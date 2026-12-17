package org.gmautostop.hitchlogmp.console.ui.chronicles

import org.gmautostop.hitchlogmp.console.routing.ConsoleRoute
import org.gmautostop.hitchlogmp.console.routing.Router
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import mui.material.Box
import mui.material.Button
import mui.material.IconButton
import mui.material.IconButtonColor
import mui.material.PaperVariant
import mui.material.Paper
import mui.material.Switch
import mui.material.Typography
import mui.material.styles.TypographyVariant
import mui.system.sx
import org.gmautostop.hitchlogmp.console.Strings
import org.gmautostop.hitchlogmp.console.chronicles.raceCaption
import org.gmautostop.hitchlogmp.console.chronicles.ChronicleContent
import org.gmautostop.hitchlogmp.console.chronicles.ChronicleError
import org.gmautostop.hitchlogmp.console.chronicles.ChronicleEdit
import org.gmautostop.hitchlogmp.console.chronicles.ChronicleRecord
import org.gmautostop.hitchlogmp.console.chronicles.ChronicleState
import org.gmautostop.hitchlogmp.console.chronicles.ChronicleStore
import org.gmautostop.hitchlogmp.console.chronicles.ChroniclePublicationStore
import org.gmautostop.hitchlogmp.console.chronicles.ChronicleView
import org.gmautostop.hitchlogmp.console.chronicles.ChronicleViewMode
import org.gmautostop.hitchlogmp.console.di.inject
import org.gmautostop.hitchlogmp.console.ui.ConsoleLayout
import org.gmautostop.hitchlogmp.console.ui.ConsoleScreenProps
import org.gmautostop.hitchlogmp.console.ui.ContentLoader
import org.gmautostop.hitchlogmp.console.ui.useIsDesktop
import org.gmautostop.hitchlogmp.console.ui.useStateFlow
import org.gmautostop.hitchlogmp.console.ui.RaceNavigation
import org.gmautostop.hitchlogmp.console.ui.BackIcon
import org.gmautostop.hitchlogmp.console.ui.NextIcon
import org.gmautostop.hitchlogmp.console.ui.PreviousIcon
import org.gmautostop.hitchlogmp.console.ui.access.RaceAccessNotice
import react.FC
import react.Props
import react.useEffect
import react.useMemo
import react.create
import react.dom.svg.ReactSVG.path
import react.dom.svg.ReactSVG.svg
import web.cssom.AlignItems
import web.cssom.Border
import web.cssom.Color
import web.cssom.Display
import web.cssom.FlexDirection
import web.cssom.FontWeight
import web.cssom.LineStyle
import web.cssom.integer
import web.cssom.px
import web.cssom.number
import web.cssom.pct
import web.cssom.rgb

external interface ChronicleScreenProps : ConsoleScreenProps { var raceId: String; var participantId: String }

