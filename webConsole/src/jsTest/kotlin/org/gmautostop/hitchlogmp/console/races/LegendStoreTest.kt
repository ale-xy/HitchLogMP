package org.gmautostop.hitchlogmp.console.races

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.gmautostop.hitchlogmp.console.Strings
import org.gmautostop.hitchlogmp.console.routing.ConsoleRoute
import org.gmautostop.hitchlogmp.domain.AppError
import org.gmautostop.hitchlogmp.domain.model.race.Checkpoint
import org.gmautostop.hitchlogmp.domain.model.race.CrewMember
import org.gmautostop.hitchlogmp.domain.model.race.FINISH_CODE
import org.gmautostop.hitchlogmp.domain.model.race.FinishMode
import org.gmautostop.hitchlogmp.domain.model.race.Legend
import org.gmautostop.hitchlogmp.domain.model.race.Participant
import org.gmautostop.hitchlogmp.domain.model.race.Race
import org.gmautostop.hitchlogmp.domain.model.race.RaceStatus
import org.gmautostop.hitchlogmp.domain.repository.Response
import mui.material.CssBaseline
import mui.material.styles.ThemeProvider
import org.gmautostop.hitchlogmp.console.ui.races.LegendSections
import org.gmautostop.hitchlogmp.console.ui.theme.consoleTheme
import react.create
import react.dom.client.createRoot
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant
import kotlin.time.Clock
import kotlin.time.Duration.Companion.seconds

class LegendStoreTest {
    private val now = Instant.parse("2026-05-01T00:00:00Z")
    private val race = Race(id = "r1", name = "Парные №186", createdBy = "u1", status = RaceStatus.DRAFT,
        startAt = now, legend = Legend(startPlace = "Площадь"))
    private val repository = FakeRaceRepository()
    private val profiles = FakeProfileRepository()
    private val navigated = mutableListOf<ConsoleRoute>()
    private val time = MutableStateFlow(now - 1.seconds)

    private fun kotlinx.coroutines.test.TestScope.store(
        uid: String = "u1",
        checkpoints: Response<List<Checkpoint>> = Response.Success(listOf(Checkpoint(id = "c1", code = "А", description = "КП"))),
    ): LegendStore {
        repository.race.value = Response.Success(race)
        repository.checkpoints.value = checkpoints
        val clock = object : Clock {
            override fun now() = time.value
        }
        return LegendStore("r1", uid, repository, profiles, backgroundScope, navigated::add, clock, time)
    }

    @Test
    fun pendingApplicationsRequireConfirmationAndKeepTheDraftOnCancel() = runTest(UnconfinedTestDispatcher()) {
        val application = Participant(id = "crew", raceNumber = 7, members = listOf(CrewMember(name = "Иван")))
        repository.participantReadResult = Response.Success(listOf(application))
        val store = store()
        store.editSection(LegendSection.MAP)
        store.editDraft { copy(mapUrl = "https://map.example") }
        store.markDirty(LegendSection.MAP)
        store.saveMap("https://map.example")

        assertEquals(listOf(application), assertIs<LegendDialog.ConfirmChanges>(store.state.value.dialog).participants)
        assertEquals(listOf("readParticipants:r1"), repository.calls)
        assertTrue(repository.updatedRaces.isEmpty())
        store.cancelLegendChanges()
        assertEquals(LegendSection.MAP, store.state.value.editingSection)
        assertEquals("https://map.example", store.state.value.draft?.mapUrl)
        assertTrue(store.hasUnsaved())

        store.saveMap("https://map.example")
        repository.race.value = Response.Success(race.copy(legend = race.legend.copy(freeText = "Добавлено другим арбитром")))
        store.confirmLegendChanges()
        assertEquals(2, repository.calls.count { it == "readParticipants:r1" })
        assertEquals("https://map.example", repository.updatedRaces.single().legend.mapUrl)
        assertEquals("Добавлено другим арбитром", repository.updatedRaces.single().legend.freeText)
    }

