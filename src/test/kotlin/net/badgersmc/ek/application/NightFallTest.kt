package net.badgersmc.ek.application

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class NightFallTest {
    @Test fun `the sun moves on to midnight and past it to morning`() {
        assertEquals(6000.0, NightFall.time(6000.0, NightFall.MIDNIGHT, 0.0))
        assertEquals(12000.0, NightFall.time(6000.0, NightFall.MIDNIGHT, 0.5))
        assertEquals(18000.0, NightFall.time(6000.0, NightFall.MIDNIGHT, 2.0))
        assertEquals(1000.0, NightFall.time(18000.0, 1000.0, 1.0))
        assertTrue(NightFall.time(18000.0, 1000.0, 0.5) > 18000)
        // Already deep in the night: step back rather than run through a whole day.
        assertEquals(18500.0, NightFall.time(19000.0, NightFall.MIDNIGHT, 0.5))
    }
}
