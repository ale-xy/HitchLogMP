package org.gmautostop.hitchlogmp.console

import org.gmautostop.hitchlogmp.console.logs.LogListError
import org.gmautostop.hitchlogmp.console.races.ConsoleError
import org.gmautostop.hitchlogmp.console.races.LegendItem
import org.gmautostop.hitchlogmp.console.races.NewRaceError
import org.gmautostop.hitchlogmp.console.races.StatusAction
import org.gmautostop.hitchlogmp.console.races.StepNote
import org.gmautostop.hitchlogmp.console.session.SignInError
import org.gmautostop.hitchlogmp.domain.model.race.RacePhase

/**
 * All user-visible strings of the console, in Russian. Components never hardcode text: they take it
 * from here, so the texts are reviewed in one place and a translation can replace this object later.
 */
object Strings {
    const val appTitle = "Консоль гонок ГМА"
    const val loading = "Загрузка…"

    // Sign-in
    const val signInTitle = "Вход в консоль"
    const val signInWithGoogle = "Войти через Google"
    const val signInOr = "или"
    const val email = "Почта"
    const val password = "Пароль"
    const val signIn = "Войти"
    const val signingIn = "Вход…"
    const val signOut = "Выйти"

    fun signInError(error: SignInError): String = when (error) {
        SignInError.EmptyEmail -> "Введите почту"
        SignInError.EmptyPassword -> "Введите пароль"
        SignInError.InvalidEmail -> "Неверный формат почты"
        SignInError.InvalidCredentials -> "Неверная почта или пароль"
        SignInError.UserDisabled -> "Аккаунт отключён"
        SignInError.TooManyRequests -> "Слишком много попыток. Попробуйте позже"
        SignInError.Network -> "Нет связи с сервером. Проверьте подключение"
        SignInError.OperationNotAllowed -> "Этот способ входа отключён в проекте"
        SignInError.SiteNotAllowed -> "Вход с этого адреса не разрешён настройками проекта. Сообщите администратору"
        SignInError.Cancelled -> ""
        SignInError.PopupBlocked -> "Браузер заблокировал окно входа. Разрешите всплывающие окна для этого сайта"
        SignInError.AccountExistsWithOtherMethod -> "Эта почта уже зарегистрирована с другим способом входа"
        SignInError.Unknown -> "Не удалось войти. Попробуйте ещё раз"
    }

    // Top bar and menus (design: Main, RaceSettings, m-Menu)
    const val brand = "Гонки ГМА"
    const val brandSubtitle = "консоль арбитра"
    const val sectionsLabel = "Разделы"
    const val raceSectionsLabel = "Разделы гонки"
    const val openMenu = "Меню"
    const val menuClose = "Закрыть"

    // No access (design: NoAccess)
    const val noAccessTitle = "Нет доступа"
    const val noAccessText = "Консоль открыта только организаторам и арбитрам гонок."
    fun signedInAs(who: String) = "Вы вошли как $who"

    // Race list (design: Main, RacesEmpty, m-Races)
    const val racesTitle = "Гонки"
    const val newRace = "Новая гонка"
    const val filterLabel = "Фильтр"
    const val filterAll = "Все"
    const val filterActive = "Активные"
    const val filterArchive = "Архив"
    const val columnRace = "Гонка"
    const val columnStart = "Старт"
    const val columnStatus = "Статус"
    const val columnArbiter = "Арбитр"
    const val racesEmpty = "Гонок пока нет"
    const val racesFootnote = "Показаны гонки, где вы арбитр или организатор. Время — по Москве."
    const val dateNotSet = "дата не задана"
    const val untitledRace = "Без названия"
    fun raceTitle(number: Int?, name: String): String =
        number?.let { "$it соревнования Гильдии" } ?: name.ifBlank { untitledRace }
    /** Phone: archived races in one line, «Архив: 182 соревнования Гильдии · 19.04.2025». */
    fun archiveLine(items: List<String>) = "Архив: " + items.joinToString("; ")

    fun phase(phase: RacePhase): String = when (phase) {
        RacePhase.DRAFT -> "Черновик"
        RacePhase.PUBLISHED -> "Опубликована"
        RacePhase.RUNNING -> "Идёт"
        RacePhase.JUDGING -> "Судейство"
        RacePhase.CLOSED -> "Завершена"
    }

    // New race (design: NewRace, m-NewRace)
    const val raceNumber = "Номер"
    const val raceName = "Название"
    const val raceKind = "Тип"
    const val raceKindLabel = "Тип гонки"
    const val kindSolo = "Одиночная"
    const val kindPair = "Парная"
    const val raceDate = "Дата"
    const val datePlaceholder = "дд.мм.гггг"
    const val cancel = "Отмена"
    const val create = "Создать"

    fun newRaceError(error: NewRaceError): String = when (error) {
        NewRaceError.InvalidNumber -> "Номер — целое число больше нуля"
        NewRaceError.NumberOrNameRequired -> "Укажите номер или название"
        NewRaceError.InvalidDate -> "Дата в формате дд.мм.гггг"
        is NewRaceError.Failed -> consoleError(error.error)
    }