    @Test
    fun savingBeforeSwitchingBlocksOpensApplicationWarning() = runTest(UnconfinedTestDispatcher()) {
        val application = Participant(id = "crew", raceNumber = 7)
        repository.participantReadResult = Response.Success(listOf(application))
        val store = store()
        store.editSection(LegendSection.MAP)
        store.editDraft { copy(mapUrl = "https://map.example") }
        store.markDirty(LegendSection.MAP)

        store.requestEditSection(LegendSection.FINISH)
        assertIs<LegendDialog.UnsavedBlock>(store.state.value.dialog)
        store.saveSection()
        assertEquals(LegendDialog.ConfirmChanges(listOf(application)), store.state.value.dialog)
        assertTrue(repository.updatedRaces.isEmpty())

        store.confirmLegendChanges()
        assertEquals("https://map.example", repository.updatedRaces.single().legend.mapUrl)
        assertEquals(LegendSection.FINISH, store.state.value.editingSection)
        assertNull(store.state.value.dialog)
    }

    @Test
    fun raceStartLocksPendingChangesAndAllowsAdditionalInformation() = runTest(UnconfinedTestDispatcher()) {
        repository.participantReadResult = Response.Success(listOf(Participant(id = "crew")))
        val store = store()
        store.saveFinish("Финиш", "", FinishMode.CONDITION)
        assertIs<LegendDialog.ConfirmChanges>(store.state.value.dialog)

        time.value = now
        assertTrue(assertIs<LegendContent.Loaded>(store.state.value.content).view.hasStarted)
        store.confirmLegendChanges()
        assertTrue(repository.savedCheckpoints.isEmpty())
        store.saveStart(null, "Старт", "", "")
        assertTrue(repository.updatedRaces.isEmpty())

        store.saveAdditional("Информация для участников")
        assertEquals(
            listOf("readParticipants:r1", "updateLegendAdditional:r1:Информация для участников"),
            repository.calls,
        )
    }

    @Test
    fun mapsRaceAndManagerAccess() = runTest(UnconfinedTestDispatcher()) {
        val store = store()
        val view = assertIs<LegendContent.Loaded>(store.state.value.content).view
        assertTrue(view.isManager)
        assertEquals("Площадь", view.legend.startPlace)
        assertEquals(now, view.startAt)
        assertEquals(listOf("А"), view.checkpoints.map { it.code })

        val reader = store(uid = "other")
        assertFalse(assertIs<LegendContent.Loaded>(reader.state.value.content).view.isManager)
    }

    @Test
    fun validatesCheckpointCodeAndUniquenessBeforeWriting() = runTest(UnconfinedTestDispatcher()) {
        val store = store()
        store.saveCheckpoint(Checkpoint(code = "Ф"))
        assertEquals("Номер КП должен быть числом, числом с буквой или одной буквой. Буква «Ф» зарезервирована для финиша.", store.state.value.validationError)
        assertTrue(repository.savedCheckpoints.isEmpty())

        store.saveCheckpoint(Checkpoint(code = "А"))
        assertTrue(store.state.value.validationError!!.contains("уникальным"))
        assertTrue(repository.savedCheckpoints.isEmpty())

        store.saveCheckpoint(Checkpoint(code = "12б", description = "new"))
        assertEquals("12Б", repository.savedCheckpoints.single().code)
        assertEquals(12, repository.savedCheckpoints.single().group)
        assertEquals("cp-new", repository.savedCheckpoints.single().id.ifBlank { "cp-new" })
    }

