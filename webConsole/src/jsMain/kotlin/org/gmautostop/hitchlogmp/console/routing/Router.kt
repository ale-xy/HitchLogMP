package org.gmautostop.hitchlogmp.console.routing

import kotlinx.browser.window
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Current route, synced with `location.hash` (back/forward buttons and links work). */
class Router {
    val route: StateFlow<ConsoleRoute>
        field = MutableStateFlow(ConsoleRoute.parse(window.location.hash))

    init {
        window.addEventListener("hashchange", {
            route.value = ConsoleRoute.parse(window.location.hash)
        })
    }

    fun navigate(to: ConsoleRoute) {
        // Fires hashchange, which updates [route].
        window.location.hash = ConsoleRoute.toHash(to)
    }
}
