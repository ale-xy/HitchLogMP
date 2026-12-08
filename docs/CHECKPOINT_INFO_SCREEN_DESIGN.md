# Design Handoff: CheckpointInfoScreen
## HitchlogMP · Compose Multiplatform

> Not implemented yet. Split out of `docs/done/RECORD_EDIT_SCREEN_DESIGN.md` (RecordEditScreen part, implemented). Visual reference: `CheckpointInfoScreen.html`.

---

## 1. CheckpointInfoScreen

### 1.1 Overview

A sub-screen opened from `RecordEditScreen` when the record type is `CHECKPOINT` or `FINISH`. Allows the user to transcribe control marks (контрольные марки) found at the checkpoint into the chronicle.

**Data note:** The `HitchLogRecord` model does not yet have a field for checkpoint mark data. Until the data model is extended, store the mark data serialized as JSON in the existing `text` field of the record. The planned structure is described in section 1.9.

---

### 1.2 Navigation

Add to `Screen`:
```kotlin
data class Screen.CheckpointInfo(val logId: String, val recordId: String)
```

Top bar: back arrow (`Icons.AutoMirrored.Default.ArrowBack`) → returns to RecordEditScreen without a separate save step. Data is saved as part of the parent CHECKPOINT record when the user taps "Сохранить" on RecordEditScreen.

Top bar title: the КП name from the parent record's `text` field (e.g. "КП Сестрорецк"), or "Гоночная информация" if not yet set.

Top bar trailing action: "Готово" text button → same as back.

---

### 1.3 Screen layout

```
TopAppBar  ("КП Сестрорецк"  [Готово])
─────────────────────────────
scrollable body:
  MarkCard #1  (filled)
  MarkCard #2  (filled)
  MarkCard #3  (in progress)
  [ + Добавить марку ]
  FreeTextCard
─────────────────────────────
SaveBar  [Готово]
```

Background: `MaterialTheme.colorScheme.background` (`#F8F9FF`)
Cards have `8.dp` spacing between them, `10.dp` padding from edges, `12.dp` border radius.

---

### 1.4 MarkCard

Each mark card represents one control mark (контрольная марка) left by another participant at the КП.

```
┌─────────────────────────────────────────────┐
│ [seq]  № 14 · команда «Норд»           [🗑] │  ← header row (editable)
├──────────────────────────┬──────────────────┤
│ [cal]  Дата              │ [clk]  Время     │  ← row 1
│        16.05.2026        │        11:42     │
├──────────────────────────┴──────────────────┤  (focused: date dropdown appears here)
│ [bed]  Рест              │        Частей    │  ← row 2
│        02:30             │        3         │
└─────────────────────────────────────────────┘
```

#### Header row

- Background: `Surface`, color `MaterialTheme.colorScheme.surface`
- `Row`, height `38.dp`, padding `9.dp` vertical, `12.dp` horizontal
- Bottom: `HorizontalDivider()` (unless focused — then `2.dp` primary color divider)
- **Sequence number**: `Box(size = 20.dp, shape = CircleShape, background = primaryContainer)`, text `11.sp`
- **Team field**: `BasicTextField`, `fontSize = 14.sp`, `fontWeight = Medium` when filled, `Normal` when empty
  - Placeholder: "Участник…", color `onSurface.copy(alpha = 0.4f)`
  - When focused: text color `primary`, bottom border `2.dp primary`
  - When focused → show team dropdown (see 2.5)
- **Delete button**: `IconButton`, `Icons.Default.Delete`, tint `error` — removes this mark card

#### Field row 1 — Date + Time (combined, `height = 52.dp`)

Split 50/50 by a vertical `HorizontalDivider(modifier = Modifier.fillMaxHeight().width(1.dp))`.

**Date segment** (left half):
- Leading icon: `Icons.Outlined.CalendarMonth`, `14.dp`
- Label: "ДАТА", `10.sp uppercase`
- Value: `fontSize = 14.sp`, `fontVariantNumeric = TabularNums`
- Empty placeholder: "ДД.ММ.ГГГГ", color `onSurface.copy(alpha = 0.4f)`
- When focused: label and icon turn `primary`, bottom edge of segment gets `2.dp primary` underline
- When focused → show date dropdown (see 2.6)

