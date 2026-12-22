package net.badgersmc.ek.config

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.temporal.ChronoUnit

/** The monthly KOTH for the Crown of Sorrow. Null in the loaded config whenever it is off or not wired in this build. */
data class CrownMonthlyConfig(
    val arena: String,
    val revision: String = "monthly-1",
    /** 1..4 for the first to fourth matching weekday of the month, or 0 for the last one. */
    val week: Int = 1,
    val day: DayOfWeek = DayOfWeek.SATURDAY,
    val time: LocalTime = LocalTime.of(17, 0),
    /** Nothing is scheduled before this local date. */
    val from: LocalDate? = null,
    /** Hours before the start at which the event is announced, each once. */
    val noticeHours: List<Int> = listOf(72, 24, 1),
) {
    init {
        require(arena.isNotBlank()) { "crown-monthly.arena is required" }
        require(revision.matches(Regex("[a-zA-Z0-9_.-]{1,64}"))) { "crown-monthly.revision must be 1-64 letters, digits, '_', '.' or '-'" }
        require(week in 0..4) { "crown-monthly.week must be 1, 2, 3, 4 or LAST" }
        require(noticeHours.all { it in 1..168 }) { "crown-monthly.notice-hours must be between 1 and 168" }
    }

    fun fallsOn(date: LocalDate): Boolean = date.dayOfWeek == day && (from == null || date >= from) &&
        if (week == 0) date.plusWeeks(1).month != date.month else ChronoUnit.DAYS.between(date.withDayOfMonth(1), date) / 7 + 1 == week.toLong()
}
