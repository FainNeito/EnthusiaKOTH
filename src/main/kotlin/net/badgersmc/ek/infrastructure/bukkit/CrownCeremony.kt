package net.badgersmc.ek.infrastructure.bukkit

import net.badgersmc.ek.application.CrownTheme
import net.badgersmc.ek.application.WatcherCrowning
import net.badgersmc.ek.application.WatcherCue
import org.bukkit.Bukkit
import org.bukkit.SoundCategory
import org.bukkit.entity.Player
import org.bukkit.plugin.java.JavaPlugin
import java.util.UUID

/**
 * What a new wearer hears once the Crown is confirmed on their head: The Last Watch's advancement sound, then the
 * Watcher. Whoever lost it hears that end, and is told so. Nobody else hears any of it. All sounds come from the
 * server pack, so only Java players who loaded it are sent them.
 */
internal class CrownCeremony(private val plugin: JavaPlugin, private val theme: CrownTheme, private val advancement: (Player) -> Boolean) {
    private val settings get() = plugin.config.getConfigurationSection("crown-ceremony")

    fun play(wearer: Player) {
        val earned = clip("earn-sound")
        // The advancement plays its own copy where the wearer stood, and it stays there. Take that one away, and give them one that goes with them.
        if (advancement(wearer) && earned != null) wearer.stopSound(ADVANCEMENT_SOUND, SoundCategory.MASTER)
        if (earned != null && hearsPack(wearer)) wearer.hearFrom(wearer, earned, SoundCategory.MASTER, 1f, 1f)
        hear(wearer, WatcherCrowning.plan(clip("watcher-whispers"), clip("watcher-rattle")))
    }

    /** For whoever has just lost the Crown. Someone killed for it hears this once they are back, or not at all if that takes long. */
    fun farewell(loser: Player, tries: Int = 60) {
        if (!loser.isOnline || tries == 0) return
        if (loser.isDead) {
            plugin.server.scheduler.runTaskLater(plugin, Runnable { farewell(loser, tries - 1) }, 20L)
            return
        }
        val sound = clip("lost-sound")?.takeIf { hearsPack(loser) }
        hear(loser, listOfNotNull(sound?.let { WatcherCue(0, it, 1f) }))
        // The words come up as the voices are cut off; at once for whoever has no sound to wait for.
        plugin.server.scheduler.runTaskLater(plugin, Runnable {
            if (!loser.isOnline) return@Runnable
            theme.title(listOf(loser), theme.words.plain("watcher.bereft.title"), theme.words.plain("watcher.bereft.under"))
            loser.sendMessage(theme.words.line("watcher.bereft.chat"))
        }, if (sound == null) 0L else WatcherCrowning.LOST_TICK.toLong())
    }

    private fun clip(path: String) = settings?.getString(path)?.takeIf { it.matches(SOUND) }

    private fun hear(player: Player, cues: List<WatcherCue>) {
        for (cue in cues) {
            plugin.server.scheduler.runTaskLater(plugin, Runnable {
                // Sent to the player alone, from themself, so it is inside their own head and never left behind.
                if (hearsPack(player)) player.hearFrom(player, cue.clip, SoundCategory.AMBIENT, cue.volume, 1f)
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
