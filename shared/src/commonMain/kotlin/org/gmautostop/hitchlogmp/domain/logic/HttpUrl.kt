package org.gmautostop.hitchlogmp.domain.logic

private val httpAuthority = Regex("^(\\[[0-9A-Fa-f:]+\\]|[A-Za-z0-9](?:[A-Za-z0-9.-]*[A-Za-z0-9])?)(?::(\\d{1,5}))?$")

fun isHttpUrl(value: String): Boolean {
    if (!value.startsWith("http://", true) && !value.startsWith("https://", true)) return false
    if (value.any { it.isWhitespace() || it == '\\' }) return false
    val authority = value.substringAfter("://").takeWhile { it != '/' && it != '?' && it != '#' }
    if (authority.isBlank() || authority.contains('@')) return false
    val authorityMatch = httpAuthority.matchEntire(authority) ?: return false
    val host = authorityMatch.groupValues[1]
    if (!host.startsWith("[")) {
        val labels = host.split('.')
        if (labels.any { it.isEmpty() || it.startsWith('-') || it.endsWith('-') }) return false
    }
    return authorityMatch.groupValues[2].toIntOrNull()?.let { it in 1..65535 } ?: authorityMatch.groupValues[2].isEmpty()
}
