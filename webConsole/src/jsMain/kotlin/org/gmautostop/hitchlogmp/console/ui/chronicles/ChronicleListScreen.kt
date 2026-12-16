package org.gmautostop.hitchlogmp.console.ui.chronicles

import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import mui.material.Box
import mui.material.Button
import mui.material.CircularProgress
import mui.material.Paper
import mui.material.PaperVariant
import mui.material.Table
import mui.material.TableBody
import mui.material.TableCell
import mui.material.TableHead
import mui.material.TableRow
import mui.material.Typography
import mui.material.styles.TypographyVariant
import mui.system.sx
import org.gmautostop.hitchlogmp.console.Strings
import org.gmautostop.hitchlogmp.console.chronicles.raceCaption
import org.gmautostop.hitchlogmp.console.chronicles.ChronicleListItem
import org.gmautostop.hitchlogmp.console.chronicles.ChronicleListState
import org.gmautostop.hitchlogmp.console.chronicles.ChronicleListStore
import org.gmautostop.hitchlogmp.console.chronicles.ChroniclePublicationStore
import org.gmautostop.hitchlogmp.console.di.inject
import org.gmautostop.hitchlogmp.console.routing.ConsoleRoute
import org.gmautostop.hitchlogmp.console.ui.ConsoleLayout
import org.gmautostop.hitchlogmp.console.ui.ConsoleScreenProps
import org.gmautostop.hitchlogmp.console.ui.ContentLoader
import org.gmautostop.hitchlogmp.console.ui.useIsDesktop
import org.gmautostop.hitchlogmp.console.ui.useStateFlow
import org.gmautostop.hitchlogmp.console.ui.RaceNavigation
import org.gmautostop.hitchlogmp.console.ui.access.RaceAccessNotice
import react.FC
import react.Props
import react.create
import react.useEffect
import react.useMemo
import web.cssom.AlignItems
import web.cssom.Color
import web.cssom.Display
import web.cssom.FlexDirection
import web.cssom.integer
import web.cssom.px
import web.cssom.JustifyContent
import web.cssom.TextAlign
import web.cssom.WhiteSpace
import web.cssom.number
import web.cssom.pct

external interface ChronicleListScreenProps : ConsoleScreenProps { var raceId: String }

val ChronicleListScreen = FC<ChronicleListScreenProps> { props ->
    val scope = useMemo(props.raceId, props.userId) { MainScope() }
    val store = useMemo(scope) { ChronicleListStore(props.raceId, props.userId, inject(), inject(), scope, inject<org.gmautostop.hitchlogmp.console.routing.Router>()::navigate) }
    useEffect(scope) { try { kotlinx.coroutines.awaitCancellation() } finally { scope.cancel() } }
    val state = useStateFlow(store.state)
    val publications = useMemo(scope) { ChroniclePublicationStore(props.raceId, inject(), scope) }
    val publication = useStateFlow(publications.state)
    val timeZone = when (state) {
        is ChronicleListState.Loaded -> state.timeZone
        is ChronicleListState.Empty -> state.timeZone
        else -> null
    }
    useEffect(publications, timeZone) { if (timeZone != null) publications.load() }
    val desktop = useIsDesktop()
    val denied = state is ChronicleListState.NoAccess ||
        (state as? ChronicleListState.Error)?.error == org.gmautostop.hitchlogmp.console.chronicles.ChronicleListError.PermissionDenied
    val pendingRace = props.managedRaces.firstOrNull {
        it.id == props.raceId && it.isArbiter(props.userId)
    }?.takeIf { state is ChronicleListState.Loading }
    ConsoleLayout {
        userLabel = props.userLabel
        onSignOut = props.onSignOut
        mobileTitle = if (denied) Strings.noAccessTitle else Strings.chroniclesTitle
        val header = when (state) {
            is ChronicleListState.Loaded -> Triple(state.raceNumber, state.raceName, state.raceCaption)
            is ChronicleListState.Empty -> Triple(state.raceNumber, state.raceName, state.raceCaption)
            is ChronicleListState.NoAccess -> Triple(state.raceNumberLabel, state.raceName, "")
            ChronicleListState.Loading -> Triple(pendingRace?.displayNumber, pendingRace?.name.orEmpty(), pendingRace?.let(::raceCaption).orEmpty())
            is ChronicleListState.Error -> Triple(null, "", "")
        }
        mobileSubtitle = header.second.trim().takeIf(String::isNotBlank)
        navigation = RaceNavigation.create {
            currentRoute = ConsoleRoute.ChronicleList(props.raceId)
            raceId = props.raceId
            number = header.first
            name = header.second
            caption = header.third
            showChronicles = pendingRace != null || state is ChronicleListState.Loaded || state is ChronicleListState.Empty
            showPublicPage = when (state) {
                is ChronicleListState.Loaded -> state.publicPage
                is ChronicleListState.Empty -> state.publicPage
                is ChronicleListState.NoAccess -> state.publicPage
                else -> pendingRace?.publicPage == true
            }
        }
        navigationLabel = Strings.raceSectionsLabel
        mobileMenu = true
        if (desktop && !denied) Typography { variant = TypographyVariant.h5; sx { fontWeight = integer(400); marginBottom = 24.px }; +Strings.chroniclesTitle }
        if (timeZone != null) {
            ChroniclePublicationStatus {
                this.state = publication; this.store = publications; this.timeZone = timeZone; this.desktop = desktop
            }
            ChroniclePublicationDialog { this.state = publication; this.store = publications; this.desktop = desktop }
        }
        when (val value = state) {
            ChronicleListState.Loading -> ContentLoader()
            is ChronicleListState.Empty -> Empty()
            is ChronicleListState.NoAccess -> RaceAccessNotice()
            is ChronicleListState.Error -> if (denied) RaceAccessNotice() else Message { text = Strings.chronicleLoadError }
            is ChronicleListState.Loaded -> {
                if (desktop) DesktopRows { items = value.items; this.store = store }
                else MobileRows { items = value.items; this.store = store }
                Typography {
                    sx { marginTop = 8.px; fontSize = 13.px; color = "text.secondary".unsafeCast<Color>() }
                    +Strings.chronicleInfoLastSyncHelp
                }
            }
        }
    }
}

