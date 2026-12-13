package org.gmautostop.hitchlogmp.console

import org.gmautostop.hitchlogmp.console.logs.LogListError
import org.gmautostop.hitchlogmp.console.participants.AccountStatus
import org.gmautostop.hitchlogmp.console.races.ConsoleError
import org.gmautostop.hitchlogmp.console.races.LegendItem
import org.gmautostop.hitchlogmp.console.races.NewRaceError
import org.gmautostop.hitchlogmp.console.races.StatusAction
import org.gmautostop.hitchlogmp.console.races.StepNote
import org.gmautostop.hitchlogmp.console.session.SignInError
import org.gmautostop.hitchlogmp.domain.model.race.CrewCategory
import org.gmautostop.hitchlogmp.domain.model.race.RacePhase

/**
 * All user-visible strings of the console, in Russian. Components never hardcode text: they take it
 * from here, so the texts are reviewed in one place and a translation can replace this object later.
 */
object Strings {
    fun countWord(value: Int, one: String, few: String, many: String): String {
        val mod100 = value % 100
        return when {
            mod100 in 11..14 -> many
            value % 10 == 1 -> one
            value % 10 in 2..4 -> few
            else -> many
        }
    }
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

    // Race chronicles (design: ChronicleList, Chronicle, ChronicleNoLog, m-ChronicleList, m-Chronicle, m-ChronicleNoLog)
    const val chroniclesTitle = "Хроники"
    const val chronicles = "Хроники"
    const val columnCrew = "Экипаж"
    const val columnChronicle = "Хроника"
    const val columnState = "Состояние"
    const val columnRecords = "Записей"
    const val columnEdits = "Правок"
    const val columnSync = "Синхронизация"
    const val chroniclesOnlyArbiters = "Хроники доступны только арбитрам гонки"
    const val chronicleLoadError = "Не удалось загрузить хронику"
    const val notSignedIn = "Войдите в консоль"
    const val paperChronicle = "Бумажная"
    const val recordStateUnknown = "—"
    const val noChroniclesInRace = "Хроник пока нет"
    const val chronicleHeaderPrefix = "Хроника"
    const val timeChangedLabel = "время:"
    const val textChangedLabel = "текст:"
    const val chronicleTypeApp = "HitchLog"
    const val chronicleTypePaper = "Бумажная, оцифрована"
    const val stateFinish = "финиш"
    const val stateRetire = "сход"
    const val noChronicleTitle = "Хроники нет"
    const val noChronicleText = "Экипаж ещё не создал хронику гонки и не привязал существующую"
    const val backToChronicles = "Все хроники"
    const val openChronicleFor = "Открыть хронику экипажа"
    const val viewChronicle = "Хроника"
    const val viewEditsByTime = "Правки по времени"
    const val editColumnTime = "Правка в"
    const val editColumnChange = "Что"
    const val editColumnAuthor = "Кто"
    const val editColumnRecord = "Запись"
    const val unknownEditAuthor = "—"
    const val showEdits = "Показывать правки"
    const val editsSummary = "Правок: %d · удалено: %d · создано позже события: %d"
    const val published = "Опубликованы"
    const val scheduled = "Запланирована"
    const val changeTime = "Изменить время"
    const val republish = "Переопубликовать"
    const val chronicleInfoRunning = "Ведётся"
    const val chronicleInfoBothAccounts = "в HitchLog, оба аккаунта"
    const val chronicleInfoRecords = "Записей"
    const val chronicleInfoLastSync = "Последняя синхронизация"
    const val lateRecord = "создана в %s"
    const val lateRecordMinutes = "на %d мин позже времени записи"
    const val deletedRecord = "удалена"
    const val recordDeleted = "Удалена"
    const val recordUpdated = "Изменена"
    const val recordCreated = "Создана"
    const val timeChanged = "время: %s → %s"
    const val textChanged = "текст: «%s» → «%s»"
    const val duplicateRecord = "дубль %s"

    // Record type labels (matching the design)
    const val recordStart = "Старт"
    const val recordLift = "Посадка"
    const val recordGetOff = "Выход"
    const val recordWalk = "Пешком"
    const val recordWalkEnd = "Конец пешком"
    const val recordCheckpoint = "КП"
    const val recordMeet = "Встреча"
    const val recordRestOn = "Отдых начало"
    const val recordRestOff = "Отдых конец"
    const val recordOffsideOn = "Офсайд начало"
    const val recordOffsideOff = "Офсайд конец"
    const val recordFinish = "Финиш"
    const val recordRetire = "Сход"
    const val recordFreeText = "Свободный текст"

