package org.gmautostop.hitchlogmp.console.access

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.gmautostop.hitchlogmp.console.session.ConsoleAuth
import org.gmautostop.hitchlogmp.domain.repository.ProfileRepository
import org.gmautostop.hitchlogmp.domain.repository.Response

/** The name given in the email registration form, saved before the first invite code (3.17 p. 3). */
sealed interface NameSetup {
    data object Idle : NameSetup

    /** The account is being created or its name saved: the code waits, so `userCodes` gets the name. */
    data object Saving : NameSetup

    /** Saving the registration name of [uid] failed. No code until it is retried or changed in «Твоё имя». */
    data class Failed(val uid: String, val name: String) : NameSetup
}

sealed interface LoginName {
    data object Loading : LoginName
    data object Ready : LoginName
    data object Error : LoginName
    data class Required(val draft: String? = null) : LoginName
}

/** Account name: the registration name before the code and the «Твоё имя» dialog. One per page. */
class AccountNameStore(
    private val auth: ConsoleAuth,
    private val profiles: ProfileRepository,
    private val scope: CoroutineScope,
) {
    val setup: StateFlow<NameSetup>
        field = MutableStateFlow<NameSetup>(NameSetup.Idle)

    /** Wait for registration and the repository session before opening private routes. */
    suspend fun checkLoginName(uid: String, providerName: String?): LoginName {
        val registration = setup.first { it != NameSetup.Saving }
        auth.repositoryUserIds.first { it == uid }
        if (registration is NameSetup.Failed && registration.uid == uid) {
            return LoginName.Required(registration.name)
        }
        val result = profiles.observeProfile().first { it !is Response.Loading }
        if (result !is Response.Success) return LoginName.Error
        val profile = result.data
        if (profile != null && profile.uid != uid) return LoginName.Error
        if (!profile?.displayName.isNullOrBlank()) return LoginName.Ready
        val name = providerName?.trim()?.takeIf { it.isNotEmpty() } ?: return LoginName.Required()
        return if (save(name)) LoginName.Ready else LoginName.Required(name)
    }

    /** Called before the account is created: the session switches the screen before the name is saved. */
    fun beginRegistration() {
        setup.value = NameSetup.Saving
    }

    /** The account was not created. */
    fun cancelRegistration() {
        setup.update { if (it == NameSetup.Saving) NameSetup.Idle else it }
    }

    /** The account exists: saves [name] as soon as the repositories see the new user. */
    fun completeRegistration(name: String) {
        scope.launch {
            val uid = auth.users.first { it != null && !it.isAnonymous }!!.id
            auth.repositoryUserIds.first { it == uid }
            setup.value = if (write(name)) NameSetup.Idle else NameSetup.Failed(uid, name)
        }
    }

    /** Saves a failed registration name again («Повторить» on «Нет доступа»). */
    fun retry() {
        val failed = setup.value as? NameSetup.Failed ?: return
        setup.value = NameSetup.Saving
        scope.launch {
            var saved = false
            try {
                saved = write(failed.name)
            } finally {
                setup.update {
                    if (it != NameSetup.Saving) it else if (saved) NameSetup.Idle else failed
                }
            }
        }
    }

    /**
     * «Твоё имя»: saves the trimmed [name] in the profile and the code document. False on a write
     * error. A saved name replaces a failed registration name, so the code can be issued.
     */
    suspend fun save(name: String): Boolean {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return false
        val saved = write(trimmed)
        if (saved) setup.update { if (it is NameSetup.Failed) NameSetup.Idle else it }
        return saved
    }

    private suspend fun write(name: String): Boolean = try {
        profiles.saveDisplayName(name).first { it !is Response.Loading } is Response.Success
    } catch (e: CancellationException) {
        throw e
    } catch (_: Throwable) {
        false
    }
}

/** State of the «Твоё имя» dialog. */
data class NameDialogState(
    val value: String,
    val saving: Boolean = false,
    /** The last save failed: the dialog stays open with the typed name. */
    val failed: Boolean = false,
    val done: Boolean = false,
) {
    /** Empty names are not saved (design: «Укажи имя», Save disabled). */
    val blank: Boolean get() = value.isBlank()
}

/** «Твоё имя» dialog, prefilled with [current]. Lives as long as the dialog ([scope]). */
class NameDialogStore(
    current: String?,
    private val names: AccountNameStore,
    private val scope: CoroutineScope,
) {
    val state: StateFlow<NameDialogState>
        field = MutableStateFlow(NameDialogState(current.orEmpty()))

    fun edit(value: String) = state.update { if (it.saving) it else it.copy(value = value, failed = false) }

    fun submit() {
        val form = state.value
        if (form.saving || form.blank || form.done) return
        state.update { it.copy(saving = true, failed = false) }
        scope.launch {
            val saved = names.save(form.value)
            state.update { it.copy(saving = false, failed = !saved, done = saved) }
        }
    }
}
