package org.gmautostop.hitchlogmp.ui

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.launch
import org.gmautostop.hitchlogmp.domain.repository.Repository
import org.gmautostop.hitchlogmp.domain.repository.Response
import org.gmautostop.hitchlogmp.data.AuthService
import org.gmautostop.hitchlogmp.data.FirestoreSyncTracker
import org.gmautostop.hitchlogmp.data.LastOpenedLogPreferences
import org.gmautostop.hitchlogmp.data.RecentSharedChronicles
import org.gmautostop.hitchlogmp.domain.model.HitchLogRecordType
import org.gmautostop.hitchlogmp.platformWindowInsetsPadding
import org.gmautostop.hitchlogmp.ui.auth.AuthScreen
import org.gmautostop.hitchlogmp.ui.auth.EmailLoginScreen
import org.gmautostop.hitchlogmp.ui.auth.EmailLoginViewModel
import org.gmautostop.hitchlogmp.ui.auth.EmailRegisterScreen
import org.gmautostop.hitchlogmp.ui.auth.EmailRegisterViewModel
import org.gmautostop.hitchlogmp.ui.auth.ForgotPasswordScreen
import org.gmautostop.hitchlogmp.ui.auth.ForgotPasswordSentScreen
import org.gmautostop.hitchlogmp.ui.auth.ForgotPasswordViewModel
import org.gmautostop.hitchlogmp.ui.designsystem.components.HLLoadingState
import org.gmautostop.hitchlogmp.ui.designsystem.components.HLSection
import org.gmautostop.hitchlogmp.ui.designsystem.theme.HLTheme
import org.gmautostop.hitchlogmp.ui.editlog.EditLogScreen
import org.gmautostop.hitchlogmp.ui.editlog.EditLogViewModel
import org.gmautostop.hitchlogmp.ui.history.LogHistoryScreen
import org.gmautostop.hitchlogmp.ui.history.LogHistoryViewModel
import org.gmautostop.hitchlogmp.ui.history.RecordHistoryScreen
import org.gmautostop.hitchlogmp.ui.history.RecordHistoryViewModel
import org.gmautostop.hitchlogmp.ui.hitchlog.HitchLogScreen
import org.gmautostop.hitchlogmp.ui.hitchlog.HitchLogViewModel
import org.gmautostop.hitchlogmp.ui.loglist.LogListScreen
import org.gmautostop.hitchlogmp.ui.loglist.LogListViewModel
import org.gmautostop.hitchlogmp.ui.profile.LinkEmailScreen
import org.gmautostop.hitchlogmp.ui.profile.LinkEmailViewModel
import org.gmautostop.hitchlogmp.ui.profile.ProfileScreen
import org.gmautostop.hitchlogmp.ui.profile.ProfileViewModel
import org.gmautostop.hitchlogmp.ui.recordedit.EditRecordScreen
import org.gmautostop.hitchlogmp.ui.recordedit.EditRecordViewModel
import org.gmautostop.hitchlogmp.ui.races.MyRacesRoot
import org.gmautostop.hitchlogmp.ui.races.RaceRoot
import org.gmautostop.hitchlogmp.ui.races.MyRacesViewModel
import org.gmautostop.hitchlogmp.ui.races.RaceDetailViewModel
import org.gmautostop.hitchlogmp.ui.sharing.ShareSettingsScreen
import org.gmautostop.hitchlogmp.ui.sharing.ShareSettingsViewModel
import org.gmautostop.hitchlogmp.ui.sharing.SharedChronicleListViewModel
import org.gmautostop.hitchlogmp.ui.sharing.SharedChronicleScreen
import org.gmautostop.hitchlogmp.ui.sharing.SharedChronicleViewModel
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

