package net.badgersmc.ek.application

import java.io.File
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class WatcherArrivalTest {
    @Test fun `he starts and ends unseen and stands whole in between`() {
        assertEquals(WatcherArrival.models.size, WatcherArrival.frame(0).size)
        assertTrue(WatcherArrival.frame(0).all { it.scale == 0f })
        assertTrue(WatcherArrival.frame(WatcherArrival.LENGTH).all { it.scale == 0f })
        val whole = WatcherArrival.frame(172).take(WatcherArrival.Part.entries.size)
        assertTrue(whole.all { it.scale == 1f })
    }

    @Test fun `every pose is finite and stays over the hill`() {
        for (tick in 0..WatcherArrival.LENGTH step WatcherArrival.STEP) for (piece in WatcherArrival.frame(tick)) {
            assertTrue(piece.position.isFinite && piece.turn.isFinite && piece.scale in 0f..1.4f, "tick $tick")
            assertTrue(piece.position.x * piece.position.x + piece.position.z * piece.position.z < 60 * 60, "tick $tick ${piece.position}")
            assertTrue(piece.position.y in -16f..90f, "tick $tick ${piece.position}")
        }
    }

    @Test fun `the pack holds every model he uses, whole or torn`() {
        val used = (0..WatcherArrival.LENGTH).flatMap { tick -> WatcherArrival.models.indices.map { WatcherArrival.modelAt(it, tick) } }.toSet()
        assertTrue(used.containsAll(listOf("head_0", "head_1", "head_2", "head_3", "eyes", "crown")))
        for (model in used) for (path in listOf("items/watcher/$model.json", "models/item/watcher/$model.json"))
            assertTrue(File("resource-pack/crown-arrival/assets/enthusia_crown/$path").isFile, path)
    }

    @Test fun `he breaks up at the big moments and holds together between them`() {
        val limbs = WatcherArrival.Part.entries.filter { it.tears }.map { it.ordinal }
        fun torn(tick: Int) = limbs.count { !WatcherArrival.modelAt(it, tick).endsWith("_0") }
        fun ghosts(tick: Int) = WatcherArrival.frame(tick).drop(WatcherArrival.ghosts).count { it.scale > 0 }
        for (moment in listOf(WatcherArrival.EYES_OPEN, WatcherArrival.LANDS, WatcherArrival.CAUGHT + 4, WatcherArrival.CROWNED + 4)) {
            assertTrue((moment..moment + 4 step 2).sumOf(::torn) >= 3, "tick $moment")
        }
        assertTrue((60 until 196 step 2).count { ghosts(it) > 0 } >= 4)
        val calm = (60 until 196 step 2).filter { tick -> WatcherArrival.bursts.none { tick in it.at until it.at + it.length } }
        assertTrue(calm.all { ghosts(it) == 0 })
        assertTrue(calm.count { torn(it) == 0 } > calm.size / 3 && calm.any { torn(it) > 0 })
        // A fault is a hard cut both ways, or the client would blur it into a wobble.
        assertTrue(WatcherArrival.jumps(WatcherArrival.EYES_OPEN) && calm.any { !WatcherArrival.jumps(it) })
    }

    /** Set WATCHER_FRAMES to a file to write every pose for resource-pack/render_arrival.py. */
    @Test fun `poses can be drawn`() {
        val out = System.getenv("WATCHER_FRAMES") ?: return
        File(out).writeText((0..WatcherArrival.LENGTH step WatcherArrival.STEP).joinToString(",\n", "[", "]") { tick ->
            val pieces = WatcherArrival.frame(tick).mapIndexed { i, p ->
                "[\"${WatcherArrival.modelAt(i, tick)}\",${p.position.x},${p.position.y},${p.position.z},${p.turn.x},${p.turn.y},${p.turn.z},${p.turn.w},${p.scale},${p.wide}]"
            }
            "{\"tick\":$tick,\"eyes\":${WatcherArrival.eyeHeight(tick)},\"pieces\":[${pieces.joinToString(",")}]}"
        })
    }
}