val ChronicleScreen = FC<ChronicleScreenProps> { props ->
    val scope = useMemo(props.raceId, props.participantId) { MainScope() }
    val store = useMemo(scope) { ChronicleStore(props.raceId, props.participantId, props.userId, inject(), inject(), scope) }
    useEffect(scope) { try { kotlinx.coroutines.awaitCancellation() } finally { scope.cancel() } }
    val state = useStateFlow(store.state)
    val publications = useMemo(scope) { ChroniclePublicationStore(props.raceId, inject(), scope) }
    val publication = useStateFlow(publications.state)
    val hasChronicle = state.content is ChronicleContent.Loaded
    useEffect(publications, hasChronicle) { if (hasChronicle) publications.load() }
    val desktop = useIsDesktop()
    val router = inject<Router>()
    val crew = state.content as? ChronicleContent.Crew
    val pendingRace = props.managedRaces.firstOrNull {
        it.id == props.raceId && it.isArbiter(props.userId)
    }?.takeIf { state.content is ChronicleContent.Loading }
    val showChronicles = crew != null || pendingRace != null
    val denied = state.content is ChronicleContent.NoAccess ||
        (state.content as? ChronicleContent.Error)?.error == ChronicleError.PermissionDenied
    val raceHeader = when (val content = state.content) {
        is ChronicleContent.NoLog -> Triple(content.raceNumberLabel, content.raceName, content.raceCaption)
        is ChronicleContent.Loaded -> Triple(content.view.raceNumberLabel, content.view.raceName, content.view.raceCaption)
        is ChronicleContent.NoAccess -> Triple(content.raceNumberLabel, content.raceName, "")
        else -> Triple(pendingRace?.displayNumber, pendingRace?.name.orEmpty(), pendingRace?.let(::raceCaption).orEmpty())
    }
    val topBarTitle = when (val content = state.content) {
        is ChronicleContent.NoLog -> listOfNotNull(Strings.chronicleHeaderPrefix, content.raceNumber?.let { "№$it" }).joinToString(" ")
        is ChronicleContent.Loaded -> "${Strings.chronicleHeaderPrefix} №${content.view.raceNumber ?: "—"}"
        else -> if (denied) Strings.noAccessTitle else Strings.chroniclesTitle
    }
    fun openCrew(id: String) = router.navigate(ConsoleRoute.Chronicle(props.raceId, id))
    fun backToList() = router.navigate(ConsoleRoute.ChronicleList(props.raceId))

    ConsoleLayout {
        userLabel = props.userLabel
        onSignOut = props.onSignOut
        mobileTitle = topBarTitle
        mobileSubtitle = raceHeader.second.trim().takeIf(String::isNotBlank)
        navigation = RaceNavigation.create {
            currentRoute = ConsoleRoute.Chronicle(props.raceId, props.participantId)
            raceId = props.raceId
            number = raceHeader.first
            name = raceHeader.second
            caption = raceHeader.third
            this.showChronicles = showChronicles
            showPublicPage = when (val content = state.content) {
                is ChronicleContent.Loaded -> content.view.publicPage
                is ChronicleContent.NoLog -> content.publicPage
                is ChronicleContent.NoAccess -> content.publicPage
                else -> pendingRace?.publicPage == true
            }
        }
        navigationLabel = Strings.raceSectionsLabel
        mobileMenu = !showChronicles
        if (showChronicles) {
            mobileLeading = IconButton.create {
                color = IconButtonColor.inherit
                ariaLabel = Strings.backToChronicles
                onClick = { backToList() }
                sx { width = 48.px; height = 48.px; marginLeft = (-8).px }
                BackIcon { size = 22.0 }
            }
        }
        if (crew != null) {
            mobileTrailing = ChronicleCrewNavigation.create {
                previous = crew.previousCrewId
                next = crew.nextCrewId
                onSelect = ::openCrew
                inheritColor = true
            }
        }
        when (val content = state.content) {
            ChronicleContent.Loading -> ContentLoader()
            is ChronicleContent.NoAccess -> RaceAccessNotice()
            is ChronicleContent.Error -> if (denied) RaceAccessNotice() else TextCard { text = content.error.message() }
            is ChronicleContent.NoLog -> Box {
                sx { display = Display.flex; flexDirection = FlexDirection.column; gap = if (desktop) 16.px else 0.px; maxWidth = 1100.px }
                if (desktop) {
                    Box {
                        Button {
                            startIcon = PreviousIcon.create()
                            onClick = { backToList() }
                            +Strings.backToChronicles
                        }
                    }
                    DesktopCrewHeading { this.crew = content; onSelect = ::openCrew }
                } else {
                    Box {
                        sx {
                            marginTop = (-16).px
                            marginLeft = (-16).px
                            marginRight = (-16).px
                            padding = "12px 16px".unsafeCast<web.cssom.Padding>()
                            backgroundColor = Color("#fff")
                            borderBottom = Border(1.px, LineStyle.solid, rgb(0,0,0,.12))
                        }
                        CrewHeading { raceNumber = content.raceNumber; names = content.crewName; this.desktop = false }
                    }
                }
                Paper {
                    variant = PaperVariant.outlined
                    sx {
                        padding = "48px 24px".unsafeCast<web.cssom.Padding>()
                        textAlign = "center".unsafeCast<web.cssom.TextAlign>()
                        if (!desktop) {
                            backgroundColor = Color("transparent")
                            border = "none".unsafeCast<Border>()
                        }
                    }
                    Typography { sx { fontSize = (if (desktop) 18 else 17).px; fontWeight = integer(500) }; +Strings.noChronicleTitle }
                    Typography { sx { marginTop = 8.px; fontSize = 15.px; color = "text.secondary".unsafeCast<Color>() }; +Strings.noChronicleText }
                }
            }
            is ChronicleContent.Loaded -> Box { sx { display = Display.flex; flexDirection = FlexDirection.column; gap = if (desktop) 16.px else 10.px; maxWidth = 1100.px }
                if (desktop) Box {
                    Button {
                        startIcon = PreviousIcon.create()
                        onClick = { backToList() }
                        +Strings.backToChronicles
                    }
                }
                if (desktop) DesktopCrewHeading { this.crew = content; onSelect = ::openCrew }
                else CrewHeading { raceNumber = content.view.raceNumber; names = content.view.crewName; this.desktop = false }
                Paper { variant = "outlined".unsafeCast<mui.material.PaperVariant>(); sx { padding = 16.px; display = Display.flex; flexDirection = FlexDirection.row; gap = 20.px; flexWrap = "wrap".unsafeCast<web.cssom.FlexWrap>(); boxShadow = "none".unsafeCast<web.cssom.BoxShadow>() }
                    content.view.state?.let { status -> Typography { +status } }
                    Typography { +"${content.view.activeRecordCount} ${Strings.countWord(content.view.activeRecordCount, "запись", "записи", "записей")}" }
                    Typography { +"${content.view.editCount} ${Strings.countWord(content.view.editCount, "правка", "правки", "правок")}" }
                    Box {
                        Typography { +"${Strings.chronicleInfoLastSync} · ${content.view.lastSync}" }
                        Typography {
                            sx { fontSize = 13.px; color = "text.secondary".unsafeCast<Color>() }
                            +Strings.chronicleInfoLastSyncHelp
                        }
                    }
                    if (publication.publication?.publishedAt != null) Button {
                        variant = mui.material.ButtonVariant.outlined
                        sx { if (desktop) marginLeft = "auto".unsafeCast<web.cssom.MarginLeft>() }
                        disabled = publication.busy
                        onClick = { publications.openRepublish(props.participantId, content.view.raceNumber) }
                        +Strings.republish
                    }
                }
                ChroniclePublicationDialog { this.state = publication; this.store = publications; this.desktop = desktop }
                Paper { sx { overflow = "hidden".unsafeCast<web.cssom.Overflow>() }
                    Box { sx { display = Display.flex; alignItems = AlignItems.center; gap = 0.px; padding = 12.px; borderBottom = Border(1.px, LineStyle.solid, rgb(0,0,0,.12)); flexWrap = "wrap".unsafeCast<web.cssom.FlexWrap>() }
                        Button { onClick = { store.setViewMode(ChronicleViewMode.CHRONICLE) }; sx { backgroundColor = if (state.viewMode == ChronicleViewMode.CHRONICLE) Color("#E9EAF2") else Color("#FFFFFF"); color = Color("#253E8B"); fontWeight = integer(600); border = Border(1.px, LineStyle.solid, rgb(0,0,0,.14)); borderRadius = "4px 0 0 4px".unsafeCast<web.cssom.BorderRadius>(); whiteSpace = "nowrap".unsafeCast<web.cssom.WhiteSpace>() }; +Strings.viewChronicle }
                        Button { onClick = { store.setViewMode(ChronicleViewMode.EDITS) }; sx { backgroundColor = if (state.viewMode == ChronicleViewMode.EDITS) Color("#E9EAF2") else Color("#FFFFFF"); color = Color("#253E8B"); fontWeight = integer(600); border = Border(1.px, LineStyle.solid, rgb(0,0,0,.14)); borderRadius = "0 4px 4px 0".unsafeCast<web.cssom.BorderRadius>(); marginLeft = (-1).px; whiteSpace = "nowrap".unsafeCast<web.cssom.WhiteSpace>() }; +Strings.viewEditsByTime }
                        if (state.viewMode == ChronicleViewMode.CHRONICLE) {
                            Switch { checked = state.showEdits; onChange = { _, _ -> store.toggleShowEdits() } }
                            Typography { +Strings.showEdits }
                        } else {
                            Typography { sx { color = Color("#44464F"); fontSize = 13.px; marginLeft = 12.px; flexGrow = number(1.0) }; +content.view.editsSummary() }
                        }
                    }
                    if (state.viewMode == ChronicleViewMode.CHRONICLE) {
                        content.view.recordDays.forEach { day ->
                            val shown = day.records.filter { state.showEdits || !it.deleted }
                            if (shown.isNotEmpty()) DayTitle { text = day.date.toRussianLongDate() }
                            shown.forEach { record -> RecordRow { this.record = record; showEdits = state.showEdits } }
                        }
                    } else {
                        content.view.editDays.forEach { day ->
                            DayTitle { text = day.date.toRussianLongDate() }
                            EditTableHeader { this.desktop = desktop }
                            day.edits.forEach { edit -> EditTableRow { this.edit = edit; this.desktop = desktop } }
                        }
                    }
                }
            }
        }
    }
}

