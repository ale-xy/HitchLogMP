package org.gmautostop.hitchlogmp.console.ui.access

import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import mui.material.ButtonBase
import mui.material.Dialog
import mui.material.Typography
import mui.system.sx
import org.gmautostop.hitchlogmp.console.Strings
import org.gmautostop.hitchlogmp.console.di.inject
import org.gmautostop.hitchlogmp.console.session.ConsoleAuth
import org.gmautostop.hitchlogmp.console.session.SessionState
import org.gmautostop.hitchlogmp.console.session.SessionStore
import org.gmautostop.hitchlogmp.console.ui.UserAvatar
import org.gmautostop.hitchlogmp.console.ui.useFlow
import org.gmautostop.hitchlogmp.console.ui.useStateFlow
import org.gmautostop.hitchlogmp.domain.model.race.UserProfile
import org.gmautostop.hitchlogmp.domain.repository.ProfileRepository
import org.gmautostop.hitchlogmp.domain.repository.Response
import org.gmautostop.hitchlogmp.domain.repository.RoleRepository
import react.ChildrenBuilder
import react.FC
import react.Props
import react.dom.html.ReactHTML.button
import react.dom.html.ReactHTML.div
import react.dom.html.ReactHTML.hr
import react.dom.html.ReactHTML.span
import react.useState
import web.cssom.AlignItems
import web.cssom.ClassName
import web.cssom.Color
import web.cssom.Display
import web.cssom.px

internal data class AccountLabel(val name: String?, val email: String?)

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
internal fun useAccount(): AccountLabel {
    val session = useStateFlow(inject<SessionStore>().state) as? SessionState.SignedIn
    val profile = useFlow<Response<UserProfile?>>(session?.userId, Response.Loading()) {
        inject<ConsoleAuth>().repositoryUserIds.flatMapLatest { uid ->
            if (uid != null && uid == session?.userId) inject<ProfileRepository>().observeProfile()
            else flowOf(Response.Loading())
        }
    }
    val name = (profile as? Response.Success)?.data?.displayName?.trim()?.ifEmpty { null }
    return AccountLabel(name ?: session?.displayName?.takeIf { it.isNotBlank() }, session?.email)
}

internal fun ChildrenBuilder.action(
    text: String,
    classes: String = "btn",
    glyph: AccountIcon? = null,
    blocked: Boolean = false,
    click: () -> Unit,
) {
    button {
        className = ClassName(classes)
        disabled = blocked
        onClick = { click() }
        if (glyph != null) icon(glyph, if (classes == "mi") 24 else 18)
        +text
    }
}

internal fun ChildrenBuilder.accountDialog(
    kind: String,
    title: String,
    close: () -> Unit,
    body: ChildrenBuilder.() -> Unit,
) {
    Dialog {
        open = true
        className = ClassName("hl-window $kind")
        ariaLabel = title
        onClose = { _, _ -> close() }
        div {
            className = ClassName("hl-account panel")
            body()
        }
    }
}

internal external interface AccountButtonProps : Props {
    var userLabel: String
    var showLabel: Boolean
    var onSignOut: () -> Unit
}

private enum class Page { Menu, Name, Code, Organizer }

internal val AccountButton = FC<AccountButtonProps> { props ->
    val (page, setPage) = useState<Page?>(null)
    val session = useStateFlow(inject<SessionStore>().state) as? SessionState.SignedIn
    val role = useFlow<Response<Boolean>>(session?.userId, Response.Loading()) {
        inject<RoleRepository>().observeIsOrganizer()
    }
    val organizer = (role as? Response.Success)?.data == true
    val account = useAccount()
    val close: () -> Unit = { setPage(null) }
    ButtonBase {
        ariaLabel = props.userLabel
        onClick = { setPage(Page.Menu) }
        sx {
            display = Display.flex
            alignItems = AlignItems.center
            gap = 10.px
            borderRadius = 16.px
            color = Color("inherit")
            if (page == Page.Menu && props.showLabel) {
                asDynamic()["& .MuiAvatar-root"] = js("({boxShadow:'0 0 0 3px rgba(255,255,255,.4)'})")
            }
        }
        if (props.showLabel) Typography {
            sx { fontSize = 14.px }
            +props.userLabel
        }
        UserAvatar { userLabel = props.userLabel }
    }
    when (page) {
        Page.Menu -> accountDialog("account-menu", props.userLabel, close) {
            div {
                className = ClassName("menu")
                div {
                    className = ClassName("identity")
                    span { className = ClassName("av yellow"); +props.userLabel.take(1).uppercase() }
                    div {
                        className = ClassName("details")
                        span { +props.userLabel }
                        session?.email?.takeIf { it != props.userLabel }?.let {
                            span { className = ClassName("muted"); +it }
                        }
                        span {
                            className = ClassName(if (organizer) "chipr org" else "chipr arb")
                            +(if (organizer) Strings.organizerRole else Strings.columnArbiter)
                        }
                    }
                }
                hr { className = ClassName("divider") }
                action(Strings.changeName, "mi", AccountIcon.Edit) { setPage(Page.Name) }
                action(Strings.myRaceCode, "mi", AccountIcon.Key) { setPage(Page.Code) }
                if (organizer) action(Strings.addOrganizer, "mi", AccountIcon.Add) { setPage(Page.Organizer) }
                hr { className = ClassName("divider") }
                action(Strings.signOut, "mi", AccountIcon.Logout) { close(); props.onSignOut() }
            }
        }
        Page.Name -> NameDialog {
            current = account.name
            onClose = close
        }
        Page.Code -> MyCodeDialog { onClose = close }
        Page.Organizer -> if (organizer) OrganizerDialog { onClose = close }
        null -> Unit
    }
}

internal external interface AccountDialogProps : Props {
    var onClose: () -> Unit
}

internal fun ChildrenBuilder.panelTitle(title: String, desktop: Boolean, close: () -> Unit) {
    if (desktop) {
        react.dom.html.ReactHTML.h2 { className = ClassName("dt"); +title }
    } else {
        div {
            className = ClassName("mobile-bar")
            button {
                className = ClassName("icb")
                ariaLabel = Strings.close
                onClick = { close() }
                icon(AccountIcon.Close)
            }
            +title
        }
    }
}
