package org.gmautostop.hitchlogmp.data

import org.gmautostop.hitchlogmp.domain.LinkResult

/** Maps Firebase popup outcomes that need special UI handling; null means surface the error. */
internal fun googlePopupLinkResultForCode(code: String?): LinkResult? = when (code) {
    "auth/credential-already-in-use", "auth/email-already-in-use",
    "auth/account-exists-with-different-credential" -> LinkResult.ALREADY_IN_USE
    "auth/popup-closed-by-user", "auth/cancelled-popup-request" -> LinkResult.CANCELLED
    else -> null
}
