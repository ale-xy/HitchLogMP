# HitchLog — Chronicle Properties Feature

## Цель

Добавить поля свойств хроники: состав экипажа (`team`) и комментарий (`comment`), а также кэш диапазона дат записей (`startDate` / `endDate`).

---

## 1. Изменения в Firestore

Новые поля добавляются в существующий документ `logs/{logId}`. Новых коллекций не создаётся.

| Поле | Тип | Описание |
|---|---|---|
| `team` | `String?` | Состав экипажа, свободный текст. `null` если не заполнено |
| `comment` | `String?` | Комментарий к хронике. `null` если не заполнено |
| `startDate` | `Timestamp?` | Кэш: время первой записи в хронике. `null` если записей нет |
| `endDate` | `Timestamp?` | Кэш: время последней записи в хронике. `null` если записей нет |

Существующие документы без этих полей читаются без ошибок — все поля nullable.

---

## 2. Изменения в `domain/Data.kt`

Добавить поля в data class `HitchLog`:

```kotlin
data class HitchLog(
    var id: String,
    val userId: String,
    val raceId: String,
    val teamId: String,
    val name: String,
    val creationTime: Timestamp,
    // новые поля:
    val team: String? = null,
    val comment: String? = null,
    val startDate: Timestamp? = null,
    val endDate: Timestamp? = null,
)
```

---

## 3. Изменения в `data/FirestoreRepository.kt`

### 3a. Чтение / запись `HitchLog`

Убедиться, что маппинг из Firestore документа в `HitchLog` читает новые поля (`team`, `comment`, `startDate`, `endDate`). Убедиться, что `updateLog()` сохраняет новые поля в Firestore.

### 3b. Обновление кэша дат

Добавить приватный метод `updateDateCache(logId: String)`:

- Запросить все записи `records` данного лога из Firestore.
- Найти минимальное и максимальное значение `time` среди всех записей.
- Записать `startDate` и `endDate` в документ `logs/{logId}` через `update()`.
- Если записей нет — записать `null` в оба поля.

Вызывать `updateDateCache(logId)` в конце каждого из методов:
- `addRecord()`
- `updateRecord()`
- `deleteRecord()`

Кэш обновляется независимо от результата основной операции (в блоке `finally` или после `await`). Ошибка обновления кэша не должна ронять основную операцию — логировать через Napier.

---

## 4. Изменения в `ui/viewmodel/EditLogViewModel.kt`

Добавить методы для редактирования новых полей:

```kotlin
fun updateTeam(team: String)
fun updateComment(comment: String)
```

По аналогии с существующим `updateName()` — обновляют поле в текущем состоянии `HitchLog` внутри `ViewState.Show`.

Метод `saveLog()` уже сохраняет весь объект `HitchLog` — дополнительных изменений не требуется.

---

## 5. Изменения в `EditLogScreen`

Добавить два текстовых поля после существующего поля `name`:

- **Состав экипажа** (`team`) — однострочное поле, label «Экипаж», необязательное.
- **Комментарий** (`comment`) — многострочное поле (`minLines = 2`), label «Комментарий», необязательное.

Поля привязаны к `viewModel.updateTeam()` и `viewModel.updateComment()` соответственно.

---

## 6. Изменения в `LogListScreen`

В карточке каждого лога добавить отображение:

- **Диапазон дат** — если `startDate != null`: показывать в формате `dd.MM.yyyy – dd.MM.yyyy` (или одну дату, если `startDate == endDate` по дню). Если записей нет — не показывать.
- **Состав экипажа** — если `team != null && team.isNotBlank()`: показывать строкой ниже названия.

Сортировка списка хроник: добавить сортировку по `startDate DESC` (свежие гонки сверху). Хроники без записей (`startDate == null`) — в конце списка, отсортированные по `creationTime DESC`.

---

## Порядок реализации

1. `domain/Data.kt` — добавить поля в `HitchLog`
2. `data/FirestoreRepository.kt` — маппинг новых полей + метод `updateDateCache()`
3. `ui/viewmodel/EditLogViewModel.kt` — методы `updateTeam()`, `updateComment()`
4. `EditLogScreen` — два новых поля ввода
5. `LogListScreen` — отображение диапазона дат и экипажа, обновлённая сортировка