**Time segment** (right half):
- Leading icon: `Icons.Outlined.Schedule`, `14.dp`
- Label: "ВРЕМЯ", `10.sp uppercase`
- Value: `BasicTextField`, `fontSize = 14.sp`, format `HH:mm`
- Empty placeholder: "ЧЧ:ММ"

#### Field row 2 — Rest + Parts (combined, `height = 52.dp`)

**Rest segment** (left, ~65% width):
- Leading icon: `Icons.Outlined.Coffee` (or similar "rest" icon), `14.dp`
- Label: "РЕСТ", `10.sp uppercase`
- Value: `BasicTextField`, `fontSize = 14.sp`, format `HH:MM` (hours:minutes of rest used)
- Empty placeholder: "ЧЧ:ММ"

**Parts segment** (right, ~35% width, `width = 80.dp` fixed):
- No icon
- Label: "ЧАСТЕЙ", `10.sp uppercase`
- Value: `BasicTextField`, `fontSize = 14.sp`, numeric keyboard (`keyboardType = KeyboardType.Number`)
- Empty placeholder: "—"

---

### 1.5 Team Dropdown

A `DropdownMenu` anchored to the **header row**, appearing when the team `BasicTextField` receives focus.

```
┌─────────────────────────────────────────────┐
│  [ № 3 ]  [ № 7 ]  [ № 11 ] [ № 14 ]      │
│  [ № 22 ] [ № 25 ] [ № 31 ] [ № 38 ]      │
└─────────────────────────────────────────────┘
```

- Width: matches the card width exactly (`Modifier.fillMaxWidth()` on the `DropdownMenu`)
- Layout inside: `LazyVerticalGrid(columns = Fixed(4), gap = 6.dp)`, padding `8.dp`
- Each cell: `FilledTonalButton(height = 36.dp, shape = CircleShape)`, text = "№ N", `fontSize = 13.sp`, `fontVariantNumeric = TabularNums`

**Already-used marking:**
- A team number is "used" if it already appears as the header value in another mark card on this screen
- Used buttons: `opacity = 0.45f` (same background and color, just dimmed)
- Used buttons additionally show a `✓` badge: a `Box(size = 14.dp, shape = CircleShape, background = primary)` containing "✓" in `onPrimary`, positioned `offset(-2.dp, -4.dp)` from the button's top-right corner using `Box(contentAlignment = TopEnd)`
- Used buttons **remain tappable** (a participant may appear on multiple marks, e.g. joint marks)

**Manual entry:**
- The team `BasicTextField` in the header accepts free typing for participants not in the predefined list
- The dropdown dismisses on first keypress (if the user types instead of tapping a button)

**Participant list source:**
- The predefined list comes from the race configuration associated with `HitchLog.raceId`
- Until race participant data is available in the data model, hardcode a sample list or load from a new `race.participants` field

**Dismiss:**
- `expanded = teamFieldFocused`
- On item tap: set header text to "№ N", call `focusManager.clearFocus()`
- On focus loss: dismiss

---

### 1.6 Date Dropdown (inside MarkCard)

A `DropdownMenu` anchored to the **date segment**, appearing when the date `BasicTextField` receives focus.

```
┌─────────────────────────────────────────────┐
│  [ 16.05.2026 ]        [ 15.05.2026 ]      │
└─────────────────────────────────────────────┘
```

- Width: matches the **full card width** (not just the date segment)
- Layout: `Row(padding = 6.dp, gap = 6.dp)`
- Left button ("today"): `Button(modifier = Modifier.weight(1f), shape = CircleShape(20.dp))` — primary fill
  - Text: today's date in `dd.MM.yyyy` format
- Right button ("yesterday"): `FilledTonalButton(modifier = Modifier.weight(1f), shape = CircleShape(20.dp))`
  - Text: yesterday's date in `dd.MM.yyyy` format