    @Test
    fun checkpointErrorsIdentifyEachInvalidFieldAndClearAfterCorrection() = runTest(UnconfinedTestDispatcher()) {
        val editor = store()
        editor.editCheckpointDraft("new-1", Checkpoint(code = " а ", coordinates = "bad"))
        editor.editCheckpointDraft("new-2", Checkpoint())
        editor.saveCheckpoints()

        val state = editor.state.value
        val expected = setOf("checkpointCode:new-1", "checkpointCoordinates:new-1", "checkpointCode:new-2")
        assertEquals(expected, editor.checkpointErrors(requireNotNull(state.draft)).keys)
        assertTrue(state.touchedFields.containsAll(expected))
        assertTrue(repository.savedCheckpoints.isEmpty())

        editor.editCheckpointDraft("new-1", Checkpoint(code = "2"))
        editor.editCheckpointDraft("new-2", Checkpoint(code = "3"))
        assertTrue(editor.checkpointErrors(requireNotNull(editor.state.value.draft)).isEmpty())
    }

    @Test
    fun validatesWholeCheckpointDraftBeforeFirstWriteAndSupportsMultipleRows() = runTest(UnconfinedTestDispatcher()) {
        val store = store()
        store.editCheckpointDraft("new-1", Checkpoint(code = "1А", description = "first"))
        store.editCheckpointDraft("new-2", Checkpoint(code = "Ф", description = "invalid"))
        store.markDirty(LegendSection.CHECKPOINTS)
        store.saveCheckpoints()
        assertTrue(repository.savedCheckpoints.isEmpty())
        assertEquals("Номер КП должен быть числом, числом с буквой или одной буквой. Буква «Ф» зарезервирована для финиша.", store.state.value.validationError)

        store.editCheckpointDraft("new-2", Checkpoint(code = "1Б", description = "second"))
        store.saveCheckpoints()
        assertEquals(listOf("1А", "1Б"), repository.savedCheckpoints.map { it.code })
        assertNull(store.state.value.dirty[LegendSection.CHECKPOINTS])
    }

    @Test
    fun firstFinishEditUsesCheckpointSnapshotLoadedAfterRace() = runTest(UnconfinedTestDispatcher()) {
        val editor = store(checkpoints = Response.Loading())
        assertFalse(assertIs<LegendContent.Loaded>(editor.state.value.content).view.checkpointsLoaded)
        editor.editSection(LegendSection.FINISH)
        assertNull(editor.state.value.editingSection)

        // A draft created in another section before the checkpoints arrive must be preserved.
        editor.editSection(LegendSection.START)
        editor.editDraft { copy(startPlace = "Черновик старта") }
        editor.finishEditing(LegendSection.START)
        val finish = Checkpoint(
            id = "finish",
            code = FINISH_CODE,
            description = "Первая строка\nВторая строка",
            coordinates = "59.95000, 30.33000",
            finishMode = FinishMode.CHECKPOINT,
        )
        repository.checkpoints.value = Response.Success(listOf(finish))
        editor.requestEditSection(LegendSection.FINISH)

        assertEquals(LegendSection.FINISH, editor.state.value.editingSection)
        val draft = requireNotNull(editor.state.value.draft)
        assertEquals(finish.description, draft.finishDescription)
        assertEquals(finish.coordinates, draft.finishCoordinates)
        assertEquals(finish.finishMode, draft.finishMode)
        assertEquals("Черновик старта", draft.startPlace)
    }

    @Test
    fun savesStartAndFinishThroughRepositoryAndClearsDirtyOnlyOnSuccess() = runTest(UnconfinedTestDispatcher()) {
        val store = store()
        store.editSection(LegendSection.START)
        assertEquals(LegendSection.START, store.state.value.editingSection)
        store.markDirty(LegendSection.START)
        store.saveStart(now, " Новый старт ", "Беговой", "59.95, 30.33")
        assertEquals(now, repository.updatedRaces.single().startAt)
        assertEquals("Новый старт", repository.updatedRaces.single().legend.startPlace)
        assertEquals("59.95000, 30.33000", repository.updatedRaces.single().legend.startCoords)
        assertNull(store.state.value.dirty[LegendSection.START])
        assertNull(store.state.value.editingSection)

        store.markDirty(LegendSection.FINISH)
        store.saveFinish("Дом", "59.95, 30.33", FinishMode.CHECKPOINT)
        val finish = repository.savedCheckpoints.single()
        assertEquals("Ф", finish.code)
        assertEquals("Дом", finish.description)
        assertEquals("59.95000, 30.33000", finish.coordinates)
        assertEquals(FinishMode.CHECKPOINT, finish.finishMode)
        assertNull(store.state.value.dirty[LegendSection.FINISH])
    }

