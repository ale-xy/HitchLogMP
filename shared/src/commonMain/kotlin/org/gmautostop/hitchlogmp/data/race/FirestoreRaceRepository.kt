package org.gmautostop.hitchlogmp.data.race

import dev.gitlive.firebase.Firebase
import dev.gitlive.firebase.firestore.CollectionReference
import dev.gitlive.firebase.firestore.DocumentReference
import dev.gitlive.firebase.firestore.FieldValue
import dev.gitlive.firebase.firestore.QuerySnapshot
import dev.gitlive.firebase.firestore.Timestamp
import dev.gitlive.firebase.firestore.firestore
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withTimeout
import org.gmautostop.hitchlogmp.data.FirestoreFlows
import org.gmautostop.hitchlogmp.data.NotFoundException
import org.gmautostop.hitchlogmp.data.toAppError
import org.gmautostop.hitchlogmp.domain.logic.InviteCode
import org.gmautostop.hitchlogmp.domain.logic.buildPublicRaceSnapshot
import org.gmautostop.hitchlogmp.domain.logic.canDeleteRace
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
import org.gmautostop.hitchlogmp.domain.model.race.RaceStatus
import org.gmautostop.hitchlogmp.domain.model.race.toPublic
import org.gmautostop.hitchlogmp.domain.repository.RaceRepository
import org.gmautostop.hitchlogmp.domain.repository.Response
import org.lighthousegames.logging.logging
import kotlin.time.Clock
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

/**
 * Firestore implementation of [RaceRepository]. Layout and rules: firestore.rules,
 * docs/RACE_SERVICE_ARCHITECTURE.md §4. Accounts get into arbiters / memberUids / members only together
 * with a [FirestoreLinkProof] (the invite code they were found by), one account per write. The
 * proof is written to the managers-only `races/{raceId}/private/linkProof` in the same batch —
 * never into the race or participant documents, which participants read.
 *
 * The public page reads only the snapshot `publicRaces/{raceId}` ([PublicRaceSnapshot]): it is
 * refreshed after every write that changes what it shows (race settings and legend, status,
 * arbiters, checkpoints, published list) and deleted when publicPage is off. A failed refresh is
 * logged and does not fail the main write; [publishPublicSnapshot] repeats it.
 */
