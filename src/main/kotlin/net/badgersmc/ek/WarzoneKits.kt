package net.badgersmc.ek

import net.badgersmc.ek.domain.EventState
import net.badgersmc.ek.domain.KothEvent
import org.bukkit.Location
import java.time.Instant
import java.util.function.Function

/** KOTH reports arena membership. Only MaceGuard chooses combat rules. */
internal object WarzoneKits {
    private var forecast: ((Instant) -> String?)? = null
    private var admission: java.util.function.Predicate<org.bukkit.event.block.BlockPlaceEvent>? = null

    fun temporaryPlacement(event: org.bukkit.event.block.BlockPlaceEvent): Boolean =
        admission?.test(event) == true

    fun suffix(start: Instant): String = label(forecast?.invoke(start))

    internal fun label(id: String?): String = when (id) {
        null -> ""
        "smp" -> " • SMP"
        "spear-mace" -> " • Spear & Mace"
        else -> " • " + id.replace('-', ' ').replaceFirstChar { it.titlecase() }
    }

    fun at(event: KothEvent, location: Location, now: Instant): String? {
        if (event.isPrivateTest || event.state != EventState.ACTIVE ||
            now < event.liveAt || now >= event.effectiveEndsAt) return null
        val area = event.arena.protectedRegion ?: event.arena.zone
        if (!area.contains(location)) return null
        return event.arena.id
    }

    // Only Bukkit and JDK types cross plugin class loaders.
    fun connect(plugin: EnthusiaKothPlugin) {
        admission = null
        forecast = null
        if (!plugin.config.getBoolean("combat.follow-warzone-rotation", true)) return
        val guard = plugin.server.pluginManager.getPlugin("MaceGuard")?.takeIf { it.isEnabled } ?: return
        val callback = Function<Location, String?> { plugin.services.kothService.liveArenaAt(it) }
        try {
            val preview = guard.javaClass.getMethod("warzoneKitAt", Instant::class.java)
            @Suppress("UNCHECKED_CAST")
            admission = guard.javaClass.getMethod("registerKothArena", org.bukkit.plugin.Plugin::class.java,
                Function::class.java).invoke(guard, plugin, callback)
                as? java.util.function.Predicate<org.bukkit.event.block.BlockPlaceEvent>
            if (admission != null) {
                forecast = { start ->
                    if (!guard.isEnabled) null else try {
                        preview.invoke(guard, start) as? String
                    } catch (e: ReflectiveOperationException) {
                        forecast = null
                        plugin.logger.warning("Warzone preview unavailable: " + (e.cause ?: e))
                        null
                    }
                }
                plugin.logger.info("KOTH follows the MaceGuard Warzone rotation")
            }
        } catch (e: ReflectiveOperationException) {
            plugin.logger.warning("Warzone integration unavailable: " + (e.cause ?: e))
        }
    }
}
