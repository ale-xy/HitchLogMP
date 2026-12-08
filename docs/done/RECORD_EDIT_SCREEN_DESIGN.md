# Design Handoff: RecordEditScreen
## HitchlogMP · Compose Multiplatform

> Implemented. The CheckpointInfoScreen part was split into `docs/CHECKPOINT_INFO_SCREEN_DESIGN.md`.

---

## 1. RecordEditScreen

### 1.1 Navigation

Reached via `Screen.EditRecord(logId, recordId = "", recordType)`.
- Empty `recordId` = new record mode → title "Новая запись"
- Non-empty `recordId` = edit mode → title "Редактирование"
- `recordType` is always set by the caller (from QuickActions). The user cannot change it on this screen.

---

### 1.2 Screen layout (top to bottom)

```
TopAppBar
─────────────────────
TypeStrip
─────────────────────
DateRow
─────────────────────
TimeRow
─────────────────────
NoteRow  (fills remaining height)
─────────────────────
SaveBar
```

All rows sit on a single white `Surface`. Background color is `MaterialTheme.colorScheme.background` (`#F8F9FF`). The surface fills the screen edge to edge with no card gaps.

---

### 1.3 TopAppBar

```
[ × ]   "Новая запись"   [ 🗑 ]
──────────────────────────────────
```

- `navigationIcon`: `Icons.Default.Close` — dismisses without saving (back navigation)
- `title`: "Новая запись" (new) or "Редактирование" (edit)
- `actions`: `Icons.Default.Delete` in `MaterialTheme.colorScheme.error` — **only shown in edit mode** (when `recordId` is non-empty). Deletes the record after confirmation.
- Bottom divider: `HorizontalDivider()` below the TopAppBar
- **No Save action in the top bar** — save lives at the bottom only

---

### 1.4 TypeStrip

```
[ colored circle icon ]  TypeName
```

- Background: `MaterialTheme.colorScheme.surfaceVariant` (`#F2F3FA`)
- Bottom divider: `HorizontalDivider()`
- Layout: `Row`, padding `14.dp` vertical, `20.dp` horizontal
- The type chip is **read-only** — type comes from the caller, cannot be changed here
- Chip: `Surface(shape = CircleShape)` with type-specific background color + `Icon` inside, followed by type name text `fontSize = 14.sp, fontWeight = Normal`
- Type chip colors (`chipColors(type: HitchLogRecordType)`):

| Type | Circle background | Icon tint |
|---|---|---|
| START | `primary` (`#1A3A8F`) | `onPrimary` |
| LIFT | `secondary` (`#FFCC00`) | `onSecondary` (`#1A1A00`) |
| GET_OFF | `secondary` (`#FFCC00`) | `onSecondary` |
| WALK | `tertiary` (blue-purple) | `onTertiary` |
| WALK_END | `tertiary` | `onTertiary` |
| CHECKPOINT | `primary` | `onPrimary` |
| MEET | `primaryContainer` | `onPrimaryContainer` |
| REST_ON | `surfaceVariant` | `onSurfaceVariant` |
| REST_OFF | `surfaceVariant` | `onSurfaceVariant` |
| OFFSIDE_ON | `error` | `onError` |
| OFFSIDE_OFF | `surfaceVariant` | `onSurfaceVariant` |
| FINISH | `primary` | `onPrimary` |
| RETIRE | `error` | `onError` |
| FREE_TEXT | `surfaceVariant` | `onSurfaceVariant` |

- Type icons (Material Symbols Outlined):

| Type | Icon |
|---|---|
| START | `directions_run` |
| LIFT | `directions_car` |
| GET_OFF | `exit_to_app` |
| WALK | `directions_walk` |
| WALK_END | `directions_walk` (or `stop`) |
| CHECKPOINT | `location_on` |
| MEET | `group` |
| REST_ON | `hotel` |
| REST_OFF | `hotel` (with check) |
| OFFSIDE_ON | `pause_circle` |
| OFFSIDE_OFF | `play_circle` |
| FINISH | `flag` |
| RETIRE | `cancel` |
| FREE_TEXT | `notes` |

---

### 1.5 DateRow

```
[ calendar_month ]   16.05.2026, сб       [ − ] [ + ]
```

