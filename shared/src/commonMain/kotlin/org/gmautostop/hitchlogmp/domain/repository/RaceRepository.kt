package org.gmautostop.hitchlogmp.domain.repository

import kotlinx.coroutines.flow.Flow
import org.gmautostop.hitchlogmp.domain.model.HitchLog
import org.gmautostop.hitchlogmp.domain.model.race.ArbiterInfo
import org.gmautostop.hitchlogmp.domain.model.race.Checkpoint
import org.gmautostop.hitchlogmp.domain.model.race.Participant
import org.gmautostop.hitchlogmp.domain.model.race.ParticipantContact
import org.gmautostop.hitchlogmp.domain.model.race.PublicParticipant
import org.gmautostop.hitchlogmp.domain.model.race.PublicRaceSnapshot
import org.gmautostop.hitchlogmp.domain.model.race.Race
import org.gmautostop.hitchlogmp.domain.model.race.MyRace
import org.gmautostop.hitchlogmp.domain.model.race.RaceStatus

/**
 * Races (docs/RACE_SERVICE_ARCHITECTURE.md §4, §5.1, §5.9). Who may call what is enforced by
 * firestore.rules: «managers» are the organizer who created the race and its arbiters.
 *
 * Writes wait for the server (unlike chronicle writes): they are made online from the console,
 * and a rule rejection must reach the UI.
 */
interface RaceRepository {
    // ----- races -----

    /** Console: races where the user is an arbiter or which they created. Sorted by start, newest first. */
    fun observeManagedRaces(): Flow<Response<List<Race>>>

    /**
     * App «Мои гонки»: races where the user is linked to a participant (their memberships
     * `races/{id}/members/{uid}`, collection group query). Sorted by start, newest first.
     */
    fun observeMyRaces(): Flow<Response<List<MyRace>>>

    fun observeRace(raceId: String): Flow<Response<Race>>

    /** Organizer: creates a DRAFT race owned by the user (no arbiters/participants yet). Returns the id. */
    fun createRace(race: Race): Flow<Response<String>>

    /**
     * Managers: saves settings and the legend — name, kind, time zone, publicPage, startAt,
     * legend; controlEndsAt is recalculated (controlEndsAt()). Status, arbiters and members are
     * changed only by their own methods.
     */
    fun updateRace(race: Race): Flow<Response<Unit>>

    /** Changes the start and legend using the current race in the snapshot transaction. */
    fun updateLegend(raceId: String, change: (Race) -> Race): Flow<Response<Unit>>

    /** Updates only the additional information in the legend, including after the start. */
    fun updateLegendAdditional(raceId: String, freeText: String): Flow<Response<Unit>>

    /** «Опубликовать» / «Закрыть гонку» / reopen. DRAFT cannot be set again (rules). */
    fun setRaceStatus(raceId: String, status: RaceStatus): Flow<Response<Unit>>

    /** Creator only. Cancellation returns the original chronicles. Deletion requires an empty race. */
    fun linkedChronicleCount(raceId: String): Flow<Response<Int>>
    fun cancelRace(raceId: String): Flow<Response<Unit>>
    fun deleteRace(raceId: String): Flow<Response<Unit>>

    /**
     * Managers: adds an arbiter by their invite code (as typed: case, spaces and the dash are ignored).
     * Fails with [org.gmautostop.hitchlogmp.domain.AppError.NotFound] for an unknown code.
     */
    fun addArbiterByCode(raceId: String, code: String): Flow<Response<Unit>>

    fun removeArbiter(raceId: String, uid: String): Flow<Response<Unit>>

    /** Managers: an arbiter's public name and contact for applications (the arbiter must be in the race). */
    fun updateArbiterInfo(raceId: String, uid: String, info: ArbiterInfo): Flow<Response<Unit>>

    // ----- public page -----

    /**
     * Public page: the snapshot `publicRaces/{raceId}` — works without sign-in, 1 read per view.
     * Null when the race is not public.
     */
    fun observePublicRace(raceId: String): Flow<Response<PublicRaceSnapshot?>>

