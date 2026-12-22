package net.badgersmc.ek.infrastructure.bukkit

import net.badgersmc.ek.api.KothLifecycle
import net.badgersmc.ek.api.KothLifecycleEvent
import net.badgersmc.ek.application.KothSounds
import net.badgersmc.ek.application.SoundLayer
import net.badgersmc.ek.application.WatcherArrival
import net.badgersmc.ek.domain.KothArena
import org.bukkit.Location
import org.bukkit.Material
import org.bukkit.NamespacedKey
import org.bukkit.Particle
import org.bukkit.SoundCategory
import org.bukkit.entity.Display
import org.bukkit.entity.ItemDisplay
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.inventory.ItemStack
import org.bukkit.plugin.java.JavaPlugin
import org.bukkit.scheduler.BukkitTask
import org.bukkit.util.Transformation
import org.joml.Quaternionf
import org.joml.Vector3f
import java.util.UUID
import kotlin.math.atan2

/**
 * What the Crown arena does while it builds itself: night falls over the warzone and the Watcher gathers himself over
 * the hill, then leaves as the KOTH goes live. He is only a picture: item displays that are never saved, block nobody,
 * and are shown only to Java players who loaded the pack holding his model. Everyone nearby sees it; only
 * players in the arena's own area hear it.
 */
