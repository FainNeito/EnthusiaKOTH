package net.badgersmc.ek.application

import net.badgersmc.ek.config.CaptureSoundsConfig
import net.badgersmc.ek.config.SoundCueConfig
import net.badgersmc.ek.config.VICTORY_TRIUMPH

/** One note of a KOTH sound: a namespaced sound played at the listener, [delayTicks] after the sound starts. */
data class SoundLayer(val sound: String, val volume: Float, val pitch: Float, val delayTicks: Long = 0, val master: Boolean = false)

/** Every sound a KOTH plays, by the name staff use to hear it with /ekoth sound. */
object KothSounds {
    /**
     * The opening call when a KOTH goes live, built only from vanilla sounds: a beacon shutting down at half pitch as a
     * low drone, a warden's roar pitched far down as the bellow, the same roar a fifth higher as the answer, and thunder
     * rolling in behind.
     */
    val OPENING = listOf(
        SoundLayer("minecraft:block.beacon.deactivate", 1.0f, 0.5f, 0L, master = true),
        SoundLayer("minecraft:entity.warden.roar", 0.75f, 0.5f, 0L, master = true),
        SoundLayer("minecraft:entity.lightning_bolt.thunder", 0.4f, 0.6f, 4L, master = true),
        SoundLayer("minecraft:entity.warden.roar", 0.7f, 0.75f, 14L, master = true),
        SoundLayer("minecraft:entity.elder_guardian.curse", 0.35f, 0.5f, 14L, master = true),
    )

    /**
     * Under the Crown arena as it wakes: a cave's breath, a heartbeat as each of the Watcher's limbs joins, a cry as his
     * eyes light over his shoulder, then near silence for him to stand in. After that, with the Crown, it rings as he
     * catches it, his neck cracks, and one wet heartbeat goes with each pull of his head; without it there is only his
     * neck, and a shriek as he finds who has it. Timed to [WatcherArrival].
     */
    fun sorrowArrival(crown: Boolean): List<SoundLayer> = if (crown) SORROW_ARRIVAL else SORROW_ARRIVAL_EMPTY

    private val WAKES = listOf(
        layer(0, "ambient.cave", 0.8f, 0.5f), layer(0, "block.beacon.ambient", 0.7f, 0.5f),
        layer(10, "entity.warden.heartbeat", 0.8f, 0.5f), layer(14, "entity.warden.heartbeat", 0.8f, 0.6f),
        layer(30, "entity.warden.heartbeat", 0.95f, 0.5f), layer(42, "entity.warden.heartbeat", 0.9f, 0.55f), layer(46, "entity.warden.heartbeat", 0.9f, 0.65f),
        layer(WatcherArrival.EYES_OPEN.toLong(), "block.sculk_shrieker.shriek", 0.4f, 0.5f), layer(WatcherArrival.EYES_OPEN + 4L, "entity.enderman.stare", 0.3f, 0.5f),
        layer(100, "block.beacon.ambient", 0.6f, 0.5f), layer(WatcherArrival.LANDS.toLong(), "entity.warden.step", 0.9f, 0.5f),
        layer(WatcherArrival.LANDS + 2L, "block.amethyst_block.resonate", 0.6f, 0.5f), layer(146, "item.trident.return", 0.6f, 0.5f),
    )
    private fun neck(vararg ticks: Long) = ticks.flatMap {
        listOf(layer(it, "entity.turtle.egg_crack", 0.9f, 0.5f), layer(it, "block.bone_block.break", 0.55f, 0.5f))
    }
    private fun crackle(arrival: WatcherArrival) = arrival.bursts.flatMap { burst ->
        // A crackle each time he breaks up, and a low tear under the hard ones.
        listOfNotNull(layer(burst.at.toLong(), "block.sculk_sensor.clicking", 0.35f + 0.35f * burst.strength, 2f),
            layer(burst.at + 2L, "entity.enderman.teleport", 0.3f, 0.5f).takeIf { burst.strength == 1f })
    }

