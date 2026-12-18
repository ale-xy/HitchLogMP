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
    val assigning: Boolean = false,
    val grantedName: String? = null,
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

    fun confirm() = runAction(assigning = true) { current ->
        val owner = current.owner ?: return@runAction current
        assign(requireNotNull(InviteCode.normalize(current.input)), owner.uid)
        OrganizerForm(message = Strings.organizerGranted, grantedName = owner.displayName.trim())
    }

    private fun runAction(
        assigning: Boolean = false,
        action: suspend (OrganizerForm) -> OrganizerForm,
    ) {
        val current = form.value
        if (current.busy) return
        form.value = current.copy(busy = true, assigning = assigning, message = null)
        scope.launch {
            form.value = try {
                action(current)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                // A network failure allows retry. Stale codes must be looked up again.
                val code = e.asDynamic().code as? String
                if (assigning && (code == "functions/unavailable" || code == "functions/deadline-exceeded")) {
                    current.copy(message = Strings.accountFailure)
                } else {
                    val message = if (code == "functions/failed-precondition") Strings.codeUnknown
                    else if (assigning) Strings.accountFailure else Strings.checkNetwork
                    OrganizerForm(current.input, message = message)
                }
            }
        }
    }
}
