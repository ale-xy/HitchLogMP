package org.gmautostop.hitchlogmp.di

import org.gmautostop.hitchlogmp.data.FirestoreSyncTracker
import org.gmautostop.hitchlogmp.domain.repository.RaceRepository
import org.gmautostop.hitchlogmp.export.ChronicleFormatter
import org.gmautostop.hitchlogmp.export.ExportFormat
import org.gmautostop.hitchlogmp.ui.auth.AuthViewModel
import org.gmautostop.hitchlogmp.ui.auth.EmailLoginViewModel
import org.gmautostop.hitchlogmp.ui.auth.EmailRegisterViewModel
import org.gmautostop.hitchlogmp.ui.auth.ForgotPasswordViewModel
import org.gmautostop.hitchlogmp.ui.editlog.EditLogViewModel
import org.gmautostop.hitchlogmp.ui.export.CsvChronicleFormatter
import org.gmautostop.hitchlogmp.ui.export.HtmlChronicleFormatter
import org.gmautostop.hitchlogmp.ui.export.TextChronicleFormatter
import org.gmautostop.hitchlogmp.ui.export.XlsxChronicleFormatter
import org.gmautostop.hitchlogmp.ui.history.LogHistoryViewModel
import org.gmautostop.hitchlogmp.ui.history.RecordHistoryViewModel
import org.gmautostop.hitchlogmp.ui.hitchlog.HitchLogViewModel
import org.gmautostop.hitchlogmp.ui.loglist.LogListViewModel
import org.gmautostop.hitchlogmp.ui.loglist.SortPreferences
import org.gmautostop.hitchlogmp.ui.profile.LinkEmailViewModel
import org.gmautostop.hitchlogmp.ui.profile.NamePromptPreferences
import org.gmautostop.hitchlogmp.ui.profile.ProfileViewModel
import org.gmautostop.hitchlogmp.ui.profile.SettingsNamePromptPreferences
import org.gmautostop.hitchlogmp.ui.recordedit.EditRecordViewModel
import org.gmautostop.hitchlogmp.ui.races.MyRacesViewModel
import org.gmautostop.hitchlogmp.ui.races.RaceDetailViewModel
import org.gmautostop.hitchlogmp.ui.timezone.TimeZoneNames
import org.gmautostop.hitchlogmp.ui.timezone.platformTimeZoneNames
import org.gmautostop.hitchlogmp.ui.sharing.ShareSettingsViewModel
import org.gmautostop.hitchlogmp.ui.sharing.SharedChronicleListViewModel
import org.gmautostop.hitchlogmp.ui.sharing.SharedChronicleViewModel
import org.koin.core.module.dsl.viewModel
import org.koin.core.qualifier.named
import org.koin.dsl.module

val appModule = module {
    viewModel { parameters -> ShareSettingsViewModel(get(), parameters.get()) }
    viewModel { parameters -> SharedChronicleListViewModel(get(), get(), parameters.get()) }
    viewModel { parameters -> SharedChronicleViewModel(get(), parameters[0], parameters[1]) }

    // Data-layer bindings (AuthService, Repository, FirestoreSyncTracker, LastOpenedLogPreferences)
    // live in :shared — see dataModule.
    single { SortPreferences() }
    single<NamePromptPreferences> { SettingsNamePromptPreferences() }

    // Zone names from the platform (expect/actual): Android ICU, iOS NSTimeZone, JS Intl
    single<TimeZoneNames> { platformTimeZoneNames() }

    // Export formatters
    single<ChronicleFormatter>(named("text")) { TextChronicleFormatter(get()) }
    single<ChronicleFormatter>(named("csv")) { CsvChronicleFormatter() }
    single<ChronicleFormatter>(named("html")) { HtmlChronicleFormatter(get()) }
    single<ChronicleFormatter>(named("xlsx")) { XlsxChronicleFormatter(get()) }
    
    // Formatter map for easy lookup
    single<Map<ExportFormat, ChronicleFormatter>> {
        mapOf(
            ExportFormat.Text to get(named("text")),
            ExportFormat.Csv to get(named("csv")),
            ExportFormat.Html to get(named("html")),
            ExportFormat.Xlsx to get(named("xlsx"))
        )
    }
    
    // Platform-specific file saver (defined in platform modules)
    // Android: single<FileSaver> { AndroidFileSaver(androidContext()) }
    // iOS: single<FileSaver> { IosFileSaver() }
    // JS: single<FileSaver> { JsFileSaver() }

    // Auth ViewModels
    viewModel { AuthViewModel(get()) }
    viewModel { EmailLoginViewModel(get(), get()) }
    viewModel { EmailRegisterViewModel(get(), get()) }
    viewModel { ForgotPasswordViewModel(get(), get()) }
    
    // Other ViewModels
    viewModel { LogListViewModel(get(), get(), get(), get(), get()) }
    viewModel { LinkEmailViewModel(get()) }
    viewModel { ProfileViewModel(get(), get(), get<FirestoreSyncTracker>().hasPendingWrites, get()) }
    viewModel { MyRacesViewModel(get()) }
    viewModel { params -> RaceDetailViewModel(params[0], get(), get()) }
    viewModel { params ->
        EditLogViewModel(params[0], get(), get(), get(), get())
    }
    viewModel { params ->
        HitchLogViewModel(params[0], get(), get(), get(), get())
    }
    viewModel { params ->
        val races = get<RaceRepository>()
        EditRecordViewModel(
            get(), params[0], params[1], params[2],
            raceRepository = races,
            observePublicParticipants = races::observePublicParticipants,
            observeCheckpoints = races::observeCheckpoints,
            observeRace = races::observeRace,
        )
    }
    viewModel { params ->
        RecordHistoryViewModel(get(), params[0], params[1], get())
    }
    viewModel { params ->
        LogHistoryViewModel(get(), params[0], get())
    }
}
