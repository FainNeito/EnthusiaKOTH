package net.badgersmc.ek.infrastructure.bukkit

import net.badgersmc.ek.application.NightFall
import net.badgersmc.ek.domain.KothArena
import org.bukkit.Location
import org.bukkit.World
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerChangedWorldEvent
import org.bukkit.event.player.PlayerQuitEvent
import org.bukkit.plugin.java.JavaPlugin
import org.bukkit.scheduler.BukkitTask
import java.util.UUID

/**
 * Night over the warzone while the Crown is fought for. It is only what each player there sees: the world keeps its own
 * time, so nothing spawns, burns or grows differently, and the sky goes back when they leave or it ends.
 */
internal class CrownNight(
    private val plugin: JavaPlugin,
    private val regionExists: (String, String) -> Boolean,
    private val inRegion: (String, String, Location) -> Boolean,
) : Listener {
    /** One player's sky on its way somewhere, and the personal time they had before. */
    private class Sky(val offset: Long, val relative: Boolean, val from: Double, val started: Int, val length: Int, val night: Boolean)

    private val skies = mutableMapOf<UUID, Sky>()
    private var world: World? = null
    private var inside: (Location) -> Boolean = { false }
    private var falling = false
    private var fallEnds = 0
    private var tick = 0
    private var task: BukkitTask? = null

    fun fall(arena: KothArena, ticks: Int) {
        val section = plugin.config.getConfigurationSection("crown-arrival.night")?.takeIf { it.getBoolean("enabled") } ?: return
        val where = plugin.server.getWorld(arena.zone.worldName) ?: return
        clear()
        val region = section.getString("region").orEmpty().trim()
        val named = region.isNotEmpty() && regionExists(where.name, region)
        if (region.isNotEmpty() && !named)
            plugin.logger.warning("There is no WorldGuard region '$region' in ${where.name}, so night only falls over arena '${arena.id}'")
        val own = arena.worldGuardRegion
        inside = when {
            named -> { at -> inRegion(where.name, region, at) }
            own != null -> { at -> inRegion(where.name, own, at) }
            else -> { at -> arena.protectedRegion?.contains(at) ?: arena.zone.contains(at) }
        }
        world = where; falling = true; tick = 0; fallEnds = ticks
        task = plugin.server.scheduler.runTaskTimer(plugin, Runnable { advance() }, 1L, 1L)
    }

    /** Morning, or whatever the world's hour is, comes back over a few seconds. */
    fun lift() { falling = false }

    private fun advance() {
        tick++
        val where = world ?: return clear()
        if (tick % 10 == 1) for (player in where.players) {
            val sky = skies[player.uniqueId]
            val dark = falling && inside(player.location)
            if (dark == (sky?.night ?: false)) continue
            // Those here from the start share one long dusk; anyone who walks in or out gets a short one.
            val length = if (dark) (fallEnds - tick).coerceAtLeast(TURN) else TURN
            skies[player.uniqueId] = Sky(sky?.offset ?: player.playerTimeOffset, sky?.relative ?: player.isPlayerTimeRelative,
                shown(sky, where), tick, length, dark)
        }
        for ((id, sky) in skies.toMap()) {
            val player = plugin.server.getPlayer(id)?.takeIf { it.world == where } ?: continue
            val done = tick - sky.started >= sky.length
            if (done && !sky.night) { restore(player); continue }
            // Midnight holds still, so once it is reached there is nothing more to send.
            if (!done || tick - sky.started == sky.length) player.setPlayerTime(shown(sky, where).toLong(), false)
        }
        if (!falling && skies.isEmpty()) clear()
    }

    private fun shown(sky: Sky?, where: World): Double =
        if (sky == null) where.time.toDouble()
        else NightFall.time(sky.from, if (sky.night) NightFall.MIDNIGHT else where.time.toDouble(), (tick - sky.started) / sky.length.toDouble())

    private fun restore(player: Player) {
        val sky = skies.remove(player.uniqueId) ?: return
        if (sky.relative && sky.offset == 0L) player.resetPlayerTime() else player.setPlayerTime(sky.offset, sky.relative)
    }

    @EventHandler fun onQuit(event: PlayerQuitEvent) = restore(event.player)
    @EventHandler fun onWorld(event: PlayerChangedWorldEvent) = restore(event.player)

    /** Ends it at once for everyone. */
    fun clear() {
        task?.cancel(); task = null; falling = false; world = null
        skies.keys.toList().forEach { id -> plugin.server.getPlayer(id)?.let(::restore) }
        skies.clear()
    }

    private companion object { const val TURN = 60 }
}