    // Participants (design: Participants, CrewNew, CrewAccounts, PublishDialog, m-Participants)
    const val participants = "Участники"
    const val participantsEmpty = "Экипажей пока нет"
    const val addCrew = "Добавить экипаж"
    const val editCrew = "Изменить"
    const val crewNumber = "№ экипажа"
    const val crewPhone = "Телефон"
    const val chronicleMode = "Хроника"
    const val chronicleApp = "HitchLog"
    const val chroniclePaper = "Бумажная"
    const val leader = "Ведущий"
    const val follower = "Ведомый"
    const val name = "Имя и фамилия"
    const val sex = "Пол"
    const val sexMale = "М"
    const val sexFemale = "Ж"
    const val link = "Привязать"
    const val unlink = "Отвязать"
    const val alreadyLinked = "Уже привязан к другому участнику"
    const val save = "Сохранить"
    const val publish = "Опубликовать"
    const val publishList = "Опубликовать список"
    const val publishAgain = "Опубликовать снова"
    const val deleteCrew = "Удалить экипаж"
    const val categoryMale = "Мужская"
    const val categoryFemale = "Женская"
    const val categoryMixed = "Смешанная"
    const val invalidCrewNumber = "Номер — целое число больше нуля"
    const val crewNumberTaken = "Экипаж с таким номером уже есть"
    const val enterName = "Введите имя"
    const val addFollower = "Ведомый"
    const val forTriple = "для тройки"
    const val removeSecondFollower = "Убрать второго ведомого"
    const val accountAlreadyLinkedToRace = "Аккаунт уже привязан к другому участнику этой гонки"
    const val accountCannotBeLinked = "К этому аккаунту нельзя привязать код участника"
    const val inviteCodeUnavailable = "Код участника не найден или экипаж уже удалён"
    const val newCrewTitle = "Новый экипаж"
    const val crewFabLabel = "Экипаж"
    fun crewTitle(number: String) = "Экипаж №$number"
    const val publishParticipantsConfirm = "Опубликовать список участников?"
    fun publishParticipantsDescription(count: Int) = "$count экипаж${crewPlural(count)}. Список увидят участники в приложении и на публичной странице гонки."
    const val deleteCrewConfirmTitle = "Удалить экипаж?"
    const val deleteCrewConfirmText = "Экипаж будет удалён из гонки. Привязанные аккаунты участников отвяжутся."
    const val category = "Категория"
    const val phone = "Телефон"
    const val invalidPhone = "Введите международный номер с кодом страны"
    const val discardChangesTitle = "Сохранить изменения?"
    const val discardChangesText = "В экипаже есть несохранённые изменения. Сохраните их или отмените."
    const val discardChanges = "Не сохранять"
    const val keepEditing = "Остаться"
    const val searching = "Ищем…"
    const val linking = "Привязываем…"
    const val invalidInviteCode = "Формат кода XXXX-XXXX"
    const val pairCrew = "двойка"
    const val tripleCrew = "тройка"
    const val chronicleHitchLog = "HitchLog"
    const val memberName = "Имя и фамилия"
    const val accountHitchLog = "Аккаунт HitchLog"
    const val linked = "привязан"
    const val linkedAccount = "Аккаунт привязан"
    const val accountTaken = "Аккаунт уже привязан"
    const val columnNumber = "№"
    const val listChangedAfterPublish = "Список изменён после публикации"
    fun listPublishedAt(time: String) = "Список опубликован $time"
    fun listChangedAt(time: String) = "$listChangedAfterPublish $time"
    fun participantCount(count: Int): String = if (count == 0) "Экипажей нет" else "$count экипаж${crewPlural(count)}"
    fun participantsSubtitle(raceNumber: Int?, count: Int): String =
        listOfNotNull(raceNumber?.toString(), participantCount(count)).joinToString(" · ")
    private fun crewPlural(count: Int) = when {
        count % 10 == 1 && count % 100 != 11 -> ""
        count % 10 in 2..4 && count % 100 !in 12..14 -> "а"
        else -> "ей"
    }

    fun categoryLabel(category: CrewCategory): String = when (category) {
        CrewCategory.MALE -> categoryMale
        CrewCategory.FEMALE -> categoryFemale
        CrewCategory.MIXED -> categoryMixed
    }

    fun crewFormCategoryLabel(category: CrewCategory, memberCount: Int): String =
        "${categoryLabel(category)} ${if (memberCount > 2) tripleCrew else pairCrew}"

    fun accountStatusLabel(status: AccountStatus): String = when (status) {
        AccountStatus.LINKED -> "✓ аккаунт привязан"
        AccountStatus.NO_ACCOUNT -> "нет аккаунта"
        AccountStatus.NOT_NEEDED -> "аккаунт не нужен"
    }
}
