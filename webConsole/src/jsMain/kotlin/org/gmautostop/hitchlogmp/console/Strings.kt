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
    const val close = "Закрыть"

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

    // Add arbiter (design: AddArbiter, m-AddArbiter)
    const val inviteCode = "Код участника"
    const val inviteCodePlaceholder = "XXXX-XXXX"
    const val find = "Найти"
    const val codeNotFound = "Код не найден"
    const val alreadyArbiter = "Уже арбитр этой гонки"
    const val add = "Добавить"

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