- Button height: `40.dp`, `fontSize = 15.sp`, `fontVariantNumeric = TabularNums`
- **No labels** — date only, no words like "Сегодня" or "Вчера"

**Behaviour:**
- `expanded = dateFieldFocused`
- Keyboard opens simultaneously (date field is a `BasicTextField`)
- Tapping a button: fills the date field, calls `focusManager.clearFocus()` → dismisses dropdown and keyboard
- Typing in the field: dropdown remains visible until field loses focus or date is complete
- On focus loss: dismiss

**Date is not pre-filled.** Empty by default — no automatic date injection.

---

### 1.7 Add Mark Button

```
[ + ]  Добавить марку
```

- Style: `OutlinedButton` with `border = BorderStroke(1.5.dp, outline)`, `shape = RoundedCornerShape(12.dp)`, `height = 44.dp`, `Modifier.fillMaxWidth()`
- Icon: `Icons.Default.Add`
- Text: "Добавить марку", `fontSize = 14.sp`
- On tap: appends a new empty `MarkCard` to the list and scrolls to it

---

### 1.8 FreeTextCard

```
┌─────────────────────────────────────────────┐
│ ЗАМЕТКА                                     │
│ Например: судья Иванов…                     │
│                                             │
└─────────────────────────────────────────────┘
```

- `Surface`, `shape = RoundedCornerShape(12.dp)`, padding `10.dp` vertical, `12.dp` horizontal
- Label: "ЗАМЕТКА", `10.sp uppercase`, color `onSurfaceVariant`
- `BasicTextField`, `fontSize = 14.sp`, `minHeight = 80.dp`
- Placeholder: "Например: судья Иванов, марки в плохом состоянии…"
- Maps to the existing `HitchLogRecord.text` field until the data model is extended

---

### 1.9 Planned data model extension

When the data model is extended (future task), add to `HitchLogRecord`:

```kotlin
data class CheckpointMark(
    val participantId: String,    // e.g. "№ 14" or "команда «Норд»"
    val date: LocalDate?,
    val time: LocalTime?,         // time on the mark (not the current user's arrival)
    val restUsed: Duration?,      // HH:MM format from the mark
    val restParts: Int?
)

// Add to HitchLogRecord:
val checkpointMarks: List<CheckpointMark> = emptyList()
```

Until this is added: serialize the mark list as JSON in `HitchLogRecord.text`. The `FreeTextCard` note goes into a separate field or is appended after the JSON.

---

## 2. Colours & tokens (for reference)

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

## 3. Typography (M3 scale used)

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

## 4. Key implementation notes

1. **`DropdownMenu` width**: Compose's `DropdownMenu` clips to its content by default. To make it full card width, use `Modifier.width(IntrinsicSize.Max)` on the anchor `Box` and apply `Modifier.fillMaxWidth()` inside the `DropdownMenu` content — or measure the card width with `onGloballyPositioned` and pass it to the menu.

2. **Continuous stepping on long-press**: Use `Modifier.pointerInput` with a coroutine loop for the time ±1 buttons. Start at 1/sec, accelerate after 2 seconds.

3. **Date field in MarkCard**: Use `BasicTextField` with `keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)`. Parse input as `dd.MM.yyyy`. Show red underline if parse fails.

4. **Focus management**: Use `FocusRequester` and `LocalFocusManager`. On new record: auto-focus the note field via `LaunchedEffect(Unit)`. On team/date dropdown item tap: `focusManager.clearFocus()`.

5. **`animateContentSize()`**: Not needed for the dropdowns (they float). Apply it to the mark card only if any expand/collapse animation is added later.

6. **Scroll + keyboard**: Wrap the `CheckpointInfoScreen` body in `verticalScroll` + `imePadding()` so the keyboard doesn't cover the focused field.

7. **Used teams**: Compute the set of used participant IDs by scanning the current in-memory mark list. Recompute on every recomposition (it's cheap).

8. **REST_OFF hint**: The `RecordViewModel` (or a new `CheckpointViewModel`) needs to load all records for the log and find the most recent `REST_ON`. This can be a `Flow` derived from the record list already loaded on the `HitchLogScreen`.
