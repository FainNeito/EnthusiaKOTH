package net.badgersmc.ek.application

/** One of the Watcher's clips: when it starts, and how loud. A clip is always played at its own pitch. */
data class WatcherCue(val tick: Int, val clip: String, val volume: Float)

/**
 * The Watcher as the Crown settles on a new head: many of his voices mumbling over each other, all around the wearer's head,
 * and a throat rattling right behind their ear. All of it stops at once, and nothing follows.
 */
object WatcherCrowning {
    const val CROWD_TICK = 26
    const val RATTLE_TICK = 40

    fun plan(crowd: String?, rattle: String?): List<WatcherCue> = listOfNotNull(
        crowd?.let { WatcherCue(CROWD_TICK, it, 1f) },
        rattle?.let { WatcherCue(RATTLE_TICK, it, 0.8f) },
    )

    /** For whoever has just lost it: how long the voices rush in before they are cut off, and the words come up. */
    const val LOST_TICK = 36
}
