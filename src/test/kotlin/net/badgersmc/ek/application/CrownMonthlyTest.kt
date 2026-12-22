package net.badgersmc.ek.application

import io.mockk.mockk
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.util.UUID
import kotlin.random.Random
import net.badgersmc.ek.config.ArenaConfig
import net.badgersmc.ek.config.CrownMonthlyConfig
import net.badgersmc.ek.config.EnthusiaKothConfig
import net.badgersmc.ek.config.ScheduleConfig
import net.badgersmc.ek.domain.TeamMode
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class CrownMonthlyTest {
    private val eastern = ZoneId.of("America/New_York")
    private fun config(monthly: CrownMonthlyConfig? = CrownMonthlyConfig("crown"), zone: ZoneId = eastern) = EnthusiaKothConfig(
        timezone = zone, schedule = ScheduleConfig(enabled = true, zone = zone, times = listOf("15:00")),
        arenas = mapOf("crown" to ArenaConfig(), "koth1" to ArenaConfig()), crownMonthly = monthly)
    private fun year(cfg: EnthusiaKothConfig, year: Int = 2027) =
        generateSequence(LocalDate.of(year, 1, 1)) { it.plusDays(1) }.takeWhile { it.year == year }.mapNotNull { CrownMonthly.on(cfg, it) }.toList()

    @Test fun `runs on the first Saturday of every month at five eastern through both clock changes`() {
        val events = year(config())
        assertEquals(12, events.size)
        assertEquals((1..12).toList(), events.map { it.instant.atZone(eastern).monthValue })
        events.map { it.instant.atZone(eastern) }.forEach {
            assertEquals(DayOfWeek.SATURDAY, it.dayOfWeek); assertTrue(it.dayOfMonth <= 7); assertEquals(LocalTime.of(17, 0), it.toLocalTime())
        }
        assertTrue(events.all { it.teamMode == TeamMode.SOLO && it.arenaId == "crown" })
        assertEquals(Instant.parse("2027-01-02T22:00:00Z"), events[0].instant)
        assertEquals(Instant.parse("2027-07-03T21:00:00Z"), events[6].instant)
    }

    @Test fun `the day, week and time can be changed and the last weekday is supported`() {
        val fourth = year(config(CrownMonthlyConfig("crown", week = 4, day = DayOfWeek.SUNDAY, time = LocalTime.of(20, 30))))
        assertEquals(12, fourth.size)
        assertTrue(fourth.all { it.instant.atZone(eastern).let { at -> at.dayOfWeek == DayOfWeek.SUNDAY && at.dayOfMonth in 22..28 && at.hour == 20 } })
        val last = year(config(CrownMonthlyConfig("crown", week = 0, day = DayOfWeek.FRIDAY)))
        assertEquals(12, last.size)
        assertTrue(last.all { it.instant.atZone(eastern).toLocalDate().let { d -> d.plusWeeks(1).month != d.month } })
    }

    @Test fun `a skipped clock hour delays the event instead of losing the month`() {
        val march = CrownMonthlyConfig("crown", week = 2, day = DayOfWeek.SUNDAY, time = LocalTime.of(2, 30))
        val event = year(config(march)).single { it.instant.atZone(eastern).monthValue == 3 }
        assertEquals(LocalTime.of(3, 30), event.instant.atZone(eastern).toLocalTime())
    }

    @Test fun `nothing is scheduled when it is off, its arena is missing or the first date is ahead`() {
        assertTrue(year(config(null)).isEmpty())
        assertTrue(year(config(CrownMonthlyConfig("nowhere"))).isEmpty())
        assertEquals(6, year(config(CrownMonthlyConfig("crown", from = LocalDate.of(2027, 7, 1)))).size)
        assertThrows(IllegalArgumentException::class.java) { CrownMonthlyConfig("crown", week = 5) }
    }

    @Test fun `next always finds the coming event and only its own slot may start, for an hour`() {
        val cfg = config(); val slot = year(cfg)[1]
        assertEquals(slot, CrownMonthly.next(cfg, year(cfg)[0].instant))
        assertFalse(CrownMonthly.admits(cfg, slot, slot.instant.minusSeconds(1)))
        assertTrue(CrownMonthly.admits(cfg, slot, slot.instant.plusSeconds(3600)))
        assertFalse(CrownMonthly.admits(cfg, slot, slot.instant.plusSeconds(3601)))
        assertFalse(CrownMonthly.admits(cfg, slot.copy(arenaId = "koth1"), slot.instant))
        assertFalse(CrownMonthly.admits(cfg.copy(crownMonthly = null), slot, slot.instant))
        assertTrue(WeeklyCalendar.admits(cfg, slot, slot.instant))
    }

    @Test fun `the scheduler lists it beside the ordinary slots and never draws its arena for one`() {
        val cfg = config()
        val service = ScheduleService({ cfg }, mockk(relaxed = true), { emptyMap() }, mockk(relaxed = true), java.time.Clock.systemUTC(), logger = {})
        val saturday = service.occurrencesForDate(LocalDate.of(2027, 2, 6))
        assertEquals(listOf("koth1", "crown"), saturday.map { it.arenaId })
        assertTrue(CrownMonthly.owns(saturday.last().id))
        val month = (1..28).flatMap { service.occurrencesForDate(LocalDate.of(2027, 2, it)) }
        assertEquals(1, month.count { it.arenaId == "crown" })
        assertEquals(saturday.last(), service.occurrencesBetween(saturday.last().instant.minusSeconds(60), saturday.last().instant).last())
    }

    private val winner = UUID.randomUUID(); private val holder = UUID.randomUUID(); private val instance = UUID.randomUUID()
    private val award = CrownMonthlyAward("crown-monthly:x", UUID.randomUUID(), winner)
    private fun custody(who: UUID = holder, generation: Long = 1, reclaim: UUID? = null, held: Boolean = false, moving: Boolean = false, delivery: Boolean = true) =
        CrownCustody(CrownPossession(instance, who, generation), reclaim, held, moving, delivery)

    @Test fun `an unclaimed Crown is awarded and a held one is taken then given, never created again`() {
        assertEquals(CrownMonthlyStep.AwardFirst, CrownMonthlySettlement.next(award, null))
        val from = CrownPossession(instance, holder, 1); val operation = CrownMonthlySettlement.operation(award.match, from)
        assertEquals(CrownMonthlyStep.Take(operation, from), CrownMonthlySettlement.next(award, custody()))
        val begun = award.copy(operation = operation)
        assertEquals(CrownMonthlyStep.Take(operation, from), CrownMonthlySettlement.next(begun, custody(reclaim = operation)))
        assertEquals(CrownMonthlyStep.Give(operation, from), CrownMonthlySettlement.next(begun, custody(reclaim = operation, held = true)))
        assertEquals(CrownMonthlyStep.Finished, CrownMonthlySettlement.next(begun, custody(winner, 2)))
        val setAside = CrownMonthlySettlement.next(begun, custody(reclaim = operation, held = true, moving = true))
        assertTrue(setAside is CrownMonthlyStep.Wait && "winner" in setAside.reason)
        // A Crown set aside for a win that expired goes to the next winner, even its last wearer; any other hold waits.
        val later = CrownMonthlyAward("crown-monthly:2027-02:2", UUID.randomUUID(), holder)
        assertEquals(CrownMonthlyStep.Give(operation, from), CrownMonthlySettlement.next(later, custody(reclaim = operation, held = true), setOf(operation)))
        assertTrue(CrownMonthlySettlement.next(later, custody(reclaim = operation, held = true)) is CrownMonthlyStep.Wait)
        // Custody that disappears mid-transfer must never fall back to creating a Crown.
        assertTrue(CrownMonthlySettlement.next(begun, null) is CrownMonthlyStep.Wait)
    }

    @Test fun `a winning holder keeps it and unclear custody waits`() {
        assertEquals(CrownMonthlyStep.Finished, CrownMonthlySettlement.next(award, custody(winner)))
        assertEquals(CrownMonthlyStep.Finished, CrownMonthlySettlement.next(award, custody(winner, moving = true)))
        assertTrue(CrownMonthlySettlement.next(award, custody(moving = true)) is CrownMonthlyStep.Wait)
        assertTrue(CrownMonthlySettlement.next(award, custody(delivery = false)) is CrownMonthlyStep.Wait)
        assertTrue(CrownMonthlySettlement.next(award, custody(reclaim = UUID.randomUUID(), held = true)) is CrownMonthlyStep.Wait)
    }

    @Test fun `the latest win counts unless an earlier removal has already begun`() {
        val operation = UUID.randomUUID()
        val older = award.copy(operation = operation); val newer = CrownMonthlyAward("crown-monthly:y", UUID.randomUUID(), holder)
        assertEquals(newer, CrownMonthlySettlement.current(listOf(older, newer), custody()))
        assertEquals(older, CrownMonthlySettlement.current(listOf(older, newer), custody(reclaim = operation)))
        assertNull(CrownMonthlySettlement.current(emptyList(), custody()))
    }

    @Test fun `every Watcher voice is heard, overlapping and never twice in a row`() {
        val clips = listOf("a:one", "a:two", "a:three", "a:four")
        repeat(200) { seed ->
            val plan = WatcherJumble.plan(clips, Random(seed))
            assertEquals(WatcherJumble.LINES, plan.size)
            assertEquals(clips.toSet(), plan.map { it.clip }.toSet())
            plan.zipWithNext().forEach { (a, b) -> assertNotEquals(a.clip, b.clip); assertTrue(b.tick - a.tick in 7..23) }
            assertTrue(plan.last().tick < 200 && plan.all { it.volume in 0.5f..0.95f && it.pitch in 0.7f..1.25f })
        }
        assertTrue(WatcherJumble.plan(emptyList(), Random(1)).isEmpty())
        assertEquals(WatcherJumble.LINES, WatcherJumble.plan(listOf("a:one"), Random(1)).size)
    }
}