private external interface DesktopCrewHeadingProps : Props {
    var crew: ChronicleContent.Crew
    var onSelect: (String) -> Unit
}

private val DesktopCrewHeading = FC<DesktopCrewHeadingProps> { props ->
    Box {
        sx { display = Display.flex; alignItems = AlignItems.flexStart; gap = 16.px }
        when (val crew = props.crew) {
            is ChronicleContent.NoLog -> CrewHeading { raceNumber = crew.raceNumber; names = crew.crewName; desktop = true }
            is ChronicleContent.Loaded -> CrewHeading { raceNumber = crew.view.raceNumber; names = crew.view.crewName; desktop = true }
        }
        ChronicleCrewNavigation {
            previous = props.crew.previousCrewId
            next = props.crew.nextCrewId
            onSelect = props.onSelect
            inheritColor = false
        }
    }
}

private external interface CrewHeadingProps : Props {
    var raceNumber: Int?
    var names: String
    var desktop: Boolean
}

private val CrewHeading = FC<CrewHeadingProps> { props ->
    Box {
        component = react.dom.html.ReactHTML.h1
        sx {
            display = Display.flex
            alignItems = AlignItems.flexStart
            flexGrow = number(1.0)
            gap = 12.px
            margin = 0.px
        }
        props.raceNumber?.let { raceNumber ->
            Typography {
                sx {
                    color = Color("#1A3A8F")
                    fontWeight = integer(700)
                    fontSize = (if (props.desktop) 24 else 17).px
                }
                +"№$raceNumber"
            }
        }
        Typography {
            sx {
                fontSize = (if (props.desktop) 24 else 17).px
                fontWeight = integer(if (props.desktop) 400 else 500)
                whiteSpace = "pre-line".unsafeCast<web.cssom.WhiteSpace>()
                textAlign = "left".unsafeCast<web.cssom.TextAlign>()
            }
            +props.names
        }
    }
}

private external interface ChronicleCrewNavigationProps : Props {
    var previous: String?
    var next: String?
    var onSelect: (String) -> Unit
    var inheritColor: Boolean
}

private val ChronicleCrewNavigation = FC<ChronicleCrewNavigationProps> { props ->
    Box {
        sx { display = Display.flex; gap = 4.px }
        IconButton {
            if (props.inheritColor) color = IconButtonColor.inherit
            ariaLabel = Strings.previousCrew
            disabled = props.previous == null
            onClick = { props.previous?.let(props.onSelect) }
            if (props.inheritColor) sx { width = 48.px; height = 48.px }
            PreviousIcon { if (props.inheritColor) size = 22.0 }
        }
        IconButton {
            if (props.inheritColor) color = IconButtonColor.inherit
            ariaLabel = Strings.nextCrew
            disabled = props.next == null
            onClick = { props.next?.let(props.onSelect) }
            if (props.inheritColor) sx { width = 48.px; height = 48.px }
            NextIcon { if (props.inheritColor) size = 22.0 }
        }
    }
}