    val SORROW_ARRIVAL = WAKES + listOf(
        layer(WatcherArrival.CAUGHT.toLong(), "item.armor.equip_netherite", 1f, 0.6f), layer(WatcherArrival.CAUGHT.toLong(), "block.bell.resonate", 0.5f, 0.8f),
        layer(197, "entity.warden.heartbeat", 0.9f, 0.5f), layer(197, "block.sculk.spread", 0.8f, 0.5f),
        layer(202, "entity.warden.heartbeat", 0.95f, 0.5f), layer(202, "block.sculk.spread", 0.9f, 0.5f),
        layer(207, "entity.warden.heartbeat", 1f, 0.5f), layer(207, "block.sculk.spread", 1f, 0.5f),
        layer(WatcherArrival.CROWNED.toLong(), "item.armor.equip_netherite", 1f, 0.5f), layer(WatcherArrival.CROWNED.toLong(), "block.respawn_anchor.set_spawn", 0.6f, 0.5f),
        layer(WatcherArrival.CROWNED + 2L, "entity.warden.sonic_charge", 0.7f, 0.5f),
        layer(236, "entity.warden.step", 0.8f, 0.5f), layer(264, "block.respawn_anchor.deplete", 0.5f, 0.5f),
    ) + neck(182, 186, 191, 233) + crackle(WatcherArrival(crown = true))

    val SORROW_ARRIVAL_EMPTY = WAKES + listOf(
        layer(162, "block.amethyst_block.resonate", 0.35f, 0.5f), layer(190, "entity.warden.heartbeat", 0.7f, 0.5f),
        layer(WatcherArrival.FINDS.toLong(), "block.sculk_shrieker.shriek", 0.5f, 0.5f), layer(WatcherArrival.FINDS.toLong(), "entity.warden.nearby_closest", 0.8f, 0.5f),
        layer(214, "entity.enderman.stare", 0.3f, 0.5f), layer(234, "entity.elder_guardian.curse", 0.35f, 0.5f), layer(264, "block.respawn_anchor.deplete", 0.5f, 0.5f),
    ) + neck(178, 183, 222, 226, 231) + crackle(WatcherArrival(crown = false))

    /** Somebody takes the Crown's hill: a heart starts under it, and something dry stirs. */
    val SORROW_CAPTURE = listOf(
        layer(0, "entity.warden.heartbeat", 0.9f, 0.5f), layer(0, "block.sculk.spread", 0.5f, 0.5f),
        layer(3, "block.amethyst_block.resonate", 0.6f, 0.5f), layer(5, "block.sculk_sensor.clicking", 0.35f, 1.4f),
        layer(12, "entity.warden.heartbeat", 0.9f, 0.6f),
    )

    /** They step off it: the hum runs down, a last beat, and a neck cracks as he looks elsewhere. */
    val SORROW_LOST = listOf(
        layer(0, "block.respawn_anchor.deplete", 0.55f, 0.5f), layer(4, "entity.warden.heartbeat", 0.75f, 0.5f),
        layer(9, "entity.turtle.egg_crack", 0.6f, 0.5f), layer(14, "block.sculk_sensor.clicking_stop", 0.6f, 0.6f),
    )

    /** A bell under the ground, thunder a long way off, and the heart quickening. */
    val SORROW_OVERTIME = listOf(
        layer(0, "block.bell.use", 0.9f, 0.5f), layer(2, "block.bell.resonate", 0.7f, 0.5f),
        layer(6, "entity.lightning_bolt.thunder", 0.4f, 0.5f), layer(18, "entity.warden.heartbeat", 0.9f, 0.5f),
        layer(28, "entity.warden.heartbeat", 0.95f, 0.55f), layer(36, "entity.warden.heartbeat", 1f, 0.6f), layer(42, "entity.warden.heartbeat", 1f, 0.65f),
    )

    /**
     * The Crown KOTH won. Not a fanfare: one deep burst, three bells getting further apart, and the heart that has been
     * under it all match slowing until it stops. What follows is the Crown landing, or nothing.
     */
    val SORROW_VICTORY = listOf(
        layer(0, "entity.warden.sonic_boom", 0.55f, 0.5f), layer(0, "block.end_portal.spawn", 0.35f, 0.5f),
        layer(2, "block.bell.use", 1f, 0.5f), layer(4, "block.bell.resonate", 0.7f, 0.5f),
        layer(10, "entity.warden.heartbeat", 1f, 0.6f), layer(18, "entity.warden.heartbeat", 0.95f, 0.55f),
        layer(22, "block.bell.use", 0.8f, 0.5f), layer(30, "entity.warden.heartbeat", 0.85f, 0.5f),
        layer(48, "entity.warden.heartbeat", 0.7f, 0.5f), layer(50, "block.bell.use", 0.55f, 0.5f), layer(52, "ambient.cave", 0.6f, 0.5f),
    )

