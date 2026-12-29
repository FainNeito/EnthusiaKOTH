package net.badgersmc.ek

import net.badgersmc.ek.domain.EventState
import net.badgersmc.ek.domain.KothEvent
import org.bukkit.Location
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.SplittableRandom
import java.util.function.Function

/** All Blitz rounds on one local date share a kit, independent of the weekly Warzone clock. */
internal object DailyKits {
    private val cycle = listOf("smp", "spear-mace", "mace", "cart", "smp", "spear-mace")
    private val labels = mapOf("smp" to "SMP", "spear-mace" to "Spear & Mace", "mace" to "Mace", "cart" to "Cart")
    private var admission: java.util.function.Predicate<org.bukkit.event.block.BlockPlaceEvent>? = null
    private val connected get() = admission != null

    fun temporaryPlacement(event: org.bukkit.event.block.BlockPlaceEvent): Boolean =
        admission?.test(event) == true

    fun id(day: LocalDate): String = cycle.getOrNull(day.dayOfWeek.value - 1)
        ?: cycle[SplittableRandom(day.toEpochDay()).nextInt(4)]

    fun suffix(start: Instant, zone: ZoneId): String =
        if (connected) " • " + labels.getValue(id(start.atZone(zone).toLocalDate())) else ""

    fun at(event: KothEvent, location: Location, now: Instant, zone: ZoneId): String? {
        if (event.isPrivateTest || event.state != EventState.ACTIVE ||
            now < event.liveAt || now >= event.effectiveEndsAt) return null
        val area = event.arena.protectedRegion ?: event.arena.zone
        if (!area.contains(location)) return null
        return id(event.startsAt.atZone(zone).toLocalDate())
    }

    // Only Bukkit and JDK types cross the two isolated plugin class loaders.
    fun connect(plugin: EnthusiaKothPlugin) {
        admission = null
        if (!plugin.config.getBoolean("combat.daily-kits", true)) return
        val guard = plugin.server.pluginManager.getPlugin("MaceGuard")
        if (guard != null && guard.isEnabled) {
            val callback = Function<Location, String?> { plugin.services.kothService.dailyKitAt(it) }
            try {
                @Suppress("UNCHECKED_CAST")
                admission = guard.javaClass.getMethod("registerKothRotation", org.bukkit.plugin.Plugin::class.java,
                    Function::class.java).invoke(guard, plugin, callback)
                    as? java.util.function.Predicate<org.bukkit.event.block.BlockPlaceEvent>
            } catch (e: ReflectiveOperationException) {
                plugin.logger.warning("Daily kit integration unavailable: " + (e.cause ?: e))
            }
        }
        if (connected) plugin.logger.info("Daily KOTH kits registered with MaceGuard")
        else plugin.logger.warning("Daily KOTH kits unavailable. Retaining Warzone rules.")
    }
}
