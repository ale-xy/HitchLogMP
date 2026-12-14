package org.gmautostop.hitchlogmp.console.ui

import react.FC
import react.Props
import react.dom.svg.ReactSVG.circle
import react.dom.svg.ReactSVG.path
import react.dom.svg.ReactSVG.polygon
import react.dom.svg.ReactSVG.svg
import react.dom.svg.StrokeLinecap
import react.dom.svg.StrokeLinejoin

// Icons of the design, as inline SVG (no icon font / @mui/icons-material dependency).
// Decorative: buttons carry their own text or aria-label.

external interface IconProps : Props {
    var size: Double?
}

private fun strokeIcon(defaultSize: Double, body: react.ChildrenBuilder.() -> Unit) = FC<IconProps> { props ->
    val size = props.size ?: defaultSize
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
        body()
    }
}

/** Club logo (ГМА): blue triangle with a white frame, yellow «Г» and the road. Source: GMA-logo.svg. */
val LogoIcon = FC<IconProps> { props ->
    val size = props.size ?: 28.0
    svg {
        width = size
        height = size
        viewBox = "0 0 2560 2560"
        ariaHidden = true
        path { d = "M1279.23,242.5L32.44,2402h2493.58L1279.23,242.5z"; fill = LOGO_WHITE }
        path { d = "M1279.23,287.94L72.53,2378h2413.39L1279.23,287.94z"; fill = LOGO_BLUE }
        polygon { points = "1196.43,1467 1362.02,1467 1335.55,1111 1222.9,1111"; fill = LOGO_WHITE }
        polygon { points = "1295.96,579.03 1279.52,343 1279.24,343 1262.49,579.21 1279.43,547.63"; fill = LOGO_WHITE }
        polygon { points = "1135.46,2274 1129.35,2359 1429.1,2359 1422.99,2274"; fill = LOGO_WHITE }
        polygon { points = "1385.09,1771 1173.36,1771 1152.11,2056 1406.34,2056"; fill = LOGO_WHITE }
        polygon {
            points = "1823.75,1529 1280,1529 1280,1709 1721.91,1709 1933.8,2076 627.93,2076 1280.49,945.73 " +
                "1405.93,1163 1613.67,1163 1279.99,585.05 315.84,2255 2242.9,2255"
            fill = LOGO_YELLOW
        }
    }
}

// Logo colours are the club's own, not the theme's.
private const val LOGO_WHITE = "#FFFFFF"
private const val LOGO_BLUE = "#2400B9"
private const val LOGO_YELLOW = "#FFF100"

/** Google «G» of the sign-in button. */
val GoogleIcon = FC<IconProps> { props ->
    val size = props.size ?: 18.0
    svg {
        width = size
        height = size
        viewBox = "0 0 48 48"
        ariaHidden = true
        path {
            fill = "#FFC107"
            d = "M43.6 20.1H42V20H24v8h11.3C33.7 32.7 29.2 36 24 36c-6.6 0-12-5.4-12-12s5.4-12 12-12c3.1 0 5.8 1.2 7.9 3l5.7-5.7C34 6.1 29.3 4 24 4 13 4 4 13 4 24s9 20 20 20 20-9 20-20c0-1.3-.1-2.6-.4-3.9z"
        }
        path {
            fill = "#FF3D00"
            d = "M6.3 14.7l6.6 4.8C14.7 15.1 19 12 24 12c3.1 0 5.8 1.2 7.9 3l5.7-5.7C34 6.1 29.3 4 24 4 16.3 4 9.7 8.3 6.3 14.7z"
        }
        path {
            fill = "#4CAF50"
            d = "M24 44c5.2 0 9.9-2 13.4-5.2l-6.2-5.2C29.2 35.1 26.7 36 24 36c-5.2 0-9.6-3.3-11.3-7.9l-6.5 5C9.5 39.6 16.2 44 24 44z"
        }
        path {
            fill = "#1976D2"
            d = "M43.6 20.1H42V20H24v8h11.3c-.8 2.2-2.2 4.2-4.1 5.6l6.2 5.2C37 39.2 44 34 44 24c0-1.3-.1-2.6-.4-3.9z"
        }
    }
}

/** «Гонки» in the menu. */

/** «Все гонки» in the race menu. */
val PreviousIcon = strokeIcon(22.0) { path { d = "M15 18l-6-6 6-6" } }
val NextIcon = strokeIcon(22.0) { path { d = "M9 18l6-6-6-6" } }
val BackIcon = strokeIcon(20.0) { path { d = "M19 12H5M11 6l-6 6 6 6" } }

/** «Настройки» in the race menu. */
val SettingsIcon = strokeIcon(20.0) {
    path { d = "M4 6h10M18 6h2M4 12h4M12 12h8M4 18h12" }
    circle { cx = 16.0; cy = 6.0; r = 2.0 }
    circle { cx = 10.0; cy = 12.0; r = 2.0 }
    circle { cx = 18.0; cy = 18.0; r = 2.0 }
}

val PlusIcon = strokeIcon(18.0) { path { d = "M12 5v14M5 12h14" } }

/** Material Symbols style calendar icon, used as a text field end adornment. */
val CalendarTodayIcon = strokeIcon(18.0) {
    path { d = "M7 2v4M17 2v4M3 9h18M5 4h14a2 2 0 0 1 2 2v14H3V6a2 2 0 0 1 2-2z" }
}

val CloseIcon = strokeIcon(22.0) { path { d = "M6 6l12 12M18 6L6 18" } }

val LegendDeleteIcon = strokeIcon(20.0) {
    path { d = "M3 6h18M9 6V3h6v3M6 6l1 15h10l1-15M10 10v7M14 10v7" }
}

val MenuIcon = strokeIcon(22.0) { path { d = "M3 6h18M3 12h18M3 18h18" } }

val EditIcon = strokeIcon(20.0) {
    path { d = "M11 4H4a2 2 0 0 0-2 2v14a2 2 0 0 0 2 2h14a2 2 0 0 0 2-2v-7" }
    path { d = "M18.5 2.5a2.121 2.121 0 0 1 3 3L12 15l-4 1 1-4 9.5-9.5z" }
}

val CopyIcon = strokeIcon(18.0) {
    path { d = "M8 4V2.75C8 2.34 8.34 2 8.75 2h7.84c.27 0 .52.11.71.29l2.41 2.41c.19.19.29.44.29.71v10.84c0 .41-.34.75-.75.75H18" }
    path { d = "M4.75 6h7.5c.41 0 .75.34.75.75v12.5c0 .41-.34.75-.75.75h-7.5a.75.75 0 0 1-.75-.75V6.75c0-.41.34-.75.75-.75z" }
}

/** «Участники» in the race menu. */
val PeopleIcon = strokeIcon(20.0) {
    circle { cx = 9.0; cy = 8.0; r = 3.5 }
    path { d = "M2 20c0-3.5 3-6 7-6s7 2.5 7 6M16 4.5a3.5 3.5 0 0 1 0 7M18 14c2.5.6 4 2.8 4 6" }
}

val PublicPageIcon = strokeIcon(20.0) {
    path { d = "M13 5h6v6m0-6-9 9" }
    path { d = "M19 13v6H5V5h6" }
}
