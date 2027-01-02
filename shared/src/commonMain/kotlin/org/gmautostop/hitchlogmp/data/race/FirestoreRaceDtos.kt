package org.gmautostop.hitchlogmp.data.race

import dev.gitlive.firebase.firestore.Timestamp
import kotlinx.serialization.EncodeDefault
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import org.gmautostop.hitchlogmp.domain.model.race.ArbiterInfo
import org.gmautostop.hitchlogmp.domain.model.race.Checkpoint
import org.gmautostop.hitchlogmp.domain.model.race.ChronicleMode
import org.gmautostop.hitchlogmp.domain.model.race.CrewCategory
import org.gmautostop.hitchlogmp.domain.model.race.CrewMember
import org.gmautostop.hitchlogmp.domain.model.race.FinishMode
import org.gmautostop.hitchlogmp.domain.model.race.InviteCodeOwner
import org.gmautostop.hitchlogmp.domain.model.race.Legend
import org.gmautostop.hitchlogmp.domain.model.race.MemberRole
import org.gmautostop.hitchlogmp.domain.model.race.Participant
import org.gmautostop.hitchlogmp.domain.model.race.ParticipantContact
import org.gmautostop.hitchlogmp.domain.model.race.PublicParticipant
import org.gmautostop.hitchlogmp.domain.model.race.PublicRaceInfo
import org.gmautostop.hitchlogmp.domain.model.race.PublicRaceSnapshot
import org.gmautostop.hitchlogmp.domain.model.race.RACE_TIME_ZONE
import org.gmautostop.hitchlogmp.domain.model.race.Race
import org.gmautostop.hitchlogmp.domain.model.race.RaceCancellation
import org.gmautostop.hitchlogmp.domain.model.race.RaceKind
import org.gmautostop.hitchlogmp.domain.model.race.RaceMembership
import org.gmautostop.hitchlogmp.domain.model.race.RaceStatus
import org.gmautostop.hitchlogmp.domain.model.race.Sex
import org.gmautostop.hitchlogmp.domain.model.race.UserProfile
import kotlin.time.Instant

// Firestore documents of the race service (docs/RACE_SERVICE_ARCHITECTURE.md §4).
// Enums are stored as strings and parsed leniently: an unknown value (written by a newer client)
// falls back to a default instead of failing the whole list.

internal fun Instant.toFirestoreTimestamp(): Timestamp = Timestamp(epochSeconds, nanosecondsOfSecond)
internal fun Timestamp.toKotlinInstant(): Instant = Instant.fromEpochSeconds(seconds, nanoseconds)

private inline fun <reified E : Enum<E>> parseEnum(value: String?, default: E): E =
    enumValues<E>().firstOrNull { it.name == value } ?: default

/**
 * Proof that an account was added by its invite code (`races/{raceId}/private/linkProof`, managers
 * only): the rules let a write add at most one uid to arbiters / memberUids / members, and only when this
 * document, written in the same batch, points to an existing `userCodes/{code}` of that uid, and
 * its server timestamp (`createdAt`) equals the commit's Rules `request.time`.
 */
@Serializable
internal data class FirestoreLinkProof(
    val uid: String = "",
    val code: String = "",
    val createdAt: Timestamp? = null,
)

@Serializable
internal data class FirestoreArbiterInfo(
    val name: String = "",
    val contact: String? = null,
) {
    constructor(from: ArbiterInfo) : this(
        name = from.name.trim(),
        contact = from.contact?.trim()?.takeIf { it.isNotEmpty() },
    )

    fun toArbiterInfo() = ArbiterInfo(name = name, contact = contact)
}

