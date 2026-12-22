package net.badgersmc.ek.infrastructure.bukkit

import net.badgersmc.ek.application.CrownTheme
import net.badgersmc.ek.application.WatcherTitle
import net.badgersmc.ek.domain.KothEvent
import net.badgersmc.ek.infrastructure.i18n.WatcherWords
import net.kyori.adventure.title.Title
import org.bukkit.Location
import org.bukkit.SoundCategory
import org.bukkit.entity.Player
import org.bukkit.plugin.java.JavaPlugin
import org.bukkit.scheduler.BukkitRunnable
import java.time.Duration
import java.util.UUID
import kotlin.random.Random

/** The Watcher's hand in the Crown KOTH, on screen and in people's ears. */
internal class WatcherVoice(private val plugin: JavaPlugin, override val words: WatcherWords) : CrownTheme {
    /** The newest title of each viewer, so an older one stops drawing over it. */
    private val drawing = mutableMapOf<UUID, Any>()
    private val nextWhisper = mutableMapOf<UUID, Long>()
    private val lastHeard = mutableMapOf<UUID, UUID>()

    override fun title(viewers: List<Player>, big: String, small: String) {
        if (viewers.isEmpty()) return
        val mine = Any()
        viewers.forEach { drawing[it.uniqueId] = mine }
        object : BukkitRunnable() {
            var tick = 0
            override fun run() {
                val watching = viewers.filter { it.isOnline && drawing[it.uniqueId] === mine }
                if (watching.isEmpty() || tick > WatcherTitle.LENGTH) {
                    viewers.forEach { drawing.remove(it.uniqueId, mine) }
                    cancel(); return
                }
                val title = Title.title(WatcherTitle.frame(big, tick, true), WatcherTitle.frame(small, tick, false), HELD)
                watching.forEach { it.showTitle(title) }
                tick += WatcherTitle.STEP
            }
        }.runTaskTimer(plugin, 0L, WatcherTitle.STEP.toLong())
    }

    override fun won(event: KothEvent, viewers: List<Player>) {
        val zone = event.arena.zone
        val world = plugin.server.getWorld(zone.worldName) ?: return
        val point = Location(world, (zone.minX + zone.maxX) / 2, zone.objectiveY, (zone.minZ + zone.maxZ) / 2)
        KothOpening.burst(plugin, point, viewers.filter { it.world.uid == world.uid }, true)
    }

    override fun whisper(event: KothEvent, near: List<Player>) {
        val settings = plugin.config.getConfigurationSection("crown-whispers")
        if (near.isEmpty() || settings?.getBoolean("enabled", true) == false) return
        val every = (settings?.getInt("every-seconds", 45) ?: 45).coerceAtLeast(10) * 1000L
        val now = System.currentTimeMillis()
        // Never on a beat anybody could learn.
        fun later() = now + (every * (0.6 + Random.nextDouble() * 0.8)).toLong()
        nextWhisper.keys.retainAll(setOf(event.id))
        lastHeard.keys.retainAll(setOf(event.id))
        if (now < nextWhisper.getOrPut(event.id, ::later)) return
        nextWhisper[event.id] = later()
        val chosen = near.filter { it.uniqueId != lastHeard[event.id] }.randomOrNull() ?: near.random()
        lastHeard[event.id] = chosen.uniqueId
        chosen.sendMessage(words.line("watcher.whispers"))
        val clip = settings?.getStringList("voices").orEmpty().filter { it.matches(CrownCeremony.SOUND) }.randomOrNull() ?: return
        // From just behind them, and it stays there: turning round finds nobody.
        if (CrownCeremony.hearsPack(chosen)) chosen.playSound(chosen.eyeLocation.apply { pitch = 0f; subtract(direction.multiply(BEHIND)) },
            clip, SoundCategory.AMBIENT, 1f, 1f)
    }

    companion object {
        private const val BEHIND = 4.0
        /** Long enough to outlast a late tick, with no fade in: every frame replaces the last. */
        private val HELD = Title.Times.times(Duration.ZERO, Duration.ofMillis(600), Duration.ofMillis(250))
    }
}