    /**
     * Managers: rebuilds the public snapshot from the race, checkpoints and the published list,
     * or deletes it when publicPage is off. Writes below update the snapshot in the same batch (a
     * failure fails the write); this is for «Обновить публичную страницу» — e.g. after concurrent
     * edits left it a step behind.
     */
    fun publishPublicSnapshot(raceId: String): Flow<Response<Unit>>

    // ----- legend: checkpoints -----

    fun observeCheckpoints(raceId: String): Flow<Response<List<Checkpoint>>>

    /** Creates (empty id) or replaces a checkpoint. Returns its id. */
    fun saveCheckpoint(raceId: String, checkpoint: Checkpoint): Flow<Response<String>>

    fun deleteCheckpoint(raceId: String, checkpointId: String): Flow<Response<Unit>>

    // ----- participants -----

    /** Managers: all participants, by race number. */
    fun observeParticipants(raceId: String): Flow<Response<List<Participant>>>

    /** Managers: reads the current private application list from the server in one query. */
    fun readParticipants(raceId: String): Flow<Response<List<Participant>>>

    /** App: the user's own crew in the race, null if they are not linked. */
    fun observeMyParticipant(raceId: String): Flow<Response<Participant?>>

    /**
     * Managers: creates (empty id) or replaces a participant. Members without an id get one
     * ([org.gmautostop.hitchlogmp.domain.model.race.CrewMember.id]). `members[].uid` of [participant]
     * are ignored: linked accounts are kept from the stored document by member id and change only by
     * [linkMemberByCode] / [unlinkMember]; removing a member unlinks its account. Returns the id.
     */
    fun saveParticipant(raceId: String, participant: Participant): Flow<Response<String>>

    fun deleteParticipant(raceId: String, participantId: String): Flow<Response<Unit>>

    /** Managers: links the account of the invite code to the crew member [memberId] of the participant. */
    fun linkMemberByCode(raceId: String, participantId: String, memberId: String, code: String): Flow<Response<Unit>>

    fun unlinkMember(raceId: String, participantId: String, memberId: String): Flow<Response<Unit>>

    /** Managers only. Null when no contact was saved. */
    fun observeParticipantContact(raceId: String, participantId: String): Flow<Response<ParticipantContact?>>

    /** Updates only the phone. Account names are maintained by link/unlink transactions. */
    fun saveParticipantContact(raceId: String, participantId: String, contact: ParticipantContact): Flow<Response<Unit>>

    /** Readers of the race (managers, members; everyone if publicPage). By race number. */
    fun observePublicParticipants(raceId: String): Flow<Response<List<PublicParticipant>>>

    /**
     * Managers: replaces publicParticipants with the current participants (stale entries are
     * deleted) and sets Race.participantsPublishedAt.
     */
    fun publishParticipants(raceId: String): Flow<Response<Unit>>

    // ----- race chronicles -----

    /** Arbiters: chronicles of the race (logs where raceId == raceId). */
    fun observeRaceLogs(raceId: String): Flow<Response<List<HitchLog>>>

    /** Members: race chronicles the user is a member of (also those created by the partner). */
    fun observeMyRaceLogs(): Flow<Response<List<HitchLog>>>

    /**
     * A linked member creates the crew's chronicle (zone = race zone). Returns the log id after
     * server acknowledgement; while offline the Firestore write remains queued and this operation
     * stays in [Response.Loading] until it succeeds or the server rejects it.
     */
    fun createRaceLog(race: Race, participant: Participant, name: String = race.name): Flow<Response<String>>

    /**
     * A linked member attaches their existing personal chronicle to the race (one way). The flow
     * stays Loading while an offline write is queued and emits Success/Failure after server ack.
     */
    fun attachLogToRace(logId: String, race: Race, participant: Participant): Flow<Response<Unit>>

    /** Member or arbiter: copies the participant's current memberUids into the chronicle. */
    fun syncRaceLogMembers(logId: String, raceId: String, participantId: String): Flow<Response<Unit>>
}