@Serializable
internal data class FirestoreLegend(
    val freeText: String = "",
    val startPlace: String = "",
    /** Start type (dropdown, currently only "Беговой"). */
    val startType: String = "",
    /** Start coordinates (latitude, longitude). */
    val startCoords: String = "",
    val restMinutes: Int? = null,
    val restParts: Int? = null,
    val controlTimeMinutes: Int? = null,
    val safetyDeadline: Timestamp? = null,
    val closures: List<String> = emptyList(),
    /** Note about closures. */
    val closuresNote: String = "",
    /** Legacy text retained in stored legends. Arbiter details come from the race settings. */
    val arbiterText: String = "",
    val mapUrl: String? = null,
    val mapFile: String? = null,
) {
    constructor(from: Legend) : this(
        freeText = from.freeText,
        startPlace = from.startPlace,
        startType = from.startType,
        startCoords = from.startCoords,
        restMinutes = from.restMinutes,
        restParts = from.restParts,
        controlTimeMinutes = from.controlTimeMinutes,
        safetyDeadline = from.safetyDeadline?.toFirestoreTimestamp(),
        closures = from.closures,
        closuresNote = from.closuresNote,
        arbiterText = from.arbiterText,
        mapUrl = from.mapUrl,
        mapFile = from.mapFile,
    )

    fun toLegend() = Legend(
        freeText = freeText,
        startPlace = startPlace,
        startType = startType,
        startCoords = startCoords,
        restMinutes = restMinutes,
        restParts = restParts,
        controlTimeMinutes = controlTimeMinutes,
        safetyDeadline = safetyDeadline?.toKotlinInstant(),
        closures = closures,
        closuresNote = closuresNote,
        arbiterText = arbiterText,
        mapUrl = mapUrl,
        mapFile = mapFile,
    )
}

@Serializable
internal data class FirestoreRace(
    val id: String = "",
    val name: String = "",
    val kind: String = RaceKind.PAIR.name,
    val status: String = RaceStatus.DRAFT.name,
    val timeZone: String = RACE_TIME_ZONE,
    val createdBy: String = "",
    val arbiters: List<String> = emptyList(),
    val arbiterInfo: Map<String, FirestoreArbiterInfo> = emptyMap(),
    val publicPage: Boolean = false,
    val startAt: Timestamp? = null,
    val controlEndsAt: Timestamp? = null,
    val participantsPublishedAt: Timestamp? = null,
    val legend: FirestoreLegend = FirestoreLegend(),
    /** True while the race is being deleted; hides it from lists until cleanup finishes. */
    val deleting: Boolean = false,
    val cancellation: String? = null,
    /** Optimistic fence for writes that rebuild the public snapshot. Older documents read as 0. */
    val snapshotVersion: Int = 0,
    /** Lease owner while publicParticipants is replaced in multiple batches. */
    val participantsPublishOwner: String? = null,
    val participantsPublishLeaseUntil: Timestamp? = null,
    @OptIn(ExperimentalSerializationApi::class)
    @EncodeDefault(EncodeDefault.Mode.NEVER)
    val chroniclesPublishedAt: Timestamp? = null,
) {
    constructor(from: Race) : this(
        id = from.id,
        name = from.name,
        kind = from.kind.name,
        status = from.status.name,
        timeZone = from.timeZone,
        createdBy = from.createdBy,
        arbiters = from.arbiters,
        arbiterInfo = from.arbiterInfo.mapValues { FirestoreArbiterInfo(it.value) },
        publicPage = from.publicPage,
        startAt = from.startAt?.toFirestoreTimestamp(),
        controlEndsAt = from.controlEndsAt?.toFirestoreTimestamp(),
        participantsPublishedAt = from.participantsPublishedAt?.toFirestoreTimestamp(),
        legend = FirestoreLegend(from.legend),
        deleting = from.deleting,
    )

    /** [documentId] wins over the stored id field. */
    fun toRace(documentId: String = id) = Race(
        id = documentId,
        name = name,
        kind = parseEnum(kind, RaceKind.PAIR),
        status = parseEnum(status, RaceStatus.DRAFT),
        timeZone = timeZone,
        createdBy = createdBy,
        arbiters = arbiters,
        arbiterInfo = arbiterInfo.mapValues { it.value.toArbiterInfo() },
        publicPage = publicPage,
        startAt = startAt?.toKotlinInstant(),
        controlEndsAt = controlEndsAt?.toKotlinInstant(),
        participantsPublishedAt = participantsPublishedAt?.toKotlinInstant(),
        legend = legend.toLegend(),
        deleting = deleting,
        chroniclesPublishedAt = chroniclesPublishedAt?.toKotlinInstant(),
        cancellation = RaceCancellation.entries.firstOrNull { it.name == cancellation },
    )
}

