package org.gmautostop.hitchlogmp.console.ui.races

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import kotlinx.datetime.TimeZone
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant
import mui.material.Alert
import mui.material.Box
import mui.material.Button
import mui.material.ButtonVariant
import mui.material.Chip
import mui.material.Dialog
import mui.material.DialogActions
import mui.material.DialogContent
import mui.material.DialogTitle
import mui.material.DialogActions
import mui.material.DialogContent
import mui.material.Divider
import mui.material.IconButton
import mui.material.Paper
import mui.material.PaperVariant
import mui.material.Size
import mui.material.TextField
import mui.material.Typography
import mui.material.FormControlLabel
import mui.material.Table
import mui.material.TableBody
import mui.material.TableCell
import mui.material.TableContainer
import mui.material.TableRow
import mui.material.TableCellVariant
import mui.system.sx
import org.gmautostop.hitchlogmp.console.Strings
import org.gmautostop.hitchlogmp.console.di.legendStore
import org.gmautostop.hitchlogmp.console.routing.ConsoleRoute
import org.gmautostop.hitchlogmp.console.races.LegendContent
import org.gmautostop.hitchlogmp.console.races.LegendDialog
import org.gmautostop.hitchlogmp.console.races.LegendSection
import org.gmautostop.hitchlogmp.console.races.LegendState
import org.gmautostop.hitchlogmp.console.races.LegendStore
import org.gmautostop.hitchlogmp.console.races.LegendView
import org.gmautostop.hitchlogmp.console.races.formatDateTime
import org.gmautostop.hitchlogmp.console.ui.ConsoleLayout
import org.gmautostop.hitchlogmp.console.ui.ConsoleScreenProps
import org.gmautostop.hitchlogmp.console.ui.ContentLoader
import org.gmautostop.hitchlogmp.console.ui.LegendDeleteIcon
import org.gmautostop.hitchlogmp.console.ui.CalendarTodayIcon
import org.gmautostop.hitchlogmp.console.ui.CloseIcon
import org.gmautostop.hitchlogmp.console.ui.CopyIcon
import org.gmautostop.hitchlogmp.console.ui.PlusIcon
import org.gmautostop.hitchlogmp.console.ui.RaceNavigation
import org.gmautostop.hitchlogmp.console.ui.onTextChange
import org.gmautostop.hitchlogmp.console.ui.useIsDesktop
import org.gmautostop.hitchlogmp.console.ui.useStateFlow
import org.gmautostop.hitchlogmp.domain.model.race.FinishMode
import org.gmautostop.hitchlogmp.domain.model.race.Legend
import org.gmautostop.hitchlogmp.domain.model.race.RaceKind
import org.gmautostop.hitchlogmp.domain.model.race.Checkpoint
import org.gmautostop.hitchlogmp.domain.model.race.FINISH_CODE
import org.gmautostop.hitchlogmp.domain.logic.parseCoordinates
import react.FC
import react.Key
import react.Props
import react.PropsWithChildren
import react.ReactNode
import react.create
import react.useEffect
import react.useMemo
import react.useState
import kotlinx.browser.document
import kotlinx.browser.window
import org.w3c.dom.HTMLInputElement
import web.cssom.AlignItems
import web.cssom.Border
import web.cssom.Color
import web.cssom.JustifyContent
import web.cssom.Display
import web.cssom.FlexDirection
import web.cssom.FlexWrap
import web.cssom.LineStyle
import web.cssom.FontFamily
import web.cssom.Position
import web.cssom.WhiteSpace
import web.cssom.integer
import web.cssom.number
import web.cssom.px
import web.cssom.pct
import web.cssom.rgb
import web.html.InputType
import kotlin.js.JsModule
import kotlin.js.JsNonModule
import kotlin.js.JsName

@JsModule("@mui/x-date-pickers/DateCalendar") @JsNonModule
private external object DateCalendarModule { val DateCalendar: FC<DateCalendarProps> }
private external interface DateCalendarProps : Props { var value: dynamic; var onChange: (dynamic, dynamic) -> Unit }
@JsModule("@mui/x-date-pickers/DateTimePicker") @JsNonModule
private external object DateTimePickerModule { val DateTimePicker: FC<DateTimePickerProps> }
private external interface DateTimePickerProps : Props {
    var value: dynamic
    var open: Boolean
    var onChange: (dynamic, dynamic) -> Unit
    var onAccept: ((dynamic, dynamic) -> Unit)?
    var onOpen: (() -> Unit)?
    var onClose: ((dynamic) -> Unit)?
    var format: String
    var ampm: Boolean
    var closeOnSelect: Boolean
    var slotProps: dynamic
    var localeText: dynamic
    var onError: ((dynamic, dynamic) -> Unit)?
}
@JsModule("@mui/x-date-pickers/LocalizationProvider") @JsNonModule
private external object LocalizationProviderModule { val LocalizationProvider: FC<LocalizationProviderProps> }
private external interface LocalizationProviderProps : PropsWithChildren { var dateAdapter: dynamic; var adapterLocale: String }
@JsModule("@mui/x-date-pickers/AdapterDayjs") @JsNonModule
private external object AdapterDayjsModule { val AdapterDayjs: dynamic }
@JsModule("dayjs/locale/ru") @JsNonModule
private external object DayjsRussianLocale
@JsModule("dayjs") @JsNonModule
private external fun dayjs(value: String): dynamic

external interface LegendScreenProps : ConsoleScreenProps {
    var raceId: String
}

private val StartSummary = FC<StartSummaryProps> { props ->
    val cells = listOf(
        Strings.legendStartDateTime to (props.view.startAt?.formatDateTime(TimeZone.of(props.view.timeZone))?.replaceFirst(" ", ", ") ?: "—"),
        Strings.legendStartPlace to props.view.legend.startPlace.ifBlank { "—" },
        Strings.legendStartType to props.view.legend.startType.ifBlank { "—" },
    )
    Box {
        sx {
            display = Display.grid
            gridTemplateColumns = if (props.desktop) "repeat(3,minmax(0,1fr))".unsafeCast<web.cssom.GridTemplateColumns>() else "1fr".unsafeCast<web.cssom.GridTemplateColumns>()
            gap = "16px 24px".unsafeCast<web.cssom.Gap>()
            padding = if (props.desktop) "16px 20px 20px".unsafeCast<web.cssom.Padding>() else "12px 16px 16px".unsafeCast<web.cssom.Padding>()
        }
        cells.forEach { (label, value) ->
            Box {
                Typography { sx { fontSize = 12.px; color = rgb(0, 0, 0, 0.6); marginBottom = 4.px }; +label }
                Typography { sx { fontSize = 15.px }; +value }
                if (label == Strings.legendStartPlace && props.view.legend.startCoords.isNotBlank()) {
                    Typography { sx { fontSize = 13.px; fontFamily = "monospace".unsafeCast<FontFamily>(); color = rgb(0, 0, 0, 0.65) }; +props.view.legend.startCoords }
                }
            }
        }
    }
}

private external interface StartSummaryProps : Props { var view: LegendView; var desktop: Boolean }

private val CheckpointsSummary = FC<CheckpointsSummaryProps> { props ->
    val regular = props.checkpoints.filter { it.code != FINISH_CODE }
    if (regular.isEmpty()) EmptyLegendSummary()
    else if (props.desktop) {
        TableContainer {
            Table {
                sx { fontSize = 14.px }
                TableBody {
                    regular.forEach { cp ->
                        TableRow {
                            TableCell { sx { width = 64.px }; Box { sx { minWidth = 40.px; height = 32.px; padding = "0 8px".unsafeCast<web.cssom.Padding>(); display = Display.flex; alignItems = AlignItems.center; justifyContent = "center".unsafeCast<web.cssom.JustifyContent>(); backgroundColor = Color("#1A3A8F"); color = Color("#fff"); fontSize = 14.px; fontWeight = integer(700); borderRadius = 8.px }; +cp.code } }
                            TableCell { +cp.description }
                            TableCell { sx { width = 170.px; whiteSpace = WhiteSpace.nowrap; fontSize = 12.px; fontFamily = "monospace".unsafeCast<web.cssom.FontFamily>() }; +cp.coordinates }
                        }
                    }
                }
            }
        }
    } else {
        Box {
            regular.forEach { cp ->
                Box {
                    sx { display = Display.flex; gap = 12.px; padding = "12px 16px".unsafeCast<web.cssom.Padding>(); borderBottom = Border(1.px, LineStyle.solid, rgb(0, 0, 0, 0.08)); alignItems = AlignItems.flexStart }
                    Box { sx { minWidth = 40.px; height = 32.px; padding = "0 8px".unsafeCast<web.cssom.Padding>(); display = Display.flex; alignItems = AlignItems.center; justifyContent = "center".unsafeCast<web.cssom.JustifyContent>(); backgroundColor = Color("#1A3A8F"); color = Color("#fff"); fontSize = 14.px; fontWeight = integer(700); borderRadius = 4.px; flexShrink = number(0.0) }; +cp.code }
                    Box {
                        sx { minWidth = 0.px; width = 0.px; flexGrow = number(1.0); display = Display.flex; flexDirection = FlexDirection.column; gap = 4.px }
                        Typography { sx { fontSize = 15.px; lineHeight = number(1.4); overflowWrap = "anywhere".unsafeCast<web.cssom.OverflowWrap>() }; +cp.description }
                        cp.coordinates.takeIf { it.isNotBlank() }?.let { Typography { sx { fontSize = 13.px; fontFamily = "monospace".unsafeCast<web.cssom.FontFamily>(); overflowWrap = "anywhere".unsafeCast<web.cssom.OverflowWrap>(); color = rgb(0, 0, 0, 0.6) }; +it } }
                    }
                }
            }
        }
    }
}
private external interface CheckpointsSummaryProps : Props { var checkpoints: List<Checkpoint>; var desktop: Boolean }


