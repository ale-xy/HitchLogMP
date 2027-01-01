package org.gmautostop.hitchlogmp.console.participants

import org.gmautostop.hitchlogmp.console.races.ConsoleError
import org.gmautostop.hitchlogmp.console.Strings
import org.gmautostop.hitchlogmp.domain.logic.InviteCode
import org.gmautostop.hitchlogmp.domain.model.race.CrewCategory
import org.gmautostop.hitchlogmp.domain.model.race.CrewMember
import org.gmautostop.hitchlogmp.domain.model.race.MemberRole
import org.gmautostop.hitchlogmp.domain.model.race.Participant
import org.gmautostop.hitchlogmp.domain.model.race.PublicParticipant
import org.gmautostop.hitchlogmp.domain.model.race.Sex
import org.gmautostop.hitchlogmp.domain.model.race.ChronicleMode

/** State and view data for the Participants screen. */

// =========== Row data for the participants table ===========

data class ParticipantRow(
    val id: String,
    val number: Int?,
    val leader: MemberView,
    val follower: MemberView?,
    val category: CrewCategory,
    val chronicleMode: ChronicleMode,
    val additionalFollowers: List<MemberView> = emptyList(),
)

data class MemberView(
    val id: String,
    val name: String,
    val sex: Sex,
    val uid: String?, // linked account uid, null = not linked / paper
    val accountStatus: AccountStatus,
)

enum class AccountStatus {
    LINKED,       // ✓ аккаунт привязан
    NO_ACCOUNT,   // нет аккаунта (can be linked)
    NOT_NEEDED,   // аккаунт не нужен (paper chronicle)
}

/** Converts a Participant to a row for the table. */
fun Participant.toRow(): ParticipantRow {
    val leader = members.firstOrNull { it.role == MemberRole.LEADER } ?: return ParticipantRow(
        id = id, number = raceNumber, leader = MemberView("", "", Sex.M, null, AccountStatus.NOT_NEEDED),
        follower = null, category = category, chronicleMode = chronicleMode
    )
    val follower = members.firstOrNull { it.role == MemberRole.FOLLOWER }
    return ParticipantRow(
        id = id,
        number = raceNumber,
        leader = leader.toMemberView(chronicleMode),
        follower = follower?.toMemberView(chronicleMode),
        category = category,
        chronicleMode = chronicleMode,
        additionalFollowers = members.filter { it.role == MemberRole.FOLLOWER }.drop(1).map { it.toMemberView(chronicleMode) },
    )
}

private fun CrewMember.toMemberView(chronicleMode: ChronicleMode): MemberView {
    val status = when {
        uid != null -> AccountStatus.LINKED
        chronicleMode == ChronicleMode.PAPER -> AccountStatus.NOT_NEEDED
        else -> AccountStatus.NO_ACCOUNT
    }
    return MemberView(
        id = id,
        name = name.trim(),
        sex = sex,
        uid = uid,
        accountStatus = status,
    )
}

// =========== Dialog: CrewNew ===========

data class CrewNewForm(
    val number: String = "",
    val phone: String = "",
    val dirty: Boolean = false,
    val chronicleMode: ChronicleMode = ChronicleMode.APP,
    val leader: CrewMemberForm = CrewMemberForm(role = MemberRole.LEADER),
    val follower: CrewMemberForm? = CrewMemberForm(role = MemberRole.FOLLOWER), // null = solo
    val secondFollower: CrewMemberForm? = null,
    val saving: Boolean = false,
    val numberError: String? = null,
    val phoneError: String? = null,
    val leaderNameError: String? = null,
    val followerNameError: String? = null,
    val secondFollowerNameError: String? = null,
) {
    val hasFollower: Boolean get() = follower != null
    val hasSecondFollower: Boolean get() = secondFollower != null
    val leaderCodeNormalized: String? get() = InviteCode.normalize(leader.code)
    val followerCodeNormalized: String? get() = follower?.let { InviteCode.normalize(it.code) }

    val canSave: Boolean get() = !saving &&
        number.trim().toIntOrNull() != null &&
        leader.name.trim().isNotEmpty() &&
        (follower == null || follower!!.name.trim().isNotEmpty()) &&
        (secondFollower == null || secondFollower!!.name.trim().isNotEmpty()) &&
        leaderNameError == null &&
        followerNameError == null &&
        secondFollowerNameError == null &&
        numberError == null &&
        phoneError == null
}

data class CrewMemberForm(
    val role: MemberRole,
    val name: String = "",
    val sex: Sex = Sex.M,
    val code: String = "",
    val searching: Boolean = false,
    val found: FoundAccount? = null,
    val notFound: Boolean = false,
    val alreadyLinked: Boolean = false,
    val linking: Boolean = false,
    /** New-crew form only: user confirmed linking after the participant is saved. */
    val linkRequested: Boolean = false,
) {
    val codeNormalized: String? get() = InviteCode.normalize(code)
    val canLink: Boolean get() = found != null && !found.isArbiter && !alreadyLinked && !linking && !linkRequested && !searching
}