@Serializable
internal data class FirestoreCheckpoint(
    val id: String = "",
    val code: String = "",
    val group: Int? = null,
    val description: String = "",
    val coordinates: String = "",
    val finishMode: String? = null,
) {
    constructor(from: Checkpoint) : this(
        id = from.id,
        code = from.code,
        group = from.group,
        description = from.description,
        coordinates = from.coordinates,
        finishMode = from.finishMode?.name,
    )

    fun toCheckpoint(documentId: String = id) = Checkpoint(
        id = documentId,
        code = code,
        group = group,
        description = description,
        coordinates = coordinates,
        finishMode = finishMode?.let { parseEnum(it, FinishMode.CHECKPOINT) },
    )
}

@Serializable
internal data class FirestoreCrewMember(
    val role: String = MemberRole.LEADER.name,
    val name: String = "",
    val sex: String = Sex.M.name,
    val uid: String? = null,
    val id: String = "",
) {
    constructor(from: CrewMember) : this(from.role.name, from.name, from.sex.name, from.uid, from.id)

    /** A member stored before ids existed gets "m{index}" — stable until the crew is saved with real ids. */
    fun toCrewMember(index: Int) = CrewMember(
        role = parseEnum(role, MemberRole.LEADER),
        name = name,
        sex = parseEnum(sex, Sex.M),
        uid = uid?.takeIf { it.isNotEmpty() },
        id = id.ifBlank { "m$index" },
    )
}

@Serializable
internal data class FirestoreParticipant(
    val id: String = "",
    val raceNumber: Int? = null,
    val members: List<FirestoreCrewMember> = emptyList(),
    /** Derived from members[].uid — for rules and array-contains queries. */
    val memberUids: List<String> = emptyList(),
    /** Derived from members[].sex. */
    val category: String = CrewCategory.MIXED.name,
    val chronicleMode: String = ChronicleMode.APP.name,
    val chronicleReservationsReady: Boolean = false,
) {
    constructor(from: Participant, chronicleReservationsReady: Boolean = true) : this(
        id = from.id,
        raceNumber = from.raceNumber,
        members = from.members.map(::FirestoreCrewMember),
        memberUids = from.memberUids,
        category = from.category.name,
        chronicleMode = from.chronicleMode.name,
        chronicleReservationsReady = chronicleReservationsReady,
    )

    fun toParticipant(documentId: String = id) = Participant(
        id = documentId,
        raceNumber = raceNumber,
        members = members.mapIndexed { index, member -> member.toCrewMember(index) },
        chronicleMode = parseEnum(chronicleMode, ChronicleMode.APP),
    )
}

/** `races/{raceId}/members/{uid}` — `raceNumber` is an optional cached number (rules). */
@Serializable
internal data class FirestoreRaceMember(
    val uid: String = "",
    val raceId: String = "",
    val participantId: String = "",
    val raceNumber: Int? = null,
) {
    fun toMembership() = RaceMembership(uid = uid, raceId = raceId, participantId = participantId, raceNumber = raceNumber)
}

@Serializable
internal data class FirestoreParticipantContact(
    val phone: String? = null,
    val accountNames: Map<String, String> = emptyMap(),
) {
    constructor(from: ParticipantContact) : this(
        phone = from.phone?.trim()?.takeIf { it.isNotEmpty() },
        accountNames = from.accountNames,
    )

    fun toContact() = ParticipantContact(phone = phone, accountNames = accountNames)

    fun withPhone(value: String?) = copy(phone = value?.trim()?.takeIf { it.isNotEmpty() })

    fun withLinkedAccounts(uids: List<String>, owner: InviteCodeOwner? = null): FirestoreParticipantContact {
        val names = accountNames.filterKeys { it in uids }.toMutableMap()
        if (owner != null && owner.uid in uids) {
            val name = owner.displayName.trim()
            if (name.isEmpty()) names.remove(owner.uid) else names[owner.uid] = name
        }
        return copy(accountNames = names)
    }
}

