package org.gmautostop.hitchlogmp.console.ui.participants

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.MainScope
import mui.material.Alert
import mui.material.Popover
import react.useState
import web.dom.Element
import org.gmautostop.hitchlogmp.console.ui.CloseIcon
import mui.material.Avatar
import mui.material.Box
import mui.material.Button
import mui.material.ButtonColor
import mui.material.ButtonVariant
import mui.material.Dialog
import mui.material.DialogActions
import mui.material.DialogContent
import mui.material.DialogContentText
import mui.material.DialogTitle
import mui.material.FormControlLabel
import mui.material.IconButton
import mui.material.Radio
import mui.material.RadioGroup
import mui.material.Switch
import mui.material.Typography
import mui.material.styles.TypographyVariant
import mui.system.sx
import org.gmautostop.hitchlogmp.console.Strings
import org.gmautostop.hitchlogmp.console.participants.AccountStatus
import org.gmautostop.hitchlogmp.console.participants.CrewAccountsForm
import org.gmautostop.hitchlogmp.console.participants.CrewMemberEditForm
import org.gmautostop.hitchlogmp.console.participants.CrewMemberForm
import org.gmautostop.hitchlogmp.console.participants.CrewNewForm
import org.gmautostop.hitchlogmp.console.participants.ParticipantsDialog
import org.gmautostop.hitchlogmp.console.participants.ParticipantsState
import org.gmautostop.hitchlogmp.console.participants.ParticipantsStore
import org.gmautostop.hitchlogmp.console.participants.PublishDialogData
import org.gmautostop.hitchlogmp.console.races.initialsOf
import org.gmautostop.hitchlogmp.console.ui.MobileDialogBar
import org.gmautostop.hitchlogmp.console.ui.LegendDeleteIcon
import org.gmautostop.hitchlogmp.console.ui.StoreTextField
import org.gmautostop.hitchlogmp.console.ui.onTextChange
import org.gmautostop.hitchlogmp.domain.model.race.ChronicleMode
import org.gmautostop.hitchlogmp.domain.model.race.MemberRole
import org.gmautostop.hitchlogmp.domain.model.race.Sex
import org.gmautostop.hitchlogmp.domain.model.race.crewCategory
import react.FC
import react.Props
import react.ReactNode
import react.create
import web.cssom.AlignItems
import web.cssom.BackgroundColor
import web.cssom.Border
import web.cssom.Color
import web.cssom.Display
import web.cssom.FlexDirection
import web.cssom.FlexWrap
import web.cssom.number
import web.cssom.px

external interface ParticipantsDialogsProps : Props {
    var store: ParticipantsStore
    var state: ParticipantsState
    var desktop: Boolean
}

private val CrewError = FC<ParticipantsDialogsProps> { props ->
    props.state.error?.let { error ->
        Alert {
            severity = "error".unsafeCast<mui.system.Union>()
            role = "alert"
            onClose = { props.store.dismissError() }
            sx {
                zIndex = web.cssom.integer(1500)
                if (props.desktop) {
                    position = web.cssom.Position.absolute
                    left = 16.px
                    bottom = 2.px
                    maxWidth = "calc(100% - 240px)".unsafeCast<web.cssom.MaxWidth>()
                } else {
                    position = web.cssom.Position.fixed
                    top = 60.px
                    left = 12.px
                    right = 12.px
                }
            }
            +Strings.consoleError(error)
        }
    }
}