@OptIn(ExperimentalUuidApi::class, ExperimentalCoroutinesApi::class)
internal class FirestoreRaceRepository(
    private val flows: FirestoreFlows,
) : RaceRepository {
    private val firestore = Firebase.firestore

    private val racesRef = firestore.collection("races")
    private val logsRef = firestore.collection("logs")
    private fun raceRef(raceId: String) = racesRef.document(raceId)
    private fun checkpointsRef(raceId: String) = firestore.collection("races/$raceId/checkpoints")
    private fun participantsRef(raceId: String) = firestore.collection("races/$raceId/participants")
    private fun publicParticipantsRef(raceId: String) = firestore.collection("races/$raceId/publicParticipants")
    private fun contactRef(raceId: String, participantId: String) =
        firestore.document("races/$raceId/participants/$participantId/private/contact")
    private fun codeRef(code: String) = firestore.collection("userCodes").document(code)
    private fun linkProofRef(raceId: String) = firestore.document("races/$raceId/private/linkProof")
    private fun membersRef(raceId: String) = firestore.collection("races/$raceId/members")
    private fun publicRaceRef(raceId: String) = firestore.collection("publicRaces").document(raceId)

    private fun newId() = Uuid.random().toString()

    // ----- races -----

    override fun observeManagedRaces(): Flow<Response<List<Race>>> =
        flows.authenticatedSnapshot(emptyValue = emptyList(), errorMessage = "observeManagedRaces error") { uid ->
            combine(
                racesRef.where { "arbiters" contains uid }.snapshots.map { it.toRaces() },
                racesRef.where { "createdBy" equalTo uid }.snapshots.map { it.toRaces() },
            ) { asArbiter, asCreator -> sortRaces((asArbiter + asCreator).distinctBy { it.id }) }
        }

    override fun observeMyRaces(): Flow<Response<List<Race>>> =
        flows.authenticatedSnapshot(emptyValue = emptyList(), errorMessage = "observeMyRaces error") { uid ->
            // Memberships (collection group, only my own), then each race by id.
            firestore.collectionGroup("members").where { "uid" equalTo uid }.snapshots
                .map { snapshot -> snapshot.documents.map { it.data<FirestoreRaceMember>().raceId }.distinct().sorted() }
                .distinctUntilChanged()
                .flatMapLatest { raceIds ->
                    if (raceIds.isEmpty()) {
                        flowOf(emptyList())
                    } else {
                        combine(raceIds.map { raceId ->
                            raceRef(raceId).snapshots
                                .map<_, Race?> { s -> if (s.exists) s.data<FirestoreRace>().toRace(s.id) else null }
                                // One race failing (e.g. PERMISSION_DENIED right after an unlink, before
                                // the members query updates) must not fail the whole list.
                                .catch { error ->
                                    log.w { "observeMyRaces: race $raceId skipped: ${error.message}" }
                                    emit(null)
                                }
                        }) { races -> sortRaces(races.filterNotNull()) }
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
        raceRef(race.id).updateFields {
            "number" to updated.number
            "name" to updated.name
            "kind" to updated.kind.name
            "timeZone" to updated.timeZone
            "publicPage" to updated.publicPage
            "startAt" to updated.startAt?.toFirestoreTimestamp()
            "controlEndsAt" to updated.controlEndsAt?.toFirestoreTimestamp()
            "legend" to FirestoreLegend(updated.legend)
        }
        refreshPublicSnapshot(race.id)
    }

    override fun setRaceStatus(raceId: String, status: RaceStatus) = flows.repositoryFlow(isWrite = true) {
        flows.requireAuth()
        raceRef(raceId).updateFields { "status" to status.name }
        refreshPublicSnapshot(raceId)
    }

    override fun deleteRace(raceId: String) = flows.repositoryFlow(isWrite = true) {
        val uid = flows.requireAuth()
        // Preconditions of the race's delete rule before any write: otherwise the subcollections
        // would be gone while the race itself stays.
        val raceSnapshot = raceRef(raceId).get()
        if (!raceSnapshot.exists) throw NotFoundException(raceId)
        val race = raceSnapshot.data<FirestoreRace>().toRace(raceId)
        check(canDeleteRace(race, uid)) { "Race $raceId can be deleted only by its creator and only as a draft" }

        val participantIds = participantsRef(raceId).get().documents.map { it.id }
        val refs = buildList {
            membersRef(raceId).get().documents.forEach { add(it.reference) }
            checkpointsRef(raceId).get().documents.forEach { add(it.reference) }
            publicParticipantsRef(raceId).get().documents.forEach { add(it.reference) }
            participantIds.forEach { id ->
                add(contactRef(raceId, id))
                add(participantsRef(raceId).document(id))
            }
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
        firestore.batch()
            .set(linkProofRef(raceId), FirestoreLinkProof(uid = owner.uid, code = normalized))
            .updateFields(raceRef(raceId)) {
                "arbiters" to FieldValue.arrayUnion(owner.uid)
                "arbiterInfo.${owner.uid}" to FirestoreArbiterInfo(name = owner.displayName)
            }
            .commit()
        refreshPublicSnapshot(raceId)
    }

    override fun removeArbiter(raceId: String, uid: String) = flows.repositoryFlow(isWrite = true) {
        flows.requireAuth()
        raceRef(raceId).updateFields {
            "arbiters" to FieldValue.arrayRemove(uid)
            "arbiterInfo.$uid" to FieldValue.delete
        }
        refreshPublicSnapshot(raceId)
    }

    override fun updateArbiterInfo(raceId: String, uid: String, info: ArbiterInfo) = flows.repositoryFlow(isWrite = true) {
        flows.requireAuth()
        raceRef(raceId).updateFields { "arbiterInfo.$uid" to FirestoreArbiterInfo(info) }
        refreshPublicSnapshot(raceId)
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
        checkpointsRef(raceId).document(id).set(FirestoreCheckpoint(checkpoint.copy(id = id)))
        refreshPublicSnapshot(raceId)
        id
    }

    override fun deleteCheckpoint(raceId: String, checkpointId: String) = flows.repositoryFlow(isWrite = true) {
        flows.requireAuth()
        checkpointsRef(raceId).document(checkpointId).delete()
        refreshPublicSnapshot(raceId)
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
        writePublicSnapshot(raceId)
    }

    /** Rebuilds publicRaces/{raceId} from the current race (or deletes it when not public). */
    private suspend fun writePublicSnapshot(raceId: String) {
        val raceSnapshot = raceRef(raceId).get()
        if (!raceSnapshot.exists) throw NotFoundException(raceId)
        val race = raceSnapshot.data<FirestoreRace>().toRace(raceId)
        if (!race.publicPage) {
            publicRaceRef(raceId).delete()
            return
        }
        val checkpoints = checkpointsRef(raceId).get().documents.map { it.data<FirestoreCheckpoint>().toCheckpoint(it.id) }
        val published = publicParticipantsRef(raceId).get().documents
            .map { it.data<FirestorePublicParticipant>().toPublicParticipant(it.id) }
        val snapshot = buildPublicRaceSnapshot(race, checkpoints, published, Clock.System.now()) ?: return
        publicRaceRef(raceId).set(FirestorePublicRace(snapshot))
    }

    private suspend fun refreshPublicSnapshot(raceId: String) {
        try {
            writePublicSnapshot(raceId)
        } catch (e: kotlin.coroutines.cancellation.CancellationException) {
            throw e
        } catch (e: Exception) {
            log.e(err = e) { "refreshPublicSnapshot($raceId) failed; publishPublicSnapshot repeats it" }
        }
    }

    // ----- participants -----

    override fun observeParticipants(raceId: String): Flow<Response<List<Participant>>> =
        flows.authenticatedSnapshot(emptyValue = emptyList(), errorMessage = "observeParticipants error") { _ ->
            participantsRef(raceId).snapshots.map { snapshot ->
                sortParticipants(snapshot.documents.map { it.data<FirestoreParticipant>().toParticipant(it.id) })
            }
        }

    override fun observeMyParticipant(raceId: String): Flow<Response<Participant?>> =
        flows.authenticatedSnapshot<Participant?>(emptyValue = null, errorMessage = "observeMyParticipant error") { uid ->
            participantsRef(raceId).where { "memberUids" contains uid }.snapshots.map { snapshot ->
                snapshot.documents.firstOrNull()?.let { it.data<FirestoreParticipant>().toParticipant(it.id) }
            }
        }

    override fun saveParticipant(raceId: String, participant: Participant) = flows.repositoryFlow(isWrite = true) {
        flows.requireAuth()
        val id = participant.id.ifBlank { newId() }
        val existing = if (participant.id.isBlank()) null else readParticipant(raceId, id)
        val oldUids = existing?.memberUids.orEmpty()
        val added = participant.memberUids - oldUids.toSet()
        require(added.isEmpty()) { "Accounts are linked only by invite code (linkMemberByCode)" }
        val removed = oldUids - participant.memberUids.toSet()

        var batch = firestore.batch().set(participantsRef(raceId).document(id), FirestoreParticipant(participant.copy(id = id)))
        removed.forEach { batch = batch.delete(membersRef(raceId).document(it)) }
        batch.commit()
        id
    }

    override fun deleteParticipant(raceId: String, participantId: String) = flows.repositoryFlow(isWrite = true) {
        flows.requireAuth()
        val existing = readParticipant(raceId, participantId)
        var batch = firestore.batch()
            .delete(contactRef(raceId, participantId))
            .delete(publicParticipantsRef(raceId).document(participantId))
            .delete(participantsRef(raceId).document(participantId))
        existing?.memberUids.orEmpty().forEach { batch = batch.delete(membersRef(raceId).document(it)) }
        batch.commit()
    }

    override fun linkMemberByCode(
        raceId: String,
        participantId: String,
        memberIndex: Int,
        code: String,
    ) = flows.repositoryFlow(isWrite = true) {
        flows.requireAuth()
        val (normalized, owner) = resolveCode(code)
        val participant = readParticipant(raceId, participantId) ?: throw NotFoundException(participantId)
        val member = participant.members.getOrNull(memberIndex)
            ?: throw IllegalArgumentException("No member $memberIndex in participant $participantId")
        if (member.uid == owner.uid) return@repositoryFlow
        // One account — one crew member per race: members/{uid} holds one participantId, and an
        // unlink deletes it.
        check(owner.uid !in participant.memberUids && !membersRef(raceId).document(owner.uid).get().exists) {
            "Account is already linked to a crew of race $raceId"
        }
        // Replaces a previously linked account in the same batch (one added uid, with the proof).
        writeMemberUid(raceId, participant, memberIndex, owner.uid, FirestoreLinkProof(owner.uid, normalized))
    }

    override fun unlinkMember(raceId: String, participantId: String, memberIndex: Int) =
        flows.repositoryFlow(isWrite = true) {
            flows.requireAuth()
            val participant = readParticipant(raceId, participantId) ?: throw NotFoundException(participantId)
            if (participant.members.getOrNull(memberIndex)?.uid != null) {
                writeMemberUid(raceId, participant, memberIndex, uid = null)
            }
        }

    /**
     * Sets members[memberIndex].uid and keeps races/{id}/members/{uid} in sync, in one batch: the new
     * account's membership is created, the replaced account's is deleted. Adding an account needs
     * [proof], written to private/linkProof in the same batch (rules check it with getAfter).
     */
    private suspend fun writeMemberUid(
        raceId: String,
        participant: Participant,
        memberIndex: Int,
        uid: String?,
        proof: FirestoreLinkProof? = null,
    ) {
        val previousUid = participant.members[memberIndex].uid
        val updated = participant.copy(
            members = participant.members.mapIndexed { i, m -> if (i == memberIndex) m.copy(uid = uid) else m }
        )
        var batch = firestore.batch()
        if (proof != null) {
            batch = batch.set(linkProofRef(raceId), proof)
        }
        batch = batch.set(participantsRef(raceId).document(participant.id), FirestoreParticipant(updated))
        if (uid != null && proof != null) {
            batch = batch.set(
                membersRef(raceId).document(uid),
                FirestoreRaceMember(uid = uid, raceId = raceId, participantId = participant.id),
            )
        }
        if (previousUid != null && previousUid !in updated.memberUids) {
            // An account is linked to one crew per race (linkMemberByCode checks it).
            batch = batch.delete(membersRef(raceId).document(previousUid))
        }
        batch.commit()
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
            contactRef(raceId, participantId).set(FirestoreParticipantContact(contact))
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
        flows.requireAuth()
        val participants = participantsRef(raceId).get().documents
            .map { it.data<FirestoreParticipant>().toParticipant(it.id) }
        val currentIds = participants.map { it.id }.toSet()
        var batch = firestore.batch()
        publicParticipantsRef(raceId).get().documents
            .filter { it.id !in currentIds }
            .forEach { batch = batch.delete(it.reference) }
        participants.forEach { participant ->
            batch = batch.set(publicParticipantsRef(raceId).document(participant.id), FirestorePublicParticipant(participant.toPublic()))
        }
        batch = batch.updateFields(raceRef(raceId)) {
            "participantsPublishedAt" to Clock.System.now().toFirestoreTimestamp()
        }
        batch.commit()
        refreshPublicSnapshot(raceId)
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
        )
        queuedWrite("createRaceLog") { logsRef.document(id).set(log) }
        id
    }

    override fun attachLogToRace(logId: String, race: Race, participant: Participant) = flows.repositoryFlow(isWrite = true) {
        val uid = flows.requireAuth()
        require(uid in participant.memberUids) { "Not a member of participant ${participant.id}" }
        queuedWrite("attachLogToRace") {
            logsRef.document(logId).updateFields {
                "raceId" to race.id
                "participantId" to participant.id
                "memberUids" to participant.memberUids
                "timeZone" to race.timeZone
            }
        }
    }

    override fun syncRaceLogMembers(logId: String, raceId: String, participantId: String) =
        flows.repositoryFlow(isWrite = true) {
            flows.requireAuth()
            val participant = readParticipant(raceId, participantId) ?: throw NotFoundException(participantId)
            queuedWrite("syncRaceLogMembers") {
                logsRef.document(logId).updateFields { "memberUids" to participant.memberUids }
            }
        }

    // ----- helpers -----

    private suspend fun readParticipant(raceId: String, participantId: String): Participant? {
        val snapshot = participantsRef(raceId).document(participantId).get()
        return if (snapshot.exists) snapshot.data<FirestoreParticipant>().toParticipant(snapshot.id) else null
    }

    /** Normalized code and its owner, or [NotFoundException] for an invalid/unknown code. */
    private suspend fun resolveCode(code: String): Pair<String, InviteCodeOwner> {
        val normalized = InviteCode.normalize(code) ?: throw NotFoundException(code)
        val snapshot = codeRef(normalized).get()
        if (!snapshot.exists) throw NotFoundException(normalized)
        return normalized to snapshot.data<FirestoreUserCode>().toOwner()
    }

    /**
     * Chronicle writes work offline like the rest of the chronicle (FirestoreRepository): the write
     * is queued locally; a rule rejection arrives later and is only logged.
     */
    private suspend inline fun queuedWrite(operationName: String, crossinline block: suspend () -> Unit) {
        try {
            withTimeout(QUEUED_WRITE_TIMEOUT_MS) { block() }
        } catch (e: TimeoutCancellationException) {
            log.d { "$operationName: operation timed out, but write is queued locally" }
        }
    }

    private fun QuerySnapshot.toRaces(): List<Race> =
        documents.map { it.data<FirestoreRace>().toRace(it.id) }

    private fun QuerySnapshot.toLogs(): List<HitchLog> =
        documents.map { it.data<HitchLog>().apply { id = it.id } }
            .sortedByDescending { it.creationTime.seconds }

    private companion object {
        val log = logging("FirestoreRaceRepository")
        const val QUEUED_WRITE_TIMEOUT_MS = 100L
        /** Firestore's limit of writes in one batch. */
        const val MAX_BATCH_WRITES = 500
    }
}
