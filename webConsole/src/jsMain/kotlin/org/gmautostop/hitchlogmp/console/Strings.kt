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
    const val myRaceCode = "Мой код для гонок"
    const val codeHelp = "Передай код действующему организатору. После назначения консоль откроется автоматически."
    const val sendCode = "Отправь этот код организатору, когда тебя нужно добавить в гонку или назначить организатором."
    const val creatingCode = "Создаём код…"
    const val copyCode = "Скопировать код"
    const val newCode = "Новый код"
    const val replaceCode = "Перевыпустить"
    const val replaceTitle = "Перевыпустить код?"
    const val replaceWarning = "Старый код перестанет работать. Доступ и роли, которые тебе уже выданы, останутся."
    const val codeFailed = "Не удалось получить код"
    const val checkNetwork = "Проверь подключение к интернету и попробуй ещё раз."
    const val retry = "Повторить"
    const val copyFailed = "Скопируй код вручную."
    const val codeCopied = "Код скопирован"

    // Account name (design: NameDialog, Register)
    const val changeName = "Изменить имя"
    const val nameDialogTitle = "Твоё имя"
    const val nameLabel = "Имя"
    const val nameHint = "Это имя увидят при назначении организатором или арбитром. Имя арбитра также появится в легенде гонки"
    const val nameDialogHint = "$nameHint."
    const val profileLoadFailed = "Не удалось загрузить профиль"
    const val nameSaveFailed = "Не удалось сохранить имя. Попробуй ещё раз."
    const val nameRequired = "Укажи имя"
    val codeSteps = listOf(
        "Скопируй код и отправь его действующему организатору — в мессенджере или как удобно.",
        "Организатор введёт код в консоли и назначит тебя организатором или арбитром гонки.",
        "Консоль откроется сама, страницу перезагружать не нужно.",
    )
    val shortCodeSteps = listOf(
        "Скопируй код и отправь его действующему организатору.",
        "Он назначит тебя организатором или арбитром гонки.",
        "Консоль откроется сама.",
    )
    const val accessGranted = "Доступ получен"
    const val openingConsole = "Открываем консоль…"
    const val grantedOrganizer = "Тебя назначили организатором. Открываем консоль…"
    const val organizerRole = "Организатор"
    const val addOrganizer = "Добавить организатора"
    const val organizerInstruction = "Попроси человека прислать тебе его код. Он есть в профиле приложения HitchLog, а в консоли — на странице «Нет доступа» и в меню аккаунта."
    const val codeUnknown = "Код не найден. Сверь его с владельцем."
    const val accountFailure = "Не удалось назначить организатора. Проверь подключение к интернету и повтори."
    const val organizerGranted = "Роль организатора выдана."
    const val confirmOrganizer = "Назначить организатором"
    const val assigning = "Назначаем…"
    const val organizerPower = "Организатор создаёт гонки и назначает других организаторов. Хроники он видит только в тех гонках, где он арбитр."
    const val unnamedOwner = "Имя не указано"
    const val noNameWarning = "У аккаунта не указано имя, поэтому убедиться, что это тот человек, нельзя. Сверь код с владельцем, прежде чем назначать."
    const val accountFound = "Аккаунт найден по коду"
    const val targetCode = "Код аккаунта"
    fun newOrganizer(name: String) = if (name.isBlank()) organizerGranted else "$name теперь организатор"
    const val organizerResult = "Консоль откроется у него сама, перезагружать страницу не нужно. Он сможет создавать гонки и назначать других организаторов."
    const val addAnother = "Добавить ещё"
    const val done = "Готово"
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

    // Public race page (design: PublicMVP / m-PublicMVP)
    const val publicPageTitle = "Публичная страница гонки"
    const val publicArbiterNotAssigned = "не назначен"
    const val publicBrand = "Гильдия мастеров автостопа"
    const val publicRaceHeading = "соревнования Гильдии"
    const val publicControlTimeHours = "%d часов"
    const val publicRaceNotFound = "Гонка не найдена"
    const val publicPageDisabled = "Публичная страница гонки выключена"
    const val publicRaceLoadError = "Не удалось загрузить страницу гонки"
    const val publicParticipants = "Участники"
    const val publicSoloKind = "Одиночные гонки"
    const val publicPairKind = "Парные гонки"
    const val publicTeamKind = "Командные гонки"
    const val publicListNotPublished = "Список участников ещё не опубликован"
    const val publicMapLink = "Карта на Яндекс Картах"
    const val publicFullChronicle = "Вся хроника"
    const val publicRaceBack = "Назад к странице гонки"
    const val publicMarks = "Марки"
    const val publicMapFile = "GPX для навигатора"

    // Sign-in
    const val createAccount = "Создать аккаунт"
    const val registrationTitle = "Регистрация"
    const val continueWithGoogle = "Продолжить через Google"
    const val registrationHint = "Регистрация даёт только вход в аккаунт. Доступ к консоли выдаёт действующий организатор."
    const val registrationNetworkError = "Не удалось создать аккаунт. Проверь подключение к интернету и повтори."
    const val noAccount = "Нет аккаунта?"
    const val haveAccount = "Уже есть аккаунт?"
    const val passwordHint = "Не короче 6 символов"
    const val confirmPassword = "Повторите пароль"
    const val registering = "Создаём аккаунт…"
    const val signInTitle = "Вход в консоль"
    const val signInWithGoogle = "Войти через Google"
    const val signInOr = "или"
    const val email = "Почта"
    const val password = "Пароль"
    const val signIn = "Войти"
    const val signingIn = "Вход…"
    const val signOut = "Выйти"

    fun signInError(error: SignInError): String = when (error) {
        SignInError.EmptyName -> nameRequired
        SignInError.EmailTaken -> "Этот адрес уже зарегистрирован."
        SignInError.WeakPassword -> passwordHint
        SignInError.PasswordMismatch -> "Пароли не совпадают"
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
    fun signedInAs(who: String) = "Ты вошёл как $who"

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
    const val raceName = "Название"
    const val raceKind = "Тип"
    const val raceKindLabel = "Тип гонки"
    const val kindSolo = "Одиночная"
    const val kindPair = "Парная"
    const val cancel = "Отмена"
    const val create = "Создать"

    fun newRaceError(error: NewRaceError): String = when (error) {
        NewRaceError.NameRequired -> "Укажите название гонки"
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
        StatusAction.CLOSE -> "Завершить гонку"
    }
    fun statusDialogTitle(action: StatusAction): String = when (action) {
        StatusAction.PUBLISH -> "Опубликовать гонку?"
        StatusAction.CLOSE -> "Завершить гонку?"
    }
    const val publicPage = "Публичная страница"
    const val publicPageOn = "Включена"
    const val publicPageOff = "Выключена"
    const val publicOpen = "Открыть публичную страницу"
    const val arbiters = "Арбитры"
    const val arbiterContact = "Контакт для заявок и связи"
    const val removeArbiter = "Убрать арбитра"
    const val addArbiter = "Добавить арбитра"
    const val addSelfAsArbiter = "Добавить себя"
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
    const val legendCheckpointCodeRequired = "Введите номер КП."
    const val legendCheckpointCodeInvalid = "Номер КП должен быть числом, числом с буквой или одной буквой. Буква «Ф» зарезервирована для финиша."
    const val legendCheckpointCodeDuplicate = "Номер КП должен быть уникальным в этой гонке."
    const val legendCheckpointAdd = "+ КП"
    const val legendCheckpointCoordinates = "Координаты"
    const val legendCheckpointCoordinatesHelper = "Широта, долгота"
    const val legendFinish = "Финиш"
    const val legendFinishDesc = "Описание"
    const val legendFinishCheckpointMode = "Как КП, с марками"
    const val legendFinishConditionMode = "По условию, без марок"
    const val legendFinishNotSet = "Финиш не задан (нет КП с номером «Ф»)"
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
    const val addArbiterInSettings = "Добавь в настройках"
    const val goToLegend = "К легенде"
    const val legendAdditional = "Дополнительная информация"
    const val legendFreeText = "Текст"
    const val legendMap = "Ссылка на карту"
    const val legendMapUrl = "Ссылка на карту"
    const val legendMapUrlHelper = "Ссылка на карту"
    const val legendNotManager = "Только для руководителей"
    const val legendNotManagerText = "У вас нет прав на редактирование легенды этой гонки."
    const val legendChangesLocked = "После старта можно изменить только дополнительную информацию."
    const val legendChangesFailed = "Произошла непредвиденная ошибка"
    const val legendConfirmChangesTitle = "Изменить легенду?"
    const val legendConfirmChangesWarning = "Осторожно! На гонку уже поданы заявки. Если изменение действительно необходимо, арбитр обязан лично известить всех участников!"
    const val legendCancelChanges = "Не менять"
    const val legendConfirmChanges = "Менять"
    const val legendTextDialogTitle = "Текст легенды"
    const val copy = "Скопировать"
    const val dialogClose = "Закрыть"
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
    const val checkpointGroupHint = "Группа определяется по номеру КП: «1», «2» — строгий порядок; «1А», «1Б» — любой порядок внутри группы; «А» — плавающий."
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
        ConsoleError.Unexpected -> "Произошла непредвиденная ошибка"
        ConsoleError.AlreadyArbiter -> arbiterCannotBeParticipant
        ConsoleError.AlreadyParticipant -> participantCannotBeArbiter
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
    const val previousCrew = "Предыдущий экипаж"
    const val nextCrew = "Следующий экипаж"
    const val noChronicleInList = "нет"
    const val noChronicleTitle = "Хроники нет"
    const val noChronicleText = "Экипаж ещё не создал хронику гонки"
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
    const val publicationLabel = "Публикация хроник"
    const val publicationTimeTitle = "Время публикации хроник"
    const val publicationTimeDescription = "Хроники всех участников откроются на публичной странице разом, в это время. Отказаться от публикации нельзя."
    const val publicationDateField = "Дата"
    const val publicationMoscowTime = "Время по Москве"
    const val publicationCalculated = "Расчётное время по легенде"
    const val publicationFormula = "старт + весь rest + самый длинный КВП с учётом коэффициентов участвующих двоек"
    const val publicationRepublishDescription = "Опубликованная хроника на публичной странице будет заменена текущей: только активные записи, без истории правок и удалённых записей."
    const val publicationLoadError = "Не удалось загрузить сведения о публикации"
    const val publicationInvalidDate = "Укажите дату и время публикации"
    const val publicationTooEarly = "Время публикации не может быть раньше расчётного"
    const val publicationSaveError = "Не удалось изменить время публикации"
    const val publicationRepublishError = "Не удалось переопубликовать хронику"
    fun publicationRepublishTitle(number: Int?): String = "Переопубликовать хронику экипажа" + (number?.let { " №$it" } ?: "") + "?"
    fun publicationTimeInZone(zone: String): String = "Время ($zone)"
    const val chronicleInfoRunning = "Ведётся"
    const val chronicleInfoBothAccounts = "в HitchLog, оба аккаунта"
    const val chronicleInfoRecords = "Записей"
    const val chronicleInfoLastSync = "Последняя синхронизация"
    const val chronicleInfoLastSyncHelp = "Время последнего изменения записей, принятого сервером. Изменения из старых версий приложения здесь не учитываются."
    const val lateRecord = "создана в %s"
    const val earlyRecordMinutes = "на %d мин раньше времени записи"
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
    const val close = "Закрыть"
    const val save = "Сохранить"
    const val publish = "Опубликовать"
    const val publishList = "Опубликовать список"
    const val publishAgain = "Опубликовать снова"
    const val crewAccountRemovalLocked = "Гонка началась, и у экипажа есть хроника. Отвязка, замена аккаунта и удаление экипажа недоступны."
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
    const val arbiterCannotBeParticipant = "Это арбитр. Он не может быть участником"
    const val participantCannotBeArbiter = "Это участник. Он не может быть арбитром"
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
    fun participantsSubtitle(raceName: String?, count: Int): String =
        listOfNotNull(raceName?.trim()?.takeIf(String::isNotBlank), participantCount(count)).joinToString(" · ")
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