private val TextCard = FC<TextProps> { p -> Paper { sx { padding = 24.px }; Typography { +p.text } } }
private external interface TextProps : Props { var text: String }
private fun ChronicleError.message(): String = when (this) {
    ChronicleError.PermissionDenied -> Strings.chroniclesOnlyArbiters
    ChronicleError.NotAuthenticated -> Strings.notSignedIn
    is ChronicleError.Other -> Strings.chronicleLoadError
}
private val DayTitle = FC<TextProps> { p -> Typography { sx { padding = "6px 12px".unsafeCast<web.cssom.Padding>(); backgroundColor = Color("#E4E5F0"); fontSize = 12.px; fontWeight = integer(500) }; +p.text } }
private fun ChronicleView.editsSummary(): String {
    val updateCount = edits.count { it.change == org.gmautostop.hitchlogmp.domain.model.ChangeType.UPDATE }
    val deletedCount = edits.count { it.change == org.gmautostop.hitchlogmp.domain.model.ChangeType.DELETE }
    val lateCreateCount = edits.count { it.change == org.gmautostop.hitchlogmp.domain.model.ChangeType.CREATE && (it.lateByMinutes ?: 0) > 0 }
    return Strings.editsSummary
        .replaceFirst("%d", updateCount.toString())
        .replaceFirst("%d", deletedCount.toString())
        .replaceFirst("%d", lateCreateCount.toString())
}
private external interface EditTableLayoutProps : Props { var desktop: Boolean }
private val EditTableHeader = FC<EditTableLayoutProps> { p ->
    Box { sx { display = Display.grid; gridTemplateColumns = editGridColumns(p.desktop).unsafeCast<web.cssom.GridTemplateColumns>(); gap = if (p.desktop) 12.px else 8.px; padding = if (p.desktop) "8px 16px".unsafeCast<web.cssom.Padding>() else "7px 8px".unsafeCast<web.cssom.Padding>(); fontSize = if (p.desktop) 12.px else 10.px; fontWeight = integer(500); color = Color("#626574"); borderBottom = Border(1.px, LineStyle.solid, rgb(0,0,0,.08)); alignItems = AlignItems.center }
        Typography { variant = TypographyVariant.caption; sx { fontSize = if (p.desktop) 12.px else 10.px; whiteSpace = "nowrap".unsafeCast<web.cssom.WhiteSpace>() }; +Strings.editColumnTime }
        Typography { variant = TypographyVariant.caption; sx { fontSize = if (p.desktop) 12.px else 10.px }; +Strings.editColumnChange }
        Typography { variant = TypographyVariant.caption; sx { fontSize = if (p.desktop) 12.px else 10.px }; +Strings.editColumnRecord }
    }
}
private fun editGridColumns(desktop: Boolean) = if (desktop) "72px 120px minmax(0, 1fr)" else "58px 76px minmax(0, 1fr)"

private external interface EditTableRowProps : EditTableLayoutProps { var edit: ChronicleEdit }
private val EditTableRow = FC<EditTableRowProps> { p ->
    val edit = p.edit
    Box { sx { display = Display.grid; gridTemplateColumns = editGridColumns(p.desktop).unsafeCast<web.cssom.GridTemplateColumns>(); gap = if (p.desktop) 12.px else 8.px; padding = if (p.desktop) "12px 16px".unsafeCast<web.cssom.Padding>() else "10px 8px".unsafeCast<web.cssom.Padding>(); borderBottom = Border(1.px, LineStyle.solid, rgb(0,0,0,.08)); alignItems = AlignItems.start; minWidth = 0.px; width = 100.pct; boxSizing = "border-box".unsafeCast<web.cssom.BoxSizing>() }
        Typography { sx { fontSize = if (p.desktop) 14.px else 12.px; fontWeight = integer(700); fontVariantNumeric = "tabular-nums".unsafeCast<web.cssom.FontVariantNumeric>(); paddingTop = 3.px }; +edit.time }
        EditChangeChip { change = edit.change; desktop = p.desktop }
        Box { sx { display = Display.flex; flexDirection = FlexDirection.column; gap = 4.px; minWidth = 0.px }
            Box { sx { display = Display.flex; alignItems = AlignItems.center; gap = 6.px; minWidth = 0.px }
                TypeMark { type = edit.type; deleted = edit.change == org.gmautostop.hitchlogmp.domain.model.ChangeType.DELETE; small = true }
                Typography { sx { fontSize = 14.px; fontWeight = integer(600); minWidth = 0.px }; +edit.type.toLabel() }
                Typography { variant = TypographyVariant.caption; sx { color = Color("#686868"); whiteSpace = "nowrap".unsafeCast<web.cssom.WhiteSpace>() }; +"· ${edit.recordTime}" }
            }
            EditDetails { this.edit = edit }
            edit.lateByMinutes?.let { minutes ->
                val message = if (minutes > 0) Strings.lateRecordMinutes else Strings.earlyRecordMinutes
                Typography { variant = TypographyVariant.caption; sx { color = Color("#93000A"); lineHeight = number(1.2) }; +message.replace("%d", kotlin.math.abs(minutes).toString()) }
            }
        }
    }
}