/** All dialogs of the Participants screen. */
val ParticipantsDialogs = FC<ParticipantsDialogsProps> { props ->
    val store = props.store
    val dialog = props.state.dialog
    val busy = props.state.busy

    // CrewNew dialog
    Dialog {
        val form = (dialog as? ParticipantsDialog.CrewNew)?.form
        open = form != null
        fullScreen = !props.desktop
        maxWidth = "md"
        fullWidth = !props.desktop
        if (props.desktop) asDynamic().PaperProps = js("({ sx: { width: 760, maxWidth: 'calc(100% - 64px)' } })")
        onClose = { _, _ -> store.closeDialog() }
        if (form != null) {
            CrewError { this.state = props.state; this.store = store; this.desktop = props.desktop }
            if (props.desktop) {
                DialogTitle { +Strings.newCrewTitle }
                DialogContent {
                    CrewNewFields { this.store = store; this.form = form; this.desktop = true }
                }
                DialogActions {
                    Button {
                        disabled = form.saving
                        onClick = { store.closeDialog() }
                        +Strings.cancel
                    }
                    Button {
                        disabled = !form.canSave
                        onClick = { store.confirmCrewNew() }
                        +Strings.save
                    }
                }
            } else {
                MobileDialogBar {
                    title = Strings.newCrewTitle
                    actionLabel = Strings.save
                    actionEnabled = form.canSave
                    onClose = { store.closeDialog() }
                    onAction = { store.confirmCrewNew() }
                }
                Box {
                    sx { padding = 16.px }
                    CrewNewFields { this.store = store; this.form = form; this.desktop = false }
                }
            }
        }
    }

    // CrewAccounts dialog (edit existing)
    Dialog {
        val form = (dialog as? ParticipantsDialog.CrewAccounts)?.form
        open = form != null
        fullScreen = !props.desktop
        maxWidth = "md"
        fullWidth = !props.desktop
        if (props.desktop) asDynamic().PaperProps = js("({ sx: { width: 760, maxWidth: 'calc(100% - 64px)' } })")
        onClose = { _, _ -> store.closeDialog() }
        if (form != null) {
            CrewError { this.state = props.state; this.store = store; this.desktop = props.desktop }
            if (props.desktop) {
                DialogTitle { +Strings.crewTitle(form.number) }
                DialogContent {
                    CrewAccountsFields { this.store = store; this.form = form; this.desktop = true }
                }
                DialogActions {
                    Button {
                        disabled = form.saving
                        onClick = { store.closeDialog() }
                        +Strings.cancel
                    }
                    Button {
                        disabled = !form.canSave
                        onClick = { store.confirmCrewAccounts() }
                        +Strings.save
                    }
                }
            } else {
                MobileDialogBar {
                    title = Strings.crewTitle(form.number)
                    actionLabel = Strings.save
                    actionEnabled = form.canSave
                    onClose = { store.closeDialog() }
                    onAction = { store.confirmCrewAccounts() }
                }
                Box {
                    sx { padding = 16.px }
                    CrewAccountsFields { this.store = store; this.form = form; this.desktop = false }
                }
            }
        }
    }

    // Publish dialog
    Dialog {
        val data = (dialog as? ParticipantsDialog.Publish)?.data
        open = data != null
        maxWidth = "sm"
        fullWidth = true
        onClose = { _, _ -> store.closeDialog() }
        if (data != null) {
            DialogTitle { +Strings.publishParticipantsConfirm }
            DialogContent {
                DialogContentText { +Strings.publishParticipantsDescription(data.crewCount) }
            }
            DialogActions {
                Button {
                    disabled = data.publishing || busy
                    onClick = { store.closeDialog() }
                    +Strings.cancel
                }
                Button {
                    disabled = data.publishing || busy
                    onClick = { store.confirmPublish() }
                    +Strings.publish
                }
            }
        }
    }

    // Delete participant confirmation
    Dialog {
        val delete = dialog as? ParticipantsDialog.Delete
        open = delete != null
        maxWidth = "sm"
        fullWidth = true
        onClose = { _, _ -> store.closeDialog() }
        if (delete != null) {
            DialogTitle { +Strings.deleteCrewConfirmTitle }
            DialogContent {
                DialogContentText { +Strings.deleteCrewConfirmText }
            }
            DialogActions {
                Button {
                    disabled = busy
                    onClick = { store.closeDialog() }
                    +Strings.cancel
                }
                Button {
                    color = ButtonColor.error
                    disabled = busy
                    onClick = { store.confirmDeleteParticipant(delete.participantId) }
                    +Strings.delete
                }
            }
        }
    }

    Dialog {
        val discard = dialog as? ParticipantsDialog.ConfirmDiscard
        open = discard != null
        maxWidth = "sm"
        fullWidth = true
        onClose = { _, _ -> store.keepEditing() }
        if (discard != null) {
            DialogTitle { +Strings.discardChangesTitle }
            DialogContent { DialogContentText { +Strings.discardChangesText } }
            DialogActions {
                Button { onClick = { store.keepEditing() }; +Strings.keepEditing }
                Button { onClick = { store.discardChanges() }; +Strings.discardChanges }
                Button {
                    variant = ButtonVariant.contained
                    disabled = when (val pending = discard.pending) {
                        is ParticipantsDialog.CrewNew -> !pending.form.canSave || busy
                        is ParticipantsDialog.CrewAccounts -> !pending.form.canSave || busy
                        else -> true
                    }
                    onClick = { store.savePendingChanges() }
                    +Strings.save
                }
            }
        }
    }
}

// =========== CrewNew Fields ===========

external interface CrewNumberFieldProps : Props {
    var value: String
    var error: String?
    var disabled: Boolean
    var onChange: (String) -> Unit
}

private val CrewNumberField = FC<CrewNumberFieldProps> { props ->
    StoreTextField {
        label = ReactNode(Strings.columnNumber)
        asDynamic().FormHelperTextProps = js("({ sx: { width: 235, minHeight: 20, marginLeft: 0 } })")
        value = props.value
        disabled = props.disabled
        error = props.error != null
        helperText = ReactNode(props.error ?: " ")
        onTextChange { props.onChange(it) }
        asDynamic().inputProps = js("({ style: { fontFamily: \"'Roboto Mono', monospace\", letterSpacing: '1px' } })")
    }
}

private external interface PhoneFieldProps : Props {
    var value: String
    var error: String?
    var disabled: Boolean
    var onChange: (String) -> Unit
}

private val PhoneField = FC<PhoneFieldProps> { props ->
    StoreTextField {
        label = ReactNode(Strings.phone)
        asDynamic().FormHelperTextProps = js("({ sx: { minHeight: 20, marginX: 0 } })")
        asDynamic().type = "tel"
        value = props.value
        disabled = props.disabled
        error = props.error != null
        helperText = ReactNode(props.error ?: " ")
        fullWidth = true
        onTextChange { props.onChange(it) }
        sx { maxWidth = 320.px }
    }
}