private val FinishSummary = FC<FinishSummaryProps> { props ->
    Box {
        sx { display = Display.flex; flexWrap = FlexWrap.wrap; gap = "8px 24px".unsafeCast<web.cssom.Gap>(); alignItems = AlignItems.baseline; padding = if (props.desktop) "16px 20px 20px".unsafeCast<web.cssom.Padding>() else "12px 16px 16px".unsafeCast<web.cssom.Padding>() }
        Typography { sx { flex = (if (props.desktop) "1 1 480px" else "1 1 100%").unsafeCast<web.cssom.Flex>(); fontSize = 15.px }; +props.checkpoint.description }
        Typography { sx { fontSize = 12.px; fontFamily = "monospace".unsafeCast<web.cssom.FontFamily>() }; +props.checkpoint.coordinates }
        Chip { label = ReactNode(if (props.checkpoint.finishMode == FinishMode.CONDITION) Strings.legendFinishModeCondition else Strings.legendFinishModeCheckpoint); sx { backgroundColor = Color("#FFF0A0"); color = Color("#1A1400") } }
    }
}
private external interface FinishSummaryProps : Props { var checkpoint: Checkpoint; var desktop: Boolean }

private val ClosuresSummary = FC<ClosuresSummaryProps> { props ->
    Box { sx { padding = "12px 20px 20px".unsafeCast<web.cssom.Padding>(); display = Display.flex; flexDirection = FlexDirection.column; gap = 12.px }
        if (props.closures.isNotEmpty()) Box { sx { paddingLeft = 20.px; display = Display.flex; flexDirection = FlexDirection.column; gap = 8.px; fontSize = 15.px }; props.closures.forEach { Typography { component = react.dom.html.ReactHTML.li; +it } } }
        if (props.note.isNotBlank()) Typography { sx { fontSize = 15.px }; +props.note }
    }
}
private external interface ClosuresSummaryProps : Props { var closures: List<String>; var note: String }

private val RestSummary = FC<RestSummaryProps> { props ->
    val legend = props.legend
    if (legend.restMinutes == null && legend.restParts == null && legend.controlTimeMinutes == null && legend.safetyDeadline == null) {
        SummaryBody { +Strings.legendNotFilled }
        return@FC
    }
    val rest = when {
        legend.restMinutes != null && legend.restParts != null -> "${formatClock(legend.restMinutes!!)} / ${legend.restParts} частей"
        legend.restMinutes != null -> formatClock(legend.restMinutes!!)
        else -> "—"
    }
    val cells = mutableListOf(Strings.legendRestValue to rest)
    legend.controlTimeMinutes?.let { cells += (if (props.raceKind == RaceKind.PAIR) Strings.legendControlTimePair else Strings.legendControlTime) to "${formatLegendHours(it)}" }
    legend.safetyDeadline?.let { cells += Strings.legendSafetyValue to it.formatDateTime(TimeZone.of(props.timeZone)).replaceFirst(" ", ", ") }
    Box { sx { display = Display.grid; gridTemplateColumns = if (props.desktop) "repeat(3,minmax(0,1fr))".unsafeCast<web.cssom.GridTemplateColumns>() else "1fr".unsafeCast<web.cssom.GridTemplateColumns>(); gap = "16px 24px".unsafeCast<web.cssom.Gap>(); padding = if (props.desktop) "16px 20px 20px".unsafeCast<web.cssom.Padding>() else "12px 16px 16px".unsafeCast<web.cssom.Padding>() }
        cells.forEach { (label,value) -> Box { Typography { sx { fontSize = 12.px; color = rgb(0,0,0,0.6); marginBottom = 4.px }; +label }; Typography { sx { fontSize = 15.px }; +value } } }
    }
}
private external interface RestSummaryProps : Props { var legend: Legend; var timeZone: String; var desktop: Boolean; var raceKind: RaceKind }
private fun formatLegendHours(minutes: Int) = if (minutes % 60 == 0) "${minutes / 60} ч" else "${minutes / 60}:${(minutes % 60).toString().padStart(2,'0')}"
private fun formatClock(minutes: Int) = "${minutes / 60}:${(minutes % 60).toString().padStart(2,'0')}"

private val EmptyLegendSummary = FC<Props> {
    Box { sx { padding = "12px 20px 20px".unsafeCast<web.cssom.Padding>(); color = rgb(0,0,0,0.6); fontSize = 15.px }; +Strings.legendEmpty }
}
private val SummaryBody = FC<PropsWithChildren> { props ->
    Box { sx { padding = if (props.children == null) 12.px else "12px 20px 20px".unsafeCast<web.cssom.Padding>(); fontSize = 15.px }; +props.children }
}

/** Legend editing screen (design: Legend, LegendEdit; phone: m-Legend, m-LegendEdit, m-LegendEditStart). */
val LegendScreen = FC<LegendScreenProps> { props ->
    val scope: CoroutineScope = useMemo(props.raceId, props.userId) { MainScope() }
    val store: LegendStore = useMemo(scope) { legendStore(props.raceId, props.userId, scope) }
    useEffect(scope) {
        try {
            awaitCancellation()
        } finally {
            scope.cancel()
        }
    }
    val state = useStateFlow(store.state)
    val desktop = useIsDesktop()
    val view = (state.content as? LegendContent.Loaded)?.view

    ConsoleLayout {
        userLabel = props.userLabel
        onSignOut = props.onSignOut
        mobileTitle = Strings.legendTitle
        mobileSubtitle = view?.let { it.number?.toString() ?: it.name.ifBlank { null } }
        navigationLabel = Strings.raceSectionsLabel
        mobileMenu = true
        navigation = view?.let { v ->
            RaceNavigation.create {
                raceId = v.raceId
                number = v.number
                name = v.name
                caption = listOfNotNull(v.startDate, Strings.phase(v.phase)).joinToString(" · ")
                currentRoute = ConsoleRoute.Legend(v.raceId)
                requestNavigation = store::requestNavigation
            }
        }

        Box {
            sx { display = Display.flex; alignItems = AlignItems.center; justifyContent = if (desktop) "space-between".unsafeCast<web.cssom.JustifyContent>() else "flex-start".unsafeCast<web.cssom.JustifyContent>(); flexWrap = FlexWrap.wrap; gap = 12.px; marginBottom = if (desktop) 24.px else 0.px }
            if (desktop) Typography {
                component = react.dom.html.ReactHTML.h1
                sx { fontSize = 28.px; fontWeight = integer(400); flexGrow = number(1.0) }
                +Strings.legendTitle
            }
            if (view != null) {
                Button {
                    variant = ButtonVariant.outlined
                    size = if (desktop) Size.medium else Size.small
                    onClick = { store.openLegendText() }
                    +Strings.legendTextDialogTitle
                }
            }
        }

        when (val content = state.content) {
            LegendContent.Loading -> ContentLoader()
            is LegendContent.Error -> Alert {
                severity = "error".unsafeCast<mui.system.Union>()
                +Strings.consoleError(content.error)
            }
            is LegendContent.Loaded -> LegendSections {
                this.store = store
                this.state = state
                this.view = content.view
                this.desktop = desktop
            }
        }
    }

    LegendDialogs {
        this.store = store
        this.state = state
        this.desktop = desktop
    }
}

internal external interface LegendSectionsProps : Props {
    var store: LegendStore
    var state: LegendState
    var view: LegendView
    var desktop: Boolean
}

