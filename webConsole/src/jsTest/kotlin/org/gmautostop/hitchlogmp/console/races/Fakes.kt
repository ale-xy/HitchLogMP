package org.gmautostop.hitchlogmp.console.races

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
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
import org.gmautostop.hitchlogmp.domain.model.race.UserProfile
import org.gmautostop.hitchlogmp.domain.repository.ProfileRepository
import org.gmautostop.hitchlogmp.domain.repository.RaceRepository
import org.gmautostop.hitchlogmp.domain.repository.Response
import org.gmautostop.hitchlogmp.domain.repository.RoleRepository

/** Writes answer [result] (success by default); calls are recorded. */
class FakeRaceRepository : RaceRepository {
    val managedRaces = MutableStateFlow<Response<List<Race>>>(Response.Success(emptyList()))
    val race = MutableStateFlow<Response<Race>>(Response.Loading())
    val checkpoints = MutableStateFlow<Response<List<Checkpoint>>>(Response.Success(emptyList()))
    val participants = MutableStateFlow<Response<List<Participant>>>(Response.Success(emptyList()))
    val publicParticipants = MutableStateFlow<Response<List<PublicParticipant>>>(Response.Success(emptyList()))
    val participantContact = MutableStateFlow<Response<ParticipantContact?>>(Response.Success(null))
    val publicRace = MutableStateFlow<Response<PublicRaceSnapshot?>>(Response.Success(null))

    val calls = mutableListOf<String>()
    var createResult: Response<String> = Response.Success("new-id")
    var writeResult: Response<Unit> = Response.Success(Unit)
    var participantReadResult: Response<List<Participant>> = Response.Success(emptyList())
    var linkResult: Response<Unit> = Response.Success(Unit)
    var addArbiterResult: Response<Unit> = Response.Success(Unit)
    var participantResult: Response<String> = Response.Success("p1")
    var contactResult: Response<Unit> = Response.Success(Unit)
    /** Holds writes until completed, to observe the in-progress state. */
    var gate: CompletableDeferred<Unit>? = null

    val createdRaces = mutableListOf<Race>()
    val updatedRaces = mutableListOf<Race>()
    val arbiterInfos = mutableListOf<Pair<String, ArbiterInfo>>()
    val savedCheckpoints = mutableListOf<Checkpoint>()
    val deletedCheckpoints = mutableListOf<String>()
    val savedParticipants = mutableListOf<Participant>()
    val savedContacts = mutableListOf<ParticipantContact>()

    private fun <T> answer(call: String, result: () -> Response<T>): Flow<Response<T>> = flow {
        calls += call
        emit(Response.Loading())
        gate?.await()
        emit(result())
    }

    override fun observeManagedRaces(): Flow<Response<List<Race>>> = managedRaces
    override fun observeRace(raceId: String): Flow<Response<Race>> = race
    override fun observeCheckpoints(raceId: String): Flow<Response<List<Checkpoint>>> = checkpoints

    override fun createRace(race: Race): Flow<Response<String>> {
        createdRaces += race
        return answer("createRace") { createResult }
    }

    override fun updateRace(race: Race): Flow<Response<Unit>> {
        updatedRaces += race
        return answer("updateRace") { writeResult }
    }

    override fun setRaceStatus(raceId: String, status: RaceStatus) = answer("setRaceStatus:$raceId:$status") { writeResult }
    override fun updateLegend(raceId: String, change: (Race) -> Race): Flow<Response<Unit>> =
        updateRace(change((race.value as Response.Success<Race>).data))
    override fun updateLegendAdditional(raceId: String, freeText: String) =
        answer("updateLegendAdditional:$raceId:$freeText") { writeResult }
    override fun readParticipants(raceId: String) = answer("readParticipants:$raceId") { participantReadResult }
    override fun linkedChronicleCount(raceId: String) = flowOf(Response.Success(0))
    override fun cancelRace(raceId: String) = answer("cancelRace:$raceId") { writeResult }
    override fun deleteRace(raceId: String) = answer("deleteRace:$raceId") { writeResult }
    override fun addArbiterByCode(raceId: String, code: String) = answer("addArbiterByCode:$raceId:$code") { addArbiterResult }
    override fun removeArbiter(raceId: String, uid: String) = answer("removeArbiter:$raceId:$uid") { writeResult }
    override fun updateArbiterInfo(raceId: String, uid: String, info: ArbiterInfo): Flow<Response<Unit>> {
        arbiterInfos += uid to info
        return answer("updateArbiterInfo:$raceId:$uid") { writeResult }
    }
    override fun publishPublicSnapshot(raceId: String) = answer("publishPublicSnapshot:$raceId") { writeResult }

