package org.gmautostop.hitchlogmp.data.race

import dev.gitlive.firebase.Firebase
import dev.gitlive.firebase.firestore.CollectionReference
import dev.gitlive.firebase.firestore.DocumentReference
import dev.gitlive.firebase.firestore.DocumentSnapshot
import dev.gitlive.firebase.firestore.FieldValue
import dev.gitlive.firebase.firestore.FieldsAndValuesUpdateDSL
import dev.gitlive.firebase.firestore.FirebaseFirestore
import dev.gitlive.firebase.firestore.QuerySnapshot
import dev.gitlive.firebase.firestore.ServerTimestampBehavior
import dev.gitlive.firebase.firestore.Source
import dev.gitlive.firebase.firestore.Timestamp
import dev.gitlive.firebase.firestore.Transaction
import dev.gitlive.firebase.firestore.WriteBatch
import dev.gitlive.firebase.firestore.firestore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import org.gmautostop.hitchlogmp.data.FirestoreFlows
import org.gmautostop.hitchlogmp.data.RaceRoleConflictException
import org.gmautostop.hitchlogmp.domain.AppError.RaceRoleConflict.Role
import org.gmautostop.hitchlogmp.data.NotFoundException
import org.gmautostop.hitchlogmp.data.toAppError
import org.gmautostop.hitchlogmp.domain.logic.InviteCode
import org.gmautostop.hitchlogmp.domain.logic.buildPublicRaceSnapshot
import org.gmautostop.hitchlogmp.domain.logic.canDeleteRace
import org.gmautostop.hitchlogmp.domain.logic.keepLinkedAccounts
import org.gmautostop.hitchlogmp.domain.logic.withMemberIds
import org.gmautostop.hitchlogmp.domain.logic.sortCheckpoints
import org.gmautostop.hitchlogmp.domain.logic.sortParticipants
import org.gmautostop.hitchlogmp.domain.logic.sortPublicParticipants
import org.gmautostop.hitchlogmp.domain.logic.sortRaces
import org.gmautostop.hitchlogmp.domain.logic.withControlEndsAt
import org.gmautostop.hitchlogmp.domain.model.HitchLog
import org.gmautostop.hitchlogmp.domain.model.race.ArbiterInfo
import org.gmautostop.hitchlogmp.domain.model.race.Checkpoint
import org.gmautostop.hitchlogmp.domain.model.race.InviteCodeOwner
import org.gmautostop.hitchlogmp.domain.model.race.Participant
import org.gmautostop.hitchlogmp.domain.model.race.ParticipantContact
import org.gmautostop.hitchlogmp.domain.model.race.PublicParticipant
import org.gmautostop.hitchlogmp.domain.model.race.PublicRaceSnapshot
import org.gmautostop.hitchlogmp.domain.model.race.Race
import org.gmautostop.hitchlogmp.domain.model.race.MyRace
import org.gmautostop.hitchlogmp.domain.model.race.RaceStatus
import org.gmautostop.hitchlogmp.domain.model.race.toPublic
import org.gmautostop.hitchlogmp.domain.repository.RaceRepository
import org.gmautostop.hitchlogmp.domain.repository.Response
import org.lighthousegames.logging.logging
import kotlin.time.Clock
import kotlin.time.Duration.Companion.seconds
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

/**
 * Firestore implementation of [RaceRepository]. Layout and rules: firestore.rules,
 * docs/RACE_SERVICE_ARCHITECTURE.md §4. Accounts get into arbiters / memberUids / members only together
 * with a [FirestoreLinkProof] (the invite code they were found by), one account per write. The
 * proof is written to the managers-only `races/{raceId}/private/linkProof` in the same batch with
 * a server timestamp checked against Rules `request.time` — never into the race or participant
 * documents, which participants read.
 *
 * The public page reads only the snapshot `publicRaces/{raceId}` ([PublicRaceSnapshot]): every write
 * that changes what it shows (race settings and legend, status, arbiters, checkpoints, published
 * list) rewrites it in the same transaction, or deletes it when publicPage is off — the change and
 * the snapshot succeed or fail together. Snapshot writes use an optimistic transaction fence on the
 * race document and repeat collection reads when that fence changes. Rules reject older clients'
 * snapshot-affecting writes unless they advance the same fence. Replacing the published participant
 * list uses a two-minute lease so another snapshot writer cannot observe its intermediate chunks.
 *
 * Linking and unlinking accounts, saving and deleting participants run in transactions: their
 * checks read the current participant and membership documents.
 */
