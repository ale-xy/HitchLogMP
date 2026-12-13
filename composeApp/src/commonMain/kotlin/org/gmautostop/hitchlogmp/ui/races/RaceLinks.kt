package org.gmautostop.hitchlogmp.ui.races

private val webLink = Regex(
    """https?://[^\s/?#@:\\]+(?::[0-9]{1,5})?(?:[/?#][^\s\\]*)?""",
    RegexOption.IGNORE_CASE,
)

internal fun openMapLink(raw: String, open: (String) -> Unit): Boolean {
    val url = raw.trim()
    return webLink.matches(url) && tryOpenLink(url, open)
}

internal fun tryOpenLink(uri: String, open: (String) -> Unit): Boolean = try {
    open(uri)
    true
} catch (_: IllegalArgumentException) {
    // Compose UriHandler throws when the platform has no app for this URI.
    false
}
