package net.badgersmc.ek.application

import kotlin.random.Random

/** One overlapping Watcher clip: when it starts and how it sits around the listener. */
data class WatcherCue(val tick: Int, val clip: String, val volume: Float, val pitch: Float, val angle: Double)

/** The Watcher's voices talking over each other as the Crown settles on a new head. */
object WatcherJumble {
    const val LINES = 9
    private const val FIRST_TICK = 12

    /** Every clip is heard, no clip follows itself, and starts close in on each other until the last line. */
    fun plan(clips: List<String>, random: Random): List<WatcherCue> {
        if (clips.isEmpty()) return emptyList()
        val order = mutableListOf<String>()
        while (order.size < maxOf(LINES, clips.size)) {
            val round = clips.shuffled(random).toMutableList()
            if (round.size > 1 && round.first() == order.lastOrNull()) round.add(round.removeAt(0))
            order += round
        }
        var tick = FIRST_TICK
        return order.take(maxOf(LINES, clips.size)).mapIndexed { index, clip ->
            val cue = WatcherCue(tick, clip, 0.55f + random.nextFloat() * 0.35f, 0.72f + random.nextFloat() * 0.5f,
                random.nextDouble(0.0, Math.PI * 2))
            tick += (18 - index).coerceAtLeast(7) + random.nextInt(0, 5)
            cue
        }
    }
}