@Serializable
internal data class FirestorePublicParticipant(
    val id: String = "",
    val raceNumber: Int? = null,
    val leaderName: String = "",
    val followerNames: List<String> = emptyList(),
    val category: String = CrewCategory.MIXED.name,
) {
    constructor(from: PublicParticipant) : this(
        id = from.id,
        raceNumber = from.raceNumber,
        leaderName = from.leaderName,
        followerNames = from.followerNames,
        category = from.category.name,
    )

    fun toPublicParticipant(documentId: String = id) = PublicParticipant(
        id = documentId,
        raceNumber = raceNumber,
        leaderName = leaderName,
        followerNames = followerNames,
        category = parseEnum(category, CrewCategory.MIXED),
    )
}

@Serializable
internal data class FirestoreUserProfile(
    val displayName: String = "",
    val inviteCode: String? = null,
) {
    fun toUserProfile(uid: String) = UserProfile(uid = uid, displayName = displayName, inviteCode = inviteCode)
}

@Serializable
internal data class FirestoreUserCode(
    val uid: String = "",
    val displayName: String = "",
) {
    fun toOwner() = InviteCodeOwner(uid = uid, displayName = displayName)
}

/** Public fields of the race in `publicRaces/{raceId}` — exactly the keys the rules allow. */
@Serializable
internal data class FirestorePublicRaceInfo(
    val name: String = "",
    val kind: String = RaceKind.PAIR.name,
    val status: String = RaceStatus.DRAFT.name,
    val timeZone: String = RACE_TIME_ZONE,
    val startAt: Timestamp? = null,
    val controlEndsAt: Timestamp? = null,
    val participantsPublishedAt: Timestamp? = null,
    val legend: FirestoreLegend = FirestoreLegend(),
    val arbiters: List<FirestoreArbiterInfo> = emptyList(),
) {
    constructor(from: PublicRaceInfo) : this(
        name = from.name,
        kind = from.kind.name,
        status = from.status.name,
        timeZone = from.timeZone,
        startAt = from.startAt?.toFirestoreTimestamp(),
        controlEndsAt = from.controlEndsAt?.toFirestoreTimestamp(),
        participantsPublishedAt = from.participantsPublishedAt?.toFirestoreTimestamp(),
        legend = FirestoreLegend(from.legend),
        arbiters = from.arbiters.map(::FirestoreArbiterInfo),
    )

    fun toPublicRaceInfo() = PublicRaceInfo(
        name = name,
        kind = parseEnum(kind, RaceKind.PAIR),
        status = parseEnum(status, RaceStatus.DRAFT),
        timeZone = timeZone,
        startAt = startAt?.toKotlinInstant(),
        controlEndsAt = controlEndsAt?.toKotlinInstant(),
        participantsPublishedAt = participantsPublishedAt?.toKotlinInstant(),
        legend = legend.toLegend(),
        arbiters = arbiters.map { it.toArbiterInfo() },
    )
}

/** `publicRaces/{raceId}` — snapshot for the public page (rules: fixed keys, size limits). */
@Serializable
internal data class FirestorePublicRace(
    val raceId: String = "",
    val race: FirestorePublicRaceInfo = FirestorePublicRaceInfo(),
    val checkpoints: List<FirestoreCheckpoint> = emptyList(),
    val participants: List<FirestorePublicParticipant> = emptyList(),
    val updatedAt: Timestamp? = null,
) {
    constructor(from: PublicRaceSnapshot) : this(
        raceId = from.raceId,
        race = FirestorePublicRaceInfo(from.race),
        checkpoints = from.checkpoints.map(::FirestoreCheckpoint),
        participants = from.participants.map(::FirestorePublicParticipant),
        updatedAt = from.updatedAt.toFirestoreTimestamp(),
    )

    fun toSnapshot(documentId: String = raceId) = PublicRaceSnapshot(
        raceId = documentId,
        race = race.toPublicRaceInfo(),
        checkpoints = checkpoints.map { it.toCheckpoint() },
        participants = participants.map { it.toPublicParticipant() },
        updatedAt = updatedAt?.toKotlinInstant() ?: Instant.fromEpochSeconds(0),
    )
}