data class FoundAccount(
    val uid: String,
    val displayName: String,
    val authProvider: String, // "Google", "Email", etc.
    val isArbiter: Boolean = false,
)

// =========== Dialog: CrewAccounts (edit existing participant) ===========

data class CrewAccountsForm(
    val participantId: String,
    val number: String = "",
    val phone: String = "",
    val dirty: Boolean = false,
    val chronicleMode: ChronicleMode = ChronicleMode.APP,
    val leader: CrewMemberEditForm,
    val follower: CrewMemberEditForm?,
    val secondFollower: CrewMemberEditForm? = null,
    val saving: Boolean = false,
    val numberError: String? = null,
    val phoneError: String? = null,
    val leaderNameError: String? = null,
    val followerNameError: String? = null,
    val secondFollowerNameError: String? = null,
    /** Existing contact has been read; saving before this would risk erasing it. */
    val contactLoaded: Boolean = false,
    val accountRemovalLocked: Boolean = false,
) {
    val hasFollower: Boolean get() = follower != null
    val hasSecondFollower: Boolean get() = secondFollower != null
    val canSave: Boolean get() = !saving && contactLoaded &&
        number.trim().toIntOrNull() != null &&
        leader.name.trim().isNotEmpty() &&
        (follower == null || follower!!.name.trim().isNotEmpty()) &&
        (secondFollower == null || secondFollower!!.name.trim().isNotEmpty()) &&
        leaderNameError == null &&
        followerNameError == null &&
        secondFollowerNameError == null &&
        numberError == null &&
        phoneError == null
}

data class CrewMemberEditForm(
    val memberId: String,
    val role: MemberRole,
    val name: String = "",
    val sex: Sex = Sex.M,
    val uid: String? = null, // currently linked
    val accountName: String? = null, // private account snapshot, independent of the race name
    val code: String = "",
    val searching: Boolean = false,
    val found: FoundAccount? = null,
    val notFound: Boolean = false,
    val alreadyLinked: Boolean = false,
    val linking: Boolean = false,
    val unlinking: Boolean = false,
    val linkRequested: Boolean = false,
    val unlinkRequested: Boolean = false,
) {
    val hasLinkedAccount: Boolean get() = uid != null
    val codeNormalized: String? get() = InviteCode.normalize(code)
    val canLink: Boolean get() = found != null && !found.isArbiter && !linking && !searching && (uid == null || unlinkRequested) && !alreadyLinked && !linkRequested
    val canUnlink: Boolean get() = uid != null && !unlinking && !unlinkRequested
}

// =========== Dialog: Publish ===========

/** Simple confirmation dialog — just shows crew count. */
data class PublishDialogData(
    val crewCount: Int,
    val publishing: Boolean = false,
)

// =========== Screen content state ===========

sealed interface ParticipantsContent {
    data object Loading : ParticipantsContent
    data class Loaded(val rows: List<ParticipantRow>, val participantsPublishedAt: String?, val canPublish: Boolean) : ParticipantsContent
    data class Error(val error: ConsoleError) : ParticipantsContent
    data class Empty(val canPublish: Boolean) : ParticipantsContent
}

/** The full screen state, held in a single StateFlow. */
data class ParticipantsState(
    val content: ParticipantsContent = ParticipantsContent.Loading,
    val dialog: ParticipantsDialog? = null,
    val busy: Boolean = false,
    val error: ConsoleError? = null,
)

sealed interface ParticipantsDialog {
    data class CrewNew(val form: CrewNewForm) : ParticipantsDialog
    data class CrewAccounts(val form: CrewAccountsForm) : ParticipantsDialog
    data class Publish(val data: PublishDialogData) : ParticipantsDialog
    data class Delete(val participantId: String) : ParticipantsDialog
    data class ConfirmDiscard(val pending: ParticipantsDialog) : ParticipantsDialog
}

fun validateInternationalPhone(value: String): String? {
    val phone = value.trim()
    if (phone.isEmpty()) return null
    if (!phone.startsWith('+') || phone.count { it == '+' } != 1) return Strings.invalidPhone
    if (phone.any { !it.isDigit() && it !in "+ ()-." }) return Strings.invalidPhone
    val digits = phone.filter(Char::isDigit)
    if (digits.length !in 7..15 || digits.firstOrNull() == '0') return Strings.invalidPhone
    return null
}

/** Status string for the banner. */
fun ParticipantsContent.statusText(): String? = when (this) {
    is ParticipantsContent.Loaded -> {
        if (participantsPublishedAt != null) {
            val changed = canPublish // if canPublish=true and publishedAt != null, it means changed
            if (changed) "Список изменён после публикации $participantsPublishedAt" else "Список опубликован $participantsPublishedAt"
        } else {
            null
        }
    }
    is ParticipantsContent.Empty -> null
    else -> null
}
