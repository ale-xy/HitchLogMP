package org.gmautostop.hitchlogmp

import dev.gitlive.firebase.firestore.Timestamp
import kotlinx.datetime.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.format.FormatStringsInDatetimeFormats
import kotlinx.datetime.format.byUnicodePattern
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime

// Firestore stores moments (Timestamp). LocalDateTime is always the wall-clock time in the
// chronicle's time zone (see HitchLog.timeZone / chronicleTimeZone) — never the device zone implicitly.

fun Timestamp.toLocalDateTime(timeZone: TimeZone): LocalDateTime =
    toInstant().toLocalDateTime(timeZone)

fun Timestamp.toInstant() =
    Instant.fromEpochSeconds(seconds)

fun Instant.toTimestamp() =
    Timestamp(epochSeconds, 0)

fun LocalDateTime.toTimestamp(timeZone: TimeZone): Timestamp =
    toInstant(timeZone).toTimestamp()

@OptIn(FormatStringsInDatetimeFormats::class)
val dateFormat = LocalDate.Format { byUnicodePattern("dd.MM.yyyy") }

@OptIn(FormatStringsInDatetimeFormats::class)
val timeFormat = LocalTime.Format { byUnicodePattern("HH:mm") }

@OptIn(FormatStringsInDatetimeFormats::class)
val dateTimeFormat = LocalDateTime.Format { byUnicodePattern("dd.MM.yyyy HH:mm") }

@OptIn(FormatStringsInDatetimeFormats::class)
val timeFormatForDisplay = LocalDateTime.Format { byUnicodePattern("HH:mm") }

//fun LocalDate.minusDays(days: Int): LocalDate = this.minus(DatePeriod(days = days))