    @Test
    fun localizedStartDraftAllowsPartialTypingThenValidatesAndSavesOnCommit() = runTest(UnconfinedTestDispatcher()) {
        val store = store()
        store.editDraft { copy(startDateText = "19122026", startTimeText = "0") }
        store.markDirty(LegendSection.START)
        store.saveStartFromDraft()
        assertEquals("0", store.state.value.draft?.startTimeText)
        assertEquals("Введите корректные дату и время старта", store.state.value.validationError)
        assertTrue(repository.updatedRaces.isEmpty())

        store.editDraft { copy(startTimeText = "03:04") }
        store.saveStartFromDraft()
        assertEquals(Instant.parse("2026-12-19T00:04:00Z"), repository.updatedRaces.single().startAt)
        assertEquals("2026-12-19", store.state.value.draft?.startDateText)
        assertEquals("03:04", store.state.value.draft?.startTimeText)
    }

    @Test
    fun savingUsesStateFlowDraftEvenBeforeAnInputCallback() = runTest(UnconfinedTestDispatcher()) {
        val store = store()
        assertEquals("2026-05-01", store.state.value.draft?.startDateText)
        store.saveStartFromDraft()
        assertEquals(now, repository.updatedRaces.single().startAt)
    }

    @Test
    fun restClockAndKvpHoursCommitOnlyAfterValidation() = runTest(UnconfinedTestDispatcher()) {
        val store = store()
        store.editDraft { copy(restTimeText = "9:", restPartsText = "2", controlTimeHoursText = "30:00", safetyDeadlineText = "2026-12-19T23:45") }
        store.markDirty(LegendSection.REST)
        store.saveRestFromDraft()
        assertEquals("9:", store.state.value.draft?.restTimeText)
        assertEquals(LegendSection.REST, store.state.value.validationSection)
        assertEquals("restTime", store.state.value.validationField)
        assertEquals("Введите время как часы:минуты, например 9:30", store.state.value.validationError)
        assertTrue(repository.updatedRaces.isEmpty())

        store.editDraft { copy(restTimeText = "9:00") }
        store.saveRestFromDraft()
        assertEquals(540, repository.updatedRaces.single().legend.restMinutes)
        assertEquals(2, repository.updatedRaces.single().legend.restParts)
        assertEquals(1800, repository.updatedRaces.single().legend.controlTimeMinutes)
        assertEquals(Instant.parse("2026-12-19T20:45:00Z"), repository.updatedRaces.single().legend.safetyDeadline)
        assertEquals("9:00", store.state.value.draft?.restTimeText)
        assertEquals("30:00", store.state.value.draft?.controlTimeHoursText)
    }

    @Test
    fun coordinatesValidateAcrossStartCheckpointsAndFinishAndSaveCanonically() = runTest(UnconfinedTestDispatcher()) {
        val store = store()
        store.editDraft { copy(startCoords = "abc55, xx37") }
        store.saveStartFromDraft()
        assertEquals(LegendSection.START, store.state.value.validationSection)
        assertTrue(repository.updatedRaces.isEmpty())
        store.editDraft { copy(startCoords = "59 30 N, 30 15 E") }
        store.saveStartFromDraft()
        assertEquals("59.50000, 30.25000", repository.updatedRaces.last().legend.startCoords)

        store.saveCheckpoint(Checkpoint(code = "1А", coordinates = "91, 181"))
        assertEquals(LegendSection.CHECKPOINTS, store.state.value.validationSection)
        assertTrue(repository.savedCheckpoints.isEmpty())
        store.saveCheckpoint(Checkpoint(code = "1А", coordinates = "59°30' N, 30°15' E"))
        assertEquals("59.50000, 30.25000", repository.savedCheckpoints.single().coordinates)
        store.saveCheckpoint(Checkpoint(code = "2А", coordinates = "31, 31"))
        assertEquals("31.00000, 31.00000", repository.savedCheckpoints.last().coordinates)

        store.saveFinish("Финиш", "59.5, 30.25", FinishMode.CONDITION)
        assertEquals("59.50000, 30.25000", repository.savedCheckpoints.last().coordinates)
    }