internal val LegendSections = FC<LegendSectionsProps> { props ->
    val store = props.store
    val view = props.view
    val legend = view.legend
    val checkpoints = view.checkpoints
    val draft = props.state.draft!!
    val busy = props.state.busy
    val isManager = view.isManager
    val canEditBeforeStart = isManager && !view.hasStarted
    val editing = props.state.editingSection?.takeIf { canEditBeforeStart || it == LegendSection.ADDITIONAL }

    // Local draft states for each section, synced with store on save
    val startPlace = draft.startPlace
    val startType = draft.startType
    val startCoords = draft.startCoords
    val startDateText = draft.startDateText
    val startTimeText = draft.startTimeText
    val closures = draft.closures
    val closuresNote = draft.closuresNote
    val restMinutes = draft.restMinutes
    val restParts = draft.restParts
    val controlTimeMinutes = draft.controlTimeMinutes
    val safetyDeadline = draft.safetyDeadline
    val arbiterText = draft.arbiterText
    val freeText = draft.freeText
    val mapUrl = draft.mapUrl

    Box {
        sx {
            display = Display.flex
            flexDirection = FlexDirection.column
            gap = if (props.desktop) 20.px else 12.px
            width = 100.pct
            minWidth = 0.px
            maxWidth = if (props.desktop) 1080.px else 100.pct
        }

        if (isManager && view.hasStarted) {
            Typography { +Strings.legendChangesLocked }
        }

        // ----- Start -----
        LegendSectionCard {
            title = Strings.legendStart
            validationError = props.state.validationError.takeIf { props.state.validationSection == LegendSection.START }
            repositoryError = props.state.error?.let(Strings::consoleError).takeIf { props.state.errorSection == LegendSection.START }
            this.editing = editing == LegendSection.START
            editLabel = if (view.startAt == null && legend.startPlace.isBlank() && legend.startType.isBlank() && legend.startCoords.isBlank()) Strings.fill else Strings.edit
            onEdit = if (canEditBeforeStart) ({ store.requestEditSection(LegendSection.START) }) else null
            if (!isManager && editing != null) {
                Box {
                    sx { padding = 16.px; color = rgb(0, 0, 0, 0.5) }
                    +Strings.legendNotManagerText
                }
            } else if (editing == LegendSection.START) {
                LegendSectionBody {
                    desktop = props.desktop
                    Box {
                        sx { display = Display.grid; gridTemplateColumns = if (props.desktop) "repeat(3, minmax(0, 1fr))".unsafeCast<web.cssom.GridTemplateColumns>() else "repeat(2, minmax(0, 1fr))".unsafeCast<web.cssom.GridTemplateColumns>(); gap = 16.px; gridColumn = "1 / -1".unsafeCast<web.cssom.GridColumn>() }
                        Box {
                            sx { gridColumn = "1 / 3".unsafeCast<web.cssom.GridColumn>() }
                            LegendDateTimeField {
                                label = Strings.legendStartAt
                                value = listOf(startDateText.toCalendarDate(), startTimeText).filter(String::isNotBlank).joinToString("T")
                                onChange = { dateTime -> store.editDraft { copy(startDateText = dateTime.substringBefore('T').toRawDateDigits(), startTimeText = dateTime.substringAfter('T')) }; store.markDirty(LegendSection.START) }
                                helperText = Strings.legendStartAtHelper
                                onBlur = { store.touchField("startAt") }
                                validationVisible = "startAt" in props.state.touchedFields || props.state.validationField == "startAt"
                                errorText = if ("startAt" in props.state.touchedFields || props.state.validationField == "startAt") when {
                                    startDateText.isNotBlank() && !startDateText.isValidLegendDate() -> Strings.legendFieldDateInvalid
                                    startTimeText.isNotBlank() && !startTimeText.isValidLegendClock() -> Strings.legendFieldDateInvalid
                                    else -> null
                                } else null
                            }
                        }
                        if (props.desktop) LegendEditField {
                            label = Strings.legendStartType
                            value = startType
                            onChange = { }
                            fullWidth = true
                            helperText = Strings.legendStartTypeHelper
                            disabled = true
                        }
                    }
                    Box { sx { display = Display.grid; gridTemplateColumns = if (props.desktop) "repeat(2, minmax(0, 1fr))".unsafeCast<web.cssom.GridTemplateColumns>() else "1fr".unsafeCast<web.cssom.GridTemplateColumns>(); gap = 16.px; gridColumn = "1 / -1".unsafeCast<web.cssom.GridColumn>() }
                        LegendEditField { label = Strings.legendStartPlace; value = startPlace; onChange = { store.editDraft { copy(startPlace = it) }; store.markDirty(LegendSection.START) }; fullWidth = true }
                        LegendEditField { label = Strings.legendStartCoords; value = startCoords; onChange = { store.editDraft { copy(startCoords = it) }; store.markDirty(LegendSection.START) }; fullWidth = true; helperText = Strings.legendStartCoordsHelper; onBlur = { store.touchField("startCoords") }; errorText = startCoords.takeIf { ("startCoords" in props.state.touchedFields || props.state.validationField == "startCoords") && it.isNotBlank() && parseCoordinates(it) == null }?.let { Strings.legendFieldCoordinatesInvalid } }
                    }
                    if (!props.desktop) LegendEditField {
                        label = Strings.legendStartType
                        value = startType
                        onChange = { }
                        fullWidth = true
                        helperText = Strings.legendStartTypeHelper
                        disabled = true
                    }
                    LegendSectionActions {
                        dirty = true
                        onSave = { store.saveStartFromDraft() }
                        onDiscard = {
                            store.resetDraft(LegendSection.START)
                        }
                    }
                }
            } else if (view.startAt == null && legend.startPlace.isBlank() && legend.startType.isBlank() && legend.startCoords.isBlank()) SummaryBody { +Strings.legendNotFilled }
            else StartSummary { this.view = view; this.desktop = props.desktop }
        }

        // ----- Checkpoints -----
        LegendSectionCard {
            title = Strings.legendCheckpoints
            validationError = props.state.validationError.takeIf { props.state.validationSection == LegendSection.CHECKPOINTS }
            repositoryError = props.state.error?.let(Strings::consoleError).takeIf { props.state.errorSection == LegendSection.CHECKPOINTS }
            this.editing = editing == LegendSection.CHECKPOINTS
            editLabel = if (checkpoints.none { it.code != FINISH_CODE }) Strings.fill else Strings.edit
            onEdit = if (canEditBeforeStart) ({ store.requestEditSection(LegendSection.CHECKPOINTS) }) else null
            if (!isManager && editing != null) {
                Box {
                    sx { padding = 16.px; color = rgb(0, 0, 0, 0.5) }
                    +Strings.legendNotManagerText
                }
            } else if (editing == LegendSection.CHECKPOINTS) {
                CheckpointsEditor {
                    items = checkpoints
                    this.store = store
                    this.busy = props.state.busy
                        desktop = props.desktop
                }
            } else if (checkpoints.none { it.code != FINISH_CODE }) SummaryBody { +Strings.legendNotFilled }
            else CheckpointsSummary { this.checkpoints = checkpoints; this.desktop = props.desktop }
        }

        // ----- Finish -----
        val finishCp = checkpoints.firstOrNull { it.code == FINISH_CODE }
        val finishDescription = draft.finishDescription
        val finishCoordinates = draft.finishCoordinates
        val finishMode = draft.finishMode
        LegendSectionCard {
            title = Strings.legendFinish
            validationError = props.state.validationError.takeIf { props.state.validationSection == LegendSection.FINISH }
            repositoryError = props.state.error?.let(Strings::consoleError).takeIf { props.state.errorSection == LegendSection.FINISH }
            this.editing = editing == LegendSection.FINISH
            editLabel = if (finishCp == null) Strings.fill else Strings.edit
            onEdit = if (canEditBeforeStart) ({ store.requestEditSection(LegendSection.FINISH) }) else null
            if (!isManager && editing != null) {
                Box {
                    sx { padding = 16.px; color = rgb(0, 0, 0, 0.5) }
                    +Strings.legendNotManagerText
                }
            } else if (editing == LegendSection.FINISH) {
                LegendSectionBody {
                    desktop = props.desktop
                    LegendEditField {
                        label = Strings.legendFinishDesc
                        multiline = true
                        rows = 2
                        value = finishDescription
                        onChange = { store.editDraft { copy(finishDescription = it) }; store.markDirty(LegendSection.FINISH) }
                        fullWidth = true
                    }
                    Box { sx { display = Display.grid; gridTemplateColumns = if (props.desktop) "repeat(3, minmax(0, 1fr))".unsafeCast<web.cssom.GridTemplateColumns>() else "1fr".unsafeCast<web.cssom.GridTemplateColumns>(); gap = 12.px }
                        LegendEditField { label = Strings.legendCheckpointCoordinates; value = finishCoordinates; onChange = { store.editDraft { copy(finishCoordinates = it) }; store.markDirty(LegendSection.FINISH) }; fullWidth = true; helperText = Strings.legendCheckpointCoordinatesHelper; onBlur = { store.touchField("finishCoordinates") }; errorText = finishCoordinates.takeIf { ("finishCoordinates" in props.state.touchedFields || props.state.validationField == "finishCoordinates") && it.isNotBlank() && parseCoordinates(it) == null }?.let { Strings.legendFieldCoordinatesInvalid } }
                        Box { sx { gridColumn = if (props.desktop) "span 2".unsafeCast<web.cssom.GridColumn>() else "auto".unsafeCast<web.cssom.GridColumn>(); display = Display.flex; flexDirection = FlexDirection.column; gap = 8.px }
                            Typography { sx { fontSize = 12.px }; +Strings.legendFinishMode }
                            Box { sx { display = Display.flex; gap = 8.px; flexWrap = FlexWrap.wrap }
                                Button { variant = if (finishMode == FinishMode.CHECKPOINT) ButtonVariant.contained else ButtonVariant.outlined; onClick = { store.editDraft { copy(finishMode = FinishMode.CHECKPOINT) }; store.markDirty(LegendSection.FINISH) }; +Strings.legendFinishCheckpointMode }
                                Button { variant = if (finishMode == FinishMode.CONDITION) ButtonVariant.contained else ButtonVariant.outlined; onClick = { store.editDraft { copy(finishMode = FinishMode.CONDITION) }; store.markDirty(LegendSection.FINISH) }; +Strings.legendFinishConditionMode }
                            }
                        }
                    }
                    LegendSectionActions {
                        dirty = true
                        onSave = { store.saveFinish(finishDescription, finishCoordinates, finishMode) }
                        onDiscard = {
                            store.resetDraft(LegendSection.FINISH)
                        }
                    }
                }
            } else if (finishCp != null) FinishSummary { checkpoint = finishCp; desktop = props.desktop }
            else SummaryBody { +Strings.legendNotFilled }
        }

        // ----- Closures -----
        LegendSectionCard {
            title = Strings.legendClosures
            validationError = props.state.validationError.takeIf { props.state.validationSection == LegendSection.CLOSURES }
            repositoryError = props.state.error?.let(Strings::consoleError).takeIf { props.state.errorSection == LegendSection.CLOSURES }
            this.editing = editing == LegendSection.CLOSURES
            editLabel = if (closures.isEmpty() && closuresNote.isBlank()) Strings.fill else Strings.edit
            onEdit = if (canEditBeforeStart) ({ store.requestEditSection(LegendSection.CLOSURES) }) else null
            if (!isManager && editing != null) {
                Box {
                    sx { padding = 16.px; color = rgb(0, 0, 0, 0.5) }
                    +Strings.legendNotManagerText
                }
            } else if (editing == LegendSection.CLOSURES) {
                LegendSectionBody {
                    desktop = props.desktop
                    ClosuresEditor {
                        this.closures = closures.toMutableList()
                        onClosuresChange = { newList -> store.editDraft { copy(closures = newList) }; store.markDirty(LegendSection.CLOSURES) }
                        this.closuresNote = closuresNote
                        onClosuresNoteChange = { store.editDraft { copy(closuresNote = it) }; store.markDirty(LegendSection.CLOSURES) }
                        fullWidth = true
                    }
                    LegendSectionActions {
                        dirty = true
                        onSave = { store.saveClosures(closures, closuresNote) }
                        onDiscard = {
                            store.resetDraft(LegendSection.CLOSURES)
                        }
                    }
                }
            } else if (legend.closures.isNotEmpty() || legend.closuresNote.isNotBlank()) ClosuresSummary { this.closures = legend.closures; note = legend.closuresNote }
            else SummaryBody { +Strings.legendNoClosures }
        }

        // ----- Rest / KVP / SB -----
        LegendSectionCard {
            title = Strings.legendRest
            validationError = props.state.validationError.takeIf { props.state.validationSection == LegendSection.REST && props.state.validationField == null }
            repositoryError = props.state.error?.let(Strings::consoleError).takeIf { props.state.errorSection == LegendSection.REST }
            this.editing = editing == LegendSection.REST
            editLabel = if (restMinutes == null && restParts == null && controlTimeMinutes == null && safetyDeadline == null) Strings.fill else Strings.edit
            onEdit = if (canEditBeforeStart) ({ store.requestEditSection(LegendSection.REST) }) else null
            if (!isManager && editing != null) {
                Box {
                    sx { padding = 16.px; color = rgb(0, 0, 0, 0.5) }
                    +Strings.legendNotManagerText
                }
            } else if (editing == LegendSection.REST) {
                LegendSectionBody {
                    desktop = props.desktop
                    RestEditor {
                        restTimeText = draft.restTimeText
                        onRestTimeTextChange = { text ->
                            store.editDraft { copy(restTimeText = text, restPartsText = if (text.toUiDurationMinutes() == 0) "" else restPartsText) }
                            store.clearFieldValidation("restTime")
                            store.markDirty(LegendSection.REST)
                        }
                        restPartsText = draft.restPartsText
                        onRestPartsTextChange = { store.editDraft { copy(restPartsText = it) }; store.clearFieldValidation("restParts"); store.markDirty(LegendSection.REST) }
                        controlTimeHoursText = draft.controlTimeHoursText
                        onControlTimeHoursTextChange = { store.editDraft { copy(controlTimeHoursText = it) }; store.clearFieldValidation("controlTime"); store.markDirty(LegendSection.REST) }
                        safetyDeadlineText = draft.safetyDeadlineText
                        onSafetyDeadlineTextChange = { store.editDraft { copy(safetyDeadlineText = it) }; store.clearFieldValidation("safetyDeadline"); store.markDirty(LegendSection.REST) }
                        calendarDateValue = draft.safetyDeadlineText.substringBefore('T').takeIf { it.contains('-') }.orEmpty()
                        calendarDateDraft = props.state.calendarDraft
                        calendarOpen = props.state.calendarOpen
                        onCalendarOpen = store::openCalendar
                        onCalendarClose = store::closeCalendar
                        onCalendarDateDraftChange = store::setCalendarDraft
                        onCalendarDateChange = { date -> store.editDraft { copy(safetyDeadlineText = "$date${safetyDeadlineText.substringAfter('T', "T00:00")}") }; store.closeCalendar(); store.markDirty(LegendSection.REST) }
                        touchedFields = props.state.touchedFields
                        touchField = store::touchField
                        fullWidth = props.desktop
                        pairRace = view.kind == RaceKind.PAIR
                        controlEndPreview = store.controlEndPreview(draft, view.kind, view.timeZone)
                        safetyDeadlineConflict = store.safetyDeadlineConflict(draft)
                        validationField = props.state.validationField.orEmpty()
                        validationMessage = props.state.validationError.orEmpty()
                    }
                    LegendSectionActions {
                        dirty = true
                        onSave = { store.saveRestFromDraft() }
                        onDiscard = {
                            store.resetDraft(LegendSection.REST)
                        }
                    }
                }
            } else RestSummary { this.legend = legend; this.timeZone = view.timeZone; this.desktop = props.desktop; this.raceKind = view.kind }
        }

        // ----- Arbiter text in legend -----
        LegendSectionCard {
            title = Strings.legendArbiter
            validationError = props.state.validationError.takeIf { props.state.validationSection == LegendSection.ARBITER }
            repositoryError = props.state.error?.let(Strings::consoleError).takeIf { props.state.errorSection == LegendSection.ARBITER }
            this.editing = editing == LegendSection.ARBITER
            editLabel = if (arbiterText.isBlank()) Strings.fill else Strings.edit
            onEdit = if (canEditBeforeStart) ({ store.requestEditSection(LegendSection.ARBITER) }) else null
            if (!isManager && editing != null) {
                Box {
                    sx { padding = 16.px; color = rgb(0, 0, 0, 0.5) }
                    +Strings.legendNotManagerText
                }
            } else if (editing == LegendSection.ARBITER) {
                LegendSectionBody {
                    desktop = props.desktop
                    LegendEditField {
                        label = Strings.legendArbiterText
                        value = arbiterText
                        onChange = { store.editDraft { copy(arbiterText = it) }; store.markDirty(LegendSection.ARBITER) }
                        fullWidth = true
                        multiline = true
                        rows = 3
                        helperText = Strings.legendArbiterTextHelper
                    }
                    LegendSectionActions {
                        dirty = true
                        onSave = { store.saveArbiterText(arbiterText) }
                        onDiscard = {
                            store.resetDraft(LegendSection.ARBITER)
                        }
                    }
                }
            } else if (legend.arbiterText.isNotBlank()) SummaryBody { +legend.arbiterText } else SummaryBody { +Strings.legendNotFilled }
        }

        // ----- Additional info -----
        LegendSectionCard {
            title = Strings.legendAdditional
            validationError = props.state.validationError.takeIf { props.state.validationSection == LegendSection.ADDITIONAL }
            repositoryError = props.state.error?.let(Strings::consoleError).takeIf { props.state.errorSection == LegendSection.ADDITIONAL }
            this.editing = editing == LegendSection.ADDITIONAL
            editLabel = if (freeText.isBlank()) Strings.fill else Strings.edit
            onEdit = if (isManager) ({ store.requestEditSection(LegendSection.ADDITIONAL) }) else null
            if (!isManager && editing != null) {
                Box {
                    sx { padding = 16.px; color = rgb(0, 0, 0, 0.5) }
                    +Strings.legendNotManagerText
                }
            } else if (editing == LegendSection.ADDITIONAL) {
                LegendSectionBody {
                    desktop = props.desktop
                    LegendEditField {
                        label = Strings.legendFreeText
                        value = freeText
                        onChange = { store.editDraft { copy(freeText = it) }; store.markDirty(LegendSection.ADDITIONAL) }
                        fullWidth = true
                        multiline = true
                        rows = 4
                    }
                    LegendSectionActions {
                        dirty = true
                        onSave = { store.saveAdditional(freeText) }
                        onDiscard = {
                            store.resetDraft(LegendSection.ADDITIONAL)
                        }
                    }
                }
            } else if (freeText.isNotBlank()) SummaryBody { +freeText } else EmptyLegendSummary()
        }

        // ----- Map -----
        LegendSectionCard {
            title = Strings.legendMap
            validationError = props.state.validationError.takeIf { props.state.validationSection == LegendSection.MAP }
            repositoryError = props.state.error?.let(Strings::consoleError).takeIf { props.state.errorSection == LegendSection.MAP }
            this.editing = editing == LegendSection.MAP
            editLabel = null
            onEdit = null
            if (canEditBeforeStart && editing == LegendSection.MAP) {
                LegendSectionBody {
                    desktop = props.desktop
                    LegendEditField {
                        label = Strings.legendMapUrl
                        value = mapUrl
                        onChange = { store.editDraft { copy(mapUrl = it) }; store.markDirty(LegendSection.MAP) }
                        fullWidth = props.desktop
                        helperText = Strings.legendMapUrlHelper
                        onBlur = { store.touchField("mapUrl") }
                        errorText = mapUrl.takeIf { ("mapUrl" in props.state.touchedFields || props.state.validationField == "mapUrl") && it.isNotBlank() && !it.isValidLegendUrl() }?.let { Strings.legendFieldMapUrlInvalid }
                    }
                    LegendSectionActions {
                        dirty = true
                        onSave = { store.saveMap(mapUrl.ifEmpty { null }) }
                        onDiscard = { store.resetDraft(LegendSection.MAP) }
                    }
                }
            } else if (!legend.mapUrl.isNullOrBlank()) {
                LegendSectionBody { desktop = props.desktop
                    Typography { sx { fontSize = 14.px }; +legend.mapUrl.orEmpty() }
                    if (canEditBeforeStart) Button {
                        variant = ButtonVariant.outlined
                        onClick = { store.requestEditSection(LegendSection.MAP) }
                        +Strings.edit
                    }
                }
            } else if (canEditBeforeStart) LegendSectionBody { desktop = props.desktop
                Button {
                    variant = ButtonVariant.outlined
                    onClick = { store.requestEditSection(LegendSection.MAP) }
                    +Strings.fill
                }
            } else EmptyLegendSummary()
        }

        // Fixed, reserved viewport slot keeps repository errors visible beside the save action,
        // including when the user is scrolled to the bottom of a long section editor.
        Box {
            val message = props.state.error?.let(Strings::consoleError)
            sx {
                position = Position.fixed
                left = 16.px
                right = 16.px
                bottom = 16.px
                maxWidth = 560.px
                marginLeft = "auto".unsafeCast<web.cssom.MarginLeft>()
                zIndex = integer(1500)
                minHeight = 52.px
                visibility = if (message == null) web.cssom.Visibility.hidden else web.cssom.Visibility.visible
            }
            if (message != null) Alert {
                severity = "error".unsafeCast<mui.system.Union>()
                role = "alert"
                +message
                IconButton {
                    size = Size.small
                    ariaLabel = Strings.menuClose
                    onClick = { store.dismissError() }
                    CloseIcon { size = 18.0 }
                }
            }
        }
    }
}