private external interface ChronicleSelectorProps : Props {
    var mode: ChronicleMode
    var disabled: Boolean
    var onChange: (ChronicleMode) -> Unit
}

private val ChronicleSelector = FC<ChronicleSelectorProps> { props ->
    Box {
        sx { display = Display.flex; flexDirection = FlexDirection.column; gap = 4.px }
        Typography { variant = TypographyVariant.caption; sx { color = Color("#666") }; +Strings.chronicleMode }
        RadioGroup {
            value = props.mode.name
            onChange = { _, value -> props.onChange(ChronicleMode.valueOf(value)) }
            row = true
            sx { display = Display.flex; gap = 8.px; alignItems = AlignItems.center }
            FormControlLabel {
                disabled = props.disabled
                value = ChronicleMode.APP.name
                control = Radio.create { asDynamic().color = "primary" }
                label = ReactNode(Strings.chronicleHitchLog)
            }
            FormControlLabel {
                disabled = props.disabled
                value = ChronicleMode.PAPER.name
                control = Radio.create { asDynamic().color = "primary" }
                label = ReactNode(Strings.chroniclePaper)
            }
        }
    }
}

external interface CrewNewFieldsProps : Props {
    var store: ParticipantsStore
    var form: CrewNewForm
    var desktop: Boolean
}

private val CrewNewFields = FC<CrewNewFieldsProps> { props ->
    val store = props.store
    val form = props.form
    Box {
        sx {
            display = Display.flex
            flexDirection = FlexDirection.column
            gap = 20.px
            paddingTop = 8.px
        }

        val category = Strings.crewFormCategoryLabel(
            crewCategory(listOf(form.leader.sex) + listOfNotNull(form.follower?.sex, form.secondFollower?.sex)),
            1 + listOfNotNull(form.follower, form.secondFollower).size,
        )
        if (props.desktop) {
            Box {
                sx { display = Display.grid; gridTemplateColumns = "120px minmax(0,1fr) minmax(0,1fr)".unsafeCast<web.cssom.GridTemplateColumns>(); gap = 24.px; alignItems = AlignItems.flexStart }
                CrewNumberField { value = form.number; error = form.numberError; disabled = form.saving; onChange = store::onCrewNumberChange }
                Box {
                    sx { display = Display.flex; flexDirection = FlexDirection.column; gap = 4.px }
                    Typography { variant = TypographyVariant.caption; sx { color = Color("#666") }; +Strings.category }
                    Typography { sx { minHeight = 42.px; display = Display.flex; alignItems = AlignItems.center; fontSize = 16.px }; +category }
                }
                ChronicleSelector { mode = form.chronicleMode; disabled = form.saving; onChange = store::onCrewChronicleModeChange }
            }
            PhoneField { value = form.phone; error = form.phoneError; disabled = form.saving; onChange = store::onCrewPhoneChange }
        } else {
            CrewNumberField { value = form.number; error = form.numberError; disabled = form.saving; onChange = store::onCrewNumberChange }
            PhoneField { value = form.phone; error = form.phoneError; disabled = form.saving; onChange = store::onCrewPhoneChange }
            ChronicleSelector { mode = form.chronicleMode; disabled = form.saving; onChange = store::onCrewChronicleModeChange }
            Box {
                sx { display = Display.flex; flexDirection = FlexDirection.column; gap = 4.px }
                Typography { variant = TypographyVariant.caption; sx { color = Color("#666") }; +Strings.category }
                Typography { sx { minHeight = 42.px; display = Display.flex; alignItems = AlignItems.center; fontSize = 16.px }; +category }
            }
        }

        // Members
        Box {
            sx { display = Display.flex; flexDirection = FlexDirection.column; gap = 16.px; border = "1px solid rgba(0,0,0,0.12)".unsafeCast<web.cssom.Border>(); borderRadius = 4.px }
            MemberFormFields {
                this.store = store
                this.member = form.leader
                this.isLeader = true
                this.desktop = props.desktop
                this.saving = form.saving
                this.accountEnabled = form.chronicleMode == ChronicleMode.APP
                this.nameError = form.leaderNameError
                this.onNameChange = store::onLeaderNameChange
                this.onSexChange = store::onLeaderSexChange
                this.onCodeChange = store::onLeaderCodeChange
                this.onFindCode = store::findLeaderCode
                this.onLinkCode = store::linkLeaderCode
                this.onUnlinkSelected = store::unlinkLeaderCode
            }
            if (form.hasFollower) {
                MemberFormFields {
                    this.store = store
                    this.member = form.follower!!
                    this.isLeader = false
                    this.desktop = props.desktop
                    this.saving = form.saving
                    this.accountEnabled = form.chronicleMode == ChronicleMode.APP
                    this.nameError = form.followerNameError
                    this.onNameChange = store::onFollowerNameChange
                    this.onSexChange = store::onFollowerSexChange
                    this.onCodeChange = store::onFollowerCodeChange
                    this.onFindCode = store::findFollowerCode
                    this.onLinkCode = store::linkFollowerCode
                    this.onUnlinkSelected = store::unlinkFollowerCode
                }
            }
            form.secondFollower?.let { member ->
                MemberFormFields {
                    this.store = store; this.member = member; this.isLeader = false; this.desktop = props.desktop; this.saving = form.saving; this.accountEnabled = form.chronicleMode == ChronicleMode.APP
                    this.nameError = form.secondFollowerNameError
                    this.onNameChange = store::onSecondFollowerNameChange
                    this.onSexChange = store::onSecondFollowerSexChange
                    this.onCodeChange = store::onSecondFollowerCodeChange
                    this.onFindCode = store::findSecondFollowerCode
                    this.onLinkCode = store::linkSecondFollowerCode
                    this.onUnlinkSelected = store::unlinkSecondFollowerCode
                    this.onRemove = store::toggleSecondFollower
                }
            }
        }

        // Add a second follower for a triple.
        Box {
            sx { display = Display.flex; alignItems = AlignItems.center }
            if (!form.hasSecondFollower) {
                Button {
                    disabled = form.saving
                    startIcon = org.gmautostop.hitchlogmp.console.ui.PlusIcon.create()
                    onClick = { if (!form.hasFollower) store.toggleFollower() else store.toggleSecondFollower() }
                    +Strings.addFollower
                }
                if (form.hasFollower) Typography { variant = TypographyVariant.caption; sx { color = Color("#666"); marginLeft = 8.px }; +Strings.forTriple }
            }
        }


    }
}

