package org.gmautostop.hitchlogmp.ui.profile

/** Dialogs of linking an account (design RcAccountLinkEmail: progress, conflict, error). */
sealed interface LinkDialog {
    data object None : LinkDialog
    /** «Привязываем Google-аккаунт…» (Google only). */
    data object Progress : LinkDialog
    /** The email / Google account belongs to another account. */
    data class Conflict(val isGoogle: Boolean) : LinkDialog
    data class Error(val isNetwork: Boolean) : LinkDialog
    /** Link succeeded but email verification send failed — offer to retry sending. */
    data object EmailVerificationFailed : LinkDialog
}

/** Design: «Нет подключения…» for network failures, «Что-то пошло не так…» for all others. */
internal fun Throwable.isNetworkFailure(): Boolean {
    val text = message?.lowercase().orEmpty()
    return listOf("network", "connection", "timeout", "offline", "unreachable").any { it in text }
}
