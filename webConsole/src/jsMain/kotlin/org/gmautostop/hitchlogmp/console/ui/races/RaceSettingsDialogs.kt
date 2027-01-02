package org.gmautostop.hitchlogmp.console.ui.races

import mui.material.Alert
import mui.material.Box
import mui.material.Button
import mui.material.ButtonColor
import mui.material.ButtonVariant
import mui.material.Dialog
import mui.material.DialogActions
import mui.material.DialogContent
import mui.material.DialogContentText
import mui.material.DialogTitle
import mui.material.Typography
import mui.system.sx
import org.gmautostop.hitchlogmp.console.Strings
import org.gmautostop.hitchlogmp.console.races.AddArbiterForm
import org.gmautostop.hitchlogmp.console.races.RaceSettingsContent
import org.gmautostop.hitchlogmp.console.races.RaceSettingsState
import org.gmautostop.hitchlogmp.console.races.RaceSettingsStore
import org.gmautostop.hitchlogmp.console.races.SettingsDialog
import org.gmautostop.hitchlogmp.console.races.initialsOf
import org.gmautostop.hitchlogmp.console.ui.MobileDialogBar
import org.gmautostop.hitchlogmp.console.ui.StoreTextField
import org.gmautostop.hitchlogmp.console.ui.onTextChange
import react.FC
import react.Props
import react.ReactNode
import web.cssom.AlignItems
import web.cssom.Display
import web.cssom.FlexDirection
import web.cssom.number
import web.cssom.px

external interface RaceSettingsDialogsProps : Props {
    var store: RaceSettingsStore
    var state: RaceSettingsState
    var desktop: Boolean
}

/** Dialogs of the settings: status change, deleting the draft, adding an arbiter. */
val RaceSettingsDialogs = FC<RaceSettingsDialogsProps> { props ->
    val store = props.store
    val dialog = props.state.dialog
    val busy = props.state.busy
    val view = (props.state.content as? RaceSettingsContent.Loaded)?.view

    // «Опубликовать гонку?» (design: RaceStatusDialog, m-RaceDialog): title and two buttons.
    Dialog {
        val statusDialog = dialog as? SettingsDialog.ChangeStatus
        open = statusDialog != null
        onClose = { _, _ -> store.closeDialog() }
        maxWidth = "xs"
        fullWidth = true
        if (statusDialog != null) {
            DialogTitle { +Strings.statusDialogTitle(statusDialog.action) }
            DialogActions {
                Button {
                    disabled = busy
                    onClick = { store.closeDialog() }
                    +Strings.cancel
                }
                Button {
                    disabled = busy
                    onClick = { store.confirmStatusChange() }
                    +Strings.statusAction(statusDialog.action)
                }
            }
        }
    }

    val lifecycle = dialog as? SettingsDialog.Lifecycle
    Dialog {
        open = lifecycle != null
        onClose = { _, _ -> store.closeDialog() }
        maxWidth = "xs"
        fullWidth = true
        if (lifecycle != null && view != null) {
            val title = Strings.raceTitle(view.number, view.name)
            DialogTitle {
                if (lifecycle.cancel) +Strings.cancelRaceTitle(title) else +Strings.deleteDialogTitle(title)
            }
            DialogContent {
                DialogContentText {
                    +Strings.linkedChronicles(lifecycle.count)
                    +" "
                    when {
                        lifecycle.cancel -> +Strings.cancelRaceText
                        lifecycle.count == 0 -> +Strings.deleteDialogText
                        else -> +Strings.deleteRaceWithChronicles
                    }
                }
            }
            DialogActions {
                Button {
                    disabled = busy
                    onClick = { store.closeDialog() }
                    +Strings.cancel
                }
                Button {
                    color = ButtonColor.error
                    disabled = busy || (!lifecycle.cancel && lifecycle.count != 0)
                    onClick = { if (lifecycle.cancel) store.confirmCancellation() else store.confirmDelete() }
                    if (lifecycle.cancel) +Strings.cancelRace else +Strings.delete
                }
            }
        }
    }

    // «Добавить арбитра» (design: AddArbiter; phone: m-AddArbiter — full screen).
    Dialog {
        val form = (dialog as? SettingsDialog.AddArbiter)?.form
        open = form != null
        fullScreen = !props.desktop
        maxWidth = "sm"
        fullWidth = true
        onClose = { _, _ -> store.closeDialog() }
        if (form != null) {
            if (props.desktop) {
                DialogTitle { +Strings.addArbiter }
                DialogContent {
                    AddArbiterFields { this.store = store; this.form = form }
                }
                DialogActions {
                    Button {
                        disabled = form.adding || form.searching
                        onClick = { store.closeDialog() }
                        +Strings.cancel
                    }
                    Button {
                        disabled = !form.canAdd
                        onClick = { store.addArbiter() }
                        +Strings.addArbiterAction
                    }
                }
            } else {
                MobileDialogBar {
                    title = Strings.addArbiter
                    actionLabel = Strings.addArbiterAction
                    actionEnabled = form.canAdd
                    onClose = { store.closeDialog() }
                    onAction = { store.addArbiter() }
                }
                Box {
                    sx { padding = 16.px }
                    AddArbiterFields { this.store = store; this.form = form }
                }
            }
        }
    }
}

private external interface AddArbiterFieldsProps : Props {
    var store: RaceSettingsStore
    var form: AddArbiterForm
}

/** Code + «Найти»; found account (avatar, name) and its contact for applications. */
private val AddArbiterFields = FC<AddArbiterFieldsProps> { props ->
    val store = props.store
    val form = props.form
    Box {
        sx {
            display = Display.flex
            flexDirection = FlexDirection.column
            gap = 16.px
            paddingTop = 8.px
        }
        form.error?.let { error ->
            Alert {
                severity = "error".unsafeCast<mui.system.Union>()
                +Strings.consoleError(error)
            }
        }
        Box {
            sx { display = Display.flex; gap = 8.px; alignItems = AlignItems.flexStart }
            StoreTextField {
                label = ReactNode(Strings.inviteCode)
                placeholder = Strings.inviteCodePlaceholder
                value = form.code
                autoFocus = true
                disabled = form.searching || form.adding
                error = form.notFound
                helperText = when {
                    form.notFound -> ReactNode(Strings.codeNotFound)
                    form.alreadyArbiter -> ReactNode(Strings.alreadyArbiter)
                    else -> null
                }
                sx { flexGrow = number(1.0) }
                asDynamic().inputProps = js("({ style: { fontFamily: \"'Roboto Mono', monospace\", letterSpacing: '1px' } })")
                onTextChange(store::onCodeChange)
                asDynamic().onKeyDown = { event: dynamic ->
                    if (event.key == "Enter") store.findCode()
                }
            }
            Button {
                variant = ButtonVariant.outlined
                disabled = form.searching || form.adding || form.code.isBlank()
                onClick = { store.findCode() }
                sx { minHeight = 56.px }
                +Strings.find
            }
        }
        form.found?.let { owner ->
            Box {
                sx { display = Display.flex; alignItems = AlignItems.center; gap = 16.px }
                ArbiterAvatar { initials = initialsOf(owner.displayName) }
                Typography {
                    sx { fontSize = 16.px }
                    +owner.displayName.ifBlank { Strings.noValue }
                }
            }
            if (!form.alreadyArbiter) {
                StoreTextField {
                    label = ReactNode(Strings.arbiterContact)
                    value = form.contact
                    fullWidth = true
                    disabled = form.adding
                    onTextChange(store::onNewArbiterContactChange)
                }
            }
        }
    }
}
