package net.badgersmc.ek.config

import java.time.Instant
import java.time.LocalTime

/** Opt-in exclusive calendar. A disabled calendar does not modify any legacy occurrence IDs. */
data class WeeklySchedule(
    val normalFrom: Instant,
    val blitzFrom: Instant,
    val times: List<LocalTime>,
    val normalArenas: List<String>,
    val allowMoving: Boolean = false,
) {
    fun permits(id: String, family: String) = allowMoving ||
        (!id.trim().equals("moving", true) && !family.trim().equals("moving", true))
}
