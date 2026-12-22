package net.badgersmc.ek.infrastructure.bukkit

import net.badgersmc.ek.application.WatcherCrowning
import org.bukkit.Bukkit
import org.bukkit.SoundCategory
import org.bukkit.entity.Player
import org.bukkit.plugin.java.JavaPlugin
import java.util.UUID
import kotlin.random.Random

/**
 * What a new wearer hears once the Crown is confirmed on their head: The Last Watch's advancement sound, then the
 * Watcher. Nobody else hears any of it. All sounds come from the server pack, so only Java players who loaded it are sent them.
 */
internal class CrownCeremony(private val plugin: JavaPlugin, private val advancement: (Player) -> Boolean) {
    private val settings get() = plugin.config.getConfigurationSection("crown-ceremony")

    fun play(wearer: Player) {
        val earned = settings?.getString("earn-sound")?.takeIf { it.matches(SOUND) }
        // The advancement plays its own copy where the wearer stood, and it stays there. Take that one away, and give them one that goes with them.
        if (advancement(wearer) && earned != null) wearer.stopSound(ADVANCEMENT_SOUND, SoundCategory.MASTER)
        if (earned != null && hearsPack(wearer)) wearer.hearFrom(wearer, earned, SoundCategory.MASTER, 1f, 1f)
        fun clip(path: String) = settings?.getString(path)?.takeIf { it.matches(SOUND) }
        val lines = settings?.getStringList("watcher-voices").orEmpty().filter { it.matches(SOUND) }
        for (cue in WatcherCrowning.plan(clip("watcher-whispers"), clip("watcher-rattle"), lines, Random.Default)) {
            plugin.server.scheduler.runTaskLater(plugin, Runnable {
                // Sent to the wearer alone, from themself, so it is inside their own head and never left behind.
                if (hearsPack(wearer)) wearer.hearFrom(wearer, cue.clip, SoundCategory.AMBIENT, cue.volume, 1f)
            }, cue.tick.toLong())
        }
    }

    companion object {
        private const val ADVANCEMENT_SOUND = "enthusia_last_watch:challenge.last_watch"
        val SOUND = Regex("[a-z0-9_.-]+:[a-z0-9_./-]+")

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