internal class CrownArrival(
    private val plugin: JavaPlugin,
    private val arenas: () -> Map<String, KothArena>,
    private val night: CrownNight,
    /** Who wears the Crown, or null while nobody does and the Watcher still has it to give. */
    private val wearer: () -> UUID? = { null },
    private val inArea: (KothArena, Location) -> Boolean = { _, _ -> true },
) : Listener {
    private class Settings(val arena: String, val buildSeconds: Int, val watcher: Boolean, val size: Float, val height: Double,
        val range: Double, val voices: Map<String, String>)

    private fun settings(): Settings? {
        val section = plugin.config.getConfigurationSection("crown-arrival")?.takeIf { it.getBoolean("enabled") } ?: return null
        val arena = section.getString("arena").orEmpty().trim().ifEmpty { plugin.config.getString("crown-monthly.arena").orEmpty().trim() }
        return Settings(arena, section.getInt("build-seconds", 13).coerceIn(13, 30), section.getBoolean("watcher", true),
            section.getDouble("size", 3.6).coerceIn(0.5, 8.0).toFloat(), section.getDouble("height", 0.0).coerceIn(-4.0, 40.0),
            section.getDouble("range", 128.0).coerceIn(16.0, 256.0), VOICES.mapNotNull { name ->
                section.getString("voices.$name")?.takeIf { it.matches(SOUND) }?.let { name to it } }.toMap())
    }

    /** One arrival under way. */
    private inner class Scene(val arena: KothArena, val at: Location, val settings: Settings, delay: Int, private val watcher: WatcherArrival) {
        private val sounds = KothSounds.sorrowArrival(watcher.crown)
        private var tick = -delay
        private val pieces = mutableListOf<ItemDisplay>()
        private val shownTo = mutableSetOf<UUID>()
        private val shown = mutableListOf<String>()
        val task: BukkitTask = plugin.server.scheduler.runTaskTimer(plugin, Runnable {
            try { advance() } catch (failure: Exception) {
                plugin.logger.log(java.util.logging.Level.WARNING, "The Watcher's arrival stopped early", failure); stop(this)
            }
        }, 1L, 1L)

        fun near(): List<Player> = at.world.players.filter { it.location.distanceSquared(at) <= settings.range * settings.range }

        private fun advance() {
            tick++
            if (tick < 0) return
            if (tick > WatcherArrival.LENGTH) { stop(this); return }
            val near = near()
            val hearing = near.filter { inArea(arena, it.location) }
            sounds.filter { it.delayTicks == tick.toLong() }.forEach { layer -> hearing.forEach { it.hear(layer) } }
            // His throat catches as he finds somebody. Then he says it.
            if (tick == WatcherArrival.FINDS) speak(hearing, "rattle")
            if (tick == WatcherArrival.BECKONS) speak(hearing, if (watcher.crown) "crown" else "empty")
            if (tick % 3 == 0) near.forEach { player ->
                player.spawnParticle(Particle.REVERSE_PORTAL, at.clone().add(0.0, 4.0, 0.0), 10, 2.6, 3.4, 2.6, 0.03)
                if (tick > WatcherArrival.LENGTH - 26) player.spawnParticle(Particle.SOUL_FIRE_FLAME, at.clone().add(0.0, 9.0, 0.0), 6, 0.5, 3.0, 0.5, 0.02)
            }
            // He lands without weight: a ring of cold light slides out from under him.
            if (tick in WatcherArrival.LANDS..WatcherArrival.LANDS + 12 && tick % 2 == 0) {
                val radius = 1.5 + (tick - WatcherArrival.LANDS) * 0.6
                near.forEach { player ->
                    repeat(36) { val a = it * Math.PI / 18
                        player.spawnParticle(Particle.SOUL_FIRE_FLAME, at.clone().add(kotlin.math.cos(a) * radius, 0.15, kotlin.math.sin(a) * radius), 1, 0.0, 0.0, 0.0, 0.0) }
                }
            }
            if (!settings.watcher) return
            if (tick % 20 == 1) show(near)
            if (tick % WatcherArrival.STEP == 0 && pieces.isNotEmpty()) pose()
        }

        private fun show(near: List<Player>) {
            val watching = near.filter { it.uniqueId !in shownTo && CrownCeremony.hearsPack(it) }
            if (watching.isEmpty()) return
            if (pieces.isEmpty()) spawn()
            watching.forEach { player -> shownTo += player.uniqueId; pieces.forEach { player.showEntity(plugin, it) } }
        }

        private fun spawn() {
            val lit = setOf(WatcherArrival.Part.EYES.model, WatcherArrival.Part.CROWN.model)
            WatcherArrival.models.forEach { model ->
                pieces += at.world.spawn(at, ItemDisplay::class.java) { piece ->
                    piece.isPersistent = false
                    piece.isVisibleByDefault = false
                    val first = watcher.modelAt(pieces.size, tick)
                    shown += first; piece.setItemStack(stack(first))
                    piece.itemDisplayTransform = ItemDisplay.ItemDisplayTransform.NONE
                    piece.viewRange = (settings.range / 64).toFloat()
                    piece.brightness = if (model in lit) Display.Brightness(15, 15) else Display.Brightness(11, 11)
                    piece.interpolationDuration = WatcherArrival.STEP
                    piece.transformation = Transformation(Vector3f(), Quaternionf(), Vector3f(), Quaternionf())
                }
            }
        }

        private fun pose() {
            val frame = watcher.frame(tick)
            // Faults are hard cuts; everything else glides.
            val glide = if (watcher.jumps(tick)) 0 else WatcherArrival.STEP
            pieces.forEachIndexed { i, piece ->
                val placed = frame[i]
                val scale = placed.scale * settings.size
                piece.interpolationDelay = 0
                piece.interpolationDuration = glide
                piece.transformation = Transformation(
                    Vector3f(placed.position).mul(settings.size / 16f), placed.turn,
                    Vector3f(scale * placed.wide, if (i == WatcherArrival.eyes) scale * watcher.eyeHeight(tick) else scale, scale), Quaternionf())
                val model = watcher.modelAt(i, tick)
                if (model != shown[i]) { shown[i] = model; piece.setItemStack(stack(model)) }
            }
        }

        private fun speak(hearing: List<Player>, line: String) {
            val clip = settings.voices[line] ?: return
            hearing.filter(CrownCeremony::hearsPack).forEach { it.playSound(at.clone().add(0.0, 8.0, 0.0), clip, SoundCategory.AMBIENT, 6f, 1f) }
        }

        fun clear() { task.cancel(); pieces.forEach { it.remove() }; pieces.clear() }
    }

    private var scene: Scene? = null
    /** Set only while staff preview one version of him by name. */
    private var previewCrown: Boolean? = null
    fun <T> previewAs(crown: Boolean?, action: () -> T): T {
        previewCrown = crown
        try { return action() } finally { previewCrown = null }
    }

    /** The arena whose night is still up. */
    private var playing: String? = null
    private var dawn: BukkitTask? = null

    private fun stop(done: Scene) { done.clear(); if (scene === done) scene = null }

    fun isFor(arenaId: String) = settings()?.arena.equals(arenaId, true)
    /** Seconds the Crown arena takes to rise, so his whole arrival fits. Null for every other arena. */
    fun buildSeconds(arenaId: String): Int? = settings()?.takeIf { it.arena.equals(arenaId, true) }?.buildSeconds

    @EventHandler(priority = EventPriority.MONITOR)
    fun onLifecycle(event: KothLifecycleEvent) {
        val snapshot = event.snapshot
        if (snapshot.privateTest) return
        when (event.lifecycle) {
            KothLifecycle.STARTED -> begin(snapshot.arenaId)
            KothLifecycle.COMPLETED, KothLifecycle.CANCELLED -> {
                if (!snapshot.arenaId.equals(playing, true)) return
                if (!plugin.isEnabled || snapshot.reason in setOf("RELOAD", "PLUGIN_DISABLE")) { shutdown(); return }
                scene?.let(::stop)
                // The winner keeps the night for as long as the arena stands for them.
                val hold = if (event.lifecycle == KothLifecycle.COMPLETED && snapshot.winner != null) plugin.config.getInt("arena-build.victory-hold-seconds", 0) else 0
                endAfter(hold)
            }
            else -> Unit
        }
    }

    private fun begin(arenaId: String): Boolean {
        val settings = settings()?.takeIf { it.arena.equals(arenaId, true) } ?: return false
        val arena = arenas()[arenaId] ?: return false
        val world = plugin.server.getWorld(arena.zone.worldName) ?: return false
        scene?.let(::stop)
        dawn?.cancel(); dawn = null
        playing = arenaId
        val zone = arena.zone
        val at = Location(world, (zone.minX + zone.maxX) / 2, zone.objectiveY + settings.height, (zone.minZ + zone.maxZ) / 2)
        // He faces whoever came.
        val crowd = world.players.filter { it.location.distanceSquared(at) <= settings.range * settings.range }
        if (crowd.isNotEmpty()) {
            val x = crowd.sumOf { it.location.x } / crowd.size - at.x; val z = crowd.sumOf { it.location.z } / crowd.size - at.z
            if (x * x + z * z > 4) at.yaw = Math.toDegrees(atan2(-x, z)).toFloat()
        }
        val ticks = (settings.buildSeconds + 1) * 20
        val holder = wearer()
        val crown = previewCrown ?: (holder == null)
        // Without the Crown he points at whoever has it, if they came; otherwise at the crowd in front of him.
        val seen = holder?.let(plugin.server::getPlayer)?.takeIf { it.world.uid == world.uid && it.location.distanceSquared(at) in 4.0..settings.range * settings.range }
        val toward = seen?.let { Location.normalizeYaw(at.yaw - Math.toDegrees(atan2(at.x - it.location.x, it.location.z - at.z)).toFloat()) } ?: 0f
        scene = Scene(arena, at, settings, (ticks - WatcherArrival.LENGTH).coerceAtLeast(0), WatcherArrival(crown, toward))
        night.fall(arena, ticks)
        return true
    }

    /** The KOTH went live: the Watcher has gone, and speaks once more from where he was. */
    fun live(arenaId: String) {
        val settings = settings()?.takeIf { it.arena.equals(arenaId, true) } ?: return
        val arena = arenas()[arenaId] ?: return
        val zone = arena.zone
        val world = plugin.server.getWorld(zone.worldName) ?: return
        val clip = settings.voices["start"] ?: return
        val at = Location(world, (zone.minX + zone.maxX) / 2, zone.objectiveY + 12, (zone.minZ + zone.maxZ) / 2)
        // Once the bell has stopped hiding him.
        plugin.server.scheduler.runTaskLater(plugin, Runnable {
            if (!playing.equals(arenaId, true)) return@Runnable
            world.players.filter { inArea(arena, it.location) && CrownCeremony.hearsPack(it) }
                .forEach { it.playSound(at, clip, SoundCategory.AMBIENT, 6f, 1f) }
        }, START_LINE_TICKS)
    }

    /** Staff previewing the arena see all of it, without a KOTH. */
    fun preview(arenaId: String, seconds: Int) {
        if (!begin(arenaId)) return
        val arena = arenas()[arenaId] ?: return
        val mine = scene ?: return
        plugin.server.scheduler.runTaskLater(plugin, Runnable {
            if (playing != arenaId || scene != null && scene !== mine) return@Runnable
            val near = mine.near()
            KothSoundPlayer.play(plugin, near.filter { inArea(arena, it.location) }, KothSounds.SORROW_OPENING)
            KothOpening.burst(plugin, Location(mine.at.world, mine.at.x, arena.zone.objectiveY, mine.at.z), near, true)
            live(arenaId)
        }, (seconds + 1) * 20L)
        endAfter(seconds + plugin.config.getInt("arena-build.preview-seconds", 10))
    }

    private fun endAfter(seconds: Int) {
        dawn?.cancel()
        dawn = plugin.server.scheduler.runTaskLater(plugin, Runnable { dawn = null; playing = null; night.lift() }, maxOf(1L, seconds * 20L))
    }

    fun shutdown() {
        scene?.let(::stop)
        dawn?.cancel(); dawn = null; playing = null
        night.clear()
    }

    private fun Player.hear(layer: SoundLayer) =
        playSound(location, layer.sound, if (layer.master) SoundCategory.MASTER else SoundCategory.AMBIENT, layer.volume, layer.pitch)

    companion object {
        /** What he can say, each a key under crown-arrival.voices. */
        private val VOICES = listOf("rattle", "crown", "empty", "start")
        private const val START_LINE_TICKS = 70L
        private val SOUND = Regex("[a-z0-9_.-]+:[a-z0-9_./-]+")
        private fun stack(model: String) = ItemStack(Material.PAPER).also { item ->
            item.editMeta { it.itemModel = NamespacedKey("enthusia_crown", "watcher/$model") }
        }
    }
}
