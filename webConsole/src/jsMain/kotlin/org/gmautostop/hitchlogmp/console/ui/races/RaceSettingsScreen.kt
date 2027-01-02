package org.gmautostop.hitchlogmp.console.ui.races

import org.gmautostop.hitchlogmp.console.routing.ConsoleRoute
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import mui.material.Alert
import mui.material.AlertTitle
import mui.material.Avatar
import mui.material.Box
import org.gmautostop.hitchlogmp.domain.model.race.RacePhase
import mui.material.Button
import mui.material.ButtonColor
import mui.material.ButtonVariant
import mui.material.FormControlLabel
import mui.material.IconButton
import mui.material.Link
import mui.material.Orientation
import mui.material.Paper
import mui.material.PaperVariant
import mui.material.Size
import mui.material.Step
import mui.material.StepLabel
import mui.material.Stepper
import mui.material.Switch
import mui.material.Typography
import mui.system.sx
import org.gmautostop.hitchlogmp.console.Strings
import org.gmautostop.hitchlogmp.console.di.raceSettingsStore
import org.gmautostop.hitchlogmp.console.races.ArbiterRow
import org.gmautostop.hitchlogmp.console.races.RaceSettingsContent
import org.gmautostop.hitchlogmp.console.races.RaceSettingsState
import org.gmautostop.hitchlogmp.console.races.RaceSettingsStore
import org.gmautostop.hitchlogmp.console.races.RaceSettingsView
import org.gmautostop.hitchlogmp.console.races.StepState
import org.gmautostop.hitchlogmp.console.ui.ConsoleLayout
import org.gmautostop.hitchlogmp.console.ui.ConsoleScreenProps
import org.gmautostop.hitchlogmp.console.ui.ContentLoader
import org.gmautostop.hitchlogmp.console.ui.LegendDeleteIcon
import org.gmautostop.hitchlogmp.console.ui.PlusIcon
import org.gmautostop.hitchlogmp.console.ui.RaceNavigation
import org.gmautostop.hitchlogmp.console.ui.useIsDesktop
import org.gmautostop.hitchlogmp.console.ui.useStateFlow
import react.FC
import react.Key
import react.Props
import react.PropsWithChildren
import react.ReactNode
import react.create
import react.useEffect
import react.useMemo
import web.cssom.AlignItems
import web.cssom.Border
import web.cssom.Color
import web.cssom.Display
import web.cssom.FlexDirection
import web.cssom.FlexWrap
import web.cssom.LineStyle
import web.cssom.integer
import web.cssom.number
import web.cssom.px
import web.cssom.rgb

external interface RaceSettingsScreenProps : ConsoleScreenProps {
    var raceId: String
}

/** Settings of a race (design: RaceSettings; phone: m-RaceSettings with the m-Menu drawer). */
val RaceSettingsScreen = FC<RaceSettingsScreenProps> { props ->
    // One store per open race; its scope ends with the screen.
    val scope: CoroutineScope = useMemo(props.raceId, props.userId) { MainScope() }
    val store: RaceSettingsStore = useMemo(scope) { raceSettingsStore(props.raceId, props.userId, scope) }
    useEffect(scope) {
        try {
            awaitCancellation()
        } finally {
            scope.cancel()
        }
    }
    val state = useStateFlow(store.state)
    val desktop = useIsDesktop()
    val view = (state.content as? RaceSettingsContent.Loaded)?.view

    ConsoleLayout {
        userLabel = props.userLabel
        onSignOut = props.onSignOut
        mobileTitle = Strings.settings
        mobileSubtitle = view?.name?.takeIf(String::isNotBlank)
        navigationLabel = Strings.raceSectionsLabel
        mobileMenu = true
        navigation = view?.let { v ->
            RaceNavigation.create {
                raceId = v.raceId
                number = v.number
                showChronicles = !v.deleting &&
                    v.phase !in setOf(RacePhase.CANCELLING, RacePhase.CANCELLED) &&
                    v.arbiters.any { it.uid == props.userId }
                showPublicPage = v.publicPage
                name = v.name
                caption = listOfNotNull(v.startDate, Strings.phase(v.phase)).joinToString(" · ")
                currentRoute = ConsoleRoute.RaceSettings(v.raceId)
            }
        }

        if (desktop) {
            Typography {
                component = react.dom.html.ReactHTML.h1
                sx { fontSize = 28.px; fontWeight = integer(400); marginBottom = 24.px }
                +Strings.settingsTitle
            }
        }

        when (val content = state.content) {
            RaceSettingsContent.Loading -> ContentLoader()
            is RaceSettingsContent.Error -> Alert {
                severity = "error".unsafeCast<mui.system.Union>()
                +Strings.consoleError(content.error)
            }
            is RaceSettingsContent.Loaded -> SettingsSections {
                this.store = store
                this.state = state
                this.view = content.view
                this.desktop = desktop
            }
        }
    }

    RaceSettingsDialogs {
        this.store = store
        this.state = state
        this.desktop = desktop
    }
}