private external interface EditChangeChipProps : Props { var change: org.gmautostop.hitchlogmp.domain.model.ChangeType; var desktop: Boolean }
private val EditChangeChip = FC<EditChangeChipProps> { p ->
    val deleted = p.change == org.gmautostop.hitchlogmp.domain.model.ChangeType.DELETE
    val created = p.change == org.gmautostop.hitchlogmp.domain.model.ChangeType.CREATE
    val label = when (p.change) { org.gmautostop.hitchlogmp.domain.model.ChangeType.CREATE -> Strings.recordCreated; org.gmautostop.hitchlogmp.domain.model.ChangeType.UPDATE -> Strings.recordUpdated; org.gmautostop.hitchlogmp.domain.model.ChangeType.DELETE -> Strings.recordDeleted }
    Box { sx { padding = if (p.desktop) "3px 7px".unsafeCast<web.cssom.Padding>() else "2px 3px".unsafeCast<web.cssom.Padding>(); backgroundColor = Color(when { deleted -> "#FFDAD6"; created -> "#D9E2FF"; else -> "#FFF0A0" }); color = Color(when { deleted -> "#410002"; created -> "#001258"; else -> "#1A1400" }); borderRadius = 12.px; display = Display.flex; alignItems = AlignItems.center; gap = if (p.desktop) 4.px else 3.px; minHeight = 22.px; width = "fit-content".unsafeCast<web.cssom.Width>(); maxWidth = 100.pct }
        svg { width = if (p.desktop) 14.0 else 12.0; height = if (p.desktop) 14.0 else 12.0; viewBox = "0 0 24 24"; fill = "currentColor"; path { this.d = when { deleted -> DELETE_ICON_PATH; created -> ADD_ICON_PATH; else -> EDIT_ICON_PATH } } }
        Typography { variant = TypographyVariant.caption; sx { fontSize = if (p.desktop) 12.px else 10.px; fontWeight = integer(600); lineHeight = number(1.2); whiteSpace = "nowrap".unsafeCast<web.cssom.WhiteSpace>() }; +label }
    }
}
private external interface EditValueDiffProps : Props { var label: String; var beforeValue: String?; var afterValue: String? }
private val EditValueDiff = FC<EditValueDiffProps> { p ->
    Box { sx { display = Display.flex; flexWrap = "wrap".unsafeCast<web.cssom.FlexWrap>(); alignItems = AlignItems.baseline; gap = 4.px; minWidth = 0.px }
        if (p.label.isNotEmpty()) Typography { variant = TypographyVariant.caption; sx { color = Color("#686868"); fontSize = 12.px }; +p.label }
        p.beforeValue?.let { before -> Typography { variant = TypographyVariant.caption; sx { color = Color("#686868"); fontSize = 12.px; textDecoration = "line-through".unsafeCast<web.cssom.TextDecoration>() }; +before } }
        if (p.beforeValue != null && p.afterValue != null) Typography { variant = TypographyVariant.caption; sx { color = Color("#303030"); fontSize = 12.px }; +"→" }
        p.afterValue?.let { after -> Typography { variant = TypographyVariant.caption; sx { color = Color("#303030"); fontSize = 12.px }; +after } }
    }
}

internal fun kotlinx.datetime.LocalDate.toRussianLongDate(): String {
    val days = listOf("понедельник", "вторник", "среда", "четверг", "пятница", "суббота", "воскресенье")
    val months = listOf("января", "февраля", "марта", "апреля", "мая", "июня", "июля", "августа", "сентября", "октября", "ноября", "декабря")
    return "${days[dayOfWeek.ordinal]}, $day ${months[monthNumber - 1]} $year"
}
internal external interface RecordProps : Props { var record: ChronicleRecord; var showEdits: Boolean }
internal val RecordRow = FC<RecordProps> { p ->
    val singleLine = p.record.text.isBlank() && (!p.showEdits || p.record.edits.isEmpty())
    val alignment = if (singleLine) AlignItems.center else AlignItems.flexStart
    Box { sx { padding = "8px 14px".unsafeCast<web.cssom.Padding>(); borderBottom = Border(1.px, LineStyle.solid, rgb(0,0,0,.08)); display = Display.flex; alignItems = alignment; gap = 12.px }
        Typography { sx { width = 48.px; flexShrink = number(0.0); fontSize = 14.px; paddingTop = if (singleLine) 0.px else 5.px }; +"${p.record.time.hour.toString().padStart(2,'0')}:${p.record.time.minute.toString().padStart(2,'0')}" }
        Box { sx { display = Display.flex; alignItems = alignment; gap = 10.px; minWidth = 0.px; flexGrow = number(1.0) }
            TypeMark { type = p.record.type; deleted = p.record.deleted; small = false }
            Box { sx { display = Display.flex; flexDirection = FlexDirection.column; minWidth = 0.px; flexGrow = number(1.0) }
                Typography { sx { fontWeight = integer(500); color = if (p.record.deleted) Color("#888888") else Color("#202124"); textDecoration = if (p.record.deleted) "line-through".unsafeCast<web.cssom.TextDecoration>() else "none".unsafeCast<web.cssom.TextDecoration>() }; +listOfNotNull(p.record.type.toLabel(), p.record.suffix).joinToString(" ") }
                if (p.record.text.isNotBlank()) Typography { sx { whiteSpace = web.cssom.WhiteSpace.preLine; overflowWrap = "anywhere".unsafeCast<web.cssom.OverflowWrap>(); color = if (p.record.deleted) Color("#888888") else "text.secondary".unsafeCast<Color>(); textDecoration = if (p.record.deleted) "line-through".unsafeCast<web.cssom.TextDecoration>() else "none".unsafeCast<web.cssom.TextDecoration>() }; +p.record.text }
                if (p.showEdits) p.record.edits.forEach { edit -> EditRow { this.edit = edit; compact = true } }
            }
        }
    }
}
private external interface EditProps : Props { var edit: ChronicleEdit; var compact: Boolean }
private val EditRow = FC<EditProps> { p ->
    Box { sx { marginTop = 6.px; display = Display.flex; alignItems = AlignItems.center; gap = 8.px; flexWrap = "wrap".unsafeCast<web.cssom.FlexWrap>(); minWidth = 0.px; width = 100.pct }
        val isDeleted = p.edit.change == org.gmautostop.hitchlogmp.domain.model.ChangeType.DELETE
        val isCreated = p.edit.change == org.gmautostop.hitchlogmp.domain.model.ChangeType.CREATE
        Box { sx { padding = "3px 8px".unsafeCast<web.cssom.Padding>(); backgroundColor = Color(when { isDeleted -> "#FCE8E6"; isCreated -> "#D9E2FF"; else -> "#FFF4CC" }); borderRadius = 7.px; color = Color(when { isDeleted -> "#A33A32"; isCreated -> "#1A3A8F"; else -> "#725700" }); display = Display.flex; alignItems = AlignItems.center; gap = 5.px; flexShrink = number(0.0) }
            svg { width = 16.0; height = 16.0; viewBox = "0 0 24 24"; fill = "currentColor"; path { this.d = when { isDeleted -> DELETE_ICON_PATH; isCreated -> ADD_ICON_PATH; else -> EDIT_ICON_PATH } } }
            Typography { variant = TypographyVariant.caption; sx { fontSize = 12.px; lineHeight = number(1.2); fontWeight = integer(700); whiteSpace = "nowrap".unsafeCast<web.cssom.WhiteSpace>() }
                val label = when (p.edit.change) { org.gmautostop.hitchlogmp.domain.model.ChangeType.CREATE -> Strings.recordCreated; org.gmautostop.hitchlogmp.domain.model.ChangeType.UPDATE -> Strings.recordUpdated; org.gmautostop.hitchlogmp.domain.model.ChangeType.DELETE -> Strings.recordDeleted }
                +"$label в ${p.edit.time}"
            }
        }
        if (!p.compact) Typography { variant = TypographyVariant.caption; sx { color = Color("#555555"); flexShrink = number(0.0) }; +"${p.edit.type.toLabel()} · ${p.edit.recordTime}" }
        EditDetails { edit = p.edit }
    }
}

