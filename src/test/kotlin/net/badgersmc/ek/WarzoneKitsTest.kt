package net.badgersmc.ek

import java.time.*
import net.badgersmc.ek.domain.*
import org.bukkit.Location
import org.bukkit.World
import io.mockk.*
import java.util.UUID
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class WarzoneKitsTest {
    @Test fun onlyReportsLivePublicArenaAcrossMidnight() {
        val world = mockk<World>()
        every { world.name } returns "world"
        fun loc(x: Double) = Location(world, x, 50.0, 0.0)
        val hill = CaptureZone("hill", "world", loc(0.0), loc(1.0))
        val arena = KothArena("a", "conquest", hill, hill.copy(corner2 = loc(9.0)),
            durationSeconds = 900, captureSeconds = 60)
        val start = Instant.parse("2026-12-29T04:58:00Z")
        val event = KothEvent(UUID.randomUUID(), arena, start, start.plusSeconds(900), EventState.ACTIVE,
            liveAt = start.plusSeconds(10))
        fun kit(e: KothEvent = event, x: Double = 5.0, seconds: Long = 180) =
            WarzoneKits.at(e, loc(x), start.plusSeconds(seconds))
        assertEquals("a", kit())
        assertNull(kit(x = 10.0))
        assertNull(kit(seconds = 9))
        assertNull(kit(seconds = 900))
        assertNull(kit(event.copy(isPrivateTest = true)))
        assertNull(kit(event.copy(state = EventState.CANCELLED)))
    }

    @Test fun noIndependentScheduleWhenWarzoneUnavailable() {
        assertEquals("", WarzoneKits.suffix(Instant.parse("2026-12-28T20:00:00Z")))
        assertEquals("", WarzoneKits.label(null))
        assertEquals(" • SMP", WarzoneKits.label("smp"))
        assertEquals(" • Spear & Mace", WarzoneKits.label("spear-mace"))
        assertEquals(" • Cart", WarzoneKits.label("cart"))
    }
}