    /** The Crown KOTH going live, in place of [OPENING]: a dull burst, then a bell tolled twice with its hum left hanging. */
    val SORROW_OPENING = listOf(
        SoundLayer("minecraft:entity.warden.sonic_boom", 0.6f, 0.5f, 0L, master = true),
        SoundLayer("minecraft:block.end_portal.spawn", 0.4f, 0.5f, 0L, master = true),
        SoundLayer("minecraft:block.bell.use", 1.0f, 0.5f, 4L, master = true),
        SoundLayer("minecraft:block.bell.resonate", 0.8f, 0.5f, 6L, master = true),
        SoundLayer("minecraft:entity.elder_guardian.curse", 0.35f, 0.5f, 10L, master = true),
        SoundLayer("minecraft:block.bell.use", 0.9f, 0.5f, 34L, master = true),
        SoundLayer("minecraft:ambient.cave", 0.6f, 0.5f, 36L, master = true),
    )

    /** One war horn, thunder, then two descending tolls. No custom pack or world effects. */
    val OVERTIME = listOf(
        layer(0, "item.goat_horn.sound.1", 0.75f, 0.8f),
        layer(4, "entity.lightning_bolt.thunder", 0.4f, 0.65f),
        layer(12, "block.bell.use", 0.7f, 0.75f),
        layer(26, "block.bell.use", 0.6f, 0.55f),
    )

    /** In the order a KOTH plays them. */
    val NAMES = listOf("start", "capture", "lost", "overtime", "victory",
        "crown-arrival", "crown-arrival-empty", "crown-start", "crown-capture", "crown-lost", "crown-overtime", "crown-victory")

    /** A note block's pitch for a note [semitones] above F#3, the lowest it plays (F#3 = 0.5, F#4 = 1.0, F#5 = 2.0). */
    private fun note(semitones: Int): Float = Math.pow(2.0, (semitones - 12) / 12.0).toFloat()
    private val C4 = note(6); private val E4 = note(10); private val G4 = note(13); private val C5 = note(18); private val E5 = note(22)

    private fun layer(tick: Long, sound: String, volume: Float, pitch: Float) = SoundLayer("minecraft:$sound", volume, pitch, tick)

