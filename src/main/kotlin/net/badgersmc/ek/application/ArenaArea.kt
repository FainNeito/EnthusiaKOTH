package net.badgersmc.ek.application

import net.badgersmc.ek.domain.KothArena
import org.bukkit.Location

/** Who counts as being at an arena, for the sounds of its KOTH starting and ending. */
object ArenaArea {
    /** Blocks around the capture zone that count when an arena has no region of its own. */
    const val AROUND = 48.0

    /** [inRegion] answers for the arena's WorldGuard region, or is null when it has none that exists. */
    fun contains(arena: KothArena, location: Location, inRegion: Boolean?): Boolean {
        val zone = arena.zone
        if (location.world?.name != zone.worldName) return false
        if (zone.contains(location)) return true
        if (inRegion != null) return inRegion
        arena.protectedRegion?.let { return it.contains(location) }
        val x = (zone.minX - location.x).coerceAtLeast(location.x - zone.maxX).coerceAtLeast(0.0)
        val z = (zone.minZ - location.z).coerceAtLeast(location.z - zone.maxZ).coerceAtLeast(0.0)
        return x * x + z * z <= AROUND * AROUND
    }
}
