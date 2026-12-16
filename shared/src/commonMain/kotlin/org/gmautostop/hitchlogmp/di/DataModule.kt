package org.gmautostop.hitchlogmp.di

import dev.gitlive.firebase.Firebase
import dev.gitlive.firebase.auth.auth
import org.gmautostop.hitchlogmp.data.AuthService
import org.gmautostop.hitchlogmp.data.FirebaseChronicleSharingRepository
import org.gmautostop.hitchlogmp.data.FirestoreFlows
import org.gmautostop.hitchlogmp.data.FirestoreRepository
import org.gmautostop.hitchlogmp.data.race.FirestoreProfileRepository
import org.gmautostop.hitchlogmp.data.race.FirestorePublishedChronicleRepository
import org.gmautostop.hitchlogmp.data.race.FirestoreRaceRepository
import org.gmautostop.hitchlogmp.data.race.FirestoreRoleRepository
import org.gmautostop.hitchlogmp.data.FirestoreSyncTracker
import org.gmautostop.hitchlogmp.data.LastOpenedLogPreferences
import org.gmautostop.hitchlogmp.data.RecentSharedChronicles
import org.gmautostop.hitchlogmp.domain.AccountSession
import org.gmautostop.hitchlogmp.domain.repository.ChronicleSharingRepository
import org.gmautostop.hitchlogmp.domain.repository.ProfileRepository
import org.gmautostop.hitchlogmp.domain.repository.PublishedChronicleRepository
import org.gmautostop.hitchlogmp.domain.repository.RaceRepository
import org.gmautostop.hitchlogmp.domain.repository.Repository
import org.gmautostop.hitchlogmp.domain.repository.RoleRepository
import org.koin.core.module.dsl.singleOf
import org.koin.dsl.bind
import org.koin.dsl.module

/** Data-layer bindings shared by every client of :shared (mobile app, future web console). */
val dataModule = module {
    single {
        AuthService(Firebase.auth)
    }.bind<AccountSession>()

    singleOf(::FirestoreSyncTracker)
    singleOf(::FirestoreFlows)
    single { FirestoreRepository(get()) }.bind<Repository>()
    single { FirestoreRaceRepository(get()) }.bind<RaceRepository>()
    singleOf(::FirestorePublishedChronicleRepository).bind<PublishedChronicleRepository>()
    singleOf(::FirestoreProfileRepository).bind<ProfileRepository>()
    singleOf(::FirestoreRoleRepository).bind<RoleRepository>()
    single<ChronicleSharingRepository> { FirebaseChronicleSharingRepository() }
    single { LastOpenedLogPreferences() }
    single { RecentSharedChronicles() }
}
