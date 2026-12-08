# HitchLog — UI Design: Chronicle Properties

Визуальный референс: `hitchlog_screens.html`

---

## 1. LogListScreen

### Карточка хроники

Карточка остаётся как есть — `ListItem` с иконкой слева и карандашом справа. Добавляется одно новое поле.

**Было:**
- `headlineContent`: название лога (`titleLarge`)

**Стало:**
- `headlineContent`: название лога (`titleLarge`), перенос строки разрешён (`maxLines` не ограничен)
- `supportingContent`: дата начала из `startDate` в формате «15 мая 2025» (`bodyMedium`, `OnSurfaceVariant`). Если `startDate == null` — `supportingContent` отсутствует, поле не показывается.

### Сортировка — иконка в тулбаре

В `TopAppBar` добавляется иконка сортировки (`Icons.Default.Sort`) перед существующими иконками.

- Обычное состояние: `IconButton`, цвет `OnSurfaceVariant`
- Активное (меню открыто): фон `Primary.copy(alpha=0.12f)`, цвет иконки `Primary`

### Сортировка — выпадающее меню

При нажатии на иконку открывается `DropdownMenu` от правого края тулбара.

Ширина меню: `220.dp`.

Структура меню:

```
[заголовок]  "Сортировка"  — Text, labelSmall, OnSurfaceVariant, padding 8dp/14dp/4dp

[строка 1]   Icon(CalendarToday)  "По дате создания"   ↓  ↑
[строка 2]   Icon(Schedule)       "По дате записей"    ↓  ↑
[строка 3]   Icon(SortByAlpha)    "По названию"        ↓  ↑
```

Каждая строка — `DropdownMenuItem` с кастомным содержимым:
- Иконка `16.dp`, цвет `OnSurfaceVariant`
- Текст `bodyMedium`, flex-fill
- Две кнопки-стрелки вплотную друг к другу:
  - `Icons.Default.ArrowDownward` (по убыванию)
  - `Icons.Default.ArrowUpward` (по возрастанию)
  - Размер кнопки: `30×30.dp`, `border-radius 6.dp`
  - Неактивная: фон `Surface`, граница `OutlineVariant`
  - Активная: фон `Primary`, граница `Primary`, иконка белая

Нажатие на любую стрелку:
1. Устанавливает сортировку = (данный пункт + данное направление)
2. Закрывает меню
3. Сохраняет выбор в `DataStore` (персистентно между сессиями)

**Дефолтная сортировка:** по дате создания, убывание (новые сверху).

Хроники без `startDate` при сортировке «по дате записей» помещаются в конец списка.

---

## 2. EditLogScreen

### Структура экрана

`Scaffold` с `TopAppBar` + белый фон контента.

**TopAppBar:**
- Навигация: иконка `Close` (X) — закрыть без сохранения
- Заголовок: «Редактирование»
- Trailing: `IconButton` с иконкой `Delete`, цвет `Error` — удалить хронику с подтверждением через `AlertDialog`

**Контент:** `Column` во весь экран, белый фон (`Surface`).

### Поля — стиль строк

Каждое поле — строка с иконкой слева, разделитель `HorizontalDivider` между строками.

Паттерн строки:
```
[Icon 20dp, OnSurfaceVariant]  [Column: Label 12sp OnSurfaceVariant / Value 15sp]
```

При фокусе на поле: иконка и label меняют цвет на `Primary`.

**Поле 1 — Название хроники**
- Иконка: `Icons.Default.MenuBook`
- Label: «Название хроники»
- `TextField`, однострочный, `singleLine = true`

**Поле 2 — Команда**
- Иконка: `Icons.Default.Group`
- Label: «Команда»
- `TextField`, однострочный
- Placeholder: пустая строка (нет подсказки)

**Поле 3 — Комментарий**
- Иконка: `Icons.Default.Chat`
- Label: «Комментарий»
- `TextField`, многострочный, `modifier = Modifier.weight(1f)` — занимает всё оставшееся место до кнопки
- Placeholder: «Заметки для себя...»

### Кнопка сохранения

`Button` полной ширины, `padding 16.dp` со всех сторон, `shape = RoundedCornerShape(28.dp)`.
- Фон: `Primary` (`#1A3A8F`)
- Текст: «Сохранить», белый

### Поведение с клавиатурой

При появлении клавиатуры поле «Комментарий» сжимается (через `weight(1f)`), кнопка «Сохранить» остаётся видна над клавиатурой. Использовать `WindowInsets.ime` для корректного отступа.

---

## 3. HitchLogScreen — карточка свойств хроники

### Позиция

Первый элемент в скролле, **перед** записями. Расположен между закреплённой карточкой статуса и первым `DateHeader`.

### Стиль — плоская секция во всю ширину (Вариант Б)

Белый фон (`Surface`), без скруглений, без внешних отступов. Верхний и нижний `HorizontalDivider` (`OutlineVariant`). Padding: `12.dp` вертикальный, `16.dp` горизонтальный.