private external interface SectionsProps : Props {
    var store: RaceSettingsStore
    var state: RaceSettingsState
    var view: RaceSettingsView
    var desktop: Boolean
}

private val SettingsSections = FC<SectionsProps> { props ->
    val store = props.store
    val view = props.view
    val busy = props.state.busy
    Box {
        sx {
            display = Display.flex
            flexDirection = FlexDirection.column
            gap = if (props.desktop) 20.px else 12.px
            maxWidth = 880.px
        }

        props.state.error?.let { error ->
            Alert {
                severity = "error".unsafeCast<mui.system.Union>()
                onClose = { store.dismissError() }
                +Strings.consoleError(error)
            }
        }

        // ----- status -----
        Section {
            title = Strings.status
            Box {
                sx {
                    padding = "20px 16px".unsafeCast<web.cssom.Padding>()
                    display = Display.flex
                    flexDirection = FlexDirection.column
                    gap = 20.px
                }
                Stepper {
                    orientation = if (props.desktop) Orientation.horizontal else Orientation.vertical
                    activeStep = view.steps.indexOfFirst { it.state == StepState.CURRENT }
                    view.steps.forEach { step ->
                        Step {
                            key = Key(step.phase.name)
                            completed = step.state == StepState.DONE
                            StepLabel {
                                step.note?.let { note ->
                                    optional = Typography.create {
                                        sx { fontSize = 12.px; color = rgb(0, 0, 0, 0.6) }
                                        +Strings.stepNote(note)
                                    }
                                }
                                +Strings.phase(step.phase)
                            }
                        }
                    }
                }
                if (view.missing.isNotEmpty()) {
                    Alert {
                        severity = "error".unsafeCast<mui.system.Union>()
                        AlertTitle { +Strings.cannotPublish }
                        +Strings.fillInLegend(view.missing)
                        Box {
                            sx { marginTop = 8.px }
                            Link {
                                href = ConsoleRoute.toHash(ConsoleRoute.Legend(view.raceId))
                                +Strings.goToLegend
                            }
                        }
                    }
                    Box {
                        Button {
                            variant = ButtonVariant.contained
                            disabled = true
                            +Strings.statusAction(org.gmautostop.hitchlogmp.console.races.StatusAction.PUBLISH)
                        }
                    }
                }
                view.action?.let { action ->
                    Box {
                        Button {
                            variant = ButtonVariant.contained
                            disabled = busy
                            onClick = { store.requestStatusChange(action) }
                            +Strings.statusAction(action)
                        }
                    }
                }
            }
        }

        // ----- public page -----
        Section {
            title = Strings.publicPage
            Box {
                sx {
                    padding = "12px 16px".unsafeCast<web.cssom.Padding>()
                    display = Display.flex
                    flexWrap = FlexWrap.wrap
                    alignItems = AlignItems.center
                    gap = 8.px
                }
                // «Открыть» of the design links to the public page — task 2.9.
                FormControlLabel {
                    label = ReactNode(if (view.publicPage) Strings.publicPageOn else Strings.publicPageOff)
                    control = Switch.create {
                        checked = view.publicPage
                        disabled = busy || !view.canEditSettings || (!view.publicPage && !view.canEnablePublicPage)
                        onChange = { _, checked -> store.setPublicPage(checked) }
                    }
                }
                if (view.publicPage) Link {
                    href = ConsoleRoute.toHash(ConsoleRoute.PublicRace(view.raceId))
                    asDynamic().target = "_blank"
                    asDynamic().rel = "noopener noreferrer"
                    underline = "hover".unsafeCast<mui.material.LinkUnderline>()
                    +Strings.publicOpen
                }
            }
        }

        // ----- arbiters -----
        Section {
            title = if (view.arbiters.size > 1) Strings.arbiters else Strings.legendArbiter
            view.arbiters.forEach { arbiter ->
                ArbiterItem {
                    key = Key(arbiter.uid)
                    this.arbiter = arbiter
                    contact = props.state.contactDrafts[arbiter.uid] ?: arbiter.contact
                    this.store = store
                    disabled = busy || !view.canEditSettings
                }
            }
            if (!view.canEditSettings) return@Section
            Box {
                sx { padding = 8.px; display = Display.flex; flexWrap = FlexWrap.wrap; gap = 8.px }
                Button {
                    startIcon = PlusIcon.create()
                    disabled = busy
                    onClick = { store.openAddArbiter() }
                    +Strings.addArbiter
                }
                if (view.canAddSelfAsArbiter) Button {
                    disabled = busy
                    onClick = { store.addSelfAsArbiter() }
                    +Strings.addSelfAsArbiter
                }
            }
        }

        if (view.canCancel) {
            Button {
                variant = ButtonVariant.outlined
                color = ButtonColor.error
                disabled = busy
                onClick = { store.requestCancellation() }
                if (view.phase == RacePhase.CANCELLING) {
                    +Strings.resumeCancellation
                } else {
                    +Strings.cancelRace
                }
            }
        }
        if (view.canDelete) {
            Paper {
                variant = PaperVariant.outlined
                component = react.dom.html.ReactHTML.section
                ariaLabel = Strings.deleteSection
                Box {
                    sx {
                        padding = 16.px
                        display = Display.flex
                        flexWrap = FlexWrap.wrap
                        alignItems = AlignItems.center
                        gap = 12.px
                    }
                    Typography {
                        sx { flexGrow = number(1.0); fontSize = 15.px }
                        if (view.deleting) +Strings.resumeRaceDeletion else +Strings.deleteDraft
                    }
                    Button {
                        variant = ButtonVariant.outlined
                        color = ButtonColor.error
                        disabled = busy
                        onClick = { store.requestDelete() }
                        +Strings.delete
                    }
                }
            }
        }
    }
}