@OptIn(ExperimentalUuidApi::class, ExperimentalCoroutinesApi::class)
internal class FirestoreRaceRepository(
    private val flows: FirestoreFlows,
    /**
     * The default app's Firestore in the app and the console. A parameter only for the emulator
     * tests (jsTest `*EmulatorTest`): each signed-in test user has its own Firebase app.
     */
    private val firestore: FirebaseFirestore = Firebase.firestore,
) : RaceRepository {

    private val racesRef = firestore.collection("races")
    private val logsRef = firestore.collection("logs")
    private fun raceRef(raceId: String) = racesRef.document(raceId)
    private fun checkpointsRef(raceId: String) = firestore.collection("races/$raceId/checkpoints")
    private fun participantsRef(raceId: String) = firestore.collection("races/$raceId/participants")
    private fun chronicleReservationRef(raceId: String, participantId: String) =
        firestore.document("races/$raceId/participants/$participantId/raceChronicle/reservation")
    private fun publicParticipantsRef(raceId: String) = firestore.collection("races/$raceId/publicParticipants")
    private fun contactRef(raceId: String, participantId: String) =
        firestore.document("races/$raceId/participants/$participantId/private/contact")
    private fun codeRef(code: String) = firestore.collection("userCodes").document(code)
    private fun linkProofRef(raceId: String) = firestore.document("races/$raceId/private/linkProof")
    private fun linkProofData(uid: String, code: String): Map<String, Any> = mapOf<String, Any>(
        "uid" to uid,
        "code" to code,
        "createdAt" to FieldValue.serverTimestamp,
    )
    private fun membersRef(raceId: String) = firestore.collection("races/$raceId/members")
    private fun publicRaceRef(raceId: String) = firestore.collection("publicRaces").document(raceId)

    private fun newId() = Uuid.random().toString()

    // ----- races -----

    override fun observeManagedRaces(): Flow<Response<List<Race>>> =
        flows.authenticatedSnapshot(emptyValue = emptyList(), errorMessage = "observeManagedRaces error") { uid ->
            combine(
                racesRef.where { "arbiters" contains uid }.where { "deleting" equalTo false }.snapshots.map { it.toRaces() },
                racesRef.where { "createdBy" equalTo uid }.where { "deleting" equalTo false }.snapshots.map { it.toRaces() },
            ) { asArbiter, asCreator -> sortRaces((asArbiter + asCreator).distinctBy { it.id }) }
        }

    override fun observeMyRaces(): Flow<Response<List<MyRace>>> =
        flows.authenticatedSnapshot(emptyValue = emptyList(), errorMessage = "observeMyRaces error") { uid ->
            // Memberships (collection group, only my own), then each race by id.
            firestore.collectionGroup("members").where { "uid" equalTo uid }.snapshots
                .map { snapshot -> snapshot.documents.map { it.data<FirestoreRaceMember>().toMembership() }.distinctBy { it.raceId }.sortedBy { it.raceId } }
                .distinctUntilChanged()
                .flatMapLatest { memberships ->
                    if (memberships.isEmpty()) {
                        flowOf(emptyList())
                    } else {
                        combine(memberships.map { membership ->
                            // Older memberships only contain the crew id. Read that crew once,
                            // without delaying the race list or keeping a participant listener.
                            val number = membership.raceNumber?.let { flowOf(it) } ?: flow<Int?> {
                                emit(null)
                                val crew = readParticipant(membership.raceId, membership.participantId)
                                if (crew != null && uid in crew.memberUids) emit(crew.raceNumber)
                            }.catch { error ->
                                log.w { "Unable to load crew number for ${membership.raceId}: ${error.message}" }
                            }
                            raceRef(membership.raceId).snapshots
                                .combine(number) { s, raceNumber ->
                                    if (s.exists) MyRace(s.data<FirestoreRace>().toRace(s.id), raceNumber) else null
                                }
                                // One race failing (e.g. PERMISSION_DENIED right after an unlink, before
                                // the members query updates) must not fail the whole list.
                                .catch { error ->
                                    log.w { "observeMyRaces: race ${membership.raceId} skipped: ${error.message}" }
                                    emit(null)
                                }
                        }) { races ->
                            val available = races.filterNotNull().filter { !it.race.deleting }.associateBy { it.race.id }
                            sortRaces(available.values.map { it.race }).map { available.getValue(it.id) }
                        }
                    }
                }
        }

    override fun observeRace(raceId: String): Flow<Response<Race>> =
        flows.authenticatedSnapshot(errorMessage = "observeRace error") { _ ->
            raceRef(raceId).snapshots.map { snapshot ->
                if (!snapshot.exists) throw NotFoundException(raceId)
                snapshot.data<FirestoreRace>().toRace(snapshot.id)
            }
        }

    override fun createRace(race: Race) = flows.repositoryFlow(isWrite = true) {
        val uid = flows.requireAuth()
        val id = newId()
        val created = race.copy(
            id = id,
            createdBy = uid,
            status = RaceStatus.DRAFT,
            arbiters = emptyList(),
            arbiterInfo = emptyMap(),
            participantsPublishedAt = null,
        ).withControlEndsAt()
        raceRef(id).set(FirestoreRace(created))
        id
    }

    override fun updateRace(race: Race) = flows.repositoryFlow(isWrite = true) {
        flows.requireAuth()
        val updated = race.withControlEndsAt()
        writePublicSnapshotChange(race.id, change = { current -> current.copy(
            name = updated.name,
            kind = updated.kind,
            timeZone = updated.timeZone,
            publicPage = updated.publicPage,
            startAt = updated.startAt,
            controlEndsAt = updated.controlEndsAt,
            legend = updated.legend,
        ) }) {
            "name" to updated.name
            "kind" to updated.kind.name
            "timeZone" to updated.timeZone
            "publicPage" to updated.publicPage
            "startAt" to updated.startAt?.toFirestoreTimestamp()
            "controlEndsAt" to updated.controlEndsAt?.toFirestoreTimestamp()
            "legend" to FirestoreLegend(updated.legend)
        }
    }

    override fun updateLegend(raceId: String, change: (Race) -> Race) = flows.repositoryFlow(isWrite = true) {
        flows.requireAuth()
        writePublicSnapshotChange(raceId, change = { current ->
            val updated = change(current)
            current.copy(startAt = updated.startAt, legend = updated.legend).withControlEndsAt()
        }) { updated ->
            "startAt" to updated.startAt?.toFirestoreTimestamp()
            "controlEndsAt" to updated.controlEndsAt?.toFirestoreTimestamp()
            "legend" to FirestoreLegend(updated.legend)
        }
    }

    override fun updateLegendAdditional(raceId: String, freeText: String) = flows.repositoryFlow(isWrite = true) {
        flows.requireAuth()
        writePublicSnapshotChange(raceId, change = { race ->
            race.copy(legend = race.legend.copy(freeText = freeText))
        }) {
            "legend.freeText" to freeText
        }
    }

    override fun setRaceStatus(raceId: String, status: RaceStatus) = flows.repositoryFlow(isWrite = true) {
        flows.requireAuth()
        writePublicSnapshotChange(raceId, change = { it.copy(status = status) }) {
            "status" to status.name
        }
    }

    override fun deleteRace(raceId: String) = flows.repositoryFlow(isWrite = true) {
        val uid = flows.requireAuth()
        // Preconditions of the race's delete rule before any write: otherwise the subcollections
        // would be gone while the race itself stays.
        val race = readRace(raceId)
        check(canDeleteRace(race, uid)) { "Race $raceId can be deleted only by its creator and only as a draft" }

        check(logsRef.where { "raceId" equalTo raceId }.get().documents.isEmpty()) {
            "The race still has linked chronicles"
        }

        check(participantsRef(raceId).get().documents.all { it.data<FirestoreParticipant>().chronicleReservationsReady }) {
            "Chronicle reservations must be migrated before deleting the race"
        }

        // Step 1: Mark the race as "deleting" so it disappears from lists immediately.
        // If the process crashes here, the race has deleting=true and won't appear in queries.
        // A retry or cleanup job can finish the remaining work.
        firestore.batch().updateFields(raceRef(raceId)) { "deleting" to true }.commit()

        // Keep every crew with its memberships and stay within the rules' document access limit.
        for (group in participantsRef(raceId).get().documents.chunked(3)) {
            var batch = firestore.batch()
            for (crew in group) {
                batch = batch.delete(crew.reference).delete(contactRef(raceId, crew.id))
                for (memberUid in crew.data<FirestoreParticipant>().memberUids) {
                    batch = batch.delete(membersRef(raceId).document(memberUid))
                }
            }
            batch.commit()
        }
        val refs = buildList {
            membersRef(raceId).get().documents.forEach { add(it.reference) }
            checkpointsRef(raceId).get().documents.forEach { add(it.reference) }
            publicParticipantsRef(raceId).get().documents.forEach { add(it.reference) }
            add(linkProofRef(raceId))
            add(publicRaceRef(raceId))
        }
        // A batch holds at most MAX_BATCH_WRITES writes (300 crews × 2 + 100 checkpoints exceed it).
        // Chunks are not atomic together; a failed delete is repeated: the race stays until the end.
        refs.chunked(MAX_BATCH_WRITES).forEach { chunk ->
            chunk.fold(firestore.batch()) { batch, ref -> batch.delete(ref) }.commit()
        }
        // The race last: subcollection rules check the race document.
        raceRef(raceId).delete()
    }

    override fun addArbiterByCode(raceId: String, code: String) = flows.repositoryFlow(isWrite = true) {
        flows.requireAuth()
        val (normalized, owner) = resolveCode(code)
        writePublicSnapshotChange(
            raceId,
            change = { current -> current.copy(
                arbiters = (current.arbiters + owner.uid).distinct(),
                arbiterInfo = current.arbiterInfo + (owner.uid to ArbiterInfo(name = owner.displayName)),
            ) },
            write = {
                if (get(membersRef(raceId).document(owner.uid)).exists) {
                    throw RaceRoleConflictException(Role.PARTICIPANT)
                }
                set(linkProofRef(raceId), linkProofData(owner.uid, normalized))
            },
        ) { updated ->
            "arbiters" to updated.arbiters
            "arbiterInfo.${owner.uid}" to FirestoreArbiterInfo(name = owner.displayName)
        }
    }

    override fun removeArbiter(raceId: String, uid: String) = flows.repositoryFlow(isWrite = true) {
        flows.requireAuth()
        writePublicSnapshotChange(raceId, change = { current ->
            current.copy(arbiters = current.arbiters - uid, arbiterInfo = current.arbiterInfo - uid)
        }) { updated ->
            "arbiters" to updated.arbiters
            "arbiterInfo.$uid" to FieldValue.delete
        }
    }

    override fun updateArbiterInfo(raceId: String, uid: String, info: ArbiterInfo) = flows.repositoryFlow(isWrite = true) {
        flows.requireAuth()
        writePublicSnapshotChange(raceId, change = { current ->
            current.copy(arbiterInfo = current.arbiterInfo + (uid to info))
        }) {
            "arbiterInfo.$uid" to FirestoreArbiterInfo(info)
        }
    }

    // ----- checkpoints -----

    override fun observeCheckpoints(raceId: String): Flow<Response<List<Checkpoint>>> =
        flows.authenticatedSnapshot(emptyValue = emptyList(), errorMessage = "observeCheckpoints error") { _ ->
            checkpointsRef(raceId).snapshots.map { snapshot ->
                sortCheckpoints(snapshot.documents.map { it.data<FirestoreCheckpoint>().toCheckpoint(it.id) })
            }
        }

    override fun saveCheckpoint(raceId: String, checkpoint: Checkpoint) = flows.repositoryFlow(isWrite = true) {
        flows.requireAuth()
        val id = checkpoint.id.ifBlank { newId() }
        val saved = checkpoint.copy(id = id)
        writePublicSnapshotChange(
            raceId,
            checkpoints = { current -> current.filter { it.id != id } + saved },
            write = { set(checkpointsRef(raceId).document(id), FirestoreCheckpoint(saved)) },
        )
        id
    }

    override fun deleteCheckpoint(raceId: String, checkpointId: String) = flows.repositoryFlow(isWrite = true) {
        flows.requireAuth()
        writePublicSnapshotChange(
            raceId,
            checkpoints = { current -> current.filter { it.id != checkpointId } },
            write = { delete(checkpointsRef(raceId).document(checkpointId)) },
        )
    }

    // ----- public page -----

    override fun observePublicRace(raceId: String): Flow<Response<PublicRaceSnapshot?>> =
        publicRaceRef(raceId).snapshots
            .map<_, Response<PublicRaceSnapshot?>> { snapshot ->
                Response.Success(if (snapshot.exists) snapshot.data<FirestorePublicRace>().toSnapshot(snapshot.id) else null)
            }
            .catch { error ->
                log.e(err = error) { "observePublicRace error: ${error.message}" }
                emit(Response.Failure(error.toAppError("observePublicRace error")))
            }

    override fun publishPublicSnapshot(raceId: String) = flows.repositoryFlow(isWrite = true) {
        flows.requireAuth()
        writePublicSnapshotChange(raceId)
    }

    /**
     * Reads collection sources, then transactionally checks their fence before applying [write]
     * and the matching public snapshot. If another snapshot writer committed between the queries
     * and transaction, the sources are reread (bounded to avoid an unending retry loop).
     */
    private suspend fun writePublicSnapshotChange(
        raceId: String,
        change: (Race) -> Race = { it },
        checkpoints: (List<Checkpoint>) -> List<Checkpoint> = { it },
        allowParticipantsPublishBy: String? = null,
        write: suspend Transaction.() -> Unit = {},
        raceFields: FieldsAndValuesUpdateDSL.(Race) -> Unit = {},
    ) {
        repeat(MAX_SNAPSHOT_WRITE_ATTEMPTS) { attempt ->
            val initial = raceRef(raceId).get()
            if (!initial.exists) throw NotFoundException(raceId)
            val dto = initial.data<FirestoreRace>()
            val version = dto.snapshotVersion
            val storedCheckpoints = checkpointsRef(raceId).get().documents
                .map { it.data<FirestoreCheckpoint>().toCheckpoint(it.id) }
            val storedPublished = publicParticipantsRef(raceId).get().documents
                .map { it.data<FirestorePublicParticipant>().toPublicParticipant(it.id) }
            try {
                firestore.runTransaction {
                    val latestSnapshot = get(raceRef(raceId))
                    if (!latestSnapshot.exists) throw NotFoundException(raceId)
                    val latestDto = latestSnapshot.data<FirestoreRace>()
                    if (latestDto.snapshotVersion != version) throw SnapshotVersionChanged()
                    if (latestDto.participantsPublishingNow() && latestDto.participantsPublishOwner != allowParticipantsPublishBy) {
                        throw ParticipantsPublishInProgress()
                    }
                    if (allowParticipantsPublishBy != null && latestDto.participantsPublishOwner != allowParticipantsPublishBy) {
                        throw ParticipantsPublishInProgress()
                    }
                    val before = latestDto.toRace(raceId)
                    val after = change(before)
                    write()
                    // A self-removing arbiter loses write access with this update.
                    // Include the version in the same write as the changed race fields.
                    updateFields(raceRef(raceId)) {
                        raceFields(after)
                        "snapshotVersion" to version + 1
                    }

                    val publicRef = publicRaceRef(raceId)
                    if (!after.publicPage) {
                        delete(publicRef)
                    } else {
                        val snapshot = buildPublicRaceSnapshot(
                            race = after,
                            checkpoints = checkpoints(storedCheckpoints),
                            publishedParticipants = storedPublished,
                            now = Clock.System.now(),
                        )
                        if (snapshot == null) delete(publicRef) else set(publicRef, FirestorePublicRace(snapshot))
                    }
                }
                return
            } catch (conflict: SnapshotVersionChanged) {
                if (attempt == MAX_SNAPSHOT_WRITE_ATTEMPTS - 1) throw conflict
            } catch (error: Throwable) {
                if (error is CancellationException) throw error
                // Some Firestore emulators/rules configurations report the losing concurrent
                // transaction as PERMISSION_DENIED before the SDK retries it. Retry only when the
                // race fence actually advanced; ordinary authorization failures are preserved.
                if (attempt == MAX_SNAPSHOT_WRITE_ATTEMPTS - 1) throw error
                val current = try {
                    raceRef(raceId).get()
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Throwable) {
                    // Loss of read access must not mask the original commit failure.
                    throw error
                }
                if (!current.exists || current.data<FirestoreRace>().snapshotVersion == version) throw error
            }
        }
    }

    private suspend fun acquireParticipantsPublishLease(raceId: String, uid: String) {
        firestore.runTransaction {
            val snapshot = get(raceRef(raceId))
            if (!snapshot.exists) throw NotFoundException(raceId)
            val current = snapshot.data<FirestoreRace>()
            check(!current.participantsPublishingNow() || current.participantsPublishOwner == uid) {
                "Another manager is publishing the participant list; retry shortly"
            }
            updateFields(raceRef(raceId)) {
                "snapshotVersion" to current.snapshotVersion + 1
                "participantsPublishOwner" to uid
                "participantsPublishLeaseUntil" to (Clock.System.now() + PARTICIPANTS_PUBLISH_LEASE_SECONDS.seconds).toFirestoreTimestamp()
            }
        }
    }

    private fun FirestoreRace.participantsPublishingNow(): Boolean =
        participantsPublishLeaseUntil?.toKotlinInstant()?.let { it > Clock.System.now() } == true

    // ----- participants -----

    override fun observeParticipants(raceId: String): Flow<Response<List<Participant>>> =
        flows.authenticatedSnapshot(emptyValue = emptyList(), errorMessage = "observeParticipants error") { _ ->
            participantsRef(raceId).snapshots.map { it.toParticipants() }
        }

    override fun readParticipants(raceId: String) = flows.repositoryFlow {
        flows.requireAuth()
        participantsRef(raceId).get(Source.SERVER).toParticipants()
    }

    private fun QuerySnapshot.toParticipants(): List<Participant> =
        sortParticipants(documents.map { it.data<FirestoreParticipant>().toParticipant(it.id) })

    override fun observeMyParticipant(raceId: String): Flow<Response<Participant?>> =
        flows.authenticatedSnapshot<Participant?>(emptyValue = null, errorMessage = "observeMyParticipant error") { uid ->
            participantsRef(raceId).where { "memberUids" contains uid }.snapshots.map { snapshot ->
                snapshot.documents.firstOrNull()?.let { it.data<FirestoreParticipant>().toParticipant(it.id) }
            }
        }

    override fun saveParticipant(raceId: String, participant: Participant) = flows.repositoryFlow(isWrite = true) {
        flows.requireAuth()
        val id = participant.id.ifBlank { newId() }
        val ref = participantsRef(raceId).document(id)
        val edited = participant.copy(id = id).withMemberIds { newId() }
        // A transaction: accounts come from the stored document as it is at commit time, by member
        // id, so a link made meanwhile by another arbiter is kept (keepLinkedAccounts).
        firestore.runTransaction {
            val snapshot = get(ref)
            val stored = snapshot.toParticipantOrNull()
            val toStore = keepLinkedAccounts(edited, stored)
            val removed = stored?.memberUids.orEmpty() - toStore.memberUids.toSet()
            val memberships = toStore.memberUids.associateWith { uid ->
                val memberRef = membersRef(raceId).document(uid)
                val snapshot = get(memberRef)
                memberRef to (if (snapshot.exists) snapshot.data<FirestoreRaceMember>() else null)
            }
            val chronicle = if (stored != null && stored.memberUids != toStore.memberUids) {
                readCrewChronicle(raceId, id)
            } else null
            if (removed.isNotEmpty()) syncAccountNames(raceId, toStore)
            updateCrewChronicle(chronicle, toStore.memberUids)
            val reservationsReady = !snapshot.exists || snapshot.data<FirestoreParticipant>().chronicleReservationsReady
            set(ref, FirestoreParticipant(toStore, reservationsReady))
            memberships.values.forEach { (memberRef, membership) ->
                if (membership?.participantId == toStore.id && membership.raceNumber != toStore.raceNumber) {
                    set(memberRef, membership.copy(raceNumber = toStore.raceNumber))
                }
            }
            removed.forEach { uid ->
                delete(membersRef(raceId).document(uid))
            }
        }
        id
    }

    override fun deleteParticipant(raceId: String, participantId: String) = flows.repositoryFlow(isWrite = true) {
        flows.requireAuth()
        val ref = participantsRef(raceId).document(participantId)
        firestore.runTransaction {
            val race = get(raceRef(raceId)).data<FirestoreRace>()
            check(!race.participantsPublishingNow()) { "The published participant list is being replaced; retry shortly" }
            val stored = get(ref).toParticipantOrNull()
            updateCrewChronicle(readCrewChronicle(raceId, participantId), emptyList())
            delete(contactRef(raceId, participantId))
            delete(publicParticipantsRef(raceId).document(participantId))
            delete(ref)
            stored?.memberUids.orEmpty().forEach { uid -> delete(membersRef(raceId).document(uid)) }
            updateFields(raceRef(raceId)) { "snapshotVersion" to race.snapshotVersion + 1 }
            Unit
        }
    }

    override fun linkMemberByCode(
        raceId: String,
        participantId: String,
        memberId: String,
        code: String,
    ) = flows.repositoryFlow(isWrite = true) {
        flows.requireAuth()
        val (normalized, owner) = resolveCode(code)
        // A transaction: the check «one account — one crew member per race» (members/{uid} holds one
        // participantId, and an unlink deletes it) and the write commit together; two arbiters linking
        // the same account at once cannot both pass it.
        firestore.runTransaction {
            val race = get(raceRef(raceId))
            if (!race.exists) throw NotFoundException(raceId)
            if (owner.uid in race.data<FirestoreRace>().arbiters) {
                throw RaceRoleConflictException(Role.ARBITER)
            }
            val snapshot = get(participantsRef(raceId).document(participantId))
            val participant = snapshot.toParticipantOrNull() ?: throw NotFoundException(participantId)
            val memberIndex = participant.memberIndexOf(memberId)
            val member = participant.members[memberIndex]
            if (member.uid == owner.uid) {
                syncAccountNames(raceId, participant, owner)
                return@runTransaction
            }
            check(owner.uid !in participant.memberUids && !get(membersRef(raceId).document(owner.uid)).exists) {
                "Account is already linked to a crew of race $raceId"
            }
            // Replaces a previously linked account in the same commit (one added uid, with the proof).
            writeMemberUid(
                raceId, participant, memberIndex,
                snapshot.data<FirestoreParticipant>().chronicleReservationsReady,
                owner, normalized,
            )
        }
    }

    override fun unlinkMember(raceId: String, participantId: String, memberId: String) =
        flows.repositoryFlow(isWrite = true) {
            flows.requireAuth()
            firestore.runTransaction {
                val snapshot = get(participantsRef(raceId).document(participantId))
                val participant = snapshot.toParticipantOrNull() ?: throw NotFoundException(participantId)
                val memberIndex = participant.memberIndexOf(memberId)
                if (participant.members[memberIndex].uid != null) {
                    writeMemberUid(
                        raceId, participant, memberIndex,
                        snapshot.data<FirestoreParticipant>().chronicleReservationsReady,
                        owner = null,
                    )
                }
            }
        }

    private suspend fun Transaction.readCrewChronicle(
        raceId: String,
        participantId: String,
    ): Pair<DocumentReference, DocumentSnapshot>? {
        val reservation = chronicleReservationRef(raceId, participantId)
        val snapshot = get(reservation)
        if (!snapshot.exists) return null
        val logId = snapshot.get<String>("logId")
        return reservation to get(logsRef.document(logId))
    }

    private fun Transaction.updateCrewChronicle(
        chronicle: Pair<DocumentReference, DocumentSnapshot>?,
        memberUids: List<String>,
    ) {
        val (reservation, log) = chronicle ?: return
        if (log.get<String>("userId") in memberUids) {
            updateFields(log.reference) { "memberUids" to memberUids }
        } else {
            updateFields(log.reference) {
                "raceId" to ""
                "sharingResetAt" to FieldValue.serverTimestamp
                "participantId" to FieldValue.delete
                "chronicleReservationId" to FieldValue.delete
                "memberUids" to FieldValue.delete
            }
            delete(reservation)
        }
    }

    // Read the manager-only document before any transaction writes, so concurrent phone edits
    // and links for other crew members survive retries. Crew-readable data contains only the UID.
    private suspend fun Transaction.syncAccountNames(raceId: String, participant: Participant, owner: InviteCodeOwner? = null) {
        val ref = contactRef(raceId, participant.id)
        val current = get(ref).privateContact()
        val updated = current.withLinkedAccounts(participant.memberUids, owner)
        if (current != updated) set(ref, updated)
    }

    private fun DocumentSnapshot.privateContact(): FirestoreParticipantContact =
        if (exists) data<FirestoreParticipantContact>() else FirestoreParticipantContact()

    /**
     * Sets members[memberIndex].uid and keeps races/{id}/members/{uid} in sync, in the transaction: the
     * new account's membership is created, the replaced account's is deleted. Adding an account needs
     * [code], written to private/linkProof in the same commit (rules check it with getAfter).
     */
    private suspend fun Transaction.writeMemberUid(
        raceId: String,
        participant: Participant,
        memberIndex: Int,
        reservationsReady: Boolean,
        owner: InviteCodeOwner?,
        code: String? = null,
    ) {
        val uid = owner?.uid
        val previousUid = participant.members[memberIndex].uid
        val updated = participant.copy(
            members = participant.members.mapIndexed { i, m -> if (i == memberIndex) m.copy(uid = uid) else m }
        )
        val chronicle = readCrewChronicle(raceId, participant.id)
        syncAccountNames(raceId, updated, owner)
        updateCrewChronicle(chronicle, updated.memberUids)
        if (uid != null) {
            set(linkProofRef(raceId), linkProofData(uid, requireNotNull(code)))
        }
        set(participantsRef(raceId).document(participant.id), FirestoreParticipant(updated, reservationsReady))
        if (uid != null) {
            set(membersRef(raceId).document(uid), FirestoreRaceMember(uid = uid, raceId = raceId, participantId = participant.id, raceNumber = participant.raceNumber))
        }
        if (previousUid != null && previousUid !in updated.memberUids) {
            // An account is linked to one crew per race (linkMemberByCode checks it).
            delete(membersRef(raceId).document(previousUid))
        }
    }

    override fun observeParticipantContact(raceId: String, participantId: String): Flow<Response<ParticipantContact?>> =
        flows.authenticatedSnapshot<ParticipantContact?>(emptyValue = null, errorMessage = "observeParticipantContact error") { _ ->
            contactRef(raceId, participantId).snapshots.map { snapshot ->
                if (snapshot.exists) snapshot.data<FirestoreParticipantContact>().toContact() else null
            }
        }

    override fun saveParticipantContact(raceId: String, participantId: String, contact: ParticipantContact) =
        flows.repositoryFlow(isWrite = true) {
            flows.requireAuth()
            val ref = contactRef(raceId, participantId)
            firestore.runTransaction {
                val current = get(ref).privateContact()
                set(ref, current.withPhone(contact.phone))
                Unit
            }
        }

    override fun observePublicParticipants(raceId: String): Flow<Response<List<PublicParticipant>>> =
        flows.authenticatedSnapshot(emptyValue = emptyList(), errorMessage = "observePublicParticipants error") { _ ->
            publicParticipantsRef(raceId).snapshots.map { snapshot ->
                snapshot.documents
                    .map { it.data<FirestorePublicParticipant>().toPublicParticipant(it.id) }
                    .let(::sortPublicParticipants)
            }
        }

    override fun publishParticipants(raceId: String) = flows.repositoryFlow(isWrite = true) {
        val uid = flows.requireAuth()
        acquireParticipantsPublishLease(raceId, uid)
        val participants = participantsRef(raceId).get().documents
            .map { it.data<FirestoreParticipant>().toParticipant(it.id) }
        val currentIds = participants.map { it.id }.toSet()
        val publishedAt = Clock.System.now()
        val publishedList = participants.map { it.toPublic() }
        // The list itself (stale entries deleted, every crew set) in chunks of ≤ MAX_BATCH_WRITES:
        // 300 crews plus removed ones may exceed one batch. publicParticipants is read only by the
        // race's managers and members, so a partly written list is not public; a failed publish is
        // repeated as a whole. The public page changes only in the last batch, together with
        // participantsPublishedAt.
        val listWrites: List<(WriteBatch) -> WriteBatch> =
            publicParticipantsRef(raceId).get().documents
                .filter { it.id !in currentIds }
                .map { stale -> { batch: WriteBatch -> batch.delete(stale.reference) } } +
                publishedList.map { published ->
                    { batch: WriteBatch ->
                        batch.set(publicParticipantsRef(raceId).document(published.id), FirestorePublicParticipant(published))
                    }
                }
        listWrites.chunked(MAX_BATCH_WRITES).forEach { chunk ->
            chunk.fold(firestore.batch()) { batch, write -> write(batch) }.commit()
        }
        writePublicSnapshotChange(
            raceId,
            change = { it.copy(participantsPublishedAt = publishedAt) },
            allowParticipantsPublishBy = uid,
        ) {
            "participantsPublishedAt" to publishedAt.toFirestoreTimestamp()
            "participantsPublishOwner" to null
            "participantsPublishLeaseUntil" to null
        }
    }

    // ----- race chronicles -----

    override fun observeRaceLogs(raceId: String): Flow<Response<List<HitchLog>>> =
        flows.authenticatedSnapshot(emptyValue = emptyList(), errorMessage = "observeRaceLogs error") { _ ->
            logsRef.where { "raceId" equalTo raceId }.snapshots.map { it.toLogs() }
        }

    override fun observeMyRaceLogs(): Flow<Response<List<HitchLog>>> =
        flows.authenticatedSnapshot(emptyValue = emptyList(), errorMessage = "observeMyRaceLogs error") { uid ->
            logsRef.where { "memberUids" contains uid }.snapshots.map { it.toLogs() }
        }

    override fun createRaceLog(race: Race, participant: Participant, name: String) = flows.repositoryFlow(isWrite = true) {
        val uid = flows.requireAuth()
        require(uid in participant.memberUids) { "Not a member of participant ${participant.id}" }
        val id = newId()
        val log = HitchLog(
            id = id,
            userId = uid,
            raceId = race.id,
            name = name,
            creationTime = Timestamp.now(),
            timeZone = race.timeZone,
            participantId = participant.id,
            memberUids = participant.memberUids,
            chronicleReservationId = participant.id,
        )
        // A create-only reservation and log write are queued atomically. Firestore Rules use
        // getAfter to ensure they arrive as one batch; competing devices cannot both reserve it.
        firestore.batch()
            .set(chronicleReservationRef(race.id, participant.id), mapOf("logId" to id, "participantId" to participant.id))
            .set(logsRef.document(id), log)
            .commit()
        id
    }

    override fun attachLogToRace(logId: String, race: Race, participant: Participant) = flows.repositoryFlow(isWrite = true) {
        val uid = flows.requireAuth()
        require(uid in participant.memberUids) { "Not a member of participant ${participant.id}" }
        val logRef = logsRef.document(logId)
        firestore.batch()
            .set(chronicleReservationRef(race.id, participant.id), mapOf("logId" to logId, "participantId" to participant.id))
            .update(logRef, mapOf(
                "raceId" to race.id,
                "participantId" to participant.id,
                "memberUids" to participant.memberUids,
                "timeZone" to race.timeZone,
                "chronicleReservationId" to participant.id,
                "sharingResetAt" to FieldValue.serverTimestamp,
            ))
            .commit()
    }

    override fun syncRaceLogMembers(logId: String, raceId: String, participantId: String) =
        flows.repositoryFlow(isWrite = true) {
            flows.requireAuth()
            val participant = readParticipant(raceId, participantId) ?: throw NotFoundException(participantId)
            logsRef.document(logId).updateFields { "memberUids" to participant.memberUids }
        }

    // ----- helpers -----

    private suspend fun readRace(raceId: String): Race {
        val snapshot = raceRef(raceId).get()
        if (!snapshot.exists) throw NotFoundException(raceId)
        return snapshot.data<FirestoreRace>().toRace(raceId)
    }

    private suspend fun readParticipant(raceId: String, participantId: String): Participant? =
        participantsRef(raceId).document(participantId).get().toParticipantOrNull()

    private fun Participant.memberIndexOf(memberId: String): Int =
        members.indexOfFirst { it.id == memberId }.takeIf { it >= 0 }
            ?: throw IllegalArgumentException("No member $memberId in participant $id")

    private fun DocumentSnapshot.toParticipantOrNull(): Participant? =
        if (exists) data<FirestoreParticipant>().toParticipant(id) else null

    /** Normalized code and its owner, or [NotFoundException] for an invalid/unknown code. */
    private suspend fun resolveCode(code: String): Pair<String, InviteCodeOwner> {
        val normalized = InviteCode.normalize(code) ?: throw NotFoundException(code)
        val snapshot = codeRef(normalized).get()
        if (!snapshot.exists) throw NotFoundException(normalized)
        return normalized to snapshot.data<FirestoreUserCode>().toOwner()
    }

    private fun QuerySnapshot.toRaces(): List<Race> =
        documents.map { it.data<FirestoreRace>().toRace(it.id) }

    private fun QuerySnapshot.toLogs(): List<HitchLog> =
        documents.map { it.data<HitchLog>(ServerTimestampBehavior.PREVIOUS).apply { id = it.id } }
            .sortedByDescending { it.creationTime.seconds }

    private companion object {
        val log = logging("FirestoreRaceRepository")
        const val MAX_SNAPSHOT_WRITE_ATTEMPTS = 3
        const val PARTICIPANTS_PUBLISH_LEASE_SECONDS = 120
        /** Firestore's limit of writes in one batch. */
        const val MAX_BATCH_WRITES = 500
    }

    private class SnapshotVersionChanged : Exception("Race changed while rebuilding its public snapshot")
    private class ParticipantsPublishInProgress : Exception("Participant list publication is in progress")
}