Намеренно отличается от:
- Карточки статуса (у той фон `#e8edf7`, скруглённые края, внешние отступы)
- Карточек записей (те внутри `LazyColumn` с иконками типа записи)

### Содержимое

`Row` с `props-content` слева и кнопкой редактирования справа.

**Левая часть (`Column`, `weight(1f)`):**

- Название хроники: `bodyLarge`, `fontWeight = Medium`, `OnSurface`
- Команда (если `team != null && team.isNotBlank()`):
  - `Row`: иконка `Icons.Default.Group` `14.dp` `OnSurfaceVariant` + текст `bodySmall` `OnSurfaceVariant`
  - `marginTop = 4.dp`
- Комментарий (если `comment != null && comment.isNotBlank()`):
  - `Row`: иконка `Icons.Default.Chat` `14.dp` `OnSurfaceVariant` + текст `bodySmall` `OnSurfaceVariant`
  - `marginTop = 4.dp`

Если заполнено только название — показывается только название.

**Правая часть:**
- `IconButton`, иконка `Icons.Default.Edit`, цвет `Primary`
- По нажатию → переход на `EditLogScreen`

---

## Порядок реализации

1. `EditLogScreen` — добавить поля «Команда» и «Комментарий»
2. `HitchLogScreen` — добавить карточку свойств первым элементом в `LazyColumn`
3. `LogListScreen` — добавить `startDate` в карточку, добавить меню сортировки

---

## 4. Цветовые метки (Color Labels)

### Палитра

Хранится как enum `LogColor` в `domain/Data.kt`. Каждый цвет задаётся парой значений для светлой и тёмной темы.

```kotlin
enum class LogColor(val light: Color, val dark: Color) {
    BLUE   (Color(0xFF1A3A8F), Color(0xFF5B7FD4)),  // дефолт
    RED    (Color(0xFFC62828), Color(0xFFEF9A9A)),
    YELLOW (Color(0xFFF9A825), Color(0xFFFFD54F)),
    GREEN  (Color(0xFF2E7D32), Color(0xFF66BB6A)),
    PURPLE (Color(0xFF6A1B9A), Color(0xFFCE93D8)),
    CYAN   (Color(0xFF0288D1), Color(0xFF4FC3F7)),
    BLACK  (Color(0xFF212121), Color(0xFF616161)),
    WHITE  (Color(0xFFE8E8E8), Color(0xFFE0E0E0)),
}
```

Выбор активного цвета: `if (isSystemInDarkTheme()) color.dark else color.light`

### Хранение

Добавить поле в `HitchLog`:
```kotlin
val color: LogColor = LogColor.BLUE
```

В Firestore хранить как строку — имя enum (`"BLUE"`, `"RED"` и т.д.). При десериализации неизвестное значение → `BLUE`.

### LogListScreen — полоска слева в карточке

Убрать иконку книги из карточки. Вместо неё — цветная полоска `6.dp` шириной по всей высоте карточки слева.

```kotlin
Row(modifier = Modifier.fillMaxWidth()) {
    Box(modifier = Modifier
        .width(6.dp)
        .fillMaxHeight()
        .background(log.color.resolve())  // resolve() = light/dark по теме
    )
    // остальной контент карточки
}
```

Белый цвет (`WHITE`) на светлой теме: полоска `#E8E8E8` — достаточно светлее фона карточки чтобы читаться.

### EditLogScreen — выбор цвета

Новая строка между полем «Команда» и полем «Комментарий».

Структура строки — аналогична другим строкам (иконка + контент):
- Иконка: `Icons.Default.Palette`, `OnSurfaceVariant`
- Label: «Цветовая метка»
- Ниже label: горизонтальный ряд из 8 свотчей

Каждый свотч:
- `24.dp` диаметр, форма `CircleShape`
- Фон: `color.resolve()`
- Белый цвет: дополнительно `border = 0.5.dp, OutlineVariant`
- Выбранный: `border = 2.dp, outline` (цвет контура — `OutlineVariant` на светлой, `Outline` на тёмной) + иконка `Icons.Default.Check` внутри (белая для тёмных цветов, тёмная для жёлтого и белого)
- Нажатие → `viewModel.updateColor(color)` → `saveLog()` не вызывается сразу, только при нажатии «Сохранить»

### HitchLogScreen — полоска в карточке свойств

Карточка свойств использует Вариант В (полоска слева). Цвет полоски = `log.color.resolve()`.

```kotlin
Row(modifier = Modifier
    .fillMaxWidth()
    .clip(RoundedCornerShape(topEnd = 10.dp, bottomEnd = 10.dp))
    .border(...)
) {
    Box(modifier = Modifier
        .width(6.dp)
        .fillMaxHeight()
        .background(log.color.resolve())
    )
    // props content
}
```
