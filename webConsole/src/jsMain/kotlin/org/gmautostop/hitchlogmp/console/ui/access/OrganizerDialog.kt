package org.gmautostop.hitchlogmp.console.ui.access

import kotlinx.coroutines.MainScope
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import mui.material.CircularProgress
import org.gmautostop.hitchlogmp.console.Strings
import org.gmautostop.hitchlogmp.console.access.OrganizerForm
import org.gmautostop.hitchlogmp.console.access.OrganizerStore
import org.gmautostop.hitchlogmp.console.di.inject
import org.gmautostop.hitchlogmp.console.races.initialsOf
import org.gmautostop.hitchlogmp.console.ui.useDraftText
import org.gmautostop.hitchlogmp.console.ui.useIsDesktop
import org.gmautostop.hitchlogmp.console.ui.useStateFlow
import react.ChildrenBuilder
import react.FC
import react.dom.html.ReactHTML.button
import react.dom.html.ReactHTML.div
import react.dom.html.ReactHTML.h2
import react.dom.html.ReactHTML.input
import react.dom.html.ReactHTML.label
import react.dom.html.ReactHTML.p
import react.dom.html.ReactHTML.span
import react.useEffect
import react.useMemo
import web.cssom.ClassName

internal val OrganizerDialog = FC<AccountDialogProps> { props ->
    val desktop = useIsDesktop()
    val scope = useMemo(Unit) { MainScope() }
    useEffect(scope) {
        try {
            awaitCancellation()
        } finally {
            scope.cancel()
        }
    }
    val store = useMemo(scope) { OrganizerStore(scope, inject()) }
    val form = useStateFlow(store.form)
    val (draft, changeDraft) = useDraftText(form.input)
    val close = { if (!form.busy) props.onClose() }
    accountDialog("organizer", Strings.addOrganizer, close) {
        panelTitle(Strings.addOrganizer, desktop, close)
        val granted = form.grantedName
        if (granted != null) {
            div {
                className = ClassName("dc success")
                span { className = ClassName("okring"); icon(AccountIcon.Success, 32) }
                h2 { +Strings.newOrganizer(granted) }
                p { className = ClassName("dp"); +Strings.organizerResult }
            }
            div {
                className = ClassName("da finished")
                action(Strings.addAnother) { store.edit("") }
                action(Strings.done, "btn fill", click = close)
            }
        } else {
            div {
                className = ClassName("dc")
                p { className = ClassName("dp"); +Strings.organizerInstruction }
                val invalid = form.message == Strings.codeUnknown
                div {
                    className = ClassName("search")
                    div {
                        className = ClassName(when {
                            invalid -> "field bad"
                            form.busy -> "field off"
                            else -> "field"
                        })
                        label { htmlFor = web.dom.ElementId("organizer-code"); +Strings.targetCode }
                        input {
                            id = web.dom.ElementId("organizer-code")
                            className = ClassName("mono")
                            placeholder = Strings.inviteCodePlaceholder
                            disabled = form.busy
                            value = draft
                            asDynamic()["aria-invalid"] = invalid
                            onChange = { event ->
                                val text = event.target.value
                                changeDraft(text)
                                store.edit(text)
                            }
                            onKeyDown = { event ->
                                if (event.key == "Enter") {
                                    event.preventDefault()
                                    store.find()
                                }
                            }
                        }
                        if (invalid) div {
                            className = ClassName("help bad")
                            asDynamic().role = "alert"
                            +Strings.codeUnknown
                        }
                    }
                    action(Strings.find, "btn out", blocked = form.busy) { store.find() }
                }
                candidate(form)
            }
            div {
                className = ClassName("da")
                if (desktop) action(Strings.cancel, blocked = form.busy, click = close)
                if (form.assigning) {
                    button {
                        className = ClassName("btn fill")
                        disabled = true
                        CircularProgress { asDynamic().size = 18; asDynamic().color = "inherit" }
                        +Strings.assigning
                    }
                } else action(
                    if (form.message == Strings.accountFailure && form.owner != null) Strings.retry else Strings.confirmOrganizer,
                    "btn fill",
                    blocked = form.busy || form.owner == null,
                ) { store.confirm() }
            }
        }
    }
}

private fun ChildrenBuilder.candidate(form: OrganizerForm) {
    form.owner?.let { owner ->
        val name = owner.displayName.trim()
        div {
            className = ClassName("person")
            span {
                className = ClassName("av")
                +initialsOf(name)
            }
            div {
                span { +name.ifBlank { Strings.unnamedOwner } }
                span { className = ClassName("muted"); +Strings.accountFound }
            }
        }
        val warning = name.isEmpty()
        div {
            className = ClassName(if (warning) "alert warn" else "alert info")
            icon(if (warning) AccountIcon.Warning else AccountIcon.Info, 22)
            div { +(if (warning) Strings.noNameWarning else Strings.organizerPower) }
        }
    }
    form.message?.takeIf { it != Strings.codeUnknown }?.let {
        div {
            className = ClassName("alert err")
            asDynamic().role = "alert"
            icon(AccountIcon.Error, 22)
            div { +it }
        }
    }
}
