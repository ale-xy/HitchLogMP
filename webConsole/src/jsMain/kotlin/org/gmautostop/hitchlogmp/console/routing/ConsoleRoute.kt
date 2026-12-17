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

    /** Participants of one race: crews, accounts, publication. */
    data class Participants(val raceId: String) : ConsoleRoute {
        override val path = "/races/$raceId/participants"
    }

    /** The signed-in user's own chronicles (the first console screen; no link in the menu yet). */
    data object Logs : ConsoleRoute {
        override val path = "/logs"
    }

    /** Public race snapshot page; intentionally available before the session and role gates. */
    data class PublicRace(val raceId: String, val showChronicles: Boolean = false) : ConsoleRoute {
        override val path = if (showChronicles) "/r/$raceId/chronicles" else "/r/$raceId"
    }

    data class PublicChronicle(val raceId: String, val participantId: String) : ConsoleRoute {
        override val path = "/r/$raceId/chronicles/$participantId"
    }

    /** Legend editing screen for a race. */
    data class Legend(val raceId: String) : ConsoleRoute {
        override val path = "/races/$raceId/legend"
    }

    /** Race chronicles list for arbiters (design: ChronicleList / m-ChronicleList). */
    data class ChronicleList(val raceId: String) : ConsoleRoute {
        override val path = "/races/$raceId/chronicles"
    }

    /** Single crew's chronicle view for arbiters (design: Chronicle / ChronicleNoLog / m-Chronicle / m-ChronicleNoLog). */
    data class Chronicle(val raceId: String, val participantId: String) : ConsoleRoute {
        override val path = "/races/$raceId/chronicles/$participantId"
    }

    companion object {
        val Default: ConsoleRoute = Races

        private val raceIdPattern = Regex("[A-Za-z0-9_-]+")

        /**
         * `#/races`, `/races/{id}/settings`, `/races/{id}/legend`, `/races/{id}/participants`, `/races/{id}/chronicles`, `/races/{id}/chronicles/{participantId}`
         * or `races` → route; empty or unknown → [Default].
         * `/races/{id}` opens the race's settings (for backward compatibility).
         */
        fun parse(hash: String): ConsoleRoute {
            val segments = hash.removePrefix("#").trim('/').split('/').filter { it.isNotEmpty() }
            return when {
                segments == listOf("races") -> Races
                segments == listOf("logs") -> Logs
                segments.size == 2 && segments[0] == "r" && raceIdPattern.matches(segments[1]) -> PublicRace(segments[1])
                segments.size == 3 && segments[0] == "r" && raceIdPattern.matches(segments[1]) &&
                    segments[2] == "chronicles" -> PublicRace(segments[1], showChronicles = true)
                segments.size == 4 && segments[0] == "r" && raceIdPattern.matches(segments[1]) &&
                    segments[2] == "chronicles" && raceIdPattern.matches(segments[3]) ->
                    PublicChronicle(segments[1], segments[3])
                segments.size == 3 && segments[0] == "races" && raceIdPattern.matches(segments[1]) &&
                    segments[2] == "legend" -> Legend(segments[1])
                segments.size == 3 && segments[0] == "races" && raceIdPattern.matches(segments[1]) &&
                    segments[2] == "participants" -> Participants(segments[1])
                segments.size in 2..3 && segments[0] == "races" && raceIdPattern.matches(segments[1]) &&
                    (segments.size == 2 || segments[2] == "settings") -> RaceSettings(segments[1])
                segments.size == 3 && segments[0] == "races" && raceIdPattern.matches(segments[1]) &&
                    segments[2] == "chronicles" -> ChronicleList(segments[1])
                segments.size == 4 && segments[0] == "races" && raceIdPattern.matches(segments[1]) &&
                    segments[2] == "chronicles" && raceIdPattern.matches(segments[3]) ->
                    Chronicle(segments[1], segments[3])
                else -> Default
            }
        }

        fun toHash(route: ConsoleRoute): String = "#${route.path}"
    }
}
