package org.gmautostop.hitchlogmp.console.ui.access

import mui.material.Alert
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
import react.dom.html.ReactHTML.div
import react.dom.html.ReactHTML.h1
import react.dom.html.ReactHTML.hr
import react.dom.html.ReactHTML.main
import react.dom.html.ReactHTML.p
import react.dom.html.ReactHTML.span
import react.useState
import web.cssom.ClassName
import web.cssom.number
import web.cssom.px
import web.cssom.rgb

external interface NoAccessScreenProps : Props {
    var userLabel: String
    var onSignOut: () -> Unit
    /** Roles could not be read: shown instead of a wrong «no access». */
    var error: String?
    var email: String?
    /** Current account name for «Твоё имя»; null when there is none. */
    var name: String?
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

val NoAccessScreen = FC<NoAccessScreenProps> { props ->
    val desktop = useIsDesktop()
    val (editing, setEditing) = useState(false)
    PlainTopBar { userLabel = props.userLabel }
    main {
        className = ClassName("hl-account access")
        div {
            className = ClassName("access-content")
            div {
                className = ClassName("intro")
                h1 { className = ClassName("h1"); +Strings.noAccessTitle }
                val error = props.error
                if (error != null) {
                    Alert { severity = "error".unsafeCast<mui.system.Union>(); +error }
                } else p { className = ClassName("p muted"); +Strings.noAccessText }
                p {
                    className = ClassName("p")
                    +Strings.signedInAs(props.userLabel)
                    if (desktop) props.email?.let { span { className = ClassName("muted"); +" · $it" } }
                }
                action(Strings.changeName, "btn change-name") { setEditing(true) }
            }
            if (desktop) hr { className = ClassName("divider") }
            InviteCodePanel { onSignOut = props.onSignOut }
        }
    }
    if (editing) NameDialog {
        current = props.name
        onClose = { setEditing(false) }
    }
}

internal external interface GrantedProps : Props {
    var userLabel: String
    var organizer: Boolean
}

internal val AccessGrantedScreen = FC<GrantedProps> { props ->
    PlainTopBar { userLabel = props.userLabel }
    main {
        className = ClassName("hl-account access granted")
        div {
            className = ClassName("access-content")
            span { className = ClassName("okring"); icon(AccountIcon.Success, 32) }
            h1 { className = ClassName("h1"); +Strings.accessGranted }
            p {
                className = ClassName("p muted")
                +(if (props.organizer) Strings.grantedOrganizer else Strings.openingConsole)
            }
            div {
                className = ClassName("ind")
                asDynamic().role = "progressbar"
                ariaLabel = Strings.openingConsole
                span {}
            }
        }
    }
}
