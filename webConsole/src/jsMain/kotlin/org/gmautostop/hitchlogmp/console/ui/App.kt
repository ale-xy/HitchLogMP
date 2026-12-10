package org.gmautostop.hitchlogmp.console.ui

import mui.material.CssBaseline
import mui.material.styles.ThemeProvider
import org.gmautostop.hitchlogmp.console.di.inject
import org.gmautostop.hitchlogmp.console.routing.ConsoleRoute
import org.gmautostop.hitchlogmp.console.routing.Router
import org.gmautostop.hitchlogmp.console.session.SessionState
import org.gmautostop.hitchlogmp.console.session.SessionStore
import org.gmautostop.hitchlogmp.console.ui.logs.LogsScreen
import org.gmautostop.hitchlogmp.console.ui.signin.SignInScreen
import org.gmautostop.hitchlogmp.console.ui.theme.consoleTheme
import react.FC

/** Root: theme + session gate. */
val App = FC {
    ThemeProvider {
        theme = consoleTheme
        CssBaseline()
        SessionGate()
    }
}

/** Not signed in → sign-in form; signed in → console layout with the current screen. */
private val SessionGate = FC {
    val sessionStore = inject<SessionStore>()
    when (val session = useStateFlow(sessionStore.state)) {
        SessionState.Initializing -> FullScreenLoader()
        SessionState.SignedOut -> SignInScreen()
        is SessionState.SignedIn -> ConsoleLayout {
            email = session.email
            onSignOut = sessionStore::signOut
            ConsoleScreen()
        }
    }
}

/** Screen of the current route. New screens are added here. */
private val ConsoleScreen = FC {
    val router = inject<Router>()
    when (useStateFlow(router.route)) {
        ConsoleRoute.Logs -> LogsScreen()
    }
}