private external interface SectionProps : PropsWithChildren {
    var title: String
}

/** Card with a header (design: `.card` + `.sechead`). */
private val Section = FC<SectionProps> { props ->
    Paper {
        variant = PaperVariant.outlined
        component = react.dom.html.ReactHTML.section
        ariaLabel = props.title
        Box {
            sx {
                padding = 16.px
                borderBottom = Border(1.px, LineStyle.solid, rgb(0, 0, 0, 0.12))
            }
            Typography {
                component = react.dom.html.ReactHTML.h2
                sx { fontSize = 20.px; fontWeight = integer(500); lineHeight = number(1.6) }
                +props.title
            }
        }
        +props.children
    }
}

private external interface ArbiterItemProps : Props {
    var arbiter: ArbiterRow
    var contact: String
    var store: RaceSettingsStore
    var disabled: Boolean
}

/** Arbiter: avatar, name, contact for applications (saved on leaving the field), remove. */
private val ArbiterItem = FC<ArbiterItemProps> { props ->
    val arbiter = props.arbiter
    Box {
        sx {
            display = Display.flex
            alignItems = AlignItems.flexStart
            gap = 16.px
            padding = "12px 8px 16px 16px".unsafeCast<web.cssom.Padding>()
            borderBottom = Border(1.px, LineStyle.solid, rgb(0, 0, 0, 0.08))
        }
        ArbiterAvatar { initials = arbiter.initials }
        Box {
            sx {
                flexGrow = number(1.0)
                minWidth = 0.px
                display = Display.flex
                flexDirection = FlexDirection.column
                gap = 16.px
            }
            Typography {
                sx { fontSize = 16.px; lineHeight = 40.px }
                +arbiter.name.ifBlank { Strings.noValue }
            }
            LegendEditField {
                label = Strings.arbiterContact
                value = props.contact
                fullWidth = true
                disabled = props.disabled
                onChange = { props.store.onContactChange(arbiter.uid, it) }
                onBlur = { props.store.saveContact(arbiter.uid) }
            }
        }
        IconButton {
            ariaLabel = Strings.removeArbiter
            disabled = props.disabled
            onClick = { props.store.removeArbiter(arbiter.uid) }
            LegendDeleteIcon { size = 20.0 }
        }
    }
}

external interface ArbiterAvatarProps : Props {
    var initials: String
}

/** Light-blue round avatar with initials (design: `.av`). */
val ArbiterAvatar = FC<ArbiterAvatarProps> { props ->
    Avatar {
        sx {
            width = 40.px
            height = 40.px
            fontSize = 16.px
            backgroundColor = Color("#D9E2FF")
            color = Color("#001258")
        }
        +props.initials
    }
}
