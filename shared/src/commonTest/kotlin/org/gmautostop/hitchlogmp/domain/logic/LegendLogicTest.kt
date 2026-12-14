package org.gmautostop.hitchlogmp.domain.logic

import kotlin.test.Test
import kotlin.test.assertEquals
import org.gmautostop.hitchlogmp.domain.model.race.Checkpoint
import org.gmautostop.hitchlogmp.domain.model.race.Legend
import org.gmautostop.hitchlogmp.domain.model.race.Race
import org.gmautostop.hitchlogmp.domain.model.race.RaceKind
import org.gmautostop.hitchlogmp.domain.model.race.RaceStatus
import kotlinx.datetime.Instant

class LegendLogicTest {

    @Test
    fun `groupInfo - pure number codes are ordered`() {
        val cp1 = Checkpoint(code = "1")
        val cp2 = Checkpoint(code = "2")
        val cp12 = Checkpoint(code = "12")

        assertEquals(CheckpointGroup(group = 1, isFloating = false, isOrdered = true), cp1.groupInfo())
        assertEquals(CheckpointGroup(group = 2, isFloating = false, isOrdered = true), cp2.groupInfo())
        assertEquals(CheckpointGroup(group = 12, isFloating = false, isOrdered = true), cp12.groupInfo())
    }

    @Test
    fun `groupInfo - number with letter suffix is any order in group`() {
        val cp1a = Checkpoint(code = "1А")
        val cp1b = Checkpoint(code = "1Б")
        val cp2a = Checkpoint(code = "2А")

        assertEquals(CheckpointGroup(group = 1, isFloating = false, isOrdered = false), cp1a.groupInfo())
        assertEquals(CheckpointGroup(group = 1, isFloating = false, isOrdered = false), cp1b.groupInfo())
        assertEquals(CheckpointGroup(group = 2, isFloating = false, isOrdered = false), cp2a.groupInfo())
    }

    @Test
    fun `groupInfo - letter-only codes are floating`() {
        val cpA = Checkpoint(code = "А")
        val cpB = Checkpoint(code = "Б")

        assertEquals(CheckpointGroup(group = null, isFloating = true, isOrdered = false), cpA.groupInfo())
        assertEquals(CheckpointGroup(group = null, isFloating = true, isOrdered = false), cpB.groupInfo())
    }

    @Test
    fun `sortCheckpointsForLegend - ordered by group then code, then floating, then finish`() {
        val checkpoints = listOf(
            Checkpoint(id = "1", code = "2Б", group = 2),
            Checkpoint(id = "2", code = "1А", group = 1),
            Checkpoint(id = "3", code = "Ф", group = null, finishMode = org.gmautostop.hitchlogmp.domain.model.race.FinishMode.CONDITION),
            Checkpoint(id = "4", code = "1", group = 1),
            Checkpoint(id = "5", code = "2", group = 2),
            Checkpoint(id = "6", code = "2А", group = 2),
            Checkpoint(id = "7", code = "А", group = null),
            Checkpoint(id = "8", code = "Б", group = null),
        )

        val sorted = sortCheckpointsForLegend(checkpoints)
        val codes = sorted.map { it.code }
        assertEquals(listOf("1", "1А", "2", "2А", "2Б", "А", "Б", "Ф"), codes)
    }

    @Test
    fun `sortCheckpointsForLegend - finish stays last after floating checkpoints`() {
        val sorted = sortCheckpointsForLegend(listOf(
            Checkpoint(code = "Я"),
            Checkpoint(code = "Ф", finishMode = org.gmautostop.hitchlogmp.domain.model.race.FinishMode.CONDITION),
            Checkpoint(code = "1"),
        ))
        assertEquals(listOf("1", "Я", "Ф"), sorted.map { it.code })
    }

