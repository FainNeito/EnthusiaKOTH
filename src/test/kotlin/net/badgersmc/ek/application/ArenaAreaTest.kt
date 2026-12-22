package net.badgersmc.ek.application

import io.mockk.every
import io.mockk.mockk
import net.badgersmc.ek.domain.CaptureZone
import net.badgersmc.ek.domain.KothArena
import org.bukkit.Location
import org.bukkit.World
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class ArenaAreaTest {
    private val world = mockk<World> { every { name } returns "world" }
    private val other = mockk<World> { every { name } returns "nether" }
    private fun at(x: Double, w: World = world) = Location(w, x, 75.0, 0.0)
    private fun zone(reach: Double) = CaptureZone("hill", "world", Location(world, -reach, 60.0, -reach), Location(world, reach, 100.0, reach))
    private val open = KothArena(id = "a", family = "koth", zone = zone(7.0), durationSeconds = 60, captureSeconds = 60)

    @Test fun `without a region the area is the zone and what is close around it`() {
        assertTrue(ArenaArea.contains(open, at(0.0), null))
        assertTrue(ArenaArea.contains(open, at(7 + ArenaArea.AROUND), null))
        assertFalse(ArenaArea.contains(open, at(8 + ArenaArea.AROUND), null))
        assertFalse(ArenaArea.contains(open, at(0.0, other), null))
    }

    @Test fun `a region decides on its own, but the capture zone always counts`() {
        assertFalse(ArenaArea.contains(open, at(20.0), false))
        assertTrue(ArenaArea.contains(open, at(500.0), true))
        assertTrue(ArenaArea.contains(open, at(0.0), false))
        val guarded = open.copy(protectedRegion = zone(25.0))
        assertTrue(ArenaArea.contains(guarded, at(24.0), null))
        assertFalse(ArenaArea.contains(guarded, at(30.0), null))
    }
}
