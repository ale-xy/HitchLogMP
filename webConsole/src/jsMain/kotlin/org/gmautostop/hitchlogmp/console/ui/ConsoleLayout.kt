package org.gmautostop.hitchlogmp.console.ui

import mui.material.AppBar
import mui.material.AppBarPosition
import mui.material.Box
import mui.material.Button
import mui.material.ButtonColor
import mui.material.CircularProgress
import mui.material.Container
import mui.material.Toolbar
import mui.material.Typography
import mui.material.styles.TypographyVariant
import mui.system.sx
import org.gmautostop.hitchlogmp.console.Strings
import react.FC
import react.PropsWithChildren
import web.cssom.AlignItems
import web.cssom.Display
import web.cssom.JustifyContent
import web.cssom.number
import web.cssom.px
import web.cssom.vh

external interface ConsoleLayoutProps : PropsWithChildren {
    var email: String?
    var onSignOut: () -> Unit
}

/** Top bar (title, account, sign-out) and the page content. Same layout on desktop and phone. */
val ConsoleLayout = FC<ConsoleLayoutProps> { props ->
    AppBar {
        position = AppBarPosition.static
        Toolbar {
            Typography {
                variant = TypographyVariant.h6
                sx { flexGrow = number(1.0) }
                +Strings.appTitle
            }
            props.email?.let { email ->
                Typography {
                    variant = TypographyVariant.body2
                    sx {
                        marginRight = 16.px
                        // Responsive value (MUI breakpoints): no email on phones, the title and the button must fit.
                        asDynamic().display = js("({ xs: 'none', sm: 'block' })")
                    }
                    +email
                }
            }
            Button {
                color = ButtonColor.inherit
                onClick = { props.onSignOut() }
                +Strings.signOut
            }
        }
    }
    Container {
        maxWidth = "lg"
        sx {
            paddingTop = 24.px
            paddingBottom = 24.px
        }
        +props.children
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