    // Race settings (design: RaceSettings, m-RaceSettings)
    const val allRaces = "Все гонки"
    const val settings = "Настройки"
    const val settingsTitle = "Настройки гонки"
    const val status = "Статус"
    const val cannotPublish = "Гонку нельзя опубликовать"
    fun fillInLegend(items: List<LegendItem>) = "Заполните в легенде: " + items.joinToString(", ") { legendItem(it) }
    fun legendItem(item: LegendItem): String = when (item) {
        LegendItem.START -> "старт"
        LegendItem.FINISH -> "финиш"
        LegendItem.CONTROL_TIME -> "КВП"
        LegendItem.SAFETY_DEADLINE -> "СБ"
    }
    fun stepNote(note: StepNote): String = when (note) {
        is StepNote.Start -> "старт ${note.day} в ${note.time}"
        is StepNote.ControlEnd -> "конец КВП: ${note.day} в ${note.time}"
    }
    fun statusAction(action: StatusAction): String = when (action) {
        StatusAction.PUBLISH -> "Опубликовать"
        StatusAction.CLOSE -> "Закрыть гонку"
    }
    fun statusDialogTitle(action: StatusAction): String = when (action) {
        StatusAction.PUBLISH -> "Опубликовать гонку?"
        StatusAction.CLOSE -> "Закрыть гонку?"
    }
    const val publicPage = "Публичная страница"
    const val publicPageOn = "Включена"
    const val publicPageOff = "Выключена"
    const val arbiters = "Арбитры"
    const val arbiterContact = "Контакт для заявок и связи"
    const val removeArbiter = "Убрать арбитра"
    const val addArbiter = "Добавить арбитра"
    const val deleteSection = "Удаление"
    const val deleteDraft = "Удалить черновик гонки"
    const val delete = "Удалить"
    fun deleteDialogTitle(raceTitle: String) = "Удалить черновик «$raceTitle»?"
    const val deleteDialogText = "Легенда и участники будут удалены."

