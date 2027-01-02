package org.gmautostop.hitchlogmp.console.di

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.MainScope
import org.gmautostop.hitchlogmp.console.access.AccessStore
import org.gmautostop.hitchlogmp.console.access.AccountNameStore
import org.gmautostop.hitchlogmp.console.chronicles.ChroniclePublicationClient
import org.gmautostop.hitchlogmp.console.chronicles.ChroniclePublicationGateway
import org.gmautostop.hitchlogmp.console.logs.LogListStore
import org.gmautostop.hitchlogmp.console.races.LegendStore
import org.gmautostop.hitchlogmp.console.participants.ParticipantsStore
import org.gmautostop.hitchlogmp.console.races.RaceListStore
import org.gmautostop.hitchlogmp.console.races.RaceSettingsStore
import org.gmautostop.hitchlogmp.console.publicrace.PublicRaceStore
import org.gmautostop.hitchlogmp.console.routing.Router
import org.gmautostop.hitchlogmp.console.session.ConsoleAuth
import org.gmautostop.hitchlogmp.console.session.FirebaseConsoleAuth
import org.gmautostop.hitchlogmp.console.session.SessionStore
import org.gmautostop.hitchlogmp.console.session.SignInStore
import org.gmautostop.hitchlogmp.di.dataModule
import org.koin.core.context.startKoin
import org.koin.core.module.dsl.factoryOf
import org.koin.core.module.dsl.singleOf
import org.koin.core.parameter.parametersOf
import org.koin.dsl.bind
import org.koin.dsl.module
import org.koin.mp.KoinPlatform

/**
 * Console state holders. Stores are page-wide singletons (the console is a single page);
 * screen-scoped state is collected from their cold flows while the screen is shown.
 * [RaceSettingsStore], [ParticipantsStore] and [LegendStore] are per screen: created with the screen's scope.
 */
val consoleModule = module {
    single<CoroutineScope> { MainScope() }
    singleOf(::FirebaseConsoleAuth).bind<ConsoleAuth>()
    singleOf(::SessionStore)
    factoryOf(::SignInStore)
    singleOf(::AccessStore)
    singleOf(::AccountNameStore)
    single { LogListStore(get()) }
    single { RaceListStore(get(), get(), navigate = get<Router>()::navigate) }
    factory { (raceId: String, uid: String, scope: CoroutineScope) ->
        RaceSettingsStore(raceId, uid, get(), get(), scope, navigate = get<Router>()::navigate)
    }
    factory { (raceId: String, uid: String, scope: CoroutineScope) ->
        LegendStore(raceId, uid, get(), get(), scope, get<Router>()::navigate)
    }
    factory { (raceId: String, uid: String, scope: CoroutineScope) ->
        ParticipantsStore(raceId, uid, get(), get(), scope, navigate = get<Router>()::navigate)
    }
    singleOf(::ChroniclePublicationClient).bind<ChroniclePublicationGateway>()
    factory { PublicRaceStore(get()) }
    singleOf(::Router)
}

fun initKoin() {
    startKoin { modules(dataModule, consoleModule) }
}

/** Dependency lookup for React components (they cannot take constructor parameters). */
inline fun <reified T : Any> inject(): T = KoinPlatform.getKoin().get()

/** Settings store of [raceId] for [uid], living in [scope] (the screen's). */
fun raceSettingsStore(raceId: String, uid: String, scope: CoroutineScope): RaceSettingsStore =
    KoinPlatform.getKoin().get { parametersOf(raceId, uid, scope) }

/** Legend store of [raceId] for [uid], living in [scope] (the screen's). */
fun legendStore(raceId: String, uid: String, scope: CoroutineScope): LegendStore =
    KoinPlatform.getKoin().get { parametersOf(raceId, uid, scope) }

/** Participants store of [raceId] for [uid], living in [scope] (the screen's). */
fun participantsStore(raceId: String, uid: String, scope: CoroutineScope): ParticipantsStore =
    KoinPlatform.getKoin().get { parametersOf(raceId, uid, scope) }

fun publicRaceStore(): PublicRaceStore = KoinPlatform.getKoin().get()