    @Test
    fun `generateLegendText - basic legend with start, checkpoints, finish, rest, KVP, SB, closures, arbiter`() {
        val race = Race(
            id = "race1",
            number = 185,
            name = "Парные гонки",
            kind = RaceKind.PAIR,
            status = RaceStatus.PUBLISHED,
            timeZone = "Europe/Moscow",
            startAt = Instant.parse("2026-04-18T05:00:00Z"), // 08:00 Moscow
            legend = Legend(
                startPlace = "ж.д. пл. Дачное",
                startType = "Беговой",
                startCoords = "59.95, 30.33",
                restMinutes = 540, // 9:00
                restParts = 9,
                controlTimeMinutes = 1800,
                safetyDeadline = Instant.parse("2026-04-19T20:00:00Z"), // 23:00 Moscow
                closures = listOf(
                    "А-181 «Скандинавия» между 53 км и 99 км",
                    "А-121 «Сортавала» от КАД до 27 км",
                ),
                closuresNote = "Все закрытия действуют только для проезда, пеший проход разрешён.",
                arbiterText = "Алексей Кричун",
                freeText = "Дополнительная информация",
                mapUrl = "https://maps.example/race",
            ),
            arbiters = listOf("arb1"),
            arbiterInfo = mapOf("arb1" to org.gmautostop.hitchlogmp.domain.model.race.ArbiterInfo(name = "Алексей Кричун")),
        )

        val checkpoints = listOf(
            Checkpoint(id = "1", code = "1А", group = 1, description = "Лисино-Корпус, пересечение дорог...", coordinates = "59.44, 30.71"),
            Checkpoint(id = "2", code = "1Б", group = 1, description = "Поворот на НСТ «Колгомпя»..."),
            Checkpoint(id = "3", code = "2А", group = 2, description = "Поворот на Керро..."),
            Checkpoint(id = "4", code = "Ф", group = null, description = "Санкт-Петербург, Земледельческая улица...", finishMode = org.gmautostop.hitchlogmp.domain.model.race.FinishMode.CONDITION, coordinates = "59.98, 30.33"),
        )

        val text = generateLegendText(race, race.legend, checkpoints)

        // Check key parts
        assertEquals(true, text.contains("185 соревнования Гильдии. Парные гонки"))
        assertEquals(true, text.contains("Старт: 08:00 18.04.2026, ж.д. пл. Дачное, беговой"))
        assertEquals(true, text.contains("КП 1А: Лисино-Корпус, пересечение дорог..."))
        assertEquals(true, text.contains("КП 1Б: Поворот на НСТ «Колгомпя»..."))
        assertEquals(true, text.contains("КП 2А: Поворот на Керро..."))
        assertEquals(true, text.contains("Финиш: Санкт-Петербург, Земледельческая улица..."))
        assertEquals(true, text.contains("Рест: 9:00/9"))
        assertEquals(true, text.contains("КВП: 30 часов"))
        assertEquals(true, text.contains("СБ: 23:00 19.04.2026"))
        assertEquals(true, text.contains("Закрытия:"))
        assertEquals(true, text.contains("А-181 «Скандинавия» между 53 км и 99 км"))
        assertEquals(true, text.contains("Все закрытия действуют только для проезда, пеший проход разрешён."))
        assertEquals(true, text.contains("Арбитр: Алексей Кричун"))
        assertEquals(true, text.contains("Дополнительная информация"))
        assertEquals(true, text.contains("Карта: https://maps.example/race"))
        assertEquals(false, text.contains("59.95, 30.33"))
        assertEquals(false, text.contains("59.44, 30.71"))
        assertEquals(false, text.contains("59.98, 30.33"))
    }

    @Test
    fun `generateLegendText - empty legend produces minimal text`() {
        val race = Race(
            id = "race1",
            number = 1,
            name = "Тест",
            kind = RaceKind.SOLO,
            status = RaceStatus.DRAFT,
            timeZone = "Europe/Moscow",
            legend = Legend(),
        )

        val text = generateLegendText(race, race.legend, emptyList())

        // Race title includes the race name
        assertEquals(true, text.contains("1 соревнования Гильдии. Тест. Одиночные гонки"))
    }

    @Test
    fun `generateLegendText - only rest minutes without parts`() {
        val race = Race(
            id = "race1",
            number = 1,
            name = "Тест",
            kind = RaceKind.SOLO,
            status = RaceStatus.DRAFT,
            timeZone = "Europe/Moscow",
            legend = Legend(restMinutes = 540),
        )

        val text = generateLegendText(race, race.legend, emptyList())
        assertEquals(true, text.contains("Рест: 9:00"))
    }

    @Test
    fun `generateLegendText - only rest parts without minutes`() {
        val race = Race(
            id = "race1",
            number = 1,
            name = "Тест",
            kind = RaceKind.SOLO,
            status = RaceStatus.DRAFT,
            timeZone = "Europe/Moscow",
            legend = Legend(restParts = 5),
        )

        val text = generateLegendText(race, race.legend, emptyList())
        assertEquals(true, text.contains("Рест: 5 частей"))
    }

    @Test
    fun `generateLegendText - no arbiterText falls back to arbiterInfo`() {
        val race = Race(
            id = "race1",
            number = 1,
            name = "Тест",
            kind = RaceKind.SOLO,
            status = RaceStatus.DRAFT,
            timeZone = "Europe/Moscow",
            legend = Legend(),
            arbiters = listOf("arb1", "arb2"),
            arbiterInfo = mapOf(
                "arb1" to org.gmautostop.hitchlogmp.domain.model.race.ArbiterInfo(name = "Иван"),
                "arb2" to org.gmautostop.hitchlogmp.domain.model.race.ArbiterInfo(name = "Петр"),
            ),
        )

        val text = generateLegendText(race, race.legend, emptyList())
        assertEquals(true, text.contains("Арбитр: Иван, Петр"))
    }
}