private val Empty = FC {
    Box { sx { padding = 48.px }; Typography { +Strings.noChroniclesInRace } }
}

private external interface MessageProps : Props { var text: String }
private val Message = FC<MessageProps> { p ->
    Paper { sx { padding = 24.px }; Typography { +p.text } }
}

private external interface RowsProps : Props { var items: List<ChronicleListItem>; var store: ChronicleListStore }
private val DesktopRows = FC<RowsProps> { p ->
    Table {
        TableHead { TableRow {
            listOf(
                Strings.columnNumber, Strings.columnCrew, Strings.columnChronicle, Strings.columnState,
                Strings.columnRecords, Strings.columnEdits, Strings.chronicleInfoLastSync,
            ).forEach { label -> TableCell { +label } }
        } }
        TableBody { p.items.forEach { item -> TableRow {
            onClick = { p.store.openChronicle(item.participantId) }
            hover = true
            asDynamic().role = "button"
            asDynamic().tabIndex = 0
            asDynamic().ariaLabel = "${Strings.openChronicleFor} ${item.crewNames.replace('\n', ' ')}"
            asDynamic().onKeyDown = { event: dynamic ->
                if (event.key == "Enter" || event.key == " ") {
                    event.preventDefault()
                    p.store.openChronicle(item.participantId)
                }
            }
            asDynamic().sx = js("({ cursor: 'pointer', '&:active': { backgroundColor: 'rgba(26,58,143,.14)' }, '&:focus-visible': { outline: '2px solid #1A3A8F', outlineOffset: '-2px' } })")
            TableCell { +(item.raceNumber?.toString() ?: "—") }
            TableCell {
                asDynamic().sx = js("({ whiteSpace: 'pre-line' })")
                +item.crewNames
            }
            TableCell { +item.chronicleType }
            TableCell { +item.state }
            TableCell { +item.recordCount }
            TableCell { +item.editCount }
            TableCell { +item.lastSync }
        } } }
    }
}

/** Mobile crew cards follow the number and details columns in the race chronicle list design. */
private val MobileRows = FC<RowsProps> { p ->
    Box {
        sx { display = Display.flex; flexDirection = FlexDirection.column; gap = 8.px }
        p.items.forEach { item ->
            Paper {
                key = react.Key(item.participantId)
                variant = PaperVariant.outlined
                Button {
                    onClick = { p.store.openChronicle(item.participantId) }
                    sx {
                        width = 100.pct
                        padding = "12px 16px".unsafeCast<web.cssom.Padding>()
                        gap = 12.px
                        alignItems = AlignItems.flexStart
                        justifyContent = JustifyContent.flexStart
                        textAlign = TextAlign.left
                        color = "text.primary".unsafeCast<Color>()
                    }
                    item.raceNumber?.let { number ->
                        Typography {
                            sx { minWidth = 40.px; fontSize = 17.px; fontWeight = integer(500) }
                            +"№$number"
                        }
                    }
                    Box {
                        sx { minWidth = 0.px; flexGrow = number(1.0) }
                        Typography {
                            sx { whiteSpace = WhiteSpace.preLine; fontSize = 16.px }
                            +item.crewNames
                        }
                        Typography {
                            sx { marginTop = 4.px; color = "text.secondary".unsafeCast<Color>(); fontSize = 13.px }
                            +(if (item.hasChronicle) "${item.chronicleType} · ${item.state}" else Strings.noChronicleTitle)
                        }
                        if (item.hasChronicle) Typography {
                            sx { color = "text.secondary".unsafeCast<Color>(); fontSize = 13.px }
                            +"${item.recordCount} ${Strings.columnRecords.lowercase()} · ${item.editCount} ${Strings.columnEdits.lowercase()}"
                        }
                        Typography {
                            sx { color = "text.secondary".unsafeCast<Color>(); fontSize = 13.px }
                            +"${Strings.chronicleInfoLastSync} · ${item.lastSync}"
                        }
                    }
                }
            }
        }
    }
}
