package org.gmautostop.hitchlogmp.console.ui.access

import mui.material.Alert
import mui.material.Box
import mui.material.Button
import mui.material.ButtonVariant
import mui.material.Paper
import mui.material.PaperVariant
import mui.material.Typography
import mui.material.styles.TypographyVariant
import mui.system.sx
import org.gmautostop.hitchlogmp.console.Strings
import org.gmautostop.hitchlogmp.console.ui.PlainTopBar
import org.gmautostop.hitchlogmp.console.ui.useIsDesktop
import react.FC
import react.Props
import web.cssom.AlignItems
import web.cssom.Display
import web.cssom.FlexDirection
import web.cssom.JustifyContent
import web.cssom.Length
import web.cssom.number
import web.cssom.pct
import web.cssom.px
import web.cssom.rgb

external interface NoAccessScreenProps : Props {
    var userLabel: String
    var onSignOut: () -> Unit
    /** Roles could not be read: shown instead of a wrong «no access». */
    var error: String?
    var message: String?
}

internal val RaceAccessNotice = FC {
    Paper {
        variant = PaperVariant.outlined
        sx { padding = 24.px }
        Typography {
            variant = TypographyVariant.h5
            component = react.dom.html.ReactHTML.h1
            +Strings.noAccessTitle
        }
        Typography { sx { marginTop = 8.px }; +Strings.chroniclesOnlyArbiters }
    }
}

/** Signed in, but neither an organizer nor a race manager (design: NoAccess, phone: m-NoAccess). */
val NoAccessScreen = FC<NoAccessScreenProps> { props ->
    val desktop = useIsDesktop()
    PlainTopBar { userLabel = props.userLabel }
    Box {
        component = react.dom.html.ReactHTML.main
        sx {
            if (desktop) {
                display = Display.flex
                alignItems = AlignItems.center
                justifyContent = JustifyContent.center
                minHeight = "calc(100vh - 64px)".unsafeCast<Length>()
                padding = 24.px
            }
        }
        val content: react.ChildrenBuilder.() -> Unit = {
            Typography {
                variant = TypographyVariant.h5
                component = react.dom.html.ReactHTML.h1
                sx { fontWeight = number(400.0).unsafeCast<web.cssom.FontWeight>() }
                +Strings.noAccessTitle
            }
            val error = props.error
            if (error != null) {
                Alert {
                    severity = "error".unsafeCast<mui.system.Union>()
                    +error
                }
            } else {
                Typography {
                    sx { fontSize = 16.px; lineHeight = number(1.5); color = rgb(0, 0, 0, 0.6) }
                    +(props.message ?: Strings.noAccessText)
                }
            }
            Typography {
                sx { fontSize = 16.px; lineHeight = number(1.5) }
                +Strings.signedInAs(props.userLabel)
            }
            Typography { +Strings.myRaceCode }
            Typography { +Strings.codeHelp }
            AccountTools()
            Box {
                sx {
                    display = Display.flex
                    justifyContent = if (desktop) JustifyContent.flexEnd else JustifyContent.flexStart
                    paddingTop = 8.px
                    if (!desktop) marginLeft = (-8).px
                }
                Button {
                    variant = ButtonVariant.text
                    onClick = { props.onSignOut() }
                    +Strings.signOut
                }
            }
        }
        if (desktop) {
            Paper {
                variant = PaperVariant.outlined
                sx {
                    width = 440.px
                    maxWidth = 100.pct
                    padding = "32px 24px 16px".unsafeCast<web.cssom.Padding>()
                    display = Display.flex
                    flexDirection = FlexDirection.column
                    gap = 12.px
                }
                content()
            }
        } else {
            Box {
                sx {
                    padding = "32px 24px".unsafeCast<web.cssom.Padding>()
                    display = Display.flex
                    flexDirection = FlexDirection.column
                    gap = 12.px
                }
                content()
            }
        }
    }
}