external interface MemberFormFieldsProps : Props {
    var store: ParticipantsStore
    var member: CrewMemberForm
    var isLeader: Boolean
    var desktop: Boolean
    var saving: Boolean
    var accountEnabled: Boolean
    var nameError: String?
    var onNameChange: (String) -> Unit
    var onSexChange: (Sex) -> Unit
    var onCodeChange: (String) -> Unit
    var onFindCode: () -> Unit
    var onLinkCode: () -> Unit
    var onUnlinkSelected: () -> Unit
    var onRemove: (() -> Unit)?
}

private val MemberFormFields = FC<MemberFormFieldsProps> { props ->
    val m = props.member
    val nameError = props.nameError
    val (anchor, setAnchor) = useState<Element?>(null)
    Box {
        sx {
            display = if (props.desktop) Display.grid else Display.flex
            if (!props.desktop) flexDirection = FlexDirection.column
            if (props.desktop) gridTemplateColumns = "minmax(0,1fr) minmax(0,1fr)".unsafeCast<web.cssom.GridTemplateColumns>()
            gap = if (props.desktop) 12.px else 16.px
            padding = "20px 16px".unsafeCast<web.cssom.Padding>()
            borderBottom = "1px solid rgba(0,0,0,0.12)".unsafeCast<web.cssom.Border>()
        }
        Box {
            sx { display = Display.flex; alignItems = AlignItems.center; justifyContent = web.cssom.JustifyContent.spaceBetween; minWidth = 0.px }
            Typography {
                sx { fontSize = 12.px; fontWeight = web.cssom.integer(500); letterSpacing = "0.08em".unsafeCast<web.cssom.LetterSpacing>(); textTransform = "uppercase".unsafeCast<web.cssom.TextTransform>(); color = Color("rgba(0,0,0,0.6)") }
                +if (props.isLeader) Strings.leader.uppercase() else Strings.follower.uppercase()
            }
            props.onRemove?.let { remove -> IconButton {
                ariaLabel = Strings.removeSecondFollower
                disabled = props.saving
                onClick = { remove() }
                LegendDeleteIcon { size = 20.0 }
            } }
        }
        if (props.desktop) Typography {
            sx { fontSize = 12.px; fontWeight = web.cssom.integer(500); letterSpacing = "0.08em".unsafeCast<web.cssom.LetterSpacing>(); textTransform = "uppercase".unsafeCast<web.cssom.TextTransform>(); color = Color("rgba(0,0,0,0.6)") }
            +Strings.accountHitchLog.uppercase()
        }

        // Name + Sex
        Box {
            sx { if (props.desktop) gridColumn = "1 / 2".unsafeCast<web.cssom.GridColumn>(); display = Display.flex; gap = 12.px; alignItems = AlignItems.flexStart; flexWrap = "wrap".unsafeCast<web.cssom.FlexWrap>(); minWidth = 0.px }
            StoreTextField {
                label = ReactNode(Strings.memberName)
                value = m.name
                disabled = props.saving
                error = nameError != null
                helperText = ReactNode(nameError ?: " ")
                onTextChange { props.onNameChange(it) }
                sx { flexGrow = number(1.0); minWidth = 200.px }
            }
            // Sex selector
            Box {
                sx { display = Display.flex; gap = 0.px; flex = "none".unsafeCast<web.cssom.Flex>() }
                Button {
                    variant = ButtonVariant.outlined
                    disabled = props.saving
                    onClick = { props.onSexChange(Sex.M) }
                    sx { minWidth = 44.px; minHeight = 56.px; borderRadius = "4px 0 0 4px".unsafeCast<web.cssom.BorderRadius>(); borderRight = "none".unsafeCast<web.cssom.Border>(); backgroundColor = Color(if (m.sex == Sex.M) "rgba(26,58,143,0.08)" else "#fff"); color = Color(if (m.sex == Sex.M) "#1A3A8F" else "rgba(0,0,0,0.54)"); fontWeight = web.cssom.integer(if (m.sex == Sex.M) 600 else 500) }
                    +Strings.sexMale
                }
                Button {
                    variant = ButtonVariant.outlined
                    disabled = props.saving
                    onClick = { props.onSexChange(Sex.F) }
                    sx { minWidth = 44.px; minHeight = 56.px; borderRadius = "0 4px 4px 0".unsafeCast<web.cssom.BorderRadius>(); backgroundColor = Color(if (m.sex == Sex.F) "rgba(26,58,143,0.08)" else "#fff"); color = Color(if (m.sex == Sex.F) "#1A3A8F" else "rgba(0,0,0,0.54)"); fontWeight = web.cssom.integer(if (m.sex == Sex.F) 600 else 500) }
                    +Strings.sexFemale
                }
            }
        }

        // Account linking
        Box {
            sx { if (props.desktop) gridColumn = "2 / 3".unsafeCast<web.cssom.GridColumn>(); minHeight = if (props.desktop) 79.px else 107.px; display = Display.flex; flexDirection = FlexDirection.column; gap = 8.px; minWidth = 0.px }
            if (!props.desktop) Typography { variant = TypographyVariant.caption; sx { color = Color("#666") }; +Strings.accountHitchLog }
            if (m.linkRequested && m.found != null) {
                LinkedAccount {
                    name = m.found.displayName
                    disabled = props.saving || !props.accountEnabled
                    onUnlink = props.onUnlinkSelected
                }
            } else {
                Box {
                    sx { display = Display.flex; gap = 8.px; alignItems = AlignItems.flexStart; minWidth = 0.px }
                    StoreTextField {
                        label = ReactNode(Strings.inviteCode)
                        placeholder = "XXXX-XXXX"
                        value = m.code
                        disabled = props.saving || !props.accountEnabled || m.searching || m.linking
                        error = m.notFound || m.alreadyLinked || (m.code.isNotBlank() && m.codeNormalized == null)
                        helperText = ReactNode(when {
                            m.alreadyLinked -> Strings.accountTaken
                            m.notFound -> Strings.codeNotFound
                            m.code.isNotBlank() && m.codeNormalized == null -> Strings.invalidInviteCode
                            m.searching -> Strings.searching
                            else -> " "
                        })
                        onTextChange { props.onCodeChange(it) }
                        asDynamic().inputProps = js("({ style: { fontFamily: \"'Roboto Mono', monospace\", letterSpacing: '1px' } })")
                        sx { flexGrow = number(1.0); minWidth = 0.px }
                    }
                    Button {
                        variant = ButtonVariant.outlined
                        disabled = props.saving || !props.accountEnabled || m.searching || m.linking || m.codeNormalized == null
                        onClick = { event -> setAnchor(event.currentTarget); props.onFindCode() }
                        sx { minHeight = 56.px }
                        +Strings.find
                    }
                }
                if (m.found != null && anchor != null) AccountPreview {
                    this.anchor = anchor
                    this.name = m.found.displayName
                    this.errorMessage = when {
                        m.found.isArbiter -> Strings.arbiterCannotBeParticipant
                        m.alreadyLinked -> Strings.alreadyLinked
                        else -> null
                    }
                    this.disabled = !m.canLink || props.saving || !props.accountEnabled
                    this.onLink = props.onLinkCode
                    this.onDismiss = { setAnchor(null); props.onCodeChange(m.code) }
                }
            }
        }
    }
}

