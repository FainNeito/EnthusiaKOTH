package net.badgersmc.ek.infrastructure.bukkit

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import net.badgersmc.ek.config.CrownMonthlyConfig
import org.bukkit.configuration.file.FileConfiguration

/** A malformed section turns off the Crown event alone; it never falls back to a guessed date or arena. */
internal object CrownMonthlyLoader {
    fun load(config: FileConfiguration, problem: (String) -> Unit): CrownMonthlyConfig? {
        val section = config.getConfigurationSection("crown-monthly")?.takeIf { it.getBoolean("enabled") } ?: return null
        return runCatching {
            // One Crown has one owner of its fate: the quest and inactivity events cannot run beside this one.
            require(!config.getBoolean("crown-quest.enabled") && !config.getBoolean("crown-recovery.enabled")) {
                "crown-monthly cannot run together with crown-quest or crown-recovery"
            }
            val time = section.getString("time").orEmpty().trim()
            require(time.matches(Regex("""\d{2}:\d{2}"""))) { "crown-monthly.time must use quoted HH:mm" }
            CrownMonthlyConfig(
                arena = section.getString("arena").orEmpty().trim(),
                revision = section.getString("revision").orEmpty().trim(),
                week = section.getString("week").orEmpty().trim().let { raw ->
                    if (raw.equals("LAST", true)) 0
                    else requireNotNull(raw.toIntOrNull()?.takeIf { it in 1..4 }) { "crown-monthly.week must be 1, 2, 3, 4 or LAST" }
                },
                day = DayOfWeek.valueOf(section.getString("day").orEmpty().trim().uppercase()),
                time = LocalTime.parse(time),
                from = section.getString("from")?.trim()?.takeIf(String::isNotEmpty)?.let(LocalDate::parse),
                noticeHours = section.getIntegerList("notice-hours").distinct().sortedDescending(),
            )
        }.onFailure { problem("The monthly Crown KOTH is off until its settings are fixed: ${it.message}") }.getOrNull()
    }
}