private external interface LegendSectionCardProps : PropsWithChildren {
    var title: String
    var editLabel: String?
    var onEdit: (() -> Unit)?
    var editing: Boolean
    var validationError: String?
    var repositoryError: String?
}

/** Card with a header (design: `.card` + `.sechead`). */
private val LegendSectionCard = FC<LegendSectionCardProps> { props ->
    Paper {
        variant = PaperVariant.outlined
        component = react.dom.html.ReactHTML.section
        ariaLabel = props.title
            sx { width = 100.pct; minWidth = 0.px; if (props.editing) border = Border(2.px, LineStyle.solid, Color("#1A3A8F")) }
        Box {
            sx {
                display = Display.flex
                alignItems = AlignItems.center
                gap = 12.px
                padding = if (props.onEdit == null) 16.px else "8px 8px 8px 16px".unsafeCast<web.cssom.Padding>()
                borderBottom = Border(1.px, LineStyle.solid, rgb(0, 0, 0, 0.12))
            }
            Typography {
                component = react.dom.html.ReactHTML.h2
                sx { fontSize = 18.px; fontWeight = integer(500); lineHeight = number(1.4); flexGrow = number(1.0) }
                +props.title
            }
            if (!props.editing && props.onEdit != null && props.editLabel != null) Button {
                variant = if (props.onEdit != null) ButtonVariant.text else ButtonVariant.outlined
                size = Size.small
                onClick = { props.onEdit?.invoke() }
                +props.editLabel!!
            }
        }
        Box {
            sx { minHeight = if (props.editing) 52.px else 0.px; visibility = if (props.validationError != null) web.cssom.Visibility.visible else web.cssom.Visibility.hidden }
            if (props.validationError != null) Alert {
                severity = "error".unsafeCast<mui.system.Union>()
                +props.validationError!!
            }
        }
        +props.children
    }
}

