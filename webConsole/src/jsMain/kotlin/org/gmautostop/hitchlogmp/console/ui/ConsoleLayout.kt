package org.gmautostop.hitchlogmp.console.ui

import mui.material.AppBar
import mui.material.AppBarPosition
import mui.material.Avatar
import mui.material.Box
import mui.material.ButtonBase
import mui.material.CircularProgress
import mui.material.Drawer
import mui.material.IconButton
import mui.material.IconButtonColor
import mui.material.Menu
import mui.material.MenuItem
import mui.material.Toolbar
import mui.material.Typography
import mui.material.useMediaQuery
import mui.system.sx
import org.gmautostop.hitchlogmp.console.Strings
import org.gmautostop.hitchlogmp.console.ui.theme.ON_SECONDARY_COLOR
import org.gmautostop.hitchlogmp.console.ui.theme.SECONDARY_COLOR
import react.FC
import react.Props
import react.PropsWithChildren
import react.ReactNode
import react.dom.html.ReactHTML.nav
import react.useState
import web.cssom.AlignItems
import web.cssom.Color
import web.cssom.Display
import web.cssom.FlexDirection
import web.cssom.FontWeight
import web.cssom.JustifyContent
import web.cssom.Length
import web.cssom.Border
import web.cssom.LineStyle
import web.cssom.integer
import web.cssom.number
import web.cssom.pct
import web.cssom.px
import web.cssom.rgb
import web.cssom.vh
import web.dom.Element

/** Desktop layout (side menu) from this width; below it — the phone layout of the design. */
const val DESKTOP_QUERY = "(min-width:900px)"

fun useIsDesktop(): Boolean = useMediaQuery(DESKTOP_QUERY)

external interface ConsoleLayoutProps : PropsWithChildren {
    /** Who is signed in (email): avatar letter and the account menu. */
    var userLabel: String
    var onSignOut: () -> Unit

    /** Phone top bar: screen title («Гонки», «Настройки») and an optional second line (race number). */
    var mobileTitle: String
    var mobileSubtitle: String?
    var mobileLeading: ReactNode?
    var mobileTrailing: ReactNode?

    /** Side menu content (desktop); on the phone — a drawer behind the menu button, when [mobileMenu]. */
    var navigation: ReactNode?
    var navigationLabel: String
    var mobileMenu: Boolean
}

/**
 * Console frame (design: Main / RaceSettings on desktop, m-Races / m-RaceSettings / m-Menu on the phone):
 * blue top bar, white side menu, content on the light background.
 */
val ConsoleLayout = FC<ConsoleLayoutProps> { props ->
    val desktop = useIsDesktop()
    val (drawerOpen, setDrawerOpen) = useState(false)

    AppBar {
        position = AppBarPosition.static
        Toolbar {
            sx {
                gap = 12.px
                if (desktop) minHeight = 64.px
            }
            if (desktop) {
                BrandTitle()
            } else {
                if (props.mobileLeading != null) {
                    +props.mobileLeading
                } else if (props.mobileMenu) {
                    IconButton {
                        color = IconButtonColor.inherit
                        ariaLabel = Strings.openMenu
                        onClick = { setDrawerOpen(true) }
                        sx { marginLeft = (-8).px }
                        MenuIcon()
                    }
                } else {
                    LogoIcon()
                }
                Box {
                    sx {
                        flexGrow = number(1.0)
                        display = Display.flex
                        flexDirection = FlexDirection.column
                    }
                    Typography {
                        sx { fontSize = 20.px; fontWeight = integer(500); lineHeight = number(1.2) }
                        +props.mobileTitle
                    }
                    props.mobileSubtitle?.let { subtitle ->
                        Typography {
                            sx { fontSize = 13.px; opacity = number(0.8) }
                            +subtitle
                        }
                    }
                }
                props.mobileTrailing?.let { +it }
            }
            AccountButton {
                userLabel = props.userLabel
                showLabel = desktop
                onSignOut = props.onSignOut
            }
        }
    }

    if (desktop) {
        Box {
            sx {
                display = Display.flex
                minHeight = "calc(100vh - 64px)".unsafeCast<Length>()
            }
            props.navigation?.let { navigation ->
                nav {
                    ariaLabel = props.navigationLabel
                    Box {
                        sx {
                            width = 260.px
                            flexShrink = number(0.0)
                            height = 100.pct
                            backgroundColor = Color("#fff")
                            borderRight = Border(1.px, LineStyle.solid, rgb(0, 0, 0, 0.12))
                            paddingTop = 8.px
                            paddingBottom = 8.px
                        }
                        +navigation
                    }
                }
            }
            Box {
                component = react.dom.html.ReactHTML.main
                sx {
                    flexGrow = number(1.0)
                    minWidth = 0.px
                    padding = "24px 32px 48px".unsafeCast<web.cssom.Padding>()
                }
                Box {
                    sx { maxWidth = 1100.px }
                    +props.children
                }
            }
        }
    } else {
        if (props.mobileMenu && props.navigation != null) {
            Drawer {
                open = drawerOpen
                onClose = { _, _ -> setDrawerOpen(false) }
                nav {
                    ariaLabel = props.navigationLabel
                    Box {
                        sx { width = 280.px; paddingTop = 8.px }
                        // Any choice in the menu closes it.
                        onClick = { setDrawerOpen(false) }
                        +props.navigation
                    }
                }
            }
        }
        Box {
            component = react.dom.html.ReactHTML.main
            sx { width = "100%".unsafeCast<web.cssom.Width>(); minWidth = 0.px; padding = 16.px; paddingBottom = 96.px }
            +props.children
        }
    }
}

