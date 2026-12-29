package net.badgersmc.ek

import java.time.*
import net.badgersmc.ek.domain.*
import org.bukkit.Location
import org.bukkit.World
import io.mockk.*
import java.util.UUID
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class DailyKitsTest {
    @Test fun onlyDuringLivePublicArenaAndPinnedAcrossMidnight() {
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
            DailyKits.at(e, loc(x), start.plusSeconds(seconds), ZoneId.of("America/New_York"))
        assertEquals("smp", kit())
        assertNull(kit(x = 10.0))
        assertNull(kit(seconds = 9))
        assertNull(kit(seconds = 900))
        assertNull(kit(event.copy(isPrivateTest = true)))
        assertNull(kit(event.copy(state = EventState.CANCELLED)))
    }

    @Test fun weeklyPlanAndSundayAreStable() {
        val monday = LocalDate.of(2026, 12, 28)
        val kits = listOf("smp", "spear-mace", "mace", "cart", "smp", "spear-mace")
        kits.forEachIndexed { i, kit -> assertEquals(kit, DailyKits.id(monday.plusDays(i.toLong()))) }
        val sundays = (0L..51L).map { monday.plusDays(6).plusWeeks(it) }
        assertEquals(kits.toSet(), sundays.map(DailyKits::id).toSet())
        sundays.forEach { assertEquals(DailyKits.id(it), DailyKits.id(LocalDate.parse(it.toString()))) }
    }
}