private external interface LegendSectionBodyProps : PropsWithChildren { var desktop: Boolean }
private val LegendSectionBody = FC<LegendSectionBodyProps> { props ->
    Box {
        sx {
            padding = "16px 20px 20px".unsafeCast<web.cssom.Padding>()
            display = Display.flex
            flexDirection = FlexDirection.column
            gap = 16.px
            fontSize = 15.px
        }
        +props.children
    }
}

private external interface LegendSectionActionsProps : Props {
    var dirty: Boolean
    var onSave: () -> Unit
    var onDiscard: () -> Unit
}

private val LegendSectionActions = FC<LegendSectionActionsProps> { props ->
    if (props.dirty) {
        Box {
            sx { display = Display.flex; gap = 8.px; justifyContent = JustifyContent.flexEnd }
            Button {
                variant = ButtonVariant.text
                size = Size.small
                onClick = { props.onDiscard() }
                +Strings.cancel
            }
            Button {
                variant = ButtonVariant.contained
                size = Size.small
                onClick = { props.onSave() }
                +Strings.save
            }
        }
    }
}

private external interface LegendEditFieldProps : Props {
    var label: String
    var value: String
    var onChange: (String) -> Unit
    var fullWidth: Boolean
    var helperText: String?
    var multiline: Boolean
    var rows: Int
    var disabled: Boolean?
    var placeholder: String?
    var inputType: String?
    var calendarDateValue: String?
    var calendarDateDraft: String?
    var calendarOpen: Boolean
    var onCalendarOpen: ((String) -> Unit)?
    var onCalendarClose: (() -> Unit)?
    var onCalendarDateDraftChange: ((String) -> Unit)?
    var onCalendarDateChange: ((String) -> Unit)?
    var errorText: String?
    var onBlur: (() -> Unit)?
}

