package org.gmautostop.hitchlogmp.console.ui

import mui.material.CssBaseline
import mui.material.styles.ThemeProvider
import org.gmautostop.hitchlogmp.console.Strings
import org.gmautostop.hitchlogmp.console.access.AccessState
import org.gmautostop.hitchlogmp.console.access.AccessStore
import org.gmautostop.hitchlogmp.console.access.AccountNameStore
import org.gmautostop.hitchlogmp.console.access.LoginName
import org.gmautostop.hitchlogmp.console.ui.access.NameDialog
import org.gmautostop.hitchlogmp.console.ui.access.accountDialog
import org.gmautostop.hitchlogmp.console.ui.access.action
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
import kotlinx.coroutines.delay
import org.gmautostop.hitchlogmp.console.ui.access.AccessGrantedScreen
import org.gmautostop.hitchlogmp.console.ui.access.useAccount
import react.useEffect
import react.useState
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
        is SessionState.SignedIn -> NameGate {
            sessionInfo = session
            key = react.Key(session.userId)
            onSignOut = sessionStore::signOut
        }
    }
}

private external interface NameGateProps : Props {
    var sessionInfo: SessionState.SignedIn
    var onSignOut: () -> Unit
}

private val NameGate = FC<NameGateProps> { props ->
    val session = props.sessionInfo
    val names = inject<AccountNameStore>()
    val (status, setStatus) = useState<LoginName>(LoginName.Loading)
    val (attempt, setAttempt) = useState(0)
    useEffect(session.userId, attempt) {
        setStatus(LoginName.Loading)
        setStatus(names.checkLoginName(session.userId, session.displayName))
    }
    when (status) {
        LoginName.Loading -> FullScreenLoader()
        LoginName.Error -> accountDialog("name", Strings.profileLoadFailed, {}) {
            react.dom.html.ReactHTML.h2 { +Strings.profileLoadFailed }
            action(Strings.signOut, click = props.onSignOut)
            action(Strings.retry, "btn fill") { setAttempt(attempt + 1) }
        }
        is LoginName.Required -> NameDialog {
            current = status.draft
            onSignOut = props.onSignOut
            onClose = { setStatus(LoginName.Ready) }
        }
        LoginName.Ready -> AccessGate {
            userId = session.userId
            userLabel = session.email ?: session.userId
            onSignOut = props.onSignOut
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
    /** Display name, falling back to the email. */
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
    val account = useAccount()
    val label = account.name ?: props.userLabel
    val (wasDenied, setWasDenied) = useState(false)
    useEffect(access is AccessState.Denied, access is AccessState.Granted) {
        if (access is AccessState.Denied) setWasDenied(true)
        if (access is AccessState.Granted && wasDenied) {
            delay(1500)
            setWasDenied(false)
        }
    }
    when (access) {
        AccessState.Loading -> FullScreenLoader()
        AccessState.Denied, is AccessState.Error -> NoAccessScreen {
            userLabel = label
            email = account.email?.takeIf { it != label }
            name = account.name
            onSignOut = props.onSignOut
            error = (access as? AccessState.Error)?.let { Strings.consoleError(it.error) }
        }
        is AccessState.Granted -> if (wasDenied) {
            AccessGrantedScreen {
                userLabel = label
                organizer = access.isOrganizer
            }
        } else ConsoleScreen {
            managedRaces = access.managedRaces
            userId = props.userId
            userLabel = label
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
