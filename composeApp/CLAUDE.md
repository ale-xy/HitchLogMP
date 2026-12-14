# Compose Multiplatform app

```text
composeApp/src/
  commonMain/kotlin/org/gmautostop/hitchlogmp/
    di/         # appModule (ViewModels, formatters, SortPreferences), initKoin = dataModule + appModule + platformModule
    export/     # ChronicleFormatter, FileSaver, createZipArchive (expect)
    ui/         # Screens, ViewModels, Navigation
    ui/timezone/  # TimeZoneNames (expect/actual: names + collator — Android ICU, iOS NSTimeZone/NSString, JS Intl) + pure option/label/search functions (TimeZoneOptions, TimeZoneSearch);
                  # name and sort language come from the time_zone_names_language string resource (UI language, not the device locale)
  mobileMain/   # Google authentication via KMPAuth for Android and iOS. JS uses Firebase in jsMain.
  androidMain/  # Android entry point
  iosMain/      # iOS entry point
  jsMain/       # Web entry point
```

**Strings:** Use `stringResource(Res.string.*)` — never hardcode. Include `contentDescription` for all icons/images.

## Navigation
`Screen` sealed interface: Auth, LogList, EditLog, Log, EditRecord

## ViewModels
All use `ViewState<T>`: Loading, Show(value), Error(error)
- `AuthViewModel`, `LogListViewModel`, `EditLogViewModel`, `HitchLogViewModel`, `RecordViewModel`
- Date format: `dd.MM.yyyy`, Time format: `HH:mm`

Use the chronicle time zone for display and editing. See [shared](../shared/CLAUDE.md) for conversion rules.