// =========== CrewAccounts Fields (edit existing) ===========

external interface CrewAccountsFieldsProps : Props {
    var store: ParticipantsStore
    var form: CrewAccountsForm
    var desktop: Boolean
}

private val CrewAccountsFields = FC<CrewAccountsFieldsProps> { props ->
    val store = props.store
    val form = props.form
    Box {
        sx {
            display = Display.flex
            flexDirection = FlexDirection.column
            gap = 20.px
            paddingTop = 8.px
        }

        val category = Strings.crewFormCategoryLabel(
            crewCategory(listOf(form.leader.sex) + listOfNotNull(form.follower?.sex, form.secondFollower?.sex)),
            1 + listOfNotNull(form.follower, form.secondFollower).size,
        )
        if (props.desktop) {
            Box {
                sx { display = Display.grid; gridTemplateColumns = "120px minmax(0,1fr) minmax(0,1fr)".unsafeCast<web.cssom.GridTemplateColumns>(); gap = 24.px; alignItems = AlignItems.flexStart }
                CrewNumberField { value = form.number; error = form.numberError; disabled = form.saving; onChange = store::onEditNumberChange }
                Box {
                    sx { display = Display.flex; flexDirection = FlexDirection.column; gap = 4.px }
                    Typography { variant = TypographyVariant.caption; sx { color = Color("#666") }; +Strings.category }
                    Typography { sx { minHeight = 42.px; display = Display.flex; alignItems = AlignItems.center; fontSize = 16.px }; +category }
                }
                ChronicleSelector { mode = form.chronicleMode; disabled = form.saving; onChange = store::onEditChronicleModeChange }
            }
            PhoneField { value = form.phone; error = form.phoneError; disabled = form.saving || !form.contactLoaded; onChange = store::onEditPhoneChange }
        } else {
            CrewNumberField { value = form.number; error = form.numberError; disabled = form.saving; onChange = store::onEditNumberChange }
            PhoneField { value = form.phone; error = form.phoneError; disabled = form.saving || !form.contactLoaded; onChange = store::onEditPhoneChange }
            ChronicleSelector { mode = form.chronicleMode; disabled = form.saving; onChange = store::onEditChronicleModeChange }
            Box {
                sx { display = Display.flex; flexDirection = FlexDirection.column; gap = 4.px }
                Typography { variant = TypographyVariant.caption; sx { color = Color("#666") }; +Strings.category }
                Typography { sx { minHeight = 42.px; display = Display.flex; alignItems = AlignItems.center; fontSize = 16.px }; +category }
            }
        }

        // Members
        Box {
            sx { display = Display.flex; flexDirection = FlexDirection.column; gap = 16.px; border = "1px solid rgba(0,0,0,0.12)".unsafeCast<web.cssom.Border>(); borderRadius = 4.px }
            MemberEditFormFields {
                this.store = store
                this.accountRemovalLocked = form.accountRemovalLocked
                this.member = form.leader
                this.isLeader = true
                this.desktop = props.desktop
                this.saving = form.saving
                this.accountEnabled = form.chronicleMode == ChronicleMode.APP
                this.nameError = form.leaderNameError
                this.onNameChange = store::onEditLeaderNameChange
                this.onSexChange = store::onEditLeaderSexChange
                this.onCodeChange = store::onEditLeaderCodeChange
                this.onFindCode = store::findEditLeaderCode
                this.onLinkCode = store::linkEditLeaderCode
                this.onUnlink = store::unlinkEditLeader
                this.onCancelSelection = store::cancelEditLeaderLink
                this.onCancelUnlink = store::cancelEditLeaderUnlink
            }
            if (form.hasFollower) {
                MemberEditFormFields {
                    this.store = store
                    this.accountRemovalLocked = form.accountRemovalLocked
                    this.member = form.follower!!
                    this.isLeader = false
                    this.desktop = props.desktop
                    this.saving = form.saving
                    this.accountEnabled = form.chronicleMode == ChronicleMode.APP
                    this.nameError = form.followerNameError
                    this.onNameChange = store::onEditFollowerNameChange
                    this.onSexChange = store::onEditFollowerSexChange
                    this.onCodeChange = store::onEditFollowerCodeChange
                    this.onFindCode = store::findEditFollowerCode
                    this.onLinkCode = store::linkEditFollowerCode
                    this.onUnlink = store::unlinkEditFollower
                    this.onCancelSelection = store::cancelEditFollowerLink
                    this.onCancelUnlink = store::cancelEditFollowerUnlink
                }
            }
            form.secondFollower?.let { member ->
                MemberEditFormFields {
                    this.store = store
                    this.accountRemovalLocked = form.accountRemovalLocked
                    this.member = member
                    this.isLeader = false
                    this.desktop = props.desktop
                    this.saving = form.saving
                    this.accountEnabled = form.chronicleMode == ChronicleMode.APP
                    this.nameError = form.secondFollowerNameError
                    this.onNameChange = store::onEditSecondFollowerNameChange
                    this.onSexChange = store::onEditSecondFollowerSexChange
                    this.onCodeChange = store::onEditSecondFollowerCodeChange
                    this.onFindCode = store::findEditSecondFollowerCode
                    this.onLinkCode = store::linkEditSecondFollowerCode
                    this.onUnlink = store::unlinkEditSecondFollower
                    this.onCancelSelection = store::cancelEditSecondFollowerLink
                    this.onCancelUnlink = store::cancelEditSecondFollowerUnlink
                    this.onRemove = store::toggleEditSecondFollower
                }
            }
        }

        if (form.accountRemovalLocked) {
            Typography { variant = TypographyVariant.caption; +Strings.crewAccountRemovalLocked }
        }

        // Add/remove follower
        Box {
            sx { display = Display.flex; alignItems = AlignItems.center }
            if (!form.hasSecondFollower) {
                Button {
                    disabled = form.saving
                    startIcon = org.gmautostop.hitchlogmp.console.ui.PlusIcon.create()
                    onClick = { if (!form.hasFollower) store.toggleEditFollower() else store.toggleEditSecondFollower() }
                    +Strings.addFollower
                }
                if (form.hasFollower) Typography { variant = TypographyVariant.caption; sx { color = Color("#666"); marginLeft = 8.px }; +Strings.forTriple }
            }
        }
        Button {
            color = ButtonColor.error
            variant = ButtonVariant.text
            disabled = form.saving || form.accountRemovalLocked
            onClick = { store.requestDeleteParticipant(form.participantId) }
            +Strings.deleteCrew
        }
    }
}

