package org.gmautostop.hitchlogmp.console.ui.access

import kotlinx.browser.window
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import mui.material.CircularProgress
import org.gmautostop.hitchlogmp.console.Strings
import org.gmautostop.hitchlogmp.console.access.AccountNameStore
import org.gmautostop.hitchlogmp.console.access.NameSetup
import org.gmautostop.hitchlogmp.console.di.inject
import org.gmautostop.hitchlogmp.console.session.ConsoleAuth
import org.gmautostop.hitchlogmp.console.session.SessionState
import org.gmautostop.hitchlogmp.console.session.SessionStore
import org.gmautostop.hitchlogmp.console.ui.useFlow
import org.gmautostop.hitchlogmp.console.ui.useIsDesktop
import org.gmautostop.hitchlogmp.console.ui.useStateFlow
import org.gmautostop.hitchlogmp.domain.logic.InviteCode
import org.gmautostop.hitchlogmp.domain.repository.ProfileRepository
import org.gmautostop.hitchlogmp.domain.repository.Response
import react.ChildrenBuilder
import react.FC
import react.Props
import react.dom.html.ReactHTML.button
import react.dom.html.ReactHTML.div
import react.dom.html.ReactHTML.h2
import react.dom.html.ReactHTML.li
import react.dom.html.ReactHTML.ol
import react.dom.html.ReactHTML.p
import react.dom.html.ReactHTML.span
import react.useEffect
import react.useState
import web.cssom.ClassName

internal val MyCodeDialog = FC<AccountDialogProps> { props ->
    val desktop = useIsDesktop()
    accountDialog("my-code", Strings.myRaceCode, props.onClose) {
        panelTitle(Strings.myRaceCode, desktop, props.onClose)
        InviteCodePanel { onClose = props.onClose }
    }
}

internal external interface InvitePanelProps : Props {
    var onClose: (() -> Unit)?
    var onSignOut: (() -> Unit)?
}

private sealed interface CodeState {
    data object Loading : CodeState
    data object Error : CodeState
    data class Ready(val code: String) : CodeState
}