private val LegendEditField = FC<LegendEditFieldProps> { props ->
    val (advanceDate, setAdvanceDate) = useState(false)
    val (pickerOpen, setPickerOpen) = useState(false)
    val calendarDraft = props.calendarDateDraft.orEmpty()
    useEffect(advanceDate) {
        if (advanceDate && props.inputType == "manual-date") {
            document.querySelector("input[placeholder='ДДММГГГГ']")?.closest("section")?.querySelector("input[type='time']")?.asDynamic()?.focus()
            setAdvanceDate(false)
        }
    }
    Box {
        sx { display = Display.flex; alignItems = AlignItems.flexStart; gap = 4.px; width = 100.pct; position = Position.relative }
        TextField {
            label = ReactNode(props.label)
            value = props.value
            onTextChange {
                if (props.inputType == "manual-date") {
                    val input = document.activeElement?.unsafeCast<HTMLInputElement>()
                    val oldDigitCount = props.value.count(Char::isDigit)
                    val caretDigitCount = it.take(input?.selectionStart ?: it.length).count(Char::isDigit)
                    val digits = it.filter(Char::isDigit).take(8)
                    val formatted = formatDateDigits(digits)
                    props.onChange(formatted)
                    val caret = caretDigitCount + (if (caretDigitCount >= 2) 1 else 0) + (if (caretDigitCount >= 4) 1 else 0)
                    if (digits.length == 8 && (oldDigitCount < 8 || '.' !in it)) setAdvanceDate(true)
                    window.requestAnimationFrame {
                        val active = document.activeElement?.unsafeCast<HTMLInputElement>()
                        active?.setSelectionRange(caret.coerceAtMost(formatted.length), caret.coerceAtMost(formatted.length))
                    }
                } else if (props.inputType == "duration-clock") {
                    val input = document.activeElement?.unsafeCast<HTMLInputElement>()
                    val caret = input?.selectionStart ?: it.length
                    val formatted = formatClockInput(it, caret)
                    props.onChange(formatted)
                    window.requestAnimationFrame {
                        if (input == null || input != document.activeElement || input.value != formatted) return@requestAnimationFrame
                        val colon = formatted.indexOf(':')
                        val advanceToMinutes = formatted.endsWith(":") && caret == formatted.length - 1 ||
                            (colon >= 0 && caret == colon && formatted.substringBefore(':').length == 2)
                        val safeCaret = (if (advanceToMinutes) caret + 1 else caret).coerceAtMost(formatted.length)
                        input.setSelectionRange(safeCaret, safeCaret)
                    }
                } else props.onChange(it)
            }
            fullWidth = props.fullWidth
            helperText = ReactNode(props.errorText ?: props.helperText.orEmpty())
            error = props.errorText != null
            asDynamic().onBlur = { _: dynamic -> props.onBlur?.invoke() }
            multiline = props.multiline
            rows = props.rows
            disabled = props.disabled ?: false
            placeholder = props.placeholder.orEmpty()
            type = (props.inputType.orEmpty().ifEmpty { "text" }.let { if (it == "manual-date" || it == "duration-clock") "text" else it }).unsafeCast<InputType>()
            size = Size.small
            if (props.inputType == "duration-clock") asDynamic().inputProps = js("({ maxLength: 9, inputMode: 'numeric' })")
            if (props.inputType == "duration-clock") asDynamic().onKeyDown = { event: dynamic ->
                val target = event.target
                val caret = target.selectionStart as? Int ?: 0
                val value = target.value as? String ?: ""
                val colon = value.indexOf(':')
                if (event.key == "Backspace" && colon >= 0 && caret == colon + 1) {
                    event.preventDefault()
                    target.setSelectionRange((colon - 1).coerceAtLeast(0), colon)
                }
            }
            sx { if (props.fullWidth) width = 100.pct else maxWidth = 400.px }
        }
        if (props.calendarDateValue != null) {
            IconButton {
                size = Size.small
                ariaLabel = Strings.legendCalendar
                onClick = { props.onCalendarOpen?.invoke(props.calendarDateValue.orEmpty()) }
                CalendarTodayIcon { size = 18.0 }
            }
            if (props.calendarOpen) Paper {
                variant = PaperVariant.outlined
                asDynamic().onKeyDown = { event: dynamic -> if (event.key == "Escape") props.onCalendarClose?.invoke() }
                sx { display = Display.flex; flexDirection = FlexDirection.column; gap = 8.px; padding = 12.px; zIndex = integer(10); position = Position.absolute; left = 0.px; top = 48.px; width = 320.px }
                Typography { +props.label }
                LocalizationProviderModule.LocalizationProvider {
                    dateAdapter = AdapterDayjsModule.AdapterDayjs
                    adapterLocale = "ru"
                    DateCalendarModule.DateCalendar {
                        value = dayjs(calendarDraft.ifBlank { props.calendarDateValue.orEmpty() }.ifBlank { "2026-12-13" })
                        onChange = { selected, _ ->
                            val date = selected?.format("YYYY-MM-DD")?.toString().orEmpty()
                            props.onCalendarDateDraftChange?.invoke(date)
                        }
                    }
                }
                Box {
                    sx { display = Display.flex; justifyContent = "flex-end".unsafeCast<JustifyContent>(); gap = 8.px }
                    Button { onClick = { props.onCalendarClose?.invoke() }; +Strings.cancel }
                    Button { onClick = { props.onCalendarDateChange?.invoke(calendarDraft) }; +Strings.legendCalendarConfirm }
                }
            }
        }
    }
}

private external interface LegendDateTimeFieldProps : Props {
    var label: String
    var value: String
    var onChange: (String) -> Unit
    var helperText: String
    var errorText: String?
    var onBlur: () -> Unit
    var validationVisible: Boolean
}

/** Shared MUI X date/time control for race start and the safety deadline. */
private val LegendDateTimeField = FC<LegendDateTimeFieldProps> { props ->
    DayjsRussianLocale
    val (fieldValue, setFieldValue) = useState<dynamic>(if (props.value.isNotBlank()) dayjs(props.value) else null)
    val (cancelValue, setCancelValue) = useState<dynamic>(if (props.value.isNotBlank()) dayjs(props.value) else null)
    val (pickerError, setPickerError) = useState(false)
    val (pickerOpen, setPickerOpen) = useState(false)
    useEffect(props.value) { setFieldValue(if (props.value.isNotBlank()) dayjs(props.value) else null) }
    LocalizationProviderModule.LocalizationProvider {
        dateAdapter = AdapterDayjsModule.AdapterDayjs
        adapterLocale = "ru"
        DateTimePickerModule.DateTimePicker {
            value = fieldValue
            open = pickerOpen
            format = "DD.MM.YYYY HH:mm"
            ampm = false
            closeOnSelect = false
            slotProps = js("({ actionBar: { actions: ['cancel', 'accept'] }, textField: { size: 'small', fullWidth: true } })")
            slotProps.textField.error = props.errorText != null || (pickerError && props.validationVisible)
            slotProps.textField.helperText = props.errorText ?: if (pickerError && props.validationVisible) Strings.legendFieldDateInvalid else props.helperText
            slotProps.textField.onBlur = { _: dynamic ->
                if (fieldValue != null && fieldValue.isValid()) props.onChange(fieldValue.format("YYYY-MM-DDTHH:mm").toString())
                props.onBlur()
            }
            slotProps.popper = js("({})")
            slotProps.popper.onKeyDown = { event: dynamic ->
                if (pickerOpen && event.key == "Escape") {
                    setPickerOpen(false)
                    setFieldValue(cancelValue)
                }
            }
            localeText = js("Object.assign({}, require('@mui/x-date-pickers/locales').ruRU.components.MuiLocalizationProvider.defaultProps.localeText, { cancelButtonLabel: 'Отмена', okButtonLabel: 'Применить' })")
            onOpen = { setCancelValue(fieldValue); setPickerOpen(true) }
            onChange = { selected, _ ->
                setFieldValue(selected)
            }
            onAccept = { selected, _ ->
                setFieldValue(selected)
                if (selected != null && selected.isValid()) props.onChange(selected.format("YYYY-MM-DDTHH:mm").toString())
            }
            onClose = { reason ->
                setPickerOpen(false)
                if (reason == "cancel" || reason == "escapeKeyDown") setFieldValue(cancelValue)
            }
            onError = { error, _ -> setPickerError(error != null) }
        }
    }
}

private fun String.toCalendarDate(): String = when {
    length == 8 && all(Char::isDigit) -> "${substring(4, 8)}-${substring(2, 4)}-${substring(0, 2)}"
    length == 10 && getOrNull(4) == '-' -> this
    length == 10 && getOrNull(2) == '.' -> "${substring(6, 10)}-${substring(3, 5)}-${substring(0, 2)}"
    else -> ""
}

private fun String.toRawDateDigits(): String = when {
    length == 10 && getOrNull(4) == '-' -> "${substring(8, 10)}.${substring(5, 7)}.${substring(0, 4)}"
    length == 10 && getOrNull(2) == '.' -> this
    length == 8 && all(Char::isDigit) -> formatDateDigits(this)
    else -> filter(Char::isDigit).take(8)
}

private fun String.toDateInputDigits(): String = toRawDateDigits()

private fun formatDateDigits(digits: String): String = when {
    digits.length > 4 -> "${digits.substring(0, 2)}.${digits.substring(2, 4)}.${digits.substring(4)}"
    digits.length > 2 -> "${digits.substring(0, 2)}.${digits.substring(2)}"
    else -> digits
}

private fun formatClockInput(input: String, caret: Int): String {
    val split = input.indexOf(':')
    val hourPart = (if (split >= 0) input.substring(0, split) else input).filter(Char::isDigit)
    val minutePart = (if (split >= 0) input.substring(split + 1) else "").filter(Char::isDigit)
    val maxHours = 2
    // When a digit is inserted at the beginning of an existing two-digit segment,
    // keep that digit as the new first value instead of shifting old digits left.
    val hour = if (hourPart.length > maxHours) hourPart.getOrNull((caret - 1).coerceIn(0, hourPart.lastIndex)).toString() else hourPart.take(maxHours)
    val minute = if (minutePart.length > 2) minutePart.getOrNull((caret - split - 2).coerceIn(0, minutePart.lastIndex)).toString() else minutePart
    if (split < 0) {
        val digits = input.filter(Char::isDigit).take(maxHours + 2)
        return when {
            digits.length < 2 -> digits
            digits.length == 2 -> "$digits:"
            else -> "${digits.dropLast(2)}:${digits.takeLast(2)}"
        }
    }
    return "$hour:$minute"
}