external interface MemberEditFormFieldsProps : Props {
    var store: ParticipantsStore
    var member: CrewMemberEditForm
    var isLeader: Boolean
    var desktop: Boolean
    var saving: Boolean
    var accountRemovalLocked: Boolean
    var accountEnabled: Boolean
    var nameError: String?
    var onNameChange: (String) -> Unit
    var onSexChange: (Sex) -> Unit
    var onCodeChange: (String) -> Unit
    var onFindCode: () -> Unit
    var onLinkCode: () -> Unit
    var onUnlink: () -> Unit
    var onCancelSelection: () -> Unit
    var onCancelUnlink: () -> Unit
    var onRemove: (() -> Unit)?
}

private val MemberEditFormFields = FC<MemberEditFormFieldsProps> { props ->
    val m = props.member
    val nameError = props.nameError
    val (anchor, setAnchor) = useState<Element?>(null)
    Box {
        sx {
            display = if (props.desktop) Display.grid else Display.flex
            if (!props.desktop) flexDirection = FlexDirection.column
            if (props.desktop) gridTemplateColumns = "minmax(0,1fr) minmax(0,1fr)".unsafeCast<web.cssom.GridTemplateColumns>()
            gap = if (props.desktop) 12.px else 16.px
            padding = "20px 16px".unsafeCast<web.cssom.Padding>()
            borderBottom = "1px solid rgba(0,0,0,0.12)".unsafeCast<web.cssom.Border>()
        }
        Box {
            sx { display = Display.flex; alignItems = AlignItems.center; justifyContent = web.cssom.JustifyContent.spaceBetween; minWidth = 0.px }
            Typography { sx { fontSize = 12.px; fontWeight = web.cssom.integer(500); letterSpacing = "0.08em".unsafeCast<web.cssom.LetterSpacing>(); textTransform = "uppercase".unsafeCast<web.cssom.TextTransform>(); color = Color("rgba(0,0,0,0.6)") }; +if (props.isLeader) Strings.leader.uppercase() else Strings.follower.uppercase() }
            props.onRemove?.let { remove -> IconButton {
                ariaLabel = Strings.removeSecondFollower
                disabled = props.saving || props.accountRemovalLocked && m.hasLinkedAccount
                onClick = { remove() }
                LegendDeleteIcon { size = 20.0 }
            } }
        }
        if (props.desktop) Typography { sx { fontSize = 12.px; fontWeight = web.cssom.integer(500); letterSpacing = "0.08em".unsafeCast<web.cssom.LetterSpacing>(); textTransform = "uppercase".unsafeCast<web.cssom.TextTransform>(); color = Color("rgba(0,0,0,0.6)") }; +Strings.accountHitchLog.uppercase() }

        // Name + Sex
        Box {
            sx { if (props.desktop) gridColumn = "1 / 2".unsafeCast<web.cssom.GridColumn>(); display = Display.flex; gap = 12.px; alignItems = AlignItems.flexStart; flexWrap = "wrap".unsafeCast<web.cssom.FlexWrap>(); minWidth = 0.px }
            StoreTextField {
                label = ReactNode(Strings.memberName)
                value = m.name
                disabled = props.saving
                error = nameError != null
                helperText = ReactNode(nameError ?: " ")
                onTextChange { props.onNameChange(it) }
                sx { flexGrow = number(1.0); minWidth = 200.px }
            }
            Box {
                sx { display = Display.flex; gap = 0.px; flex = "none".unsafeCast<web.cssom.Flex>() }
                Button {
                    variant = ButtonVariant.outlined
                    disabled = props.saving
                    onClick = { props.onSexChange(Sex.M) }
                    sx { minWidth = 44.px; minHeight = 56.px; borderRadius = "4px 0 0 4px".unsafeCast<web.cssom.BorderRadius>(); borderRight = "none".unsafeCast<web.cssom.Border>(); backgroundColor = Color(if (m.sex == Sex.M) "rgba(26,58,143,0.08)" else "#fff"); color = Color(if (m.sex == Sex.M) "#1A3A8F" else "rgba(0,0,0,0.54)"); fontWeight = web.cssom.integer(if (m.sex == Sex.M) 600 else 500) }
                    +Strings.sexMale
                }
                Button {
                    variant = ButtonVariant.outlined
                    disabled = props.saving
                    onClick = { props.onSexChange(Sex.F) }
                    sx { minWidth = 44.px; minHeight = 56.px; borderRadius = "0 4px 4px 0".unsafeCast<web.cssom.BorderRadius>(); backgroundColor = Color(if (m.sex == Sex.F) "rgba(26,58,143,0.08)" else "#fff"); color = Color(if (m.sex == Sex.F) "#1A3A8F" else "rgba(0,0,0,0.54)"); fontWeight = web.cssom.integer(if (m.sex == Sex.F) 600 else 500) }
                    +Strings.sexFemale
                }
            }
        }

        // Account linking
        Box {
            sx { if (props.desktop) gridColumn = "2 / 3".unsafeCast<web.cssom.GridColumn>(); minHeight = if (props.desktop) 79.px else 107.px; display = Display.flex; flexDirection = FlexDirection.column; gap = 8.px; minWidth = 0.px }
            if (!props.desktop) Typography { variant = TypographyVariant.caption; sx { color = Color("#666") }; +Strings.accountHitchLog }
            if (m.linkRequested && m.found != null) {
                LinkedAccount {
                    name = m.found.displayName
                    disabled = props.saving || !props.accountEnabled
                    onUnlink = props.onCancelSelection
                }
            } else if (m.hasLinkedAccount && !m.unlinkRequested) {
                LinkedAccount {
                    name = m.accountName.orEmpty()
                    disabled = props.saving || !props.accountEnabled || !m.canUnlink || props.accountRemovalLocked
                    onUnlink = props.onUnlink
                }
            } else {
                // Code input
                Box {
                    sx { display = Display.flex; gap = 8.px; alignItems = AlignItems.flexStart; minWidth = 0.px }
                    StoreTextField {
                        label = ReactNode(Strings.inviteCode)
                        placeholder = "XXXX-XXXX"
                        value = m.code
                        disabled = props.saving || !props.accountEnabled || m.searching || m.linking
                        error = m.notFound || m.alreadyLinked || (m.code.isNotBlank() && m.codeNormalized == null)
                        helperText = ReactNode(when {
                            m.alreadyLinked -> Strings.accountTaken
                            m.notFound -> Strings.codeNotFound
                            m.code.isNotBlank() && m.codeNormalized == null -> Strings.invalidInviteCode
                            m.searching -> Strings.searching
                            else -> " "
                        })
                        onTextChange { props.onCodeChange(it) }
                        asDynamic().inputProps = js("({ style: { fontFamily: \"'Roboto Mono', monospace\", letterSpacing: '1px' } })")
                        sx { flexGrow = number(1.0); minWidth = 0.px }
                    }
                    Button {
                        variant = ButtonVariant.outlined
                        disabled = props.saving || !props.accountEnabled || m.searching || m.linking || m.codeNormalized == null
                        onClick = { event -> setAnchor(event.currentTarget); props.onFindCode() }
                        sx { minHeight = 56.px }
                        +Strings.find
                    }
                }
                if (m.unlinkRequested && m.hasLinkedAccount) Button {
                    disabled = props.saving || !props.accountEnabled
                    onClick = { props.onCancelUnlink() }
                    +Strings.cancel
                }
                if (m.found != null && anchor != null) AccountPreview {
                    this.anchor = anchor
                    this.name = m.found.displayName
                    this.errorMessage = when {
                        m.found.isArbiter -> Strings.arbiterCannotBeParticipant
                        m.alreadyLinked -> Strings.alreadyLinked
                        else -> null
                    }
                    this.disabled = !m.canLink || props.saving || !props.accountEnabled
                    this.onLink = props.onLinkCode
                    this.onDismiss = { setAnchor(null); props.onCodeChange(m.code) }
                }
            }
        }
    }
}

