package org.gmautostop.hitchlogmp.console.ui.access

import kotlinx.coroutines.MainScope
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import org.gmautostop.hitchlogmp.console.Strings
import org.gmautostop.hitchlogmp.console.access.NameDialogStore
import org.gmautostop.hitchlogmp.console.di.inject
import org.gmautostop.hitchlogmp.console.ui.useDraftText
import org.gmautostop.hitchlogmp.console.ui.useIsDesktop
import org.gmautostop.hitchlogmp.console.ui.useStateFlow
import react.FC
import react.Props
import react.dom.html.ReactHTML.div
import react.dom.html.ReactHTML.input
import react.dom.html.ReactHTML.label
import react.dom.html.ReactHTML.p
import react.useEffect
import react.useMemo
import web.cssom.ClassName

internal external interface NameDialogProps : Props {
    /** Current name; empty field when there is none. */
    var current: String?
    var onSignOut: (() -> Unit)?
    var onClose: () -> Unit
}

/** «Твоё имя» (design: NameDialog, m-NameDialog). A write error keeps it open with the typed name. */
internal val NameDialog = FC<NameDialogProps> { props ->
    val desktop = useIsDesktop()
    val scope = useMemo(Unit) { MainScope() }
    useEffect(scope) {
        try {
            awaitCancellation()
        } finally {
            scope.cancel()
        }
    }
    val store = useMemo(scope) { NameDialogStore(props.current, inject(), scope) }
    val form = useStateFlow(store.state)
    val (draft, changeDraft) = useDraftText(form.value)
    useEffect(form.done) { if (form.done) props.onClose() }
    val signOut = props.onSignOut
    val close = { if (signOut == null && !form.saving) props.onClose() }
    accountDialog("name", Strings.nameDialogTitle, close) {
        if (signOut == null) panelTitle(Strings.nameDialogTitle, desktop, close)
        else react.dom.html.ReactHTML.h2 { className = ClassName("dt"); +Strings.nameDialogTitle }
        div {
            className = ClassName("dc")
            p { className = ClassName("dp"); +Strings.nameDialogHint }
            div {
                div {
                    className = ClassName(when {
                        form.blank -> "field bad"
                        form.saving -> "field off"
                        else -> "field"
                    })
                    label { htmlFor = web.dom.ElementId("account-name"); +Strings.nameLabel }
                    input {
                        id = web.dom.ElementId("account-name")
                        asDynamic().autoComplete = "name"
                        disabled = form.saving
                        value = draft
                        asDynamic()["aria-invalid"] = form.blank
                        onChange = { event ->
                            val text = event.target.value
                            changeDraft(text)
                            store.edit(text)
                        }
                        onKeyDown = { event ->
                            if (event.key == "Enter") {
                                event.preventDefault()
                                store.submit()
                            }
                        }
                    }
                }
                if (form.failed) div {
                    className = ClassName("help bad")
                    asDynamic().role = "alert"
                    +Strings.nameSaveFailed
                }
                if (form.blank) div {
                    className = ClassName("help bad")
                    asDynamic().role = "alert"
                    +Strings.nameRequired
                }
            }
        }
        div {
            className = ClassName("da")
            if (signOut != null) action(Strings.signOut, blocked = form.saving, click = signOut)
            else if (desktop) action(Strings.cancel, blocked = form.saving, click = close)
            action(
                Strings.save,
                if (desktop) "btn fill" else "btn fill lg",
                blocked = form.saving || form.blank,
            ) { store.submit() }
        }
    }
}