private fun String.isValidLegendDate(): Boolean = try {
    val date = toCalendarDate()
    if (date.isBlank()) false else LocalDate.parse(date).let { it.year in 1..9999 }
} catch (_: Throwable) { false }

private fun String.isValidLegendClock(): Boolean = matches(Regex("^(?:[01]\\d|2[0-3]):[0-5]\\d$"))

private fun String.isValidLegendDuration(): Boolean = matches(Regex("^\\d{1,6}:[0-5]\\d$"))

private fun String.toUiDurationMinutes(): Int? = try {
    val parts = split(':')
    if (parts.size != 2 || parts[1].length != 2) null else {
        val hours = parts[0].toInt()
        val minutes = parts[1].toInt()
        if (hours < 0 || minutes !in 0..59) null else hours * 60 + minutes
    }
} catch (_: Throwable) { null }

private fun String.isValidLegendDateTime(): Boolean = try {
    val parts = split('T', limit = 2)
    parts.size == 2 && parts[0].isValidLegendDate() && parts[1].isValidLegendClock()
} catch (_: Throwable) { false }

private fun String.isValidLegendUrl(): Boolean = matches(Regex("^https?://[^\\s/]+(?:/[^\\s]*)?$", RegexOption.IGNORE_CASE))

private external interface CheckpointsEditorProps : Props {
    var items: List<org.gmautostop.hitchlogmp.domain.model.race.Checkpoint>
    var store: LegendStore
    var busy: Boolean
    var desktop: Boolean
}

private val CheckpointsEditor = FC<CheckpointsEditorProps> { props ->
    val draft = props.store.state.value.draft
    Box {
        sx { padding = if (props.desktop) "16px 20px 20px".unsafeCast<web.cssom.Padding>() else 16.px; display = Display.flex; flexDirection = FlexDirection.column; gap = 12.px }
        if (props.desktop) CheckpointEditorHeaders()
        props.items.filter { it.code != FINISH_CODE && it.id !in draft?.deletedCheckpointIds.orEmpty() }.forEach { cp -> CheckpointEditorRow {
            checkpoint = props.store.checkpointDraft(cp)
            draftKey = cp.id
            key = Key(cp.id)
            store = props.store
            busy = props.busy
            desktop = props.desktop
        } }
        draft?.checkpointDrafts?.filterKeys { it.startsWith("new-") }?.forEach { (key, cp) -> CheckpointEditorRow {
            checkpoint = cp
            draftKey = key
            this.key = Key(key)
            store = props.store
            busy = props.busy
            desktop = props.desktop
        } }
        Box {
            Button {
                variant = ButtonVariant.outlined
                disabled = props.busy
                onClick = { props.store.setAddingCheckpoint(true); props.store.markDirty(LegendSection.CHECKPOINTS) }
                +Strings.legendCheckpointAdd
            }
        }
        Box {
            sx { display = Display.flex; gap = 8.px; justifyContent = JustifyContent.flexEnd }
            Button { disabled = props.busy; onClick = { props.store.resetDraft(LegendSection.CHECKPOINTS) }; +Strings.cancel }
            Button { variant = ButtonVariant.contained; disabled = props.busy; onClick = { props.store.saveCheckpoints() }; +Strings.save }
        }
    }
}

private val CheckpointEditorHeaders = FC<Props> {
    Box { sx { display = Display.grid; gridTemplateColumns = "72px minmax(0, 1fr) 185px 44px".unsafeCast<web.cssom.GridTemplateColumns>(); gap = 12.px; fontSize = 12.px; color = rgb(0, 0, 0, 0.6) }
        Typography { +Strings.checkpointCode }
        Typography { +Strings.checkpointDescription }
        Typography { +Strings.legendCheckpointCoordinates }
        Box {}
    }
}

private external interface CheckpointEditorRowProps : Props {
    var checkpoint: Checkpoint
    var draftKey: String
    var store: LegendStore
    var busy: Boolean
    var desktop: Boolean
}

private val CheckpointEditorRow = FC<CheckpointEditorRowProps> { props ->
    val code = props.checkpoint.code
    val description = props.checkpoint.description
    val coordinates = props.checkpoint.coordinates
    val draftKey = props.draftKey
    Box {
        sx { display = if (props.desktop) Display.grid else Display.flex; flexDirection = if (props.desktop) FlexDirection.row else FlexDirection.column; gridTemplateColumns = if (props.desktop) "72px minmax(0, 1fr) 185px 44px".unsafeCast<web.cssom.GridTemplateColumns>() else "none".unsafeCast<web.cssom.GridTemplateColumns>(); gap = 12.px; alignItems = AlignItems.start; paddingBottom = 8.px }
            Box { sx { display = Display.flex; flexDirection = FlexDirection.column; gap = 4.px; alignItems = AlignItems.stretch }
                TextField {
                    value = code
                    onTextChange { props.store.editCheckpointDraft(draftKey, props.checkpoint.copy(code = it)); props.store.markDirty(LegendSection.CHECKPOINTS) }
                    size = Size.small
                    sx { width = if (props.desktop) 72.px else 100.pct; textAlign = "center".unsafeCast<web.cssom.TextAlign>(); fontWeight = integer(700) }
                }
            }
            Box {
                sx { display = Display.flex; flexDirection = FlexDirection.column; gap = 4.px; minWidth = 0.px }
                TextField {
                    value = description
                    onTextChange { props.store.editCheckpointDraft(draftKey, props.checkpoint.copy(description = it)); props.store.markDirty(LegendSection.CHECKPOINTS) }
                    size = Size.small
                    multiline = true
                    minRows = 2
                    fullWidth = true
                }
            }
            TextField {
                val coordinateErrorVisible = "checkpointCoordinates:$draftKey" in props.store.state.value.touchedFields || props.store.state.value.validationField == "checkpointCoordinates:$draftKey"
                val coordinateInvalid = coordinates.isNotBlank() && parseCoordinates(coordinates) == null
                value = coordinates
                onTextChange { props.store.editCheckpointDraft(draftKey, props.checkpoint.copy(coordinates = it)); props.store.markDirty(LegendSection.CHECKPOINTS) }
                size = Size.small
                placeholder = Strings.legendCoordinateHint
                error = coordinateErrorVisible && coordinateInvalid
                helperText = ReactNode(if (coordinateErrorVisible && coordinateInvalid) Strings.legendFieldCoordinatesInvalid else " ")
                asDynamic().onBlur = { _: dynamic -> props.store.touchField("checkpointCoordinates:$draftKey") }
                sx { width = if (props.desktop) 185.px else 100.pct; fontFamily = "monospace".unsafeCast<web.cssom.FontFamily>(); fontSize = 13.px }
            }
            IconButton {
                ariaLabel = Strings.remove
                disabled = props.busy
                onClick = { props.store.removeCheckpointDraft(props.checkpoint, draftKey); props.store.markDirty(LegendSection.CHECKPOINTS) }
                LegendDeleteIcon { size = 20.0 }
            }
    }
}

private external interface ClosuresEditorProps : Props {
    var closures: MutableList<String>
    var onClosuresChange: (MutableList<String>) -> Unit
    var closuresNote: String
    var onClosuresNoteChange: (String) -> Unit
    var fullWidth: Boolean
}

private val ClosuresEditor = FC<ClosuresEditorProps> { props ->
    Box {
        sx { display = Display.flex; flexDirection = FlexDirection.column; gap = 8.px }
        props.closures.forEachIndexed { index, closure ->
            Box {
                sx { display = Display.flex; gap = 8.px; alignItems = AlignItems.center }
                TextField {
                    value = closure
                    onTextChange { newVal ->
                        val newList = props.closures.toMutableList()
                        newList[index] = newVal
                        props.onClosuresChange(newList)
                    }
                    size = Size.small
                    fullWidth = true
                    sx { flexGrow = number(1.0) }
                }
                IconButton {
                    ariaLabel = Strings.remove
                    onClick = {
                        val newList = props.closures.toMutableList()
                        newList.removeAt(index)
                        props.onClosuresChange(newList)
                    }
                    LegendDeleteIcon { size = 20.0 }
                }
            }
        }
        Button {
            variant = ButtonVariant.outlined
            size = Size.small
            startIcon = PlusIcon.create()
            onClick = {
                val newList = props.closures.toMutableList()
                newList.add("")
                props.onClosuresChange(newList)
            }
            sx { alignSelf = web.cssom.AlignSelf.flexStart }
            +Strings.legendClosure
        }
        TextField {
            label = ReactNode(Strings.legendClosuresNote)
            value = props.closuresNote
            onTextChange { props.onClosuresNoteChange(it) }
            fullWidth = props.fullWidth
            size = Size.small
            sx { if (!props.fullWidth) maxWidth = 400.px }
        }
    }
}

private external interface DurationFieldProps : Props {
    var label: String
    var value: String
    var onChange: (String) -> Unit
    var onBlur: () -> Unit
    var touched: Boolean
    var invalid: Boolean
}

