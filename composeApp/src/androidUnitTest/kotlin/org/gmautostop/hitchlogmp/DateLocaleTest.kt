package org.gmautostop.hitchlogmp

import kotlinx.datetime.LocalDate
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals

class DateLocaleTest {
    @Test
    fun russianRaceDateOmitsWeekdayAndPreservesChronicleFormat() {
        val original = Locale.getDefault()
        try {
            Locale.setDefault(Locale.forLanguageTag("ru-RU"))
            val date = LocalDate(2026, 12, 14)
            assertEquals("14 декабря 2026", formatDateLocale(date, includeWeekday = false))
            assertEquals("14 декабря 2026, понедельник", formatDateLocale(date))
        } finally {
            Locale.setDefault(original)
        }
    }
}
