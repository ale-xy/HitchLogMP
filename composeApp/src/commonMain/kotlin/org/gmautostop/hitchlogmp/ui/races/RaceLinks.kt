package org.gmautostop.hitchlogmp.ui.races

import org.gmautostop.hitchlogmp.domain.logic.isHttpUrl

private val phone = Regex("""\+?[0-9 ()-]+""")
private val telegram = Regex("""@([a-zA-Z0-9_]+)(?: в Telegram)?""", RegexOption.IGNORE_CASE)

/** Contacts are free text. A partial match must not turn an arbitrary note into a link. */
internal fun contactUri(contact: String): String? {
    val value = contact.trim()
    if (isHttpUrl(value)) return value
    if (value.startsWith("t.me/", ignoreCase = true) && value.length > 5) {
        return "https://$value".takeIf(::isHttpUrl)
    }
    telegram.matchEntire(value)?.let { return "https://t.me/${it.groupValues[1]}" }
    if (!phone.matches(value)) return null
    val digits = value.filter(Char::isDigit)
    if (digits.length !in 7..15) return null
    return if (value.startsWith('+')) "tel:+$digits" else "tel:$digits"
}

internal fun openMapLink(raw: String, open: (String) -> Unit): Boolean {
    val url = raw.trim()
    return isHttpUrl(url) && tryOpenLink(url, open)
}

internal fun tryOpenLink(uri: String, open: (String) -> Unit): Boolean = try {
    open(uri)
    true
} catch (_: IllegalArgumentException) {
    // Compose UriHandler throws when the platform has no app for this URI.
    false
}
