package org.gmautostop.hitchlogmp.console.routing

/**
 * Console screens. A new screen = a new route here + a branch in `ConsoleScreen` (ui/App.kt).
 *
 * URLs are hash-based (`#/races`): Firebase Hosting serves index.html for any path anyway, but the
 * hash keeps links working when the console is opened from a file or a dev server without rewrites.
 */
sealed interface ConsoleRoute {
    val path: String

    /** Races the user manages (organizer or arbiter). */
    data object Races : ConsoleRoute {
        override val path = "/races"
    }

    /** Settings of one race: status, public page, arbiters, deletion. */
    data class RaceSettings(val raceId: String) : ConsoleRoute {
        override val path = "/races/$raceId/settings"
    }

    /** The signed-in user's own chronicles (the first console screen; no link in the menu yet). */
    data object Logs : ConsoleRoute {
        override val path = "/logs"
    }

    /** Legend editing screen for a race. */
    data class Legend(val raceId: String) : ConsoleRoute {
        override val path = "/races/$raceId/legend"
    }

    companion object {
        val Default: ConsoleRoute = Races

        private val raceIdPattern = Regex("[A-Za-z0-9_-]+")

        /**
         * `#/races`, `/races/{id}/settings`, `/races/{id}/legend` or `races` → route; empty or unknown → [Default].
         * `/races/{id}` opens the race's settings (its only section so far).
         */
        fun parse(hash: String): ConsoleRoute {
            val segments = hash.removePrefix("#").trim('/').split('/').filter { it.isNotEmpty() }
            return when {
                segments == listOf("races") -> Races
                segments == listOf("logs") -> Logs
                segments.size == 3 && segments[0] == "races" && raceIdPattern.matches(segments[1]) &&
                    segments[2] == "legend" -> Legend(segments[1])
                segments.size in 2..3 && segments[0] == "races" && raceIdPattern.matches(segments[1]) &&
                    (segments.size == 2 || segments[2] == "settings") -> RaceSettings(segments[1])
                else -> Default
            }
        }

        fun toHash(route: ConsoleRoute): String = "#${route.path}"
    }
}