private external interface EditDetailsProps : Props { var edit: ChronicleEdit }
private val EditDetails = FC<EditDetailsProps> { p ->
    val edit = p.edit
    Box {
        sx {
            display = Display.flex
            flexDirection = FlexDirection.column
            minWidth = 0.px
            gap = 4.px
            whiteSpace = web.cssom.WhiteSpace.preLine
            overflowWrap = "anywhere".unsafeCast<web.cssom.OverflowWrap>()
        }
        if (edit.beforeTime != null && edit.beforeTime != edit.afterTime) EditValueDiff {
            label = Strings.timeChangedLabel
            beforeValue = edit.beforeTime
            afterValue = edit.afterTime
        }
        edit.selectionChange?.let { diff ->
            EditValueDiff {
                label = "${edit.type.toLabel()}:"
                beforeValue = diff.before
                afterValue = diff.after
            }
        }
        if (edit.markChanges.isNotEmpty()) {
            Typography { variant = TypographyVariant.caption; +"${Strings.publicMarks}:" }
            edit.markChanges.forEach { diff ->
                EditValueDiff {
                    label = ""
                    beforeValue = diff.before
                    afterValue = diff.after
                }
            }
        }
        if (edit.beforeText != edit.afterText) EditValueDiff {
            label = Strings.textChangedLabel
            beforeValue = edit.beforeText
            afterValue = edit.afterText
        }
    }
}

private external interface TypeMarkProps : Props { var type: org.gmautostop.hitchlogmp.domain.model.HitchLogRecordType; var deleted: Boolean; var small: Boolean }
private val TypeMark = FC<TypeMarkProps> { p ->
    val type = p.type
    val typeName = type.name
    val (markColor, fg, end) = when (typeName) {
        "START", "CHECKPOINT", "FINISH" -> Triple("#1A3A8F", "#FFFFFF", false)
        "LIFT" -> Triple("#FFC400", "#1A1400", false)
        "GET_OFF" -> Triple("#FFC400", "#725700", true)
        "WALK" -> Triple("#E65100", "#FFFFFF", false)
        "WALK_END" -> Triple("#E65100", "#E65100", true)
        "REST_ON" -> Triple("#2E7D32", "#FFFFFF", false)
        "REST_OFF" -> Triple("#2E7D32", "#2E7D32", true)
        "OFFSIDE_ON" -> Triple("#AD1457", "#FFFFFF", false)
        "OFFSIDE_OFF" -> Triple("#AD1457", "#AD1457", true)
        "RETIRE" -> Triple("#6A1B9A", "#FFFFFF", false)
        "MEET" -> Triple("#212121", "#FFFFFF", false)
        else -> Triple("#E8E8E8", "#1A1B20", false)
    }
    Box { sx { width = if (p.small) 24.px else 36.px; height = if (p.small) 24.px else 36.px; flexShrink = number(0.0); borderRadius = 50.pct; backgroundColor = Color(if (p.deleted) "#E6E6E6" else if (end) "#FFFFFF" else markColor); border = if (end && !p.deleted) Border(2.px, LineStyle.solid, Color(markColor)) else Border(0.px, LineStyle.solid, Color(markColor)); color = Color(if (p.deleted) "#9B9B9B" else fg); display = Display.flex; alignItems = AlignItems.center; justifyContent = web.cssom.JustifyContent.center }
        svg { width = if (p.small) 15.0 else 20.0; height = if (p.small) 15.0 else 20.0; viewBox = "0 0 24 24"; fill = "currentColor"; path { this.d = RECORD_ICON_PATHS[typeName] ?: "" } }
    }
}

