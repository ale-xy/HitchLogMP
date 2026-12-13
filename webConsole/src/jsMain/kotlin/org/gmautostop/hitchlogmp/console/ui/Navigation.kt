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
}

/** Menu item (design: `.navlink`, `.navlink.on`). */
val NavItem = FC<NavItemProps> { props ->
    val router = inject<Router>()
    ListItemButton {
        // The wrappers declare `selected` and `sx` on ListItemButtonBaseProps, which the props type lacks.
        asDynamic().selected = props.selected
        if (props.selected) ariaCurrent = AriaCurrent.page
        onClick = { router.navigate(props.route) }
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

/** Main menu (design: Main — «Гонки»). */
val RacesNavigation = FC {
    NavItem {
        icon = FlagIcon
        label = Strings.racesTitle
        selected = true
        route = ConsoleRoute.Races
    }
}

external interface RaceNavigationProps : Props {
    var raceId: String
    var number: Int?
    var name: String
    /** «16.05.2026 · Черновик» */
    var caption: String
}

/**
 * Race menu (design: RaceSettings `.nav`, phone: m-Menu): «Все гонки», the race header, the
 * race's sections. Only «Настройки» exists so far; legend (2.3), participants (2.4) and the rest
 * are added with their screens.
 */
val RaceNavigation = FC<RaceNavigationProps> { props ->
    NavItem {
        icon = BackIcon
        label = Strings.allRaces
        selected = false
        route = ConsoleRoute.Races
    }
    Box {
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
        selected = true
        route = ConsoleRoute.RaceSettings(props.raceId)
    }
    NavItem {
        icon = SettingsIcon
        label = Strings.chroniclesTitle
        selected = false
        route = ConsoleRoute.ChronicleList(props.raceId)
    }
}

/** Race menu on the read-only chronicles screens (task 2.5). */
val RaceChroniclesNavigation = FC<RaceNavigationProps> { props ->
    NavItem { icon = BackIcon; label = Strings.allRaces; selected = false; route = ConsoleRoute.Races }
    Box {
        sx { display = Display.flex; flexDirection = FlexDirection.column; gap = 2.px; padding = "16px 16px 12px".unsafeCast<web.cssom.Padding>() }
        props.number?.let { number -> Typography { sx { fontSize = 32.px; fontWeight = integer(500); color = Color(PRIMARY_COLOR); lineHeight = number(1.0) }; +number.toString() } }
        if (props.name.isNotBlank() || props.number == null) Typography { sx { fontSize = 14.px; fontWeight = integer(500) }; +props.name.ifBlank { Strings.untitledRace } }
        Typography { sx { fontSize = 12.px; color = rgb(0, 0, 0, 0.6) }; +props.caption }
    }
    Divider { sx { marginBottom = 8.px } }
    NavItem { icon = SettingsIcon; label = Strings.settings; selected = false; route = ConsoleRoute.RaceSettings(props.raceId) }
    NavItem { icon = SettingsIcon; label = Strings.chroniclesTitle; selected = true; route = ConsoleRoute.ChronicleList(props.raceId) }
}
