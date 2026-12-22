package net.badgersmc.ek.application

/** The hour a player's sky shows on its way from one time of day to another. */
object NightFall {
    const val MIDNIGHT = 18000.0

    /** [progress] 0..1. The sun only ever moves on, except for a short step back when it is just past [to]. */
    fun time(from: Double, to: Double, progress: Double): Double {
        val x = progress.coerceIn(0.0, 1.0)
        val ahead = (to - from).mod(24000.0).let { if (it > 21000) it - 24000 else it }
        return (from + ahead * x * x * (3 - 2 * x)).mod(24000.0)
    }
}
