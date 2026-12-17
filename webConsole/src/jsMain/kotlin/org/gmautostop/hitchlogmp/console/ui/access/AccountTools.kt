package org.gmautostop.hitchlogmp.console.ui.access

import kotlinx.coroutines.MainScope
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import mui.material.Button
import mui.material.Typography
import org.gmautostop.hitchlogmp.console.Strings
import org.gmautostop.hitchlogmp.console.access.OrganizerStore
import org.gmautostop.hitchlogmp.console.di.inject
import org.gmautostop.hitchlogmp.console.session.ConsoleAuth
import org.gmautostop.hitchlogmp.console.session.SessionState
import org.gmautostop.hitchlogmp.console.session.SessionStore
import org.gmautostop.hitchlogmp.console.ui.StoreTextField
import org.gmautostop.hitchlogmp.console.ui.onTextChange
import org.gmautostop.hitchlogmp.console.ui.useFlow
import org.gmautostop.hitchlogmp.console.ui.useStateFlow
import org.gmautostop.hitchlogmp.domain.logic.InviteCode
import org.gmautostop.hitchlogmp.domain.model.race.UserProfile
import org.gmautostop.hitchlogmp.domain.repository.ProfileRepository
import org.gmautostop.hitchlogmp.domain.repository.Response
import org.gmautostop.hitchlogmp.domain.repository.RoleRepository
import react.FC
import react.ReactNode
import react.useEffect
import react.useMemo
import react.useState

internal val AccountTools = FC {
    val session = useStateFlow(inject<SessionStore>().state) as? SessionState.SignedIn
    val repositoryUid = useFlow<String?>(Unit, null) { inject<ConsoleAuth>().repositoryUserIds }
    if (session != null && session.userId == repositoryUid) {
        AccountPanel { key = react.Key(session.userId) }
    } else {
        Typography { +Strings.loading }
    }
}

private val AccountPanel = FC {
    val profiles = inject<ProfileRepository>()
    val scope = useMemo(Unit) { MainScope() }
    useEffect(scope) {
        try {
            awaitCancellation()
        } finally {
            scope.cancel()
        }
    }
    val store = useMemo(scope) { OrganizerStore(scope, profiles) }
    val form = useStateFlow(store.form)
    val (attempt, retry) = useState(0)
    val profile = useFlow<Response<UserProfile?>>(attempt, Response.Loading()) { profiles.observeProfile() }
    val role = useFlow<Response<Boolean>>(Unit, Response.Loading()) { inject<RoleRepository>().observeIsOrganizer() }
    val code = (profile as? Response.Success)?.data?.inviteCode?.let(InviteCode::format)
    val (copied, setCopied) = useState<String?>(null)
    when {
        profile is Response.Failure -> {
            Typography { +Strings.accountFailure }
            Button { onClick = { retry(attempt + 1) }; +Strings.issueCode }
        }
        profile is Response.Loading -> Typography { +Strings.loading }
        code == null -> Button {
            disabled = form.busy
            onClick = { store.issue(false) }
            +Strings.issueCode
        }
        else -> {
            Typography { +code }
            Button {
                disabled = form.busy
                onClick = {
                    val clipboard = js("navigator.clipboard")
                    if (clipboard == null) setCopied(Strings.copyFailed)
                    else clipboard.writeText(code).then(
                        { setCopied(Strings.codeCopied) }, { setCopied(Strings.copyFailed) },
                    )
                }
                +Strings.copy
            }
            Button {
                disabled = form.busy
                onClick = {
                    if (kotlinx.browser.window.confirm(Strings.replaceWarning)) {
                        setCopied(null)
                        store.issue(true)
                    }
                }
                +Strings.replaceCode
            }
            copied?.let { Typography { +it } }
        }
    }
    if ((role as? Response.Success)?.data == true) {
        Typography { +Strings.addOrganizer }
        StoreTextField {
            label = ReactNode(Strings.targetCode)
            value = form.input
            disabled = form.busy
            fullWidth = true
            onTextChange(store::edit)
        }
        Button {
            disabled = form.busy || form.input.isBlank()
            onClick = { store.find() }
            +Strings.find
        }
        form.owner?.let { owner ->
            Typography { +owner.displayName.ifBlank { Strings.unnamedOwner } }
            Typography { +Strings.organizerPower }
            Button {
                disabled = form.busy
                onClick = { store.confirm() }
                +Strings.confirmOrganizer
            }
        }
    }
    if (form.busy) Typography { +Strings.loading }
    form.message?.let { Typography { +it } }
}