private val DurationField = FC<DurationFieldProps> { props ->
    LegendEditField {
        label = props.label
        value = props.value
        onChange = props.onChange
        onBlur = props.onBlur
        fullWidth = true
        inputType = "duration-clock"
        placeholder = Strings.legendRestTimePlaceholder
        helperText = Strings.legendDurationHelper
        errorText = if (props.invalid || (props.touched && props.value.isNotBlank() &&
                !props.value.isValidLegendDuration())) Strings.legendFieldClockInvalid else null
    }
}

private external interface RestEditorProps : Props {
    var restTimeText: String
    var onRestTimeTextChange: (String) -> Unit
    var restPartsText: String
    var onRestPartsTextChange: (String) -> Unit
    var controlTimeHoursText: String
    var onControlTimeHoursTextChange: (String) -> Unit
    var safetyDeadlineText: String
    var onSafetyDeadlineTextChange: (String) -> Unit
    var fullWidth: Boolean
    var pairRace: Boolean
    var controlEndPreview: String?
    var validationField: String
    var validationMessage: String
    var safetyDeadlineConflict: Boolean
    var calendarDateValue: String
    var calendarDateDraft: String
    var calendarOpen: Boolean
    var onCalendarOpen: (String) -> Unit
    var onCalendarClose: () -> Unit
    var onCalendarDateDraftChange: (String) -> Unit
    var onCalendarDateChange: (String) -> Unit
    var touchedFields: Set<String>
    var touchField: (String) -> Unit
}

private val RestEditor = FC<RestEditorProps> { props ->
    Box {
        sx { display = Display.grid; gridTemplateColumns = if (props.fullWidth) "repeat(3, minmax(0, 1fr))".unsafeCast<web.cssom.GridTemplateColumns>() else "1fr".unsafeCast<web.cssom.GridTemplateColumns>(); gap = 16.px }
        DurationField {
            label = Strings.legendRestMinutes
            value = props.restTimeText
            onChange = props.onRestTimeTextChange
            onBlur = { props.touchField("restTime") }
            touched = "restTime" in props.touchedFields
            invalid = props.validationField == "restTime"
        }
        LegendEditField {
            label = Strings.legendRestParts
            value = props.restPartsText
            onChange = { props.onRestPartsTextChange(it.filter(Char::isDigit)) }
            fullWidth = true
            disabled = props.restTimeText.toUiDurationMinutes() == 0
            helperText = " "
            onBlur = { props.touchField("restParts") }
            errorText = if (props.restTimeText.toUiDurationMinutes() != 0 && ("restParts" in props.touchedFields || props.validationField == "restParts")) {
                when {
                    props.restTimeText.toUiDurationMinutes()?.let { it > 0 } == true && props.restPartsText.toIntOrNull()?.let { it > 0 } != true -> Strings.legendFieldPartsInvalid
                    props.restPartsText.isNotBlank() && props.restPartsText.toIntOrNull()?.let { it > 0 } != true -> Strings.legendFieldPartsInvalid
                    props.validationField == "restParts" -> Strings.legendFieldPartsInvalid
                    else -> null
                }
            } else null
        }
        Box {
            sx { minWidth = 0.px }
            DurationField {
                label = if (props.pairRace) Strings.legendControlTimePair else Strings.legendControlTime
                value = props.controlTimeHoursText
                onChange = props.onControlTimeHoursTextChange
                onBlur = { props.touchField("controlTime") }
                touched = "controlTime" in props.touchedFields
                invalid = props.validationField == "controlTime"
            }
            if (props.pairRace) Typography {
                sx {
                    minHeight = 36.px
                    lineHeight = 18.px
                    fontSize = 12.px
                    color = rgb(0, 0, 0, 0.6)
                }
                +(props.controlEndPreview?.let { "${Strings.legendControlEndPreview}: $it" } ?: " ")
            }
        }
        // Safety deadline stays together on the second desktop row.
        Box {
            sx { display = Display.flex; gridColumn = if (props.fullWidth) "1 / -1".unsafeCast<web.cssom.GridColumn>() else "auto".unsafeCast<web.cssom.GridColumn>(); gap = 16.px }
            Box {
                sx { width = if (props.fullWidth) "calc(66.666% - 11px)".unsafeCast<web.cssom.Width>() else 100.pct }
                LegendDateTimeField {
                    label = Strings.legendSafetyDeadline
                    value = props.safetyDeadlineText
                    onChange = props.onSafetyDeadlineTextChange
                    helperText = Strings.legendSafetyDeadlineHelper
                    onBlur = { props.touchField("safetyDeadline") }
                    validationVisible = "safetyDeadline" in props.touchedFields || props.validationField == "safetyDeadline"
                    errorText = if ("safetyDeadline" in props.touchedFields || props.validationField == "safetyDeadline") {
                        props.safetyDeadlineText.takeIf { it.isNotBlank() && !it.isValidLegendDateTime() }?.let { Strings.legendFieldSafetyInvalid }
                            ?: props.validationMessage.takeIf { props.validationField == "safetyDeadline" }?.let { Strings.legendFieldSafetyInvalid }
                    } else null
                }
            }
        }
        if (props.safetyDeadlineConflict) Alert {
            severity = "warning".unsafeCast<mui.system.Union>()
            +Strings.legendSafetyBeforeStart
        }
    }
}

// ----- Dialogs -----

private external interface LegendDialogsProps : Props {
    var store: LegendStore
    var state: LegendState
    var desktop: Boolean
}

private val LegendDialogs = FC<LegendDialogsProps> { props ->
    val store = props.store
    val state = props.state

    // Unsaved changes dialog
    (state.dialog as? LegendDialog.UnsavedBlock)?.let {
        Dialog {
            open = true
            onClose = { _, _ -> store.stayOnSection() }
            maxWidth = "md"
            fullWidth = true
            DialogTitle { +Strings.unsavedChangesTitle }
            DialogContent {
                Box { sx { paddingTop = 16.px; paddingBottom = 16.px } }
                val from = store.pendingFromSection?.let { LegendSection.displayName(it) } ?: ""
                val to = store.pendingToSection?.let { LegendSection.displayName(it) } ?: ""
                Typography { +Strings.unsavedChangesText(from, to) }
            }
            DialogActions {
                Button { onClick = { store.stayOnSection() }; +Strings.stay }
                Button { onClick = { store.discardSection(store.pendingFromSection ?: "") }; +Strings.discard }
                Button {
                    variant = ButtonVariant.contained
                    onClick = { store.saveSection(store.pendingFromSection ?: "") }
                    +Strings.save
                }
            }
        }
    }

    (state.dialog as? LegendDialog.ConfirmChanges)?.let { dialog ->
        Dialog {
            open = true
            onClose = { _, _ -> store.cancelLegendChanges() }
            maxWidth = "md"
            fullWidth = true
            DialogTitle { +Strings.legendConfirmChangesTitle }
            DialogContent {
                Typography { +Strings.legendConfirmChangesWarning }
                Box {
                    sx { marginTop = 16.px }
                    dialog.participants.forEach { crew ->
                        val names = crew.members.map { it.name.trim() }.filter { it.isNotEmpty() }.joinToString(", ")
                        val number = crew.raceNumber?.let { "№ $it" }
                        Typography {
                            key = Key(crew.id)
                            +listOfNotNull(number, names.takeIf { it.isNotEmpty() }).joinToString(" — ")
                        }
                    }
                }
            }
            DialogActions {
                Button { onClick = { store.cancelLegendChanges() }; +Strings.legendCancelChanges }
                Button {
                    variant = ButtonVariant.contained
                    onClick = { store.confirmLegendChanges() }
                    +Strings.legendConfirmChanges
                }
            }
        }
    }

    // Legend text dialog
    (state.dialog as? LegendDialog.LegendText)?.let { dialog ->
        Dialog {
            open = true
            onClose = { _, _ -> store.closeDialog() }
            maxWidth = "lg"
            fullWidth = true
            DialogTitle { +Strings.legendTextDialogTitle }
            DialogContent {
                Box {
                    sx {
                        border = Border(1.px, LineStyle.solid, rgb(0, 0, 0, 0.23))
                        borderRadius = 4.px
                        padding = 14.px
                        fontSize = 15.px
                        lineHeight = number(1.5)
                        maxHeight = 720.px
                    }
                    style = js("({ whiteSpace: 'pre-wrap', overflow: 'auto' })").unsafeCast<react.CSSProperties>()
                    +dialog.text
                }
            }
            DialogActions {
                Button { onClick = { store.closeDialog() }; +Strings.dialogClose }
                Button {
                    variant = ButtonVariant.contained
                    startIcon = CopyIcon.create()
                    onClick = {
                        // Copy to clipboard
                        val clipboard = asDynamic().navigator.clipboard
                        clipboard.writeText(dialog.text)
                        store.closeDialog()
                    }
                    +Strings.copy
                }
            }
        }
    }
}
