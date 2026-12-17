package org.gmautostop.hitchlogmp.console.access

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.await
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import org.gmautostop.hitchlogmp.console.Strings
import org.gmautostop.hitchlogmp.console.chronicles.getFunctions
import org.gmautostop.hitchlogmp.console.chronicles.httpsCallable
import org.gmautostop.hitchlogmp.domain.logic.InviteCode
import org.gmautostop.hitchlogmp.domain.model.race.InviteCodeOwner
import org.gmautostop.hitchlogmp.domain.repository.ProfileRepository
import org.gmautostop.hitchlogmp.domain.repository.Response
import kotlin.js.json

internal data class OrganizerForm(
    val input: String = "",
    val owner: InviteCodeOwner? = null,
    val busy: Boolean = false,
    val message: String? = null,
)

internal class OrganizerStore(
    private val scope: CoroutineScope,
    private val profiles: ProfileRepository,
    private val assign: suspend (String, String) -> Unit = { code, uid ->
        val call = httpsCallable(getFunctions(js("undefined"), "europe-west1"), "assignOrganizer")
        call(json("code" to code, "targetUid" to uid)).await()
    },
) {
    val form: StateFlow<OrganizerForm>
        field = MutableStateFlow(OrganizerForm())

    fun edit(input: String) {
        if (!form.value.busy) form.value = OrganizerForm(input)
    }

    fun find() = runAction { current ->
        val code = InviteCode.normalize(current.input)
        if (code == null) return@runAction current.copy(message = Strings.codeUnknown)
        val result = profiles.findUserByCode(code).first { it !is Response.Loading }
        check(result is Response.Success)
        current.copy(owner = result.data, message = if (result.data == null) Strings.codeUnknown else null)
    }

    fun confirm() = runAction { current ->
        val owner = current.owner ?: return@runAction current
        assign(requireNotNull(InviteCode.normalize(current.input)), owner.uid)
        OrganizerForm(message = Strings.organizerGranted)
    }

    fun issue(replace: Boolean) = runAction { current ->
        val operation = if (replace) profiles.reissueInviteCode() else profiles.ensureInviteCode()
        check(operation.first { it !is Response.Loading } is Response.Success)
        current.copy(message = null)
    }

    private fun runAction(action: suspend (OrganizerForm) -> OrganizerForm) {
        val current = form.value
        if (current.busy) return
        form.value = current.copy(busy = true, message = null)
        scope.launch {
            form.value = try {
                action(current)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                // A rejected Firebase JS promise can contain a native Error, not a Kotlin Exception.
                OrganizerForm(current.input, message = Strings.accountFailure)
            }
        }
    }
}