internal val InviteCodePanel = FC<InvitePanelProps> { props ->
    val desktop = useIsDesktop()
    val limited = props.onSignOut != null
    val session = useStateFlow(inject<SessionStore>().state) as? SessionState.SignedIn
    val uid = useFlow<String?>(Unit, null) { inject<ConsoleAuth>().repositoryUserIds }
    val (request, setRequest) = useState(0)
    val (reissue, setReissue) = useState(false)
    val (confirm, setConfirm) = useState(false)
    val (notice, setNotice) = useState<String?>(null)
    val (state, setState) = useState<CodeState>(CodeState.Loading)
    val aligned = uid != null && uid == session?.userId
    // The registration name is saved first, so the code document gets it (3.17 p. 3).
    val names = inject<AccountNameStore>()
    val nameSetup = useStateFlow(names.setup)
    val nameSaving = nameSetup == NameSetup.Saving
    val nameFailed = nameSetup is NameSetup.Failed && nameSetup.uid == session?.userId
    useEffect(uid, request, nameSaving, nameFailed) {
        setState(if (nameFailed) CodeState.Error else CodeState.Loading)
        setNotice(null)
        if (aligned && !nameSaving && !nameFailed) {
            val profiles = inject<ProfileRepository>()
            try {
                setReissue(false)
                val issue = if (reissue) profiles.reissueInviteCode() else profiles.ensureInviteCode()
                val result = issue.first { it !is Response.Loading }
                if (result is Response.Success) {
                    setState(CodeState.Ready(InviteCode.format(result.data)))
                    profiles.observeProfile().collect { profile ->
                        when (profile) {
                            is Response.Success -> {
                                val code = profile.data?.takeIf {
                                    it.uid == uid && it.displayName.isNotBlank()
                                }?.inviteCode
                                setState(if (code == null) CodeState.Error else CodeState.Ready(InviteCode.format(code)))
                            }
                            is Response.Failure -> setState(CodeState.Error)
                            is Response.Loading -> Unit
                        }
                    }
                } else setState(CodeState.Error)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                setState(CodeState.Error)
            }
        }
    }
    useEffect(notice) {
        if (notice != null) {
            delay(2500)
            setNotice(null)
        }
    }
    val visible = if (aligned) state else CodeState.Loading
    val copy: () -> Unit = {
        if (visible is CodeState.Ready) {
            val clipboard = window.navigator.asDynamic().clipboard
            if (clipboard == null) setNotice(Strings.copyFailed)
            else clipboard.writeText(visible.code).then(
                { setNotice(Strings.codeCopied) },
                { setNotice(Strings.copyFailed) },
            )
        }
    }
    val loading = visible == CodeState.Loading
    val error = visible == CodeState.Error
    val retry: () -> Unit = {
        if (nameFailed) names.retry()
        else {
            setReissue(false)
            setRequest(request + 1)
        }
    }
    val replace: () -> Unit = { setConfirm(true) }
    div {
        className = ClassName(if (limited) "code-group" else "dc")
        if (limited) h2 { className = ClassName("h2s"); +Strings.myRaceCode }
        if (!limited && !desktop) p { className = ClassName("dp"); +Strings.sendCode }
        codeBox(visible, copy)
        if (limited) {
            p { className = ClassName("dp"); +Strings.codeHelp }
            ol {
                className = ClassName("steps")
                val steps = if (desktop) Strings.codeSteps else Strings.shortCodeSteps
                steps.forEachIndexed { index, text ->
                    li {
                        key = react.Key(index)
                        span { className = ClassName("sn"); +(index + 1).toString() }
                        span { +text }
                    }
                }
            }
        } else if (desktop) p { className = ClassName("dp"); +Strings.sendCode }
    }
    div {
        className = ClassName(if (limited) "code-actions" else "da")
        if (!limited && desktop) {
            action(Strings.newCode, "btn", AccountIcon.Refresh, loading, replace)
            action(Strings.close, click = checkNotNull(props.onClose))
        }
        val primary = if (limited || !desktop) "btn fill lg" else "btn fill"
        if (error) {
            action(Strings.retry, primary, AccountIcon.Refresh, click = retry)
        } else {
            action(Strings.copy, primary, AccountIcon.Copy, loading, copy)
            if (limited || !desktop) action(Strings.newCode, "btn out lg", AccountIcon.Refresh, loading, replace)
        }
        props.onSignOut?.let { action(Strings.signOut, "btn sign-out", click = it) }
    }
    notice?.let {
        div {
            className = ClassName("snack")
            asDynamic().role = "status"
            +it
        }
    }
    if (confirm) accountDialog("replace-code", Strings.replaceTitle, { setConfirm(false) }) {
        h2 { className = ClassName("dt"); +Strings.replaceTitle }
        div {
            className = ClassName("dc")
            p { className = ClassName("p muted"); +Strings.replaceWarning }
        }
        div {
            className = ClassName("da")
            action(Strings.cancel) { setConfirm(false) }
            action(Strings.replaceCode) {
                setConfirm(false)
                setReissue(true)
                setRequest(request + 1)
            }
        }
    }
}

private fun ChildrenBuilder.codeBox(state: CodeState, copy: () -> Unit) {
    div {
        when (state) {
            is CodeState.Ready -> {
                className = ClassName("codebox")
                span { className = ClassName("cv"); +state.code }
                button {
                    className = ClassName("icb")
                    ariaLabel = Strings.copyCode
                    onClick = { copy() }
                    icon(AccountIcon.Copy, 20)
                }
            }
            CodeState.Loading -> {
                className = ClassName("codebox ld")
                CircularProgress { asDynamic().size = 22 }
                span { className = ClassName("muted"); +Strings.creatingCode }
            }
            CodeState.Error -> {
                className = ClassName("alert err")
                asDynamic().role = "alert"
                icon(AccountIcon.Error, 22)
                div {
                    div { className = ClassName("error-title"); +Strings.codeFailed }
                    div { +Strings.checkNetwork }
                }
            }
        }
    }
}