    /**
     * Candidate victory sounds to audition in game with /ekoth sound victory-<name>. None of them plays at a real KOTH
     * until one is chosen and made the configured victory sound.
     */
    val VICTORY_DRAFTS: Map<String, List<SoundLayer>> = linkedMapOf(
        // The chosen one, now the default victory sound; kept here so the drafts can still be compared against it.
        "triumph" to VICTORY_TRIUMPH.layers(),
        // Regal: a church bell, a long horn call, the bell again, then a beacon lighting and a totem's flare under a chord.
        "coronation" to listOf(
            layer(0, "block.bell.use", 0.6f, 0.8f),
            layer(2, "item.goat_horn.sound.1", 0.7f, 1.0f),
            layer(22, "block.bell.use", 0.6f, 1.0f),
            layer(26, "block.beacon.activate", 0.6f, 1.2f),
            layer(28, "item.totem.use", 0.35f, 1.2f),
            layer(32, "block.note_block.bell", 0.45f, E4), layer(32, "block.note_block.bell", 0.45f, G4),
            layer(32, "block.note_block.bell", 0.5f, C5),
            layer(36, "ui.toast.challenge_complete", 0.5f, 1.0f),
        ),
        // Dark, like the opening call: thunder, the end portal opening and a dragon's cry, resolving to a major chord.
        "storm" to listOf(
            layer(0, "entity.lightning_bolt.thunder", 0.6f, 0.8f), layer(0, "item.trident.thunder", 0.5f, 1.0f),
            layer(4, "block.end_portal.spawn", 0.45f, 1.0f),
            layer(10, "entity.ender_dragon.growl", 0.4f, 1.3f),
            layer(22, "block.note_block.bass", 0.6f, C4), layer(22, "block.note_block.bell", 0.45f, C4),
            layer(26, "block.note_block.bell", 0.45f, G4),
            layer(30, "block.note_block.bell", 0.5f, C5), layer(30, "entity.player.levelup", 0.5f, 0.8f),
            layer(32, "entity.firework_rocket.large_blast", 0.5f, 0.8f),
        ),
        // Festive: three rockets go up, a quick chime run, then bursts and crackles overhead.
        "fireworks" to listOf(
            layer(0, "entity.firework_rocket.launch", 0.5f, 1.0f), layer(3, "entity.firework_rocket.launch", 0.5f, 1.2f),
            layer(6, "entity.firework_rocket.launch", 0.5f, 0.9f),
            layer(8, "block.note_block.pling", 0.35f, C4), layer(9, "block.note_block.pling", 0.35f, E4),
            layer(10, "block.note_block.pling", 0.35f, G4), layer(11, "block.note_block.pling", 0.35f, C5),
            layer(12, "block.note_block.pling", 0.4f, E5),
            layer(14, "entity.firework_rocket.large_blast", 0.6f, 1.0f), layer(16, "entity.firework_rocket.blast", 0.5f, 1.1f),
            layer(18, "entity.firework_rocket.large_blast", 0.55f, 0.9f),
            layer(20, "entity.firework_rocket.twinkle", 0.5f, 1.0f), layer(24, "entity.firework_rocket.twinkle", 0.45f, 1.2f),
            layer(24, "entity.player.levelup", 0.5f, 1.2f),
        ),
        // Magical: a swelling crystal hum, a chime climbing step by step, then a totem's flare and a level-up.
        "ascension" to listOf(
            layer(0, "block.amethyst_block.resonate", 0.5f, 0.8f), layer(0, "block.respawn_anchor.charge", 0.4f, 1.0f),
            layer(4, "block.note_block.chime", 0.4f, C4), layer(8, "block.note_block.chime", 0.4f, E4),
            layer(12, "block.note_block.chime", 0.4f, G4), layer(16, "block.note_block.chime", 0.45f, C5),
            layer(16, "block.beacon.activate", 0.5f, 1.0f),
            layer(20, "block.note_block.chime", 0.5f, E5), layer(20, "item.totem.use", 0.4f, 1.0f),
            layer(26, "block.note_block.bell", 0.5f, C5), layer(26, "entity.player.levelup", 0.5f, 1.0f),
        ),
    )

    /** The /ekoth sound names of the victory drafts, in audition order. */
    val DRAFT_NAMES = VICTORY_DRAFTS.keys.map { "victory-$it" }

    private val ALIASES = mapOf("opening" to "start", "live" to "start", "win" to "victory", "leave" to "lost")

    /** The canonical name for [requested], or null when no KOTH sound goes by it. */
    fun resolve(requested: String?): String? = requested?.lowercase()?.let { ALIASES[it] ?: it }?.takeIf { it in NAMES || it in DRAFT_NAMES }

    /** The notes of [name] as currently configured; empty when every note of it is switched off. */
    fun cue(name: String, sounds: CaptureSoundsConfig): List<SoundLayer> = when (val resolved = resolve(name)) {
        "start" -> OPENING
        "overtime" -> OVERTIME
        "crown-arrival" -> SORROW_ARRIVAL
        "crown-arrival-empty" -> SORROW_ARRIVAL_EMPTY
        "crown-start" -> SORROW_OPENING
        "crown-capture" -> SORROW_CAPTURE
        "crown-lost" -> SORROW_LOST
        "crown-overtime" -> SORROW_OVERTIME
        "crown-victory" -> SORROW_VICTORY
        "capture" -> listOf(sounds.capture, sounds.captureAccent, sounds.captureAccent2, sounds.captureAccent3).layers()
        "lost" -> listOf(sounds.lost).layers()
        "victory" -> sounds.victoryNotes().layers()
        null -> emptyList()
        else -> VICTORY_DRAFTS[resolved.removePrefix("victory-")].orEmpty()
    }

    private fun List<SoundCueConfig>.layers() =
        filter { it.sound.isNotBlank() && it.volume > 0f }.map { SoundLayer(it.sound, it.volume, it.pitch, it.delayTicks) }
}
