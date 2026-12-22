package net.badgersmc.ek.infrastructure.bukkit

import net.badgersmc.ek.application.WatcherJumble
import org.bukkit.Bukkit
import org.bukkit.Location
import org.bukkit.SoundCategory
import org.bukkit.entity.Player
import org.bukkit.plugin.java.JavaPlugin
import java.util.UUID
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * What a new wearer hears once the Crown is confirmed on their head: The Last Watch's advancement sound, then a jumble
 * of the Watcher's voices. All sounds come from the server pack, so only Java players who loaded it are sent them.
 */
internal class CrownCeremony(private val plugin: JavaPlugin, private val advancement: (Player) -> Boolean) {
    private val settings get() = plugin.config.getConfigurationSection("crown-ceremony")

    fun play(wearer: Player) {
        // The advancement plays its own sound the first time. Someone who earns the Crown again still hears it.
        if (!advancement(wearer) && hearsPack(wearer)) {
            settings?.getString("earn-sound")?.takeIf { it.matches(SOUND) }
                ?.let { wearer.playSound(wearer.location, it, SoundCategory.MASTER, 1f, 1f) }
        }
        val clips = settings?.getStringList("watcher-voices").orEmpty().filter { it.matches(SOUND) }
        for (cue in WatcherJumble.plan(clips, Random.Default)) {
            plugin.server.scheduler.runTaskLater(plugin, Runnable {
                if (!wearer.isOnline) return@Runnable
                val ear = wearer.eyeLocation
                val from = Location(ear.world, ear.x + cos(cue.angle) * 2.5, ear.y, ear.z + sin(cue.angle) * 2.5)
                ear.world.players.filter { it.location.distanceSquared(ear) <= RANGE * RANGE && hearsPack(it) }
                    .forEach { it.playSound(from, cue.clip, SoundCategory.AMBIENT, cue.volume, cue.pitch) }
            }, cue.tick.toLong())
        }
    }

    companion object {
        private const val RANGE = 24.0
        private val SOUND = Regex("[a-z0-9_.-]+:[a-z0-9_./-]+")

        fun hearsPack(player: Player): Boolean = player.isOnline && player.hasResourcePack() && !bedrock(player)

        /** Unknown counts as Bedrock: a missing sound is better than an error on a client that cannot play it. */
        private fun bedrock(player: Player): Boolean = try {
            val floodgate = Bukkit.getPluginManager().getPlugin("floodgate")
            if (floodgate == null) false
            else if (!floodgate.isEnabled) true
            else {
                val api = floodgate.javaClass.classLoader.loadClass("org.geysermc.floodgate.api.FloodgateApi")
                api.getMethod("isFloodgatePlayer", UUID::class.java).invoke(api.getMethod("getInstance").invoke(null), player.uniqueId) != false
            }
        } catch (_: Exception) { true } catch (_: LinkageError) { true }
    }
}
