package com.mehedieh.ventorypro.core

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** Half-open epoch-millis range [start, end). */
data class DateRange(val start: Long, val end: Long) {
    operator fun contains(t: Long) = t in start until end
}

enum class Period(val label: String) {
    TODAY("Today"), WEEK("Weekly"), MONTH("Monthly"), YEAR("Yearly"), ALL("All time");
}

object Dates {
    val zone: ZoneId get() = ZoneId.systemDefault()

    fun startOfDay(date: LocalDate): Long = date.atStartOfDay(zone).toInstant().toEpochMilli()
    fun toLocalDate(millis: Long): LocalDate = Instant.ofEpochMilli(millis).atZone(zone).toLocalDate()

    fun dayRange(date: LocalDate) = DateRange(startOfDay(date), startOfDay(date.plusDays(1)))
    fun rangeOf(from: LocalDate, toInclusive: LocalDate) = DateRange(startOfDay(from), startOfDay(toInclusive.plusDays(1)))

    fun periodRange(p: Period, today: LocalDate = LocalDate.now(zone)): DateRange = when (p) {
        Period.TODAY -> dayRange(today)
        Period.WEEK -> rangeOf(today.minusDays(6), today) // rolling 7 days incl. today
        Period.MONTH -> rangeOf(today.withDayOfMonth(1), today)
        Period.YEAR -> rangeOf(today.withDayOfYear(1), today)
        Period.ALL -> DateRange(0, startOfDay(today.plusDays(1)))
    }

    fun format(millis: Long, pattern: String): String =
        DateTimeFormatter.ofPattern(pattern).format(Instant.ofEpochMilli(millis).atZone(zone))

    fun formatDate(date: LocalDate, pattern: String): String = DateTimeFormatter.ofPattern(pattern).format(date)
}