- Height: `56.dp` minimum
- Bottom divider: `HorizontalDivider()`
- Leading icon: `Icons.Outlined.CalendarMonth`, `24.dp`, tint `onSurfaceVariant`
- Value: `fontSize = 20.sp`, `fontWeight = Normal`, `fontVariantNumeric = TabularNums`
  - Format: `dd.MM.yyyy, EEE` (e.g. "16.05.2026, сб") using Russian locale
- Trailing: two `FilledTonalIconButton(size = 36.dp, shape = CircleShape)`:
  - `−` button: `Icons.Default.Remove` → subtracts 1 day
  - `+` button: `Icons.Default.Add` → adds 1 day
- Tapping the value text opens the OS date picker as a fallback for arbitrary dates

---

### 1.6 TimeRow

```
[ schedule ]   11:12          [ − ] [ + ]
              ─────────────────────────────
              [ −10 ] [ −5 ]  [ 0 ]  [ +5 ] [ +10 ]
```

- Bottom divider: `HorizontalDivider()`
- Leading icon: `Icons.Outlined.Schedule`, `24.dp`, tint `onSurfaceVariant`

**Top line:**
- Time value: `fontSize = 40.sp`, `fontWeight = Medium`, `fontVariantNumeric = TabularNums`, color `onSurface`
- Blue underline on the time value: `Box` with `Modifier.drawBehind { drawLine(primary, ...) }` at bottom — signals it is tappable/editable
- Tapping the time value focuses a hidden `BasicTextField` → keyboard opens for HH:mm manual entry
- Trailing: two `FilledTonalIconButton(size = 40.dp)`:
  - `−`: subtract 1 minute
  - `+`: add 1 minute
  - Long-press on either: continuous stepping (1/sec, accelerating)

**Shortcut rail** (below, indented to align under value column, `padding start = 40.dp`):
- 5 chips in a `Row`, equal weight via `Modifier.weight(1f)`:
  - `−10`, `−5` → `FilledTonalButton`, `height = 34.dp`, `shape = CircleShape`
  - `0` → `FilledButton` (primary fill), `height = 34.dp`, `shape = CircleShape`, `fontSize = 15.sp` — sets time to current device time
  - `+5`, `+10` → `FilledTonalButton`

---

### 1.7 REST_OFF Pair Hint Banner

Shown **only for `REST_OFF`** records, inserted between TypeStrip and DateRow.
Not shown for any other type.

```
[ schedule icon ]  Rest начат в 12:20 · продолжается 34 мин
```

- Background: `#FFF8E1` (amber-50), text color `#854F0B`
- Height: `40.dp`, padding `8.dp` vertical, `16.dp` horizontal
- Content: "Rest начат в HH:mm · продолжается N мин"
- Data: look up the most recent `REST_ON` record in the current log to get start time; compute elapsed as `now - REST_ON.time`
- If no matching `REST_ON` found → don't show the banner

---

### 1.8 NoteRow

```
[ notes icon ]
МАРКА АВТОМОБИЛЯ
[Например: Volvo XC60, Михаил, до Зеленогорска        ]
```

- Fills remaining vertical space (`Modifier.weight(1f)`)
- Leading icon: `Icons.Outlined.Notes`, tint `onSurfaceVariant`, aligned to top
- Label: `10.sp`, `fontWeight = Medium`, `letterSpacing = 0.6.sp`, `UPPERCASE`, color `onSurfaceVariant`
- Below label: `BasicTextField` that fills the remaining space, `fontSize = 18.sp`, `lineHeight = 25.sp`
- Auto-focuses on new record (`LaunchedEffect(Unit) { focusRequester.requestFocus() }`)
- **Type-aware label and placeholder:**

| Type | Label | Placeholder |
|---|---|---|
| START | Заметка | Не обязательно |
| LIFT | Марка автомобиля | Например: Volvo XC60, Михаил, до Зеленогорска |
| GET_OFF | Место выгрузки | Развязка у Зеленогорска |
| WALK | Куда идём | Выход к трассе А-181 «Скандинавия» |
| WALK_END | Место | Не обязательно |
| CHECKPOINT | Номер КП | КП-1 / КП Сестрорецк |
| MEET | Номер участника | № 7, команда «Север-2» |
| REST_ON | Заметка | Не обязательно |
| REST_OFF | Заметка | Не обязательно |
| OFFSIDE_ON | Место и причина | Заехали к родственникам водителя |
| OFFSIDE_OFF | Заметка | Не обязательно |
| FINISH | Номер КП | КП финиш / Дворцовая площадь |
| RETIRE | Место и причина | Травма, ст. Удельная |
| FREE_TEXT | Заметка | Свободный текст |

