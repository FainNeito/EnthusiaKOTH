package net.badgersmc.ek.application

import net.badgersmc.ek.config.EnthusiaKothConfig
import net.badgersmc.ek.domain.TeamMode
import java.time.Duration
import java.time.Instant
import java.time.LocalDate

/** When the monthly Crown KOTH runs. It sits beside the normal calendar and never takes one of its slots. */
internal object CrownMonthly {
    private const val PREFIX = "crown-monthly:"

    /** It happens once a month, so a match still running elsewhere may delay it, but not lose it. */
    val START_WINDOW: Duration = Duration.ofHours(1)

    fun owns(occurrenceId: String?): Boolean = occurrenceId?.startsWith(PREFIX) == true

    fun on(cfg: EnthusiaKothConfig, date: LocalDate): ScheduledOccurrence? {
        val monthly = cfg.crownMonthly ?: return null
        if (!cfg.schedule.enabled || cfg.arenas[monthly.arena]?.enabled != true || !monthly.fallsOn(date)) return null
        val wall = date.atTime(monthly.time)
        // The month's event still happens when clocks skip this hour: it starts as the clocks jump.
        val instant = wall.atZone(cfg.schedule.zone).toInstant()
        val month = "%04d-%02d".format(date.year, date.monthValue)
        return ScheduledOccurrence("$PREFIX$month:${instant.toEpochMilli()}", monthly.arena, instant, TeamMode.SOLO)
    }

    fun next(cfg: EnthusiaKothConfig, now: Instant): ScheduledOccurrence? {
        var date = now.atZone(cfg.schedule.zone).toLocalDate()
        // Two months always contain a fourth, first or last weekday that is still ahead.
        val until = maxOf(date, cfg.crownMonthly?.from ?: date).plusDays(63)
        date = maxOf(date, cfg.crownMonthly?.from ?: date)
        while (date <= until) {
            on(cfg, date)?.takeIf { it.instant > now }?.let { return it }
            date = date.plusDays(1)
        }
        return null
    }

    fun admits(cfg: EnthusiaKothConfig, occurrence: ScheduledOccurrence, now: Instant): Boolean =
        occurrence.instant <= now && now <= occurrence.instant.plus(START_WINDOW) &&
            on(cfg, occurrence.instant.atZone(cfg.schedule.zone).toLocalDate()) == occurrence
}
