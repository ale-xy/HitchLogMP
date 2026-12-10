package org.gmautostop.hitchlogmp.console.di

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.MainScope
import org.gmautostop.hitchlogmp.console.logs.LogListStore
import org.gmautostop.hitchlogmp.console.routing.Router
import org.gmautostop.hitchlogmp.console.session.ConsoleAuth
import org.gmautostop.hitchlogmp.console.session.FirebaseConsoleAuth
import org.gmautostop.hitchlogmp.console.session.SessionStore
import org.gmautostop.hitchlogmp.console.session.SignInStore
import org.gmautostop.hitchlogmp.di.dataModule
import org.koin.core.context.startKoin
import org.koin.core.module.dsl.singleOf
import org.koin.dsl.bind
import org.koin.dsl.module
import org.koin.mp.KoinPlatform

/**
 * Console state holders. Stores are page-wide singletons (the console is a single page);
 * screen-scoped state is collected from their cold flows while the screen is shown.
 */
val consoleModule = module {
    single<CoroutineScope> { MainScope() }
    singleOf(::FirebaseConsoleAuth).bind<ConsoleAuth>()
    singleOf(::SessionStore)
    singleOf(::SignInStore)
    single { LogListStore(get()) }
    singleOf(::Router)
}

fun initKoin() {
    startKoin { modules(dataModule, consoleModule) }
}

/** Dependency lookup for React components (they cannot take constructor parameters). */
inline fun <reified T : Any> inject(): T = KoinPlatform.getKoin().get()