---

### 1.9 CHECKPOINT / FINISH extra row

For `CHECKPOINT` and `FINISH` types only, insert an additional tappable row **below the NoteRow** (before the SaveBar):

```
[ list icon ]   Гоночная информация           ›
                Предыдущие 4 участника · не заполнено
```

- Height: `56.dp`, bottom divider above SaveBar
- Leading icon: `Icons.Outlined.List`
- Title: "Гоночная информация", `fontSize = 14.sp`
- Subtitle: fill state — "не заполнено" when no marks entered, "N из 4 заполнено" when partial, "заполнено" when ≥4 marks entered
- Trailing: `Icons.Default.ChevronRight`
- Tap: navigates to `CheckpointInfoScreen(logId, recordId)`

---

### 1.10 SaveBar

```
─────────────────────────────
[ СОХРАНИТЬ                 ]
```

- `Surface` with `Modifier.fillMaxWidth()`, `border top = HorizontalDivider()`
- Padding: `12.dp` top, `16.dp` horizontal, `14.dp` bottom
- Button: `Button(modifier = Modifier.fillMaxWidth(), shape = CircleShape(24.dp))`
  - Text: "СОХРАНИТЬ", `fontSize = 14.sp`, `letterSpacing = 0.8.sp`
  - Background: `MaterialTheme.colorScheme.primary`
  - Height: `48.dp`
- On tap: calls `RecordViewModel.save()`, then navigates back

---

### 1.11 ViewModel changes needed

The existing `RecordViewModel` needs these additions:

```kotlin
// New methods to add:
fun adjustDate(days: Int)       // add/subtract days from current date
fun adjustTime(minutes: Int)    // add/subtract minutes from current time
fun setTimeToNow()              // sets time to current device time (the "0" button)

// Already exists but verify format:
// updateDate(date: String)  — format "dd.MM.yyyy"
// updateTime(time: String)  — format "HH:mm"
```

Fix the known issue: `RecordViewModel.kt:79` date parse failure is silently swallowed — show an error state.

---


## 3. Colours & tokens (for reference)

These map to M3 `ColorScheme` tokens already used in the app:

| Token | Hex | Usage |
|---|---|---|
| `primary` | `#1A3A8F` | Active fields, filled buttons, type circles |
| `onPrimary` | `#FFFFFF` | Text/icons on primary |
| `primaryContainer` | `#D9E2FF` | Sequence number backgrounds |
| `onPrimaryContainer` | `#001258` | Text on primaryContainer |
| `secondary` | `#FFCC00` | LIFT/GET_OFF type circles |
| `onSecondary` | `#1A1A00` | Text on secondary |
| `surfaceVariant` | `#F2F3FA` | TypeStrip background, tonal button fills |
| `onSurfaceVariant` | `#44464F` | Labels, icons |
| `outline` | `#C4C5D0` | Dividers, borders |
| `error` | `#BA1A1A` | Delete button, OFFSIDE/RETIRE type circles |
| `background` | `#F8F9FF` | Screen background |
| `surface` | `#FFFFFF` | Card backgrounds |

---

## 4. Typography (M3 scale used)

| Use | M3 token | Size | Weight |
|---|---|---|---|
| Screen title | `titleLarge` | `20.sp` | `Medium` |
| Type name in chip | `bodyMedium` | `14.sp` | `Normal` |
| Field value (date/time) | `bodyLarge` | `20.sp` | `Normal` |
| Hero time value | `headlineMedium` | `40.sp` | `Medium` |
| Field label (UPPERCASE) | `labelSmall` | `10–11.sp` | `Medium` |
| Note text / placeholder | `bodyLarge` | `18.sp` | `Normal` |
| Save button | `labelLarge` | `14.sp` | `Medium` |
| Shortcut chip | `labelMedium` | `13.sp` | `Medium` |
| Mark card team name | `bodyMedium` | `14.sp` | `Medium` |
| Mark card field value | `bodyMedium` | `14.sp` | `Normal` |
| Mark card field label | `labelSmall` | `10.sp` | `Medium` |

---