private external interface LinkedAccountProps : Props {
    var name: String
    var disabled: Boolean
    var onUnlink: () -> Unit
}

private val LinkedAccount = FC<LinkedAccountProps> { props ->
    Box {
        sx {
            display = Display.flex
            alignItems = AlignItems.center
            gap = 10.px
            padding = "7px 10px".unsafeCast<web.cssom.Padding>()
            border = "1px solid rgba(0,0,0,0.12)".unsafeCast<web.cssom.Border>()
            borderRadius = 4.px
            height = 56.px
        }
        Avatar {
            sx { fontSize = 16.px; backgroundColor = Color("#FFF0A0"); color = Color("#1A1400") }
            +initialsOf(props.name)
        }
        Typography {
            noWrap = true
            title = props.name.ifBlank { Strings.linkedAccount }
            sx { flexGrow = number(1.0); minWidth = 0.px }
            +props.name.ifBlank { Strings.linkedAccount }
        }
        Button {
            disabled = props.disabled
            onClick = { props.onUnlink() }
            sx { flexShrink = number(0.0) }
            +Strings.unlink
        }
    }
}

private external interface AccountPreviewProps : Props {
    var anchor: Element
    var name: String
    var errorMessage: String?
    var disabled: Boolean
    var onLink: () -> Unit
    var onDismiss: () -> Unit
}