    @Test
    fun savingStartAllowsOldSafetyDeadlineButSafetyDeadlineMustFollowStart() = runTest(UnconfinedTestDispatcher()) {
        val store = store()
        repository.race.value = Response.Success(race.copy(legend = Legend(safetyDeadline = now)))
        store.editDraft { copy(startDateText = "2026-05-01", startTimeText = "04:00") }
        store.saveStartFromDraft()
        assertNull(store.state.value.validationSection)
        assertEquals(1, repository.updatedRaces.size)

        store.editDraft { copy(startDateText = "2026-05-01", startTimeText = "02:00") }
        store.saveStartFromDraft()
        store.editDraft { copy(safetyDeadlineText = "2026-05-01T01:00") }
        store.saveRestFromDraft()
        assertEquals(LegendSection.REST, store.state.value.validationSection)
    }

    @Test
    fun mapUrlMustBeHttpAndControlEndPreviewUsesRaceZoneAndMixedPairFormula() = runTest(UnconfinedTestDispatcher()) {
        val store = store()
        store.editDraft { copy(mapUrl = "javascript:alert(1)") }
        store.saveMap("javascript:alert(1)")
        assertEquals(LegendSection.MAP, store.state.value.validationSection)
        assertTrue(repository.updatedRaces.isEmpty())
        store.saveMap("https://maps.example/race?id=1")
        assertEquals("https://maps.example/race?id=1", repository.updatedRaces.single().legend.mapUrl)

        val draft = store.state.value.draft!!.copy(
            startDateText = "2026-12-19", startTimeText = "03:04", restTimeText = "9:00",
            controlTimeHoursText = "30:00", controlTimeMinutes = null,
        )
        assertEquals("20.12.2026 18:04", store.controlEndPreview(draft, org.gmautostop.hitchlogmp.domain.model.race.RaceKind.PAIR, "Europe/Moscow"))
        assertNull(store.controlEndPreview(draft.copy(restTimeText = ""), org.gmautostop.hitchlogmp.domain.model.race.RaceKind.PAIR, "Europe/Moscow"))
    }

    @Test
    fun controlDurationAcceptsMoreThanTwentyFourHoursWithoutWrapping() = runTest(UnconfinedTestDispatcher()) {
        val store = store()
        store.editDraft { copy(controlTimeHoursText = "36:15") }
        store.saveRestFromDraft()
        assertEquals(2175, repository.updatedRaces.single().legend.controlTimeMinutes)
    }

    @Test
    fun nonZeroRestRequiresPartsAndZeroRestDropsStaleParts() = runTest(UnconfinedTestDispatcher()) {
        val store = store()
        store.editDraft { copy(restTimeText = "1:00", restPartsText = "") }
        store.saveRestFromDraft()
        assertEquals("restParts", store.state.value.validationField)
        assertTrue(repository.updatedRaces.isEmpty())

        store.editDraft { copy(restTimeText = "0:00", restPartsText = "7") }
        store.saveRestFromDraft()
        assertEquals(0, repository.updatedRaces.single().legend.restMinutes)
        assertNull(repository.updatedRaces.single().legend.restParts)
    }

    @Test
    fun preservesDirtyStateAndSurfacesFailedWrites() = runTest(UnconfinedTestDispatcher()) {
        repository.writeResult = Response.Failure(AppError.NetworkError("Missing or insufficient permissions."))
        val store = store()
        store.markDirty(LegendSection.START)
        store.saveStart(now, "New", "", "")
        assertTrue(store.state.value.dirty[LegendSection.START] == true)
        assertEquals(ConsoleError.PermissionDenied, store.state.value.error)
    }

