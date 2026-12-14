package org.gmautostop.hitchlogmp.domain.model.race

/** Checkpoint code of the finish (§4). */
const val FINISH_CODE = "Ф"

enum class FinishMode { CHECKPOINT, CONDITION }

/**
 * Checkpoint of the legend (`races/{raceId}/checkpoints/{cpId}`).
 * [group] — number for ordered checkpoints ("1", "1А" → 1), null for floating ones ("А") and the finish.
 * Coordinates can be entered manually or imported from GPX/KML (task 2.10).
 */
data class Checkpoint(
    val id: String = "",
    val code: String = "",
    val group: Int? = null,
    val description: String = "",
    /** Only for the finish ([FINISH_CODE]). */
    val finishMode: FinishMode? = null,
    /** Coordinates entered in the console or imported from a map. */
    val coordinates: String = "",
)

enum class MemberRole { LEADER, FOLLOWER }

enum class Sex { M, F }

enum class ChronicleMode { APP, PAPER }

/** Category of a crew; the coefficient of moving time in pair races (rules of the Guild). */
enum class CrewCategory(val coefficientNumerator: Int, val coefficientDenominator: Int) {
    MALE(9, 10),
    MIXED(1, 1),
    FEMALE(21, 20);

    val coefficient: Double get() = coefficientNumerator.toDouble() / coefficientDenominator
}

/** Crew member. [uid] — linked account (by invite code), null: no account / paper chronicle. */
data class CrewMember(
    val role: MemberRole = MemberRole.LEADER,
    val name: String = "",
    val sex: Sex = Sex.M,
    val uid: String? = null,
    /**
     * Stable id of the member within the crew: the linked account follows it, not the position, so
     * removing or reordering members never moves an account to another person. Empty for a member
     * not saved yet — saveParticipant assigns one.
     */
    val id: String = "",
)

/**
 * Participant (crew) of a race (`races/{raceId}/participants/{participantId}`): solo — one LEADER,
 * pair — LEADER + FOLLOWER. Readable by the race's managers and by the crew's own members.
 */
data class Participant(
    val id: String = "",
    val raceNumber: Int? = null,
    val members: List<CrewMember> = emptyList(),
    val chronicleMode: ChronicleMode = ChronicleMode.APP,
) {
    /** Derived from members' uids; stored for rules and array-contains queries. */
    val memberUids: List<String> get() = members.mapNotNull { it.uid }.distinct()

    /** Derived from members' sex. */
    val category: CrewCategory get() = crewCategory(members.map { it.sex })

    val leader: CrewMember? get() = members.firstOrNull { it.role == MemberRole.LEADER }
}

fun crewCategory(sexes: List<Sex>): CrewCategory = when {
    sexes.isNotEmpty() && sexes.all { it == Sex.M } -> CrewCategory.MALE
    sexes.isNotEmpty() && sexes.all { it == Sex.F } -> CrewCategory.FEMALE
    else -> CrewCategory.MIXED
}

/** Contacts of a crew (`participants/{id}/private/contact`): only the race's managers. */
data class ParticipantContact(
    val phone: String? = null,
    /** Manager-only snapshots at link time, keyed by account UID. Never published. */
    val accountNames: Map<String, String> = emptyMap(),
)

/** Published participant (`races/{raceId}/publicParticipants/{participantId}`): no uids, no contacts. */
data class PublicParticipant(
    val id: String = "",
    val raceNumber: Int? = null,
    val leaderName: String = "",
    val followerNames: List<String> = emptyList(),
    val category: CrewCategory = CrewCategory.MIXED,
)

fun Participant.toPublic(): PublicParticipant = PublicParticipant(
    id = id,
    raceNumber = raceNumber,
    leaderName = leader?.name.orEmpty(),
    followerNames = members.filter { it.role == MemberRole.FOLLOWER }.map { it.name },
    category = category,
)
