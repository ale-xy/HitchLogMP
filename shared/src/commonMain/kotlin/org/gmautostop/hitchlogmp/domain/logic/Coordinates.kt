package org.gmautostop.hitchlogmp.domain.logic

import kotlin.math.abs
import kotlin.math.round

data class CoordinatePair(val latitude: Double, val longitude: Double) {
    fun canonical(): String = "${formatCoordinate(latitude)}, ${formatCoordinate(longitude)}"
}

/** Parses decimal or degrees/minutes/seconds coordinates with optional compass directions. */
fun parseCoordinates(value: String): CoordinatePair? {
    val normalized = value.trim()
    if (normalized.isEmpty()) return null
    val pair = when {
        normalized.contains(';') -> normalized.split(';', limit = 2)
        normalized.count { it == ',' } == 1 -> normalized.split(',', limit = 2)
        else -> splitSpacePair(normalized) ?: return null
    }
    if (pair.size != 2) return null
    val first = parseAngle(pair[0]) ?: return null
    val second = parseAngle(pair[1]) ?: return null
    val (lat, lon) = when {
        first.axis == Axis.LAT && second.axis == Axis.LON -> first.value to second.value
        first.axis == Axis.LON && second.axis == Axis.LAT -> second.value to first.value
        first.axis == Axis.NONE && second.axis == Axis.NONE -> first.value to second.value
        else -> return null
    }
    if (abs(lat) > 90.0 || abs(lon) > 180.0) return null
    return CoordinatePair(lat, lon)
}

private enum class Axis { LAT, LON, NONE }
private data class ParsedAngle(val value: Double, val axis: Axis)

private fun parseAngle(source: String): ParsedAngle? {
    val text = source.trim().uppercase()
        .replace('′', '\'').replace('’', '\'')
        .replace('″', '"').replace('”', '"')
    val directionRegex = Regex("(NORTH|SOUTH|EAST|WEST|С\\.?Ш\\.?|Ю\\.?Ш\\.?|В\\.?Д\\.?|З\\.?Д\\.?|N|S|E|W|С|Ю|В|З)")
    val rawDirection = directionRegex.find(text)?.value
    val directionCode = rawDirection?.replace(".", "")?.replace(" ", "")?.uppercase()
    val axis = when (directionCode) {
        "N", "NORTH", "СШ", "С" -> Axis.LAT
        "S", "SOUTH", "ЮШ", "Ю" -> Axis.LAT
        "E", "EAST", "ВД", "В" -> Axis.LON
        "W", "WEST", "ЗД", "З" -> Axis.LON
        else -> Axis.NONE
    }
    var numericText = text.replace(rawDirection.orEmpty(), "").replace(',', '.')
    for (mark in listOf("°", "'", "\"", "′", "″")) numericText = numericText.replace(mark, " ")
    val numberTokens = numericText.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
    if (numberTokens.any { !Regex("^[+-]?\\d+(?:\\.\\d+)?$").matches(it) }) return null
    val nums = numberTokens.map { it.toDoubleOrNull() ?: return null }
    if (nums.isEmpty() || nums.size > 3) return null
    val hasDmsMarks = text.any { it in "°'\"" }
    val magnitude = when {
        nums.size == 1 && !hasDmsMarks -> abs(nums[0])
        nums.size in 2..3 -> {
            val degrees = abs(nums[0])
            val minutes = nums[1]
            val seconds = nums.getOrElse(2) { 0.0 }
            if (minutes < 0.0 || minutes >= 60.0 || seconds < 0.0 || seconds >= 60.0) return null
            degrees + minutes / 60.0 + seconds / 3600.0
        }
        else -> return null
    }
    val explicitSign = nums[0] < 0
    val directionSign = when (directionCode) {
        "S", "SOUTH", "ЮШ", "Ю", "W", "WEST", "ЗД", "З" -> -1
        else -> 1
    }
    if (explicitSign && directionSign > 0 && axis != Axis.NONE) return null
    var result = magnitude * if (explicitSign) -1 else 1
    if (axis != Axis.NONE && directionSign < 0) result = -abs(result)
    val max = if (axis == Axis.LAT) 90.0 else if (axis == Axis.LON) 180.0 else Double.POSITIVE_INFINITY
    if (abs(result) > max) return null
    return ParsedAngle(result, axis)
}

private fun splitSpacePair(value: String): List<String>? {
    val tokens = value.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
    if (tokens.size == 2 && tokens.all { Regex("^[+-]?\\d+(?:\\.\\d+)?$").matches(it) }) return tokens
    // Prefix compass form: N 59.5 E 30.1.
    val boundary = Regex("\\s+(?=(?:E|W|В|З|В\\.?Д\\.?|З\\.?Д\\.?)\\s*[+-]?\\d)").find(value)
        ?: Regex("\\s+(?=[+-]?\\d+(?:\\.\\d+)?\\s+(?:N|S|E|W|С|Ю|В|З|С\\.?Ш\\.?|Ю\\.?Ш\\.?|В\\.?Д\\.?|З\\.?Д\\.?)\\s*$)").find(value)
        ?: return null
    return listOf(value.substring(0, boundary.range.first), value.substring(boundary.range.last + 1))
}

private fun formatCoordinate(value: Double): String {
    val scaled = round(abs(value) * 100_000).toLong()
    val whole = scaled / 100_000
    val fraction = (scaled % 100_000).toString().padStart(5, '0')
    val sign = if (value < 0 && scaled != 0L) "-" else ""
    return "$sign$whole.$fraction"
}