    @Test
    fun supportsLeaveConfirmationActions() = runTest(UnconfinedTestDispatcher()) {
        val store = store()
        var action = ""
        store.markDirty(LegendSection.START)
        store.requestLeaveSection(LegendSection.START, LegendSection.MAP,
            onStay = { action = "stay" }, onDiscard = { action = "discard" }, onSave = { action = "save" })
        assertEquals(LegendDialog.UnsavedBlock(LegendSection.START, LegendSection.MAP), store.state.value.dialog)
        store.stayOnSection()
        assertEquals("stay", action)
        store.requestLeaveSection(LegendSection.START, LegendSection.MAP,
            onStay = {}, onDiscard = { action = "discard" }, onSave = { action = "save" })
        store.discardSection(LegendSection.START)
        assertEquals("discard", action)
        assertNull(store.state.value.dialog)

        store.markDirty(LegendSection.MAP)
        store.requestLeaveSection(LegendSection.MAP, LegendSection.START,
            onStay = {}, onDiscard = {}, onSave = {
                assertNull(store.state.value.dialog)
                action = "save"
            })
        store.saveSection()
        assertEquals("save", action)
        assertNull(store.state.value.dialog)
    }

    @Test
    fun switchingEditBlocksConfirmsDirtyDraftAndKeepsTarget() = runTest(UnconfinedTestDispatcher()) {
        val store = store()
        store.editSection(LegendSection.START)
        store.editDraft { copy(startPlace = "Unsaved") }
        store.markDirty(LegendSection.START)

        store.requestEditSection(LegendSection.FINISH)
        assertEquals(LegendDialog.UnsavedBlock(LegendSection.START, Strings.legendFinish), store.state.value.dialog)
        assertEquals(LegendSection.START, store.state.value.editingSection)
        store.discardSection(LegendSection.START)
        assertEquals(LegendSection.FINISH, store.state.value.editingSection)
        assertEquals("Площадь", store.state.value.draft?.startPlace)
    }

    @Test
    fun keepsFormDraftInStateFlowAndResetsOnlyThatBlock() = runTest(UnconfinedTestDispatcher()) {
        val store = store()
        store.editSection(LegendSection.START)
        store.editDraft { copy(startPlace = "Черновик", mapUrl = "https://example.com/map") }
        store.markDirty(LegendSection.START)
        assertEquals("Черновик", store.state.value.draft?.startPlace)
        assertEquals("https://example.com/map", store.state.value.draft?.mapUrl)

        store.resetDraft(LegendSection.START)
        assertEquals("Площадь", store.state.value.draft?.startPlace)
        assertEquals("https://example.com/map", store.state.value.draft?.mapUrl)
        assertNull(store.state.value.dirty[LegendSection.START])
        assertNull(store.state.value.editingSection)
    }

    @Test
    fun navigationWaitsForDiscardOrSuccessfulSaveOfDirtyBlock() = runTest(UnconfinedTestDispatcher()) {
        val store = store()
        val destination = ConsoleRoute.RaceSettings("r1")
        store.editDraft { copy(startPlace = "Changed") }
        store.markDirty(LegendSection.START)
        store.requestNavigation(destination, "Настройки")
        assertTrue(navigated.isEmpty())
        store.discardSection(LegendSection.START)
        assertEquals(listOf<ConsoleRoute>(destination), navigated)

        navigated.clear()
        store.editDraft { copy(startPlace = "Saved") }
        store.markDirty(LegendSection.START)
        store.requestNavigation(destination, "Настройки")
        store.saveSection()
        assertEquals("Saved", repository.updatedRaces.last().legend.startPlace)
        assertEquals(listOf<ConsoleRoute>(destination), navigated)
    }