private val AccountPreview = FC<AccountPreviewProps> { props ->
    Popover {
        open = true
        anchorEl = { props.anchor }
        asDynamic().anchorOrigin = js("({ horizontal: 'right' })")
        asDynamic().anchorOrigin.vertical = props.anchor.getBoundingClientRect().height + 8
        asDynamic().transformOrigin = js("({ vertical: 'top', horizontal: 'right' })")
        onClose = { _, _ -> props.onDismiss() }
        Box {
            sx {
                display = Display.flex
                alignItems = AlignItems.center
                gap = 8.px
                padding = 12.px
                width = "min(380px, calc(100vw - 32px))".unsafeCast<web.cssom.Width>()
            }
            Avatar { sx { backgroundColor = Color("#FFF0A0"); color = Color("#1A1400") }; +initialsOf(props.name) }
            Box {
                sx { minWidth = 0.px; flexGrow = number(1.0); overflowWrap = "anywhere".unsafeCast<web.cssom.OverflowWrap>() }
                Typography { +props.name }
                props.errorMessage?.let { message ->
                    Typography { sx { color = Color("#B3261E"); fontSize = 12.px }; +message }
                }
            }
            Button { variant = ButtonVariant.contained; disabled = props.disabled; onClick = { props.onLink() }; +Strings.link }
            IconButton { ariaLabel = Strings.close; onClick = { props.onDismiss() }; CloseIcon { size = 20.0 } }
        }
    }
}
