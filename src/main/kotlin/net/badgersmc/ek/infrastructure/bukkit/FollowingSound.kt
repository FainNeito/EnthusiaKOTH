package net.badgersmc.ek.infrastructure.bukkit

import org.bukkit.SoundCategory
import org.bukkit.entity.Entity
import org.bukkit.entity.Player

/** Plays [sound] to this player from [source], and keeps it there as [source] moves. A sound played at a place is walked away from. */
internal fun Player.hearFrom(source: Entity, sound: String, category: SoundCategory, volume: Float, pitch: Float) =
    playSound(source, sound, category, volume, pitch)
