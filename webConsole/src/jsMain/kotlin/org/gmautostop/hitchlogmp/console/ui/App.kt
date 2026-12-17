package org.gmautostop.hitchlogmp.console.ui

import mui.material.CssBaseline
import mui.material.styles.ThemeProvider
import org.gmautostop.hitchlogmp.console.Strings
import org.gmautostop.hitchlogmp.console.access.AccessState
import org.gmautostop.hitchlogmp.console.access.AccessStore
import org.gmautostop.hitchlogmp.console.di.inject
import org.gmautostop.hitchlogmp.console.routing.ConsoleRoute
import org.gmautostop.hitchlogmp.console.routing.Router
import org.gmautostop.hitchlogmp.console.session.SessionState
import org.gmautostop.hitchlogmp.console.session.SessionStore
import org.gmautostop.hitchlogmp.console.ui.access.NoAccessScreen
import org.gmautostop.hitchlogmp.console.ui.logs.LogsScreen
import org.gmautostop.hitchlogmp.console.ui.races.LegendScreen
import org.gmautostop.hitchlogmp.console.ui.participants.ParticipantsScreen
import org.gmautostop.hitchlogmp.console.ui.races.RaceSettingsScreen
import org.gmautostop.hitchlogmp.console.ui.races.RacesScreen
import org.gmautostop.hitchlogmp.console.ui.chronicles.ChronicleListScreen
import org.gmautostop.hitchlogmp.console.ui.chronicles.ChronicleScreen
import org.gmautostop.hitchlogmp.console.ui.signin.SignInScreen
import org.gmautostop.hitchlogmp.console.ui.publicrace.PublicChronicleScreen
import org.gmautostop.hitchlogmp.console.ui.publicrace.PublicRaceScreen
import org.gmautostop.hitchlogmp.console.ui.theme.consoleTheme
import org.gmautostop.hitchlogmp.domain.model.race.Race
import react.FC
import react.Props

/** Root: theme + session gate. */
val App = FC {
    ThemeProvider {
        theme = consoleTheme
        CssBaseline()
        RouteGate()
    }
}

/** Not signed in → sign-in form; signed in → access check by roles, then the current screen. */
private val SessionGate = FC {
    val sessionStore = inject<SessionStore>()
    when (val session = useStateFlow(sessionStore.state)) {
        SessionState.Initializing -> FullScreenLoader()
        SessionState.SignedOut -> SignInScreen()
        is SessionState.SignedIn -> AccessGate {
            key = react.Key(session.userId)
            userId = session.userId
            userLabel = session.email ?: session.userId
            onSignOut = sessionStore::signOut
        }
    }
}

/** Public routes do not initialize or wait for authentication or role checks. */
private val RouteGate = FC {
    val router = inject<Router>()
    when (val route = useStateFlow(router.route)) {
        is ConsoleRoute.PublicRace -> PublicRaceScreen {
            key = react.Key(route.raceId)
            raceId = route.raceId
            showChronicles = route.showChronicles
        }
        is ConsoleRoute.PublicChronicle -> PublicChronicleScreen {
            key = react.Key(route.path)
            raceId = route.raceId
            participantId = route.participantId
        }
        else -> SessionGate()
    }
}

/** The signed-in user and what they may do; passed to every console screen. */
external interface ConsoleScreenProps : Props {
    var managedRaces: List<Race>
    var userId: String
    /** Shown in the top bar and «Вы вошли как …»: the email (no display name in the session yet). */
    var userLabel: String
    var onSignOut: () -> Unit
    /** May create races. */
    var isOrganizer: Boolean
}

fun ConsoleScreenProps.copyFrom(other: ConsoleScreenProps) {
    managedRaces = other.managedRaces
    userId = other.userId
    userLabel = other.userLabel
    onSignOut = other.onSignOut
    isOrganizer = other.isOrganizer
}

/** Organizers and race managers get the console; anyone else — «Нет доступа» (design: NoAccess). */
private val AccessGate = FC<ConsoleScreenProps> { props ->
    val accessStore = inject<AccessStore>()
    val access = useFlow(props.userId, AccessState.Loading as AccessState) { accessStore.observe(props.userId) }
    when (access) {
        AccessState.Loading -> FullScreenLoader()
        AccessState.Denied -> NoAccessScreen {
            userLabel = props.userLabel
            onSignOut = props.onSignOut
            error = null
        }
        is AccessState.Error -> NoAccessScreen {
            userLabel = props.userLabel
            onSignOut = props.onSignOut
            error = Strings.consoleError(access.error)
        }
        is AccessState.Granted -> ConsoleScreen {
            managedRaces = access.managedRaces
            userId = props.userId
            userLabel = props.userLabel
            onSignOut = props.onSignOut
            isOrganizer = access.isOrganizer
        }
    }
}

/** Screen of the current route. New screens are added here. */
private val ConsoleScreen = FC<ConsoleScreenProps> { props ->
    val router = inject<Router>()
    when (val route = useStateFlow(router.route)) {
        ConsoleRoute.Races -> RacesScreen { copyFrom(props) }
        is ConsoleRoute.Legend -> LegendScreen {
            copyFrom(props)
            raceId = route.raceId
        }
        is ConsoleRoute.RaceSettings -> RaceSettingsScreen {
            copyFrom(props)
            raceId = route.raceId
        }
        is ConsoleRoute.ChronicleList -> ChronicleListScreen {
            key = react.Key(route.path)
            copyFrom(props)
            raceId = route.raceId
        }
        is ConsoleRoute.Chronicle -> ChronicleScreen {
            key = react.Key(route.path)
            copyFrom(props)
            raceId = route.raceId
            participantId = route.participantId
        }
        is ConsoleRoute.Participants -> ParticipantsScreen {
            copyFrom(props)
            raceId = route.raceId
        }
        ConsoleRoute.Logs -> ConsoleLayout {
            userLabel = props.userLabel
            onSignOut = props.onSignOut
            mobileTitle = Strings.logsTitle
            mobileSubtitle = null
            navigation = null
            navigationLabel = Strings.sectionsLabel
            mobileMenu = false
            LogsScreen()
        }
        else -> ConsoleLayout {
            userLabel = props.userLabel
            onSignOut = props.onSignOut
            mobileTitle = Strings.racesTitle
            mobileSubtitle = null
            navigation = null
            navigationLabel = Strings.sectionsLabel
            mobileMenu = false
            RacesScreen { copyFrom(props) }
        }
    }
}
