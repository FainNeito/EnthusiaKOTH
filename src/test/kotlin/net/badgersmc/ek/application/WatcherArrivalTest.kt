package net.badgersmc.ek.application

import java.io.File
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class WatcherArrivalTest {
    private val both = listOf(WatcherArrival(true), WatcherArrival(false, 40f), WatcherArrival(false, -170f))

    @Test fun `he starts and ends unseen and stands whole in between`() = both.forEach { him ->
        assertEquals(WatcherArrival.models.size, him.frame(0).size)
        assertTrue(him.frame(0).all { it.scale == 0f })
        assertTrue(him.frame(WatcherArrival.LENGTH).all { it.scale == 0f })
        val whole = him.frame(190).take(WatcherArrival.Part.entries.size)
        assertTrue(whole.withIndex().all { (i, piece) -> piece.scale == if (i == WatcherArrival.Part.CROWN.ordinal && !him.crown) 0f else 1f })
    }

    @Test fun `every pose is finite and stays over the hill`() = both.forEach { him ->
        for (tick in 0..WatcherArrival.LENGTH step WatcherArrival.STEP) for (piece in him.frame(tick)) {
            assertTrue(piece.position.isFinite && piece.turn.isFinite && piece.scale in 0f..1.4f, "tick $tick")
            assertTrue(piece.position.x * piece.position.x + piece.position.z * piece.position.z < 60 * 60, "tick $tick ${piece.position}")
            assertTrue(piece.position.y in -16f..90f, "tick $tick ${piece.position}")
        }
    }

    @Test fun `the Crown is never seen when somebody already wears it`() {
        val crown = WatcherArrival.Part.CROWN.ordinal
        assertTrue((0..WatcherArrival.LENGTH).all { WatcherArrival(false).frame(it)[crown].scale == 0f })
        assertTrue((180..240).all { WatcherArrival(true).frame(it)[crown].scale == 1f })
    }

    @Test fun `his head leaves his shoulders for the Crown and comes back`() {
        val him = WatcherArrival(true)
        fun gap(tick: Int) = him.frame(tick).let { it[WatcherArrival.Part.HEAD.ordinal].position.distance(it[WatcherArrival.Part.TORSO.ordinal].position) }
        fun apart(tick: Int) = him.frame(tick).let { it[WatcherArrival.Part.HEAD.ordinal].position.distance(it[WatcherArrival.Part.CROWN.ordinal].position) }
        val whole = gap(180)
        assertTrue(gap(214) > whole + 4, "${gap(214)} against $whole")
        assertEquals(whole, gap(242), 1f)
        // It hangs above him while he waits, and is on his head from the moment he reaches it.
        assertTrue(apart(192) > 5); assertTrue(apart(214) < 1.5f); assertTrue(apart(240) < 1.5f)
        // The Crown does not jump as his head takes it (he comes apart straight after).
        val held = (WatcherArrival.CROWNED - 6..WatcherArrival.CROWNED step 2).map { him.frame(it)[WatcherArrival.Part.CROWN.ordinal].position }
        assertTrue(held.zipWithNext().all { (a, b) -> a.distance(b) < 2.5f }, "$held")
    }

    @Test fun `nothing about him moves while he waits`() {
        for ((him, from, to) in listOf(Triple(WatcherArrival(true), 192, 194), Triple(WatcherArrival(false), 202, 204))) {
            val a = him.frame(from); val b = him.frame(to)
            listOf(WatcherArrival.Part.LEG_L, WatcherArrival.Part.TORSO, WatcherArrival.Part.ARM_L).forEach {
                assertTrue(a[it.ordinal].position.distance(b[it.ordinal].position) < .05f, "$it")
            }
        }
    }

    @Test fun `the pack holds every model he uses, whole or torn`() {
        val used = both.flatMap { him -> (0..WatcherArrival.LENGTH).flatMap { tick -> WatcherArrival.models.indices.map { him.modelAt(it, tick) } } }.toSet()
        assertTrue(used.containsAll(listOf("head_0", "head_1", "head_2", "head_3", "eyes", "crown")))
        for (model in used) for (path in listOf("items/watcher/$model.json", "models/item/watcher/$model.json"))
            assertTrue(File("resource-pack/crown-arrival/assets/enthusia_crown/$path").isFile, path)
    }

    @Test fun `he breaks up at the big moments and holds together between them`() = both.forEach { him ->
        val limbs = WatcherArrival.Part.entries.filter { it.tears }.map { it.ordinal }
        fun torn(tick: Int) = limbs.count { !him.modelAt(it, tick).endsWith("_0") }
        fun ghosts(tick: Int) = him.frame(tick).drop(WatcherArrival.ghosts).count { it.scale > 0 }
        val moments = listOf(WatcherArrival.EYES_OPEN, WatcherArrival.LANDS) + if (him.crown) listOf(WatcherArrival.CAUGHT + 4, WatcherArrival.CROWNED + 2) else listOf(WatcherArrival.FINDS + 2)
        for (moment in moments) assertTrue((moment..moment + 4 step 2).sumOf(::torn) >= 3, "tick $moment")
        assertTrue((60 until 240 step 2).count { ghosts(it) > 0 } >= 4)
        val calm = (60 until 240 step 2).filter { tick -> him.bursts.none { tick in it.at until it.at + it.length } }
        assertTrue(calm.all { ghosts(it) == 0 })
        assertTrue(calm.count { torn(it) == 0 } > calm.size / 3 && calm.any { torn(it) > 0 })
        // A fault is a hard cut both ways, or the client would blur it into a wobble.
        assertTrue(him.jumps(WatcherArrival.EYES_OPEN) && calm.any { !him.jumps(it) })
    }

    /** Set WATCHER_FRAMES to a file to write every pose for resource-pack/render_arrival.py; WATCHER_EMPTY=1 for him without the Crown. */
    @Test fun `poses can be drawn`() {
        val out = System.getenv("WATCHER_FRAMES") ?: return
        val him = WatcherArrival(System.getenv("WATCHER_EMPTY") == null, 35f)
        File(out).writeText((0..WatcherArrival.LENGTH step WatcherArrival.STEP).joinToString(",\n", "[", "]") { tick ->
            val pieces = him.frame(tick).mapIndexed { i, p ->
                "[\"${him.modelAt(i, tick)}\",${p.position.x},${p.position.y},${p.position.z},${p.turn.x},${p.turn.y},${p.turn.z},${p.turn.w},${p.scale},${p.wide}]"
            }
            "{\"tick\":$tick,\"eyes\":${him.eyeHeight(tick)},\"pieces\":[${pieces.joinToString(",")}]}"
        })
    }
}
