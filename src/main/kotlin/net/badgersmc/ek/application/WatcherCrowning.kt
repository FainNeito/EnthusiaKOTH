package net.badgersmc.ek.application

import kotlin.random.Random

/** One of the Watcher's clips: when it starts, and how loud. A clip is always played at its own pitch. */
data class WatcherCue(val tick: Int, val clip: String, val volume: Float)

/**
 * The Watcher as the Crown settles on a new head: a throat rattling right behind the wearer's ear, over a crowd of whispers
 * almost too quiet to be there. All of it stops at once, there is nothing for a moment, and then he says one line.
 */
object WatcherCrowning {
    const val CROWD_TICK = 26
    const val RATTLE_TICK = 40
    /** The crowd's own length, which outlasts the rattle, and the silence after it. */
    const val LINE_TICK = CROWD_TICK + 100 + 24

    fun plan(crowd: String?, rattle: String?, lines: List<String>, random: Random): List<WatcherCue> = listOfNotNull(
        crowd?.let { WatcherCue(CROWD_TICK, it, 1f) },
        rattle?.let { WatcherCue(RATTLE_TICK, it, 0.8f) },
        lines.randomOrNull(random)?.let { WatcherCue(if (crowd == null && rattle == null) CROWD_TICK else LINE_TICK, it, 1f) },
    )
}