private const val EDIT_ICON_PATH = "M3 17.25V21h3.75L17.81 9.94l-3.75-3.75L3 17.25ZM20.71 7.04c.39-.39.39-1.02 0-1.41l-2.34-2.34c-.39-.39-1.02-.39-1.41 0l-1.83 1.83 3.75 3.75 1.83-1.83Z"
private const val DELETE_ICON_PATH = "M6 19c0 1.1.9 2 2 2h8c1.1 0 2-.9 2-2V7H6v12ZM19 4h-3.5l-1-1h-5l-1 1H5v2h14V4Z"
private const val ADD_ICON_PATH = "M19 13h-6v6h-2v-6H5v-2h6V5h2v6h6v2Z"
private val RECORD_ICON_PATHS = mapOf(
    "START" to "M9 1 h6 v2 h-6 Z M19.03 7.39 l1.42 -1.42 c -0.43 -0.51 -0.9 -0.99 -1.41 -1.41 l-1.42 1.42 C 16.07 4.74 14.12 4 12 4 c -4.97 0 -9 4.03 -9 9 c 0 4.97 4.02 9 9 9 s 9 -4.03 9 -9 C 21 10.88 20.26 8.93 19.03 7.39 Z M13 14 h-2 V8 h2 V14 Z",
    "LIFT" to "M18.92 6.01 C 18.72 5.42 18.16 5 17.5 5 h-11 c -0.66 0 -1.21 0.42 -1.42 1.01 L3 12 v8 c 0 0.55 0.45 1 1 1 h1 c 0.55 0 1 -0.45 1 -1 v-1 h12 v1 c 0 0.55 0.45 1 1 1 h1 c 0.55 0 1 -0.45 1 -1 v-8 l-2.08 -5.99 Z M6.5 16 c -0.83 0 -1.5 -0.67 -1.5 -1.5 S 5.67 13 6.5 13 s 1.5 0.67 1.5 1.5 S 7.33 16 6.5 16 Z M17.5 16 c -0.83 0 -1.5 -0.67 -1.5 -1.5 s 0.67 -1.5 1.5 -1.5 s 1.5 0.67 1.5 1.5 s -0.67 1.5 -1.5 1.5 Z M5 11 l1.5 -4.5 h11 L19 11 L5 11 Z",
    "GET_OFF" to "M17 7 l-1.41 1.41 L18.17 11 H8 v2 h10.17 l-2.58 2.58 L17 17 l5 -5 Z M4 5 h8 V3 H4 c -1.1 0 -2 0.9 -2 2 v14 c 0 1.1 0.9 2 2 2 h8 v-2 H4 V5 Z",
    "WALK" to "M13.5 5.5 c 1.1 0 2 -0.9 2 -2 s -0.9 -2 -2 -2 s -2 0.9 -2 2 s 0.9 2 2 2 Z M9.8 8.9 L7 23 h2.1 l1.8 -8 l2.1 2 v6 h2 v-7.5 l-2.1 -2 l0.6 -3 C 14.8 12 16.8 13 19 13 v-2 c -1.9 0 -3.5 -1 -4.3 -2.4 l-1 -1.6 c -0.4 -0.6 -1 -1 -1.7 -1 c -0.3 0 -0.5 0.1 -0.8 0.1 L6 8.3 V13 h2 V9.6 l1.8 -0.7",
    "WALK_END" to "M20.5 6 c -2.61 0.7 -5.67 1 -8.5 1 s -5.89 -0.3 -8.5 -1 L3 8 c 1.86 0.5 4 0.83 6 1 v13 h2 v-6 h2 v6 h2 V9 c 2 -0.17 4.14 -0.5 6 -1 l-0.5 -2 Z M12 6 c 1.1 0 2 -0.9 2 -2 s -0.9 -2 -2 -2 s -2 0.9 -2 2 s 0.9 2 2 2 Z",
    "CHECKPOINT" to "M12 2 C 8.13 2 5 5.13 5 9 c 0 5.25 7 13 7 13 s 7 -7.75 7 -13 c 0 -3.87 -3.13 -7 -7 -7 Z M12 11.5 c -1.38 0 -2.5 -1.12 -2.5 -2.5 s 1.12 -2.5 2.5 -2.5 s 2.5 1.12 2.5 2.5 s -1.12 2.5 -2.5 2.5 Z",
    "MEET" to "M16 11 c 1.66 0 2.99 -1.34 2.99 -3 S 17.66 5 16 5 c -1.66 0 -3 1.34 -3 3 s 1.34 3 3 3 Z M8 11 c 1.66 0 2.99 -1.34 2.99 -3 S 9.66 5 8 5 C 6.34 5 5 6.34 5 8 s 1.34 3 3 3 Z M8 13 c -2.33 0 -7 1.17 -7 3.5 L1 19 h14 v-2.5 c 0 -2.33 -4.67 -3.5 -7 -3.5 Z M16 13 c -0.29 0 -0.62 0.02 -0.97 0.05 c 1.16 0.84 1.97 1.97 1.97 3.45 L17 19 h6 v-2.5 c 0 -2.33 -4.67 -3.5 -7 -3.5 Z",
    "REST_ON" to "M7 13 c 1.66 0 3 -1.34 3 -3 S 8.66 7 7 7 s -3 1.34 -3 3 s 1.34 3 3 3 Z M19 7 h-8 v7 L3 14 L3 5 L1 5 v15 h2 v-3 h18 v3 h2 v-9 c 0 -2.21 -1.79 -4 -4 -4 Z",
    "REST_OFF" to "M12 7 c -2.76 0 -5 2.24 -5 5 s 2.24 5 5 5 s 5 -2.24 5 -5 S 14.76 7 12 7 L12 7 Z M2 13 l2 0 c 0.55 0 1 -0.45 1 -1 s -0.45 -1 -1 -1 l-2 0 c -0.55 0 -1 0.45 -1 1 S 1.45 13 2 13 Z M20 13 l2 0 c 0.55 0 1 -0.45 1 -1 s -0.45 -1 -1 -1 l-2 0 c -0.55 0 -1 0.45 -1 1 S 19.45 13 20 13 Z M11 2 v2 c 0 0.55 0.45 1 1 1 s 1 -0.45 1 -1 V2 c 0 -0.55 -0.45 -1 -1 -1 S 11 1.45 11 2 Z M11 20 v2 c 0 0.55 0.45 1 1 1 s 1 -0.45 1 -1 v-2 c 0 -0.55 -0.45 -1 -1 -1 C 11.45 19 11 19.45 11 20 Z M5.99 4.58 c -0.39 -0.39 -1.03 -0.39 -1.41 0 c -0.39 0.39 -0.39 1.03 0 1.41 l1.06 1.06 c 0.39 0.39 1.03 0.39 1.41 0 s 0.39 -1.03 0 -1.41 L5.99 4.58 Z M18.36 16.95 c -0.39 -0.39 -1.03 -0.39 -1.41 0 c -0.39 0.39 -0.39 1.03 0 1.41 l1.06 1.06 c 0.39 0.39 1.03 0.39 1.41 0 c 0.39 -0.39 0.39 -1.03 0 -1.41 L18.36 16.95 Z M19.42 5.99 c 0.39 -0.39 0.39 -1.03 0 -1.41 c -0.39 -0.39 -1.03 -0.39 -1.41 0 l-1.06 1.06 c -0.39 0.39 -0.39 1.03 0 1.41 s 1.03 0.39 1.41 0 L19.42 5.99 Z M7.05 18.36 c 0.39 -0.39 0.39 -1.03 0 -1.41 c -0.39 -0.39 -1.03 -0.39 -1.41 0 l-1.06 1.06 c -0.39 0.39 -0.39 1.03 0 1.41 s 1.03 0.39 1.41 0 L7.05 18.36 Z",
    "OFFSIDE_ON" to "M12 2 C 6.48 2 2 6.48 2 12 s 4.48 10 10 10 s 10 -4.48 10 -10 S 17.52 2 12 2 Z M11 16 H9 V8 h2 V16 Z M15 16 h-2 V8 h2 V16 Z",
    "OFFSIDE_OFF" to "M8 5 v14 l11 -7 Z",
    "FINISH" to "M11 6 H9 V4 h2 V6 Z M15 4 h-2 v2 h2 V4 Z M9 14 h2 v-2 H9 V14 Z M19 10 V8 h-2 v2 H19 Z M19 14 v-2 h-2 v2 H19 Z M13 14 h2 v-2 h-2 V14 Z M19 4 h-2 v2 h2 V4 Z M13 8 V6 h-2 v2 H13 Z M7 10 V8 h2 V6 H7 V4 H5 v16 h2 v-8 h2 v-2 H7 Z M15 12 h2 v-2 h-2 V12 Z M11 10 v2 h2 v-2 H11 Z M9 8 v2 h2 V8 H9 Z M13 10 h2 V8 h-2 V10 Z M15 6 v2 h2 V6 H15 Z",
    "RETIRE" to "M12 2 C 6.48 2 2 6.48 2 12 s 4.48 10 10 10 s 10 -4.48 10 -10 S 17.52 2 12 2 Z M4 12 c 0 -4.42 3.58 -8 8 -8 c 1.85 0 3.55 0.63 4.9 1.69 L5.69 16.9 C 4.63 15.55 4 13.85 4 12 Z M12 20 c -1.85 0 -3.55 -0.63 -4.9 -1.69 L18.31 7.1 C 19.37 8.45 20 10.15 20 12 c 0 4.42 -3.58 8 -8 8 Z",
    "FREE_TEXT" to "M19 3 H4.99 C 3.89 3 3 3.9 3 5 l0.01 14 c 0 1.1 0.89 2 1.99 2 h10 l6 -6 V5 C 21 3.9 20.1 3 19 3 Z M7 8 h10 v2 H7 V8 Z M12 14 H7 v-2 h5 V14 Z M14 19.5 V14 h5.5 L14 19.5 Z",
)

