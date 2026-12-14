package org.gmautostop.hitchlogmp.console.ui

import mui.material.Box
import mui.material.Divider
import mui.material.ListItemButton
import mui.material.ListItemIcon
import mui.material.ListItemText
import mui.material.Typography
import mui.system.sx
import org.gmautostop.hitchlogmp.console.Strings
import org.gmautostop.hitchlogmp.console.di.inject
import org.gmautostop.hitchlogmp.console.routing.ConsoleRoute
import org.gmautostop.hitchlogmp.console.routing.Router
import org.gmautostop.hitchlogmp.console.ui.theme.PRIMARY_COLOR
import react.FC
import react.Props
import react.ReactNode
import react.dom.aria.AriaCurrent
import react.dom.svg.ReactSVG.circle
import react.dom.svg.ReactSVG.path
import react.dom.svg.ReactSVG.svg
import react.dom.svg.StrokeLinecap
import react.dom.svg.StrokeLinejoin
import web.cssom.Color
import web.cssom.Display
import web.cssom.FlexDirection
import web.cssom.integer
import web.cssom.number
import web.cssom.px
import web.cssom.rgb

external interface NavItemProps : Props {
    var icon: FC<IconProps>
    var label: String
    var selected: Boolean
    var route: ConsoleRoute
    var onNavigate: (() -> Unit)?
    var opensInNewTab: Boolean?
}

/** Menu item (design: `.navlink`, `.navlink.on`). */
val NavItem = FC<NavItemProps> { props ->
    val router = inject<Router>()
    ListItemButton {
        // The wrappers declare `selected` and `sx` on ListItemButtonBaseProps, which the props type lacks.
        asDynamic().selected = props.selected
        if (props.selected) ariaCurrent = AriaCurrent.page
        if (props.opensInNewTab == true) {
            asDynamic().component = "a"
            asDynamic().href = ConsoleRoute.toHash(props.route)
            asDynamic().target = "_blank"
            asDynamic().rel = "noopener noreferrer"
        } else {
            onClick = { props.onNavigate?.invoke() ?: router.navigate(props.route) }
        }
        asDynamic().sx = js("({ minHeight: 48 })")
        if (props.selected) {
            val selectedStyle: dynamic = js("({})")
            selectedStyle.color = PRIMARY_COLOR
            style = selectedStyle.unsafeCast<react.CSSProperties>()
        }
        ListItemIcon {
            sx {
                minWidth = 52.px
                if (props.selected) color = Color(PRIMARY_COLOR)
            }
            props.icon()
        }
        ListItemText {
            primary = ReactNode(props.label)
        }
    }
}

external interface RaceNavigationProps : Props {
    var raceId: String
    var number: Int?
    var name: String
    /** «16.05.2026 · Черновик» */
    var caption: String
    var currentRoute: ConsoleRoute
    var showChronicles: Boolean
    var showPublicPage: Boolean
    var requestNavigation: ((ConsoleRoute, String) -> Unit)?
}

/**
 * Race menu (design: RaceSettings `.nav`, phone: m-Menu): «Все гонки», the race header, the
 * race sections.
 */
val RaceNavigation = FC<RaceNavigationProps> { props ->
    NavItem {
        icon = BackIcon
        label = Strings.allRaces
        selected = false
        route = ConsoleRoute.Races
        onNavigate = props.requestNavigation?.let { navigate -> { navigate(route, label) } }
    }
    if (props.name.isNotBlank() || props.number != null || props.caption.isNotBlank()) Box {
        sx {
            display = Display.flex
            flexDirection = FlexDirection.column
            gap = 2.px
            padding = "16px 16px 12px".unsafeCast<web.cssom.Padding>()
        }
        props.number?.let { number ->
            Typography {
                sx {
                    fontSize = 32.px
                    fontWeight = integer(500)
                    color = Color(PRIMARY_COLOR)
                    lineHeight = number(1.0)
                }
                +number.toString()
            }
        }
        if (props.name.isNotBlank() || props.number == null) {
            Typography {
                sx { fontSize = 14.px; fontWeight = integer(500) }
                +props.name.ifBlank { Strings.untitledRace }
            }
        }
        Typography {
            sx { fontSize = 12.px; color = rgb(0, 0, 0, 0.6) }
            +props.caption
        }
    }
    Divider { sx { marginBottom = 8.px } }
    NavItem {
        icon = SettingsIcon
        label = Strings.settings
        selected = props.currentRoute is ConsoleRoute.RaceSettings
        route = ConsoleRoute.RaceSettings(props.raceId)
        onNavigate = props.requestNavigation?.let { navigate -> { navigate(route, label) } }
    }
    NavItem {
        icon = LegendIcon
        label = Strings.legendTitle
        selected = props.currentRoute is ConsoleRoute.Legend
        route = ConsoleRoute.Legend(props.raceId)
        onNavigate = props.requestNavigation?.let { navigate -> { navigate(route, label) } }
    }
    NavItem {
        icon = PeopleIcon
        label = Strings.participants
        selected = props.currentRoute is ConsoleRoute.Participants
        route = ConsoleRoute.Participants(props.raceId)
        onNavigate = props.requestNavigation?.let { navigate -> { navigate(route, label) } }
    }
    if (props.showChronicles) NavItem {
        icon = SettingsIcon
        label = Strings.chroniclesTitle
        selected = props.currentRoute is ConsoleRoute.ChronicleList || props.currentRoute is ConsoleRoute.Chronicle
        route = ConsoleRoute.ChronicleList(props.raceId)
        onNavigate = props.requestNavigation?.let { navigate -> { navigate(route, label) } }
    }
    if (props.showPublicPage) {
        Divider { sx { marginTop = 16.px; marginBottom = 8.px } }
        NavItem {
            icon = PublicPageIcon
            label = Strings.publicPage
            selected = false
            route = ConsoleRoute.PublicRace(props.raceId)
            opensInNewTab = true
        }
    }
}

/** Icon for Legend (map legend). */
private val LegendIcon = FC<IconProps> { props ->
    val size = props.size ?: 20.0
    svg {
        width = size
        height = size
        viewBox = "0 0 24 24"
        fill = "none"
        stroke = "currentColor"
        strokeWidth = 2.0
        strokeLinecap = StrokeLinecap.round
        strokeLinejoin = StrokeLinejoin.round
        ariaHidden = true
        path { d = "M12 21s-7-6.5-7-12a7 7 0 0 1 14 0c0 5.5-7 12-7 12z" }
        circle { cx = 12.0; cy = 9.0; r = 2.5 }
    }
}
