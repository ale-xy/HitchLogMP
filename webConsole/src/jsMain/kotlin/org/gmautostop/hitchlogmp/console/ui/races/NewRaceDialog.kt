package org.gmautostop.hitchlogmp.console.ui.races

import mui.material.Alert
import mui.material.Box
import mui.material.Button
import mui.material.Dialog
import mui.material.DialogActions
import mui.material.DialogContent
import mui.material.DialogTitle
import mui.material.Size
import mui.material.ToggleButton
import mui.material.ToggleButtonGroup
import mui.system.sx
import org.gmautostop.hitchlogmp.console.Strings
import org.gmautostop.hitchlogmp.console.di.inject
import org.gmautostop.hitchlogmp.console.races.NewRaceError
import org.gmautostop.hitchlogmp.console.races.NewRaceForm
import org.gmautostop.hitchlogmp.console.races.RaceListStore
import org.gmautostop.hitchlogmp.console.ui.FieldCaption
import org.gmautostop.hitchlogmp.console.ui.MobileDialogBar
import org.gmautostop.hitchlogmp.console.ui.StoreTextField
import org.gmautostop.hitchlogmp.console.ui.onTextChange
import org.gmautostop.hitchlogmp.console.ui.useIsDesktop
import org.gmautostop.hitchlogmp.console.ui.useStateFlow
import org.gmautostop.hitchlogmp.domain.model.race.RaceKind
import react.FC
import react.Props
import react.ReactNode
import web.cssom.Display
import web.cssom.FlexDirection
import web.cssom.px

/**
 * «Новая гонка» (design: NewRace — dialog; phone: m-NewRace — full screen with «Создать» in the bar).
 * Creates a draft and opens its settings (the design opens the legend: task 2.3).
 */
val NewRaceDialog = FC {
    val store = inject<RaceListStore>()
    val form = useStateFlow(store.newRace)
    val desktop = useIsDesktop()

    Dialog {
        open = form != null
        fullScreen = !desktop
        fullWidth = desktop
        if (desktop) maxWidth = "sm"
        onClose = { _, _ -> store.closeNewRace() }
        asDynamic()["aria-labelledby"] = "new-race-title"
        if (form != null) {
            if (desktop) {
                DialogTitle {
                    id = web.dom.ElementId("new-race-title")
                    +Strings.newRace
                }
                DialogContent {
                    NewRaceFields { this.form = form }
                }
                DialogActions {
                    Button {
                        onClick = { store.closeNewRace() }
                        disabled = form.inProgress
                        +Strings.cancel
                    }
                    Button {
                        onClick = { store.create() }
                        disabled = form.inProgress
                        +Strings.create
                    }
                }
            } else {
                MobileDialogBar {
                    title = Strings.newRace
                    actionLabel = Strings.create
                    actionEnabled = !form.inProgress
                    onClose = { store.closeNewRace() }
                    onAction = { store.create() }
                }
                Box {
                    sx { padding = 16.px }
                    NewRaceFields { this.form = form }
                }
            }
        }
    }
}

private external interface NewRaceFieldsProps : Props {
    var form: NewRaceForm
}

private val NewRaceFields = FC<NewRaceFieldsProps> { props ->
    val store = inject<RaceListStore>()
    val form = props.form
    val formError = form.error
    Box {
        sx {
            display = Display.flex
            flexDirection = FlexDirection.column
            gap = 16.px
            paddingTop = 8.px
        }
        StoreTextField {
            label = ReactNode(Strings.raceName)
            value = form.name
            size = Size.small
            autoFocus = true
            fullWidth = true
            disabled = form.inProgress
            error = formError == NewRaceError.NameRequired
            onTextChange(store::onNameChange)
        }
        Box {
            FieldCaption { text = Strings.raceKind }
            ToggleButtonGroup {
                exclusive = true
                value = form.kind
                disabled = form.inProgress
                size = Size.small
                ariaLabel = Strings.raceKindLabel
                onChange = { _, value -> (value as? RaceKind)?.let(store::onKindChange) }
                ToggleButton { value = RaceKind.SOLO; +Strings.kindSolo }
                ToggleButton { value = RaceKind.PAIR; +Strings.kindPair }
            }
        }
        if (formError != null) {
            Alert {
                severity = "error".unsafeCast<mui.system.Union>()
                +Strings.newRaceError(formError)
            }
        }
    }
}