/** Logo, «Гонки ГМА» and «консоль арбитра» (desktop top bar, sign-in, no access). */
val BrandTitle = FC {
    Box {
        sx {
            display = Display.flex
            alignItems = AlignItems.center
            gap = 12.px
            flexGrow = number(1.0)
        }
        LogoIcon()
        Typography {
            sx { fontSize = 18.px; fontWeight = integer(500) }
            +Strings.brand
        }
        Typography {
            sx { fontSize = 14.px; opacity = number(0.7) }
            +Strings.brandSubtitle
        }
    }
}

/** Yellow round avatar with the first letter (design: `.ava`). */
external interface UserAvatarProps : Props {
    var userLabel: String
}

val UserAvatar = FC<UserAvatarProps> { props ->
    Avatar {
        sx {
            width = 32.px
            height = 32.px
            fontSize = 14.px
            fontWeight = FontWeight.bold
            backgroundColor = Color(SECONDARY_COLOR)
            color = Color(ON_SECONDARY_COLOR)
        }
        +(props.userLabel.firstOrNull()?.uppercase() ?: "?")
    }
}

private external interface AccountButtonProps : Props {
    var userLabel: String
    var showLabel: Boolean
    var onSignOut: () -> Unit
}

/** Account in the top bar; a click opens the menu with «Выйти». */
private val AccountButton = FC<AccountButtonProps> { props ->
    val (accountOpen, setAccountOpen) = useState(false)
    val (anchor, setAnchor) = useState<Element?>(null)
    ButtonBase {
        ariaLabel = props.userLabel
        onClick = { event -> setAnchor(event.currentTarget) }
        sx {
            display = Display.flex
            alignItems = AlignItems.center
            gap = 10.px
            borderRadius = 16.px
            color = "inherit".unsafeCast<Color>()
        }
        if (props.showLabel) {
            Typography {
                sx { fontSize = 14.px }
                +props.userLabel
            }
        }
        UserAvatar { userLabel = props.userLabel }
    }
    Menu {
        open = anchor != null
        anchorEl = anchor?.let { el -> { el } }
        onClose = { setAnchor(null) }
        MenuItem {
            onClick = {
                setAnchor(null)
                setAccountOpen(true)
            }
            +Strings.myRaceCode
        }
        MenuItem {
            onClick = {
                setAnchor(null)
                props.onSignOut()
            }
            +Strings.signOut
        }
    }
    if (accountOpen) {
        mui.material.Dialog {
            open = true
            fullWidth = true
            onClose = { _, _ -> setAccountOpen(false) }
            mui.material.DialogTitle { +Strings.myRaceCode }
            mui.material.DialogContent { org.gmautostop.hitchlogmp.console.ui.access.AccountTools() }
            mui.material.DialogActions {
                mui.material.Button {
                    onClick = { setAccountOpen(false) }
                    +Strings.close
                }
            }
        }
    }
}

/** Simple top bar of the pages outside the console (design: Login, NoAccess). */
external interface PlainTopBarProps : Props {
    var userLabel: String?
}

val PlainTopBar = FC<PlainTopBarProps> { props ->
    val desktop = useIsDesktop()
    AppBar {
        position = AppBarPosition.static
        Toolbar {
            sx { gap = 12.px }
            if (desktop) {
                BrandTitle()
            } else {
                LogoIcon()
                Typography {
                    sx { fontSize = 20.px; fontWeight = integer(500); flexGrow = number(1.0) }
                    +Strings.brand
                }
            }
            props.userLabel?.let { label ->
                if (desktop) Typography { sx { fontSize = 14.px }; +label }
                UserAvatar { userLabel = label }
            }
        }
    }
}

val FullScreenLoader = FC {
    Box {
        sx {
            display = Display.flex
            alignItems = AlignItems.center
            justifyContent = JustifyContent.center
            minHeight = 100.vh
        }
        CircularProgress {
            ariaLabel = Strings.loading
        }
    }
}

/** Spinner in the content area. */
val ContentLoader = FC {
    Box {
        sx {
            display = Display.flex
            justifyContent = JustifyContent.center
            padding = 32.px
        }
        CircularProgress { ariaLabel = Strings.loading }
    }
}