    // Legend (design: Legend, LegendEdit, LegendNew, LegendDialog, LegendText; phone: m-Legend, m-LegendEdit, m-LegendNew, m-LegendDialog, m-LegendText)
    const val legendTitle = "Легенда"
    const val legendStart = "Старт"
    const val legendStartAt = "Дата и время старта"
    const val legendStartAtHelper = "Время указывается в часовом поясе гонки"
    const val legendStartDate = "Дата"
    const val legendStartTime = "Время"
    const val legendStartPlace = "Место"
    const val legendStartType = "Тип старта"
    const val legendStartTypeHelper = "Пока доступен только беговой старт."
    const val legendDefaultStartType = "Беговой"
    const val legendCoordinateHint = "широта, долгота"
    const val legendStartCoords = "Координаты"
    const val legendStartCoordsHelper = "Широта, долгота"
    const val legendCheckpoints = "Контрольные пункты"
    const val legendCheckpointsEmpty = "Не заполнено"
    const val legendEmpty = "Пусто"
    const val legendNotFilled = "Не заполнено"
    const val legendNoClosures = "Нет закрытий"
    const val legendStartDateTime = "Дата и время"
    const val legendRestValue = "Рест"
    const val legendSafetyValue = "СБ"
    const val legendControlTimePair = "КВП (смешанная двойка)"
    const val legendFinishModeCheckpoint = "Финиш по КП"
    const val legendFinishModeCondition = "Финиш по условию"
    const val legendFinishMode = "Режим финиша"
    const val legendCheckpointCodeInvalid = "Введите код: число, число с буквой или одну букву. Код «Ф» зарезервирован для финиша."
    const val legendCheckpointCodeDuplicate = "Код КП должен быть уникальным в этой гонке."
    const val legendCheckpointAdd = "+ КП"
    const val legendCheckpointCoordinates = "Координаты"
    const val legendCheckpointCoordinatesHelper = "Широта, долгота"
    const val legendFinish = "Финиш"
    const val legendFinishDesc = "Описание"
    const val legendFinishCheckpointMode = "Как КП, с марками"
    const val legendFinishConditionMode = "По условию, без марок"
    const val legendFinishNotSet = "Финиш не задан (нет КП с кодом «Ф»)"
    const val legendClosure = "Закрытие"
    const val legendClosures = "Закрытия"
    const val legendClosuresNote = "Примечание к закрытиям"
    const val legendRest = "Рест, КВП, СБ"
    const val legendRestMinutes = "Рест, время"
    const val legendDurationHelper = "ЧЧ:ММ"
    const val legendRestTimePlaceholder = "чч:мм"
    const val legendRestParts = "Рест, частей"
    const val legendRestPartsHelper = ""
    const val legendControlTime = "КВП"
    const val legendSafetyDeadline = "СБ"
    const val legendSafetyDeadlineHelper = "Срок безопасности — дата и время"
    const val legendDateTimeInvalid = "Введите корректные дату и время старта"
    const val legendTimeInputInvalid = "Проверьте формат реста, количество частей, КВП и срок безопасности"
    const val legendCoordinatesInvalid = "Введите координаты в допустимом формате: широта, долгота"
    const val legendRestTimeInvalid = "Введите время как часы:минуты, например 9:30"
    const val legendRestPartsInvalid = "Введите целое число больше нуля"
    const val legendRestPartsRequired = "Укажите количество частей для ненулевого реста"
    const val legendControlTimeInvalid = "Введите КВП в формате ЧЧ:ММ"
    const val legendSafetyDeadlineInvalid = "Введите дату и время срока безопасности"
    const val legendCalendar = "Календарь"
    const val legendCalendarConfirm = "Применить"
    const val legendSafetyBeforeStart = "Срок безопасности не может быть раньше старта"
    const val legendMapUrlInvalid = "Введите корректную ссылку, начинающуюся с http:// или https://"
    const val legendFieldDateInvalid = "Проверьте дату и время"
    const val legendFieldCoordinatesInvalid = "Проверьте координаты"
    const val legendFieldClockInvalid = "Формат ЧЧ:ММ"
    const val legendFieldPartsInvalid = "Введите число больше нуля"
    const val legendFieldSafetyInvalid = "Проверьте срок безопасности"
    const val legendFieldMapUrlInvalid = "Проверьте ссылку"
    const val legendControlEndPreview = "Конец КВП"
    const val legendArbiter = "Арбитр"
    const val legendArbiterText = "Текст арбитра"
    const val legendArbiterTextHelper = "Контакты, примечания для участников"
    const val legendAdditional = "Дополнительная информация"
    const val legendFreeText = "Текст"
    const val legendMap = "Карта"
    const val legendMapUrl = "Ссылка на карту"
    const val legendMapUrlHelper = "Ссылка на карту"
    const val legendNotManager = "Только для руководителей"
    const val legendNotManagerText = "У вас нет прав на редактирование легенды этой гонки."
    const val legendTextDialogTitle = "Текст легенды"
    const val copy = "Скопировать"
    const val dialogClose = "Закрыть"
    const val save = "Сохранить"
    const val discard = "Не сохранять"
    const val stay = "Остаться"
    const val unsavedChangesTitle = "Сохранить изменения?"
    fun unsavedChangesText(from: String, to: String) = "В блоке «$from» есть несохранённые изменения. Перед тем как открыть «$to», сохраните их или отмените."
    const val edit = "Изменить"
    const val fill = "Заполнить"
    const val addItem = "Добавить"
    const val remove = "Удалить"
    const val importFromText = "Импорт из текста"
    const val importGPXKML = "Импорт GPX/KML"
    const val exportGPXKML = "Выгрузить GPX/KML"
    const val legendText = "Текст легенды"
    const val checkpointCode = "Номер"
    const val checkpointDescription = "Описание"
    const val checkpointCoordinates = "Координаты"
    const val checkpointGroupHint = "Группа определяется по коду: «1», «2» — строгий порядок; «1А», «1Б» — любой порядок внутри группы; «А» — плавающий."
    const val finishModeMarks = "Как КП, с марками"
    const val finishModeCondition = "По условию, без марок"
    const val restTimeLabel = "Рест"
    const val controlTimeLabel = "КВП"
    const val safetyDeadlineLabel = "СБ"
    const val closuresNoteDefault = "Все закрытия действуют только для проезда, пеший проход разрешён."
    const val mapFileNotUploaded = "Файл не загружен"
    const val mapFileUploaded = "Файл загружен"
    const val emptyPlaceholder = "Пусто"
    const val notFilled = "Не заполнено"
    const val noClosures = "Нет закрытий"

    // Add arbiter (design: AddArbiter, m-AddArbiter)
    const val inviteCode = "Код участника"
    const val inviteCodePlaceholder = "XXXX-XXXX"
    const val find = "Найти"
    const val codeNotFound = "Код не найден"
    const val alreadyArbiter = "Уже арбитр этой гонки"
    const val addArbiterAction = "Добавить"

    fun consoleError(error: ConsoleError): String = when (error) {
        ConsoleError.NotAuthenticated -> "Сессия истекла. Войдите снова"
        ConsoleError.PermissionDenied -> "Нет прав на это действие"
        ConsoleError.NotFound -> "Гонка не найдена"
        is ConsoleError.Other -> "Не удалось выполнить: ${error.message}"
    }

    // Chronicle list
    const val logsTitle = "Мои хроники"
    const val logsEmpty = "Хроник пока нет. Создайте хронику в приложении — она появится здесь."
    const val columnName = "Название"
    const val columnDate = "Дата"
    const val columnTeam = "Команда"
    const val noValue = "—"
    const val untitledLog = "Без названия"

    fun logListError(error: LogListError): String = when (error) {
        LogListError.NotAuthenticated -> "Сессия истекла. Войдите снова"
        LogListError.PermissionDenied -> "Нет доступа к хроникам"
        is LogListError.Other -> "Не удалось загрузить хроники: ${error.message}"
    }
}