    @Test
    fun legendFormsRenderAndKeepPartialInput() = runTest(UnconfinedTestDispatcher()) {
        val editor = store()
        val host = js("document.createElement('div')")
        js("document.body").appendChild(host)
        val root = createRoot(host.unsafeCast<web.dom.Element>())
        val dom = js("require('react-dom')")
        fun render(section: String, width: Int = 1080) {
            host.style.width = "${width}px"
            editor.editSection(section)
            val current = editor.state.value
            dom.flushSync {
                root.render(ThemeProvider.create {
                    theme = consoleTheme
                    CssBaseline()
                    LegendSections {
                        store = editor
                        state = current
                        view = (current.content as LegendContent.Loaded).view
                        desktop = width > 600
                    }
                })
            }
        }
        fun fields(): dynamic = host.querySelectorAll(".MuiTextField-root")
        fun rect(index: Int): dynamic = fields()[index].getBoundingClientRect()
        fun type(index: Int, text: String) {
            val input = fields()[index].querySelector("input")
            input.focus()
            val setter = js("Object.getOwnPropertyDescriptor(HTMLInputElement.prototype, 'value').set")
            setter.call(input, text)
            input.dispatchEvent(js("new Event('input', {bubbles:true})"))
        }
        // MUI chooses its desktop picker by pointer type. Linux headless Chrome
        // can report no pointer, even when the test renders a desktop layout.
        val browser = js("window")
        val matchMedia = browser.matchMedia
        browser.matchMedia = { query: String ->
            matchMedia.call(browser, if (query.contains("pointer: fine")) "all" else query)
        }
        try {
            render(LegendSection.CHECKPOINTS)
            val description = fields()[1].querySelector("textarea")
            description.focus()
            val setValue = js("Object.getOwnPropertyDescriptor(HTMLTextAreaElement.prototype, 'value').set")
            setValue.call(description, "До КП")
            description.setSelectionRange(3, 3)
            description.dispatchEvent(js("new Event('input', {bubbles:true})"))
            // The parent has not received the store update yet.
            assertEquals("До КП", description.value as String)
            render(LegendSection.CHECKPOINTS)
            assertEquals(3, fields()[1].querySelector("textarea").selectionStart as Int)

            render(LegendSection.START)
            assertEquals("text", fields()[0].querySelector("input").type as String)
            assertEquals(0, host.querySelectorAll("input[type='time']").length as Int)
            assertTrue(host.querySelector("svg[data-testid='CalendarIcon']") != null, "Desktop picker should show a calendar button")
            assertEquals(4, fields().length as Int)
            render(LegendSection.REST)
            assertEquals(4, fields().length as Int)
            assertEquals("text", fields()[2].querySelector("input").type as String)
            assertTrue((fields()[2].textContent as String).contains("КВП (смешанная двойка)"))
            for (index in listOf(0, 2)) {
                type(index, "3615")
                render(LegendSection.REST)
                assertEquals("36:15", fields()[index].querySelector("input").value as String)
                type(index, "361:15")
                render(LegendSection.REST)
                assertEquals("1:15", fields()[index].querySelector("input").value as String)
            }
            editor.editDraft { copy(restTimeText = "09:00", controlTimeHoursText = "36:15") }
            render(LegendSection.REST)
            assertEquals("36:15", fields()[2].querySelector("input").value as String)
            for (width in listOf(1080, 640, 360)) {
                render(LegendSection.REST, width)
                val preview = fields()[2].parentElement.nextElementSibling
                assertEquals("Конец КВП: 03.05.2026 00:15", preview.textContent as String)
                assertTrue(preview.scrollWidth <= preview.clientWidth)
                assertTrue(preview.scrollHeight <= preview.clientHeight)
                val deadlineTop = rect(3).top as Double
                editor.editDraft { copy(controlTimeHoursText = "") }
                render(LegendSection.REST, width)
                assertEquals(deadlineTop, rect(3).top as Double)
                editor.editDraft { copy(controlTimeHoursText = "36:15") }
            }
            assertEquals(0, host.querySelectorAll("input[type='date']").length as Int)
        } finally {
            browser.matchMedia = matchMedia
            root.unmount()
            host.remove()
        }
    }
}
