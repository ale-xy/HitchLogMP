package org.gmautostop.hitchlogmp.console.routing

/**
 * Console screens. A new screen = a new route here + a branch in `ConsoleScreen` (ui/App.kt).
 *
 * URLs are hash-based (`#/logs`): Firebase Hosting serves index.html for any path anyway, but the
 * hash keeps links working when the console is opened from a file or a dev server without rewrites.
 */
sealed interface ConsoleRoute {
    val path: String

    /** The signed-in user's chronicles. */
    data object Logs : ConsoleRoute {
        override val path = "/logs"
    }

    companion object {
        val Default: ConsoleRoute = Logs

        private val all: List<ConsoleRoute> = listOf(Logs)

        /** `#/logs`, `/logs` or `logs` → route; empty or unknown → [Default]. */
        fun parse(hash: String): ConsoleRoute {
            val path = "/" + hash.removePrefix("#").trim('/')
            return all.firstOrNull { it.path == path } ?: Default
        }

        fun toHash(route: ConsoleRoute): String = "#${route.path}"
    }
}