    // Not used by the console screens of task 2.2.
    override fun observeMyRaces(): Flow<Response<List<org.gmautostop.hitchlogmp.domain.model.race.MyRace>>> = TODO()
    override fun observePublicRace(raceId: String): Flow<Response<PublicRaceSnapshot?>> {
        calls += "observePublicRace:$raceId"
        return publicRace
    }
    override fun saveCheckpoint(raceId: String, checkpoint: Checkpoint): Flow<Response<String>> {
        savedCheckpoints += checkpoint
        return answer("saveCheckpoint:$raceId") { if (writeResult is Response.Success) Response.Success(checkpoint.id.ifBlank { "cp-new" }) else (writeResult as Response.Failure).let { Response.Failure(it.error) } }
    }
    override fun deleteCheckpoint(raceId: String, checkpointId: String): Flow<Response<Unit>> {
        deletedCheckpoints += checkpointId
        return answer("deleteCheckpoint:$raceId:$checkpointId") { writeResult }
    }
    override fun observeParticipants(raceId: String): Flow<Response<List<Participant>>> = participants
    override fun observeMyParticipant(raceId: String): Flow<Response<Participant?>> = TODO()
    override fun saveParticipant(raceId: String, participant: Participant): Flow<Response<String>> {
        savedParticipants += participant
        return answer("saveParticipant") { participantResult }
    }
    override fun deleteParticipant(raceId: String, participantId: String): Flow<Response<Unit>> = answer("deleteParticipant:$participantId") { writeResult }
    override fun linkMemberByCode(raceId: String, participantId: String, memberId: String, code: String): Flow<Response<Unit>> =
        answer("linkMemberByCode:$participantId:$memberId:$code") { linkResult }
    override fun unlinkMember(raceId: String, participantId: String, memberId: String): Flow<Response<Unit>> = answer("unlinkMember:$participantId:$memberId") { writeResult }
    override fun observeParticipantContact(raceId: String, participantId: String): Flow<Response<ParticipantContact?>> = participantContact
    override fun saveParticipantContact(raceId: String, participantId: String, contact: ParticipantContact): Flow<Response<Unit>> {
        savedContacts += contact
        return answer("saveParticipantContact:$participantId") { contactResult }
    }
    override fun observePublicParticipants(raceId: String): Flow<Response<List<PublicParticipant>>> = publicParticipants
    override fun publishParticipants(raceId: String): Flow<Response<Unit>> = answer("publishParticipants:$raceId") { writeResult }
    override fun observeRaceLogs(raceId: String): Flow<Response<List<HitchLog>>> = flowOf(Response.Success(emptyList()))
    override fun observeMyRaceLogs(): Flow<Response<List<HitchLog>>> = TODO()
    override fun createRaceLog(race: Race, participant: Participant, name: String): Flow<Response<String>> = TODO()
    override fun attachLogToRace(logId: String, race: Race, participant: Participant): Flow<Response<Unit>> = TODO()
    override fun syncRaceLogMembers(logId: String, raceId: String, participantId: String): Flow<Response<Unit>> = TODO()
}

class FakeProfileRepository : ProfileRepository {
    /** Code as typed → result of the lookup. */
    var codes: Map<String, InviteCodeOwner> = emptyMap()
    var lookupFailure: Response.Failure<InviteCodeOwner?>? = null
    var lookupGate: CompletableDeferred<Unit>? = null
    val lookups = mutableListOf<String>()

    override fun findUserByCode(code: String): Flow<Response<InviteCodeOwner?>> = flow {
        lookups += code
        emit(Response.Loading())
        lookupGate?.await()
        emit(lookupFailure ?: Response.Success(codes[code]))
    }

    var profile: Response<UserProfile?> = Response.Success(null)
    override fun observeProfile(): Flow<Response<UserProfile?>> = flowOf(profile)
    /** Saved names in order; a failure leaves the name out. */
    val savedNames = mutableListOf<String>()
    var saveFailure: Response.Failure<Unit>? = null
    var saveGate: CompletableDeferred<Unit>? = null

    override fun saveDisplayName(displayName: String): Flow<Response<Unit>> = flow {
        emit(Response.Loading())
        saveGate?.await()
        val failure = saveFailure
        if (failure != null) emit(failure)
        else {
            savedNames += displayName
            emit(Response.Success(Unit))
        }
    }

    var ownCode: Response<String> = Response.Success("R4TA9KQX")
    override fun ensureInviteCode(): Flow<Response<String>> = flow { emit(ownCode) }
    override fun reissueInviteCode(): Flow<Response<String>> = TODO()
}

class FakeRoleRepository : RoleRepository {
    val organizer = MutableStateFlow<Response<Boolean>>(Response.Success(false))
    override fun observeIsOrganizer(): Flow<Response<Boolean>> = organizer
}
