package org.gmautostop.hitchlogmp.console.ui.chronicles

import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import mui.material.Box
import mui.material.Button
import mui.material.CircularProgress
import mui.material.Paper
import mui.material.Table
import mui.material.TableBody
import mui.material.TableCell
import mui.material.TableHead
import mui.material.TableRow
import mui.material.Typography
import mui.material.styles.TypographyVariant
import mui.system.sx
import org.gmautostop.hitchlogmp.console.Strings
import org.gmautostop.hitchlogmp.console.chronicles.ChronicleListItem
import org.gmautostop.hitchlogmp.console.chronicles.ChronicleListState
import org.gmautostop.hitchlogmp.console.chronicles.ChronicleListStore
import org.gmautostop.hitchlogmp.console.di.inject
import org.gmautostop.hitchlogmp.console.routing.ConsoleRoute
import org.gmautostop.hitchlogmp.console.ui.ConsoleLayout
import org.gmautostop.hitchlogmp.console.ui.ConsoleScreenProps
import org.gmautostop.hitchlogmp.console.ui.ContentLoader
import org.gmautostop.hitchlogmp.console.ui.useIsDesktop
import org.gmautostop.hitchlogmp.console.ui.useStateFlow
import org.gmautostop.hitchlogmp.console.ui.RaceNavigation
import org.gmautostop.hitchlogmp.console.ui.access.NoAccessScreen
import react.FC
import react.Props
import react.create
import react.useEffect
import react.useMemo
import web.cssom.Color
import web.cssom.Display
import web.cssom.FlexDirection
import web.cssom.FontWeight
import web.cssom.integer
import web.cssom.px
import web.cssom.Width

external interface ChronicleListScreenProps : ConsoleScreenProps { var raceId: String }

val ChronicleListScreen = FC<ChronicleListScreenProps> { props ->
    val scope = useMemo(props.raceId, props.userId) { MainScope() }
    val store = useMemo(scope) { ChronicleListStore(props.raceId, props.userId, inject(), inject(), scope, inject<org.gmautostop.hitchlogmp.console.routing.Router>()::navigate) }
    useEffect(scope) { try { kotlinx.coroutines.awaitCancellation() } finally { scope.cancel() } }
    val state = useStateFlow(store.state)
    val desktop = useIsDesktop()
    if (state == ChronicleListState.NoAccess) {
        NoAccessScreen { userLabel = props.userLabel; onSignOut = props.onSignOut; error = null; message = Strings.chroniclesOnlyArbiters }
    } else ConsoleLayout {
        userLabel = props.userLabel
        onSignOut = props.onSignOut
        mobileTitle = Strings.chroniclesTitle
        mobileSubtitle = when (state) { is ChronicleListState.Loaded -> state.raceCaption; is ChronicleListState.Empty -> state.raceCaption; else -> null }
        navigation = when (state) {
            is ChronicleListState.Loaded -> RaceNavigation.create { participantsSelected = false; chroniclesSelected = true; raceId = props.raceId; number = state.raceNumber; name = state.raceName; caption = state.raceCaption }
            is ChronicleListState.Empty -> RaceNavigation.create { participantsSelected = false; chroniclesSelected = true; raceId = props.raceId; number = state.raceNumber; name = state.raceName; caption = state.raceCaption }
            else -> null
        }
        navigationLabel = Strings.raceSectionsLabel
        mobileMenu = true
        if (desktop) Typography { variant = TypographyVariant.h5; sx { fontWeight = integer(400); marginBottom = 24.px }; +Strings.chroniclesTitle }
        when (val value = state) {
            ChronicleListState.Loading -> ContentLoader()
            is ChronicleListState.Empty -> Empty()
            ChronicleListState.NoAccess -> Unit
            is ChronicleListState.Error -> Message { text = if (value.error == org.gmautostop.hitchlogmp.console.chronicles.ChronicleListError.PermissionDenied) Strings.chroniclesOnlyArbiters else Strings.chronicleLoadError }
            is ChronicleListState.Loaded -> if (desktop) DesktopRows { items = value.items; this.store = store } else MobileRows { items = value.items; this.store = store }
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
            listOf(Strings.columnNumber, Strings.columnCrew, Strings.columnChronicle, Strings.columnState, Strings.columnRecords, Strings.columnEdits).forEach { label -> TableCell { +label } }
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
            TableCell { +item.crewNames }
            TableCell { +item.chronicleType }
            TableCell { +item.state }
            TableCell { +item.recordCount }
            TableCell { +item.editCount }
        } } }
    }
}

private val MobileRows = FC<RowsProps> { p ->
    Box { sx { display = Display.flex; flexDirection = FlexDirection.column; gap = 8.px }
        p.items.forEach { item -> Paper {
            Button { onClick = { p.store.openChronicle(item.participantId) }; sx { justifyContent = "flex-start".unsafeCast<web.cssom.JustifyContent>(); width = "100%".unsafeCast<Width>(); padding = 16.px }
                Box { sx { display = Display.flex; flexDirection = FlexDirection.column; alignItems = web.cssom.AlignItems.flexStart }
                        Typography { sx { color = Color("#1A3A8F"); fontWeight = integer(500) }; +"№${item.raceNumber ?: "—"} · ${item.chronicleType}" }
                    Typography { sx { whiteSpace = "pre-line".unsafeCast<web.cssom.WhiteSpace>() }; +item.crewNames }
                    Typography { sx { color = "text.secondary".unsafeCast<Color>() }; +"${item.state} · ${item.recordCount} ${Strings.columnRecords.lowercase()} · ${item.editCount} ${Strings.columnEdits.lowercase()}" }
                }
            }
        } }
    }
}