@Composable
fun HitchLogApp(navController: NavHostController, initialShareToken: String? = null) {
    val authService = koinInject<AuthService>()
    val currentUser by authService.currentUser.collectAsState()
    val home: Screen = if (currentUser != null) Screen.LogList else Screen.Auth
    val startDestination: Screen = initialShareToken?.let { Screen.SharedChronicle(token = it) } ?: home

    HLTheme {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background
        ) {
            NavHost(
                navController = navController,
                startDestination = startDestination,
                modifier = Modifier.platformWindowInsetsPadding()
            ) {
                composable<Screen.Auth> {
                    AuthScreen(
                        onAuthenticated = {
                            navController.navigate(Screen.LogList) {
                                popUpTo(Screen.Auth) { inclusive = true }
                            }
                        },
                        onNavigateToEmailLogin = {
                            navController.navigate(Screen.EmailLogin)
                        }
                    )
                }
                
                composable<Screen.EmailLogin> {
                    EmailLoginScreen(
                        onAuthenticated = {
                            navController.navigate(Screen.LogList) {
                                popUpTo(Screen.Auth) { inclusive = true }
                            }
                        },
                        onNavigateBack = { navController.navigateUp() },
                        onNavigateToRegister = { navController.navigate(Screen.EmailRegister) },
                        onNavigateToForgotPassword = { navController.navigate(Screen.ForgotPassword) },
                        viewModel = koinViewModel<EmailLoginViewModel>()
                    )
                }
                
                composable<Screen.EmailRegister> {
                    EmailRegisterScreen(
                        onAuthenticated = {
                            navController.navigate(Screen.LogList) {
                                popUpTo(Screen.Auth) { inclusive = true }
                            }
                        },
                        onNavigateBack = { navController.navigateUp() },
                        onNavigateToLogin = { navController.navigateUp() },
                        viewModel = koinViewModel<EmailRegisterViewModel>()
                    )
                }
                
                composable<Screen.ForgotPassword> {
                    ForgotPasswordScreen(
                        onNavigateBack = { navController.navigateUp() },
                        onEmailSent = { email ->
                            navController.navigate(Screen.ForgotPasswordSent(email))
                        },
                        viewModel = koinViewModel<ForgotPasswordViewModel>()
                    )
                }
                
                composable<Screen.ForgotPasswordSent> { backStackEntry ->
                    val forgotPasswordSent: Screen.ForgotPasswordSent = backStackEntry.toRoute()
                    ForgotPasswordSentScreen(
                        email = forgotPasswordSent.email,
                        onNavigateToAuth = {
                            navController.navigate(Screen.Auth) {
                                popUpTo(Screen.Auth) { inclusive = true }
                            }
                        }
                    )
                }
                
                composable<Screen.LogList> {
                    val lastOpenedLogPreferences = koinInject<LastOpenedLogPreferences>()

                    val logListViewModel = koinViewModel<LogListViewModel>()
                    val logListState by logListViewModel.state.collectAsState()

                    // On launch, reopen the last viewed log once the list has loaded.
                    // Until the decision is made, keep showing a loading indicator so the
                    // list never flashes before jumping to the saved log.
                    var restoreAttempted by rememberSaveable { mutableStateOf(false) }
                    val logsState = logListState.logsState
                    if (!restoreAttempted && logsState is ViewState.Show) {
                        LaunchedEffect(Unit) {
                            val savedId = lastOpenedLogPreferences.load()
                            if (savedId != null) {
                                if (logsState.value.any { it.id == savedId }) {
                                    navController.navigate(Screen.Log(savedId))
                                } else {
                                    lastOpenedLogPreferences.clear()
                                }
                            }
                            restoreAttempted = true
                        }
                    }

                    if (!restoreAttempted) {
                        HLLoadingState()
                    } else {
                        LogListScreen(
                            viewModel = logListViewModel,
                            openLog = { id -> navController.navigate(Screen.Log(id)) },
                            createLog = { navController.navigate(Screen.EditLog()) },
                            editLog = { id -> navController.navigate(Screen.EditLog(id)) },
                            onSelectSection = { section -> navController.navigateToSection(section) },
                            sharedViewModel = currentUser?.id?.let { uid ->
                                koinViewModel<SharedChronicleListViewModel>(key = uid) { parametersOf(uid) }
                            },
                            openShared = { entry ->
                                if (entry.canEdit) {
                                    navController.navigate(Screen.Log(entry.summary.logId, sharedEditor = true))
                                } else {
                                    navController.navigate(Screen.SharedChronicle(entry.summary.logId, entry.token.orEmpty()))
                                }
                            },
                        )
                    }
                }
                composable<Screen.Profile> { backStackEntry ->
                    val linkedEmail by backStackEntry.savedStateHandle
                        .getStateFlow<String?>(LINKED_EMAIL_KEY, null).collectAsState()
                    val authService = koinInject<AuthService>()
                    val syncTracker = koinInject<FirestoreSyncTracker>()
                    val scope = rememberCoroutineScope()
                    ProfileScreen(
                        viewModel = koinViewModel<ProfileViewModel>(),
                        linkedEmail = linkedEmail,
                        onLinkedEmailConsumed = { backStackEntry.savedStateHandle[LINKED_EMAIL_KEY] = null },
                        onLinkEmail = { navController.navigate(Screen.LinkEmail) },
                        onSelectSection = { section -> navController.navigateToSection(section) },
                        signOut = {
                            scope.launch {
                                authService.signOut()
                                syncTracker.reset()
                                navController.navigate(Screen.Auth) {
                                    popUpTo(navController.graph.id) { inclusive = true }
                                }
                            }
                        }
                    )
                }
                composable<Screen.MyRaces> {
                    MyRacesRoot(koinViewModel<MyRacesViewModel>(),
                        onOpenRace = { id -> navController.navigate(Screen.Race(id)) },
                        onProfile = { navController.navigate(Screen.Profile) { launchSingleTop = true } },
                        onSection = { section -> navController.navigateToSection(section) })
                }
                composable<Screen.Race> { entry ->
                    val route: Screen.Race = entry.toRoute()
                    RaceRoot(koinViewModel<RaceDetailViewModel> { parametersOf(route.raceId) },
                        onBack = { navController.popBackStack() },
                        onSection = { section -> navController.navigateToSection(section) },
                        onOpenLog = { id -> navController.navigate(Screen.Log(id)) })
                }
                composable<Screen.LinkEmail> {
                    LinkEmailScreen(
                        onNavigateBack = { navController.popBackStack() },
                        onLinked = { email ->
                            navController.previousBackStackEntry?.savedStateHandle?.set(LINKED_EMAIL_KEY, email)
                            navController.popBackStack()
                        },
                        onSignedIn = { navController.popBackStack() },
                        viewModel = koinViewModel<LinkEmailViewModel>(),
                    )
                }
                composable<Screen.EditLog> { backStackEntry ->
                    val editLog: Screen.EditLog = backStackEntry.toRoute()
                    EditLogScreen(
                        viewModel = koinViewModel<EditLogViewModel> { parametersOf(editLog.logId) },
                        onNavigateBack = { navController.popBackStack() },
                        onNavigateToLog = { logId ->
                            navController.navigate(Screen.Log(logId)) {
                                popUpTo(Screen.LogList) { inclusive = false }
                            }
                        }
                    )
                }
                composable<Screen.Log> { backStackEntry ->
                    val hitchLog: Screen.Log = backStackEntry.toRoute()
                    val lastOpenedLogPreferences = koinInject<LastOpenedLogPreferences>()
                    LaunchedEffect(hitchLog.logId) {
                        if (!hitchLog.sharedEditor) lastOpenedLogPreferences.save(hitchLog.logId)
                    }
                    HitchLogScreen(
                        viewModel = koinViewModel<HitchLogViewModel> { parametersOf(hitchLog.logId) },
                        navigateUp = { navController.navigateUp() },
                        editLog = { logId -> navController.navigate(Screen.EditLog(logId)) },
                        createRecord = { type ->
                            navController.navigate(
                                Screen.EditRecord(hitchLog.logId, recordType = type.name, sharedEditor = hitchLog.sharedEditor)
                            )
                        },
                        editRecord = { id ->
                            navController.navigate(
                                Screen.EditRecord(hitchLog.logId, recordId = id, sharedEditor = hitchLog.sharedEditor)
                            )
                        },
                        navigateToLogHistory = {
                            navController.navigate(Screen.LogHistory(hitchLog.logId))
                        },
                        onOpenRace = { raceId -> navController.navigate(Screen.Race(raceId)) },
                        sharedEditor = hitchLog.sharedEditor,
                        currentUserUid = currentUser?.id,
                        onOpenSharing = { navController.navigate(Screen.ShareSettings(hitchLog.logId)) }
                    )
                }
                composable<Screen.ShareSettings> { entry ->
                    val route: Screen.ShareSettings = entry.toRoute()
                    ShareSettingsScreen(
                        viewModel = koinViewModel<ShareSettingsViewModel> { parametersOf(route.logId) },
                        onClose = { navController.navigateUp() },
                    )
                }
                composable<Screen.SharedChronicle> { entry ->
                    val route: Screen.SharedChronicle = entry.toRoute()
                    val recentLinks = koinInject<RecentSharedChronicles>()
                    SharedChronicleScreen(
                        viewModel = koinViewModel<SharedChronicleViewModel> { parametersOf(route.logId, route.token) },
                        onBack = {
                            if (!navController.navigateUp()) {
                                navController.navigate(home) { popUpTo(navController.graph.id) { inclusive = true } }
                            }
                        },
                        onOpened = {
                            val signedInUser = currentUser
                            if (signedInUser != null && route.token.isNotEmpty()) {
                                recentLinks.remember(signedInUser.id, route.token)
                            }
                        },
                    )
                }
                composable<Screen.EditRecord> { backStackEntry ->
                    val editRecord: Screen.EditRecord = backStackEntry.toRoute()
                    if (editRecord.sharedEditor) {
                        val repository = koinInject<Repository>()
                        LaunchedEffect(backStackEntry) {
                            val failure = repository.getLog(editRecord.logId).firstOrNull { it is Response.Failure }
                            if (failure != null && navController.currentBackStackEntry == backStackEntry) {
                                navController.popBackStack()
                            }
                        }
                    }
                    EditRecordScreen(
                        koinViewModel<EditRecordViewModel> {
                            parametersOf(
                                editRecord.logId,
                                editRecord.recordId,
                                HitchLogRecordType.valueOf(editRecord.recordType)
                            )
                        },
                        finish = { navController.popBackStack() },
                        navigateToHistory = {
                            navController.navigate(
                                Screen.RecordHistory(editRecord.logId, editRecord.recordId)
                            )
                        }
                    )
                }
                composable<Screen.RecordHistory> { backStackEntry ->
                    val recordHistory: Screen.RecordHistory = backStackEntry.toRoute()
                    val viewModel = koinViewModel<RecordHistoryViewModel> {
                        parametersOf(recordHistory.logId, recordHistory.recordId)
                    }
                    RecordHistoryScreen(
                        viewModel = viewModel,
                        navigateUp = { navController.navigateUp() }
                    )
                }
                composable<Screen.LogHistory> { backStackEntry ->
                    val logHistory: Screen.LogHistory = backStackEntry.toRoute()
                    LogHistoryScreen(
                        viewModel = koinViewModel<LogHistoryViewModel> { parametersOf(logHistory.logId) },
                        navigateUp = { navController.navigateUp() }
                    )
                }
            }
        }
    }
}

private const val LINKED_EMAIL_KEY = "linkedEmail"

/** Bottom navigation: sections share one back stack entry each, «Хроники» is the root. */
private fun NavHostController.navigateToSection(section: HLSection) {
    when (section) {
        HLSection.Chronicles -> if (!popBackStack(Screen.LogList, inclusive = false)) {
            navigate(Screen.LogList) { launchSingleTop = true }
        }
        HLSection.Races -> if (!popBackStack(Screen.MyRaces, inclusive = false)) {
            navigate(Screen.MyRaces) { popUpTo(Screen.LogList) { inclusive = false }; launchSingleTop = true }
        }
        HLSection.Profile -> navigate(Screen.Profile) {
            popUpTo(Screen.LogList) { inclusive = false }
            launchSingleTop = true
        }
    }
}