internal fun org.gmautostop.hitchlogmp.domain.model.HitchLogRecordType.toLabel(): String = when (this) {
    org.gmautostop.hitchlogmp.domain.model.HitchLogRecordType.START -> Strings.recordStart
    org.gmautostop.hitchlogmp.domain.model.HitchLogRecordType.LIFT -> Strings.recordLift
    org.gmautostop.hitchlogmp.domain.model.HitchLogRecordType.GET_OFF -> "Высадка"
    org.gmautostop.hitchlogmp.domain.model.HitchLogRecordType.WALK -> "ППХ"
    org.gmautostop.hitchlogmp.domain.model.HitchLogRecordType.WALK_END -> "Конец ППХ"
    org.gmautostop.hitchlogmp.domain.model.HitchLogRecordType.CHECKPOINT -> Strings.recordCheckpoint
    org.gmautostop.hitchlogmp.domain.model.HitchLogRecordType.MEET -> Strings.recordMeet
    org.gmautostop.hitchlogmp.domain.model.HitchLogRecordType.REST_ON -> "Rest on"
    org.gmautostop.hitchlogmp.domain.model.HitchLogRecordType.REST_OFF -> "Rest off"
    org.gmautostop.hitchlogmp.domain.model.HitchLogRecordType.OFFSIDE_ON -> "Вне игры"
    org.gmautostop.hitchlogmp.domain.model.HitchLogRecordType.OFFSIDE_OFF -> "Вне игры off"
    org.gmautostop.hitchlogmp.domain.model.HitchLogRecordType.FINISH -> Strings.recordFinish
    org.gmautostop.hitchlogmp.domain.model.HitchLogRecordType.RETIRE -> Strings.recordRetire
    org.gmautostop.hitchlogmp.domain.model.HitchLogRecordType.FREE_TEXT -> "Прочее"
}
