package net.badgersmc.ek.infrastructure.persistence

import java.io.File
import java.time.Instant
import java.time.LocalTime
import java.util.UUID
import net.badgersmc.ek.application.ProgressionClaim
import net.badgersmc.ek.application.CrownCosmetics
import net.badgersmc.ek.application.CrownMonthlyAward
import net.badgersmc.ek.application.CrownPossession
import net.badgersmc.ek.domain.CrownEventPurpose
import net.badgersmc.ek.infrastructure.bukkit.CrownMonthlyLoader
import org.bukkit.configuration.file.YamlConfiguration
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import org.sqlite.SQLiteDataSource

class CrownMonthlyPersistenceTest {
    @TempDir lateinit var directory: File
    private fun source() = SQLiteDataSource().apply { url = "jdbc:sqlite:${File(directory, "monthly.db")}" }
    private val at = Instant.parse("2027-01-02T22:00:00Z")
    private val slot = CrownOccurrence("crown-monthly:2027-01:1", "crown", at, CrownEventPurpose.MONTHLY_CROWN, "monthly-1")
    private val player = UUID.randomUUID()

    @Test fun `terms can be accepted before and during the match, once, and survive a restart`() {
        val events = SqlCrownEventStore(source()).also { it.init() }; val store = SqlCrownMonthly(source()).also { it.init() }
        assertFalse(store.accept(slot.occurrenceId, "monthly-1", player))
        events.plan(slot)
        assertFalse(store.accept(slot.occurrenceId, "monthly-2", player))
        assertTrue(store.accept(slot.occurrenceId, "monthly-1", player))
        val match = UUID.randomUUID(); assertTrue(events.start(slot.occurrenceId, match))
        val late = UUID.randomUUID()
        assertTrue(store.accept(slot.occurrenceId, "monthly-1", late)); assertTrue(store.accept(slot.occurrenceId, "monthly-1", late))
        assertEquals(setOf(player, late), SqlCrownMonthly(source()).accepted(slot.occurrenceId))
        assertTrue(events.finish(slot.occurrenceId, match, false))
        assertFalse(store.accept(slot.occurrenceId, "monthly-1", UUID.randomUUID()))
        // The older finals keep their own rule: agreement closes when they start.
        assertFalse(events.acceptHelmetSacrifice(slot.occurrenceId, "monthly-1", player))
    }

    @Test fun `an event cut off by a crash is closed at startup, one with a saved result is not`() {
        val events = SqlCrownEventStore(source()).also { it.init() }; val store = SqlCrownMonthly(source()).also { it.init() }
        val played = slot.copy(occurrenceId = "crown-monthly:2027-02:2"); val match = UUID.randomUUID()
        events.plan(slot); events.start(slot.occurrenceId, UUID.randomUUID()); events.plan(played); events.start(played.occurrenceId, match)
        source().connection.use { c -> c.createStatement().use { s ->
            s.execute("CREATE TABLE koth_matches(id TEXT PRIMARY KEY, at INTEGER)"); s.execute("INSERT INTO koth_matches VALUES('$match',1)")
        } }
        assertEquals(1, store.cancelInterrupted()); store.reconcileResults()
        assertEquals(CrownOccurrenceState.CANCELLED, events.read(slot.occurrenceId)?.state)
        assertEquals(CrownOccurrenceState.COMPLETED, events.read(played.occurrenceId)?.state)
        assertEquals(0, store.cancelInterrupted())
    }

    @Test fun `an unclaimed win runs out when the next event starts, not when it is only planned`() {
        val events = SqlCrownEventStore(source()).also { it.init() }; val store = SqlCrownMonthly(source()).also { it.init() }
        val match = UUID.randomUUID(); val operation = UUID.randomUUID()
        events.plan(slot); events.start(slot.occurrenceId, match); events.finish(slot.occurrenceId, match, false)
        source().connection.use { c -> c.createStatement().use { s ->
            s.execute("INSERT INTO koth_crown_monthly_awards VALUES('${slot.occurrenceId}','$match','$player',${at.toEpochMilli()},'$operation',NULL)")
        } }
        val next = slot.copy(occurrenceId = "crown-monthly:2027-02:2", scheduledAt = at.plusSeconds(2_600_000))
        events.plan(next)
        assertTrue(store.overdue().isEmpty())
        events.start(next.occurrenceId, UUID.randomUUID())
        val overdue = store.overdue().single()
        assertEquals(match, overdue.match); assertTrue(store.orphanedRemovals().isEmpty())
        assertTrue(store.close(overdue, "EXPIRED"))
        assertTrue(store.overdue().isEmpty()); assertEquals(setOf(operation), store.orphanedRemovals())
    }

    @Test fun `each notice is claimed once across restarts`() {
        val store = SqlCrownMonthly(source()).also { it.init() }
        assertTrue(store.claimNotice("a", 24)); assertFalse(store.claimNotice("a", 24))
        assertFalse(SqlCrownMonthly(source()).claimNotice("a", 24)); assertTrue(store.claimNotice("a", 1))
    }

    @Test fun `a Crown found at first start is history, every later change is earned exactly once`() {
        val store = SqlCrownMonthly(source()).also { it.init() }; val crown = UUID.randomUUID()
        assertEquals(CrownTenureChange.HISTORY, store.observe(CrownPossession(crown, player, 1), at))
        assertEquals(CrownTenureChange.KNOWN, store.observe(CrownPossession(crown, player, 1), at))
        val next = CrownPossession(crown, UUID.randomUUID(), 2)
        assertEquals(CrownTenureChange.EARNED, store.observe(next, at))
        assertEquals(CrownTenureChange.KNOWN, SqlCrownMonthly(source()).observe(next, at))
        assertEquals(setOf(player, next.holder), store.wearers())
    }

    @Test fun `the first Crown ever is earned once tracking has begun`() {
        val store = SqlCrownMonthly(source()).also { it.init() }
        store.startTracking(at)
        assertEquals(CrownTenureChange.EARNED, store.observe(CrownPossession(UUID.randomUUID(), player, 1), at))
    }

    @Test fun `a winner who wore the Crown is settled even after losing it, an earlier wearer is not`() {
        val store = SqlCrownMonthly(source()).also { it.init() }
        val award = CrownMonthlyAward(slot.occurrenceId, UUID.randomUUID(), player); val crown = UUID.randomUUID()
        source().connection.use { c -> c.createStatement().use { s ->
            s.execute("CREATE TABLE koth_matches(id TEXT PRIMARY KEY, at INTEGER)")
            s.execute("INSERT INTO koth_matches VALUES('${award.match}',${at.toEpochMilli()})")
        } }
        assertFalse(store.hasWorn(award))
        store.observe(CrownPossession(crown, player, 1), at.minusSeconds(600))
        assertTrue(store.hasWorn(award))
        store.observe(CrownPossession(crown, UUID.randomUUID(), 2), at.minusSeconds(60))
        assertFalse(store.hasWorn(award))
        store.observe(CrownPossession(crown, player, 3), at.plusSeconds(5))
        store.observe(CrownPossession(crown, UUID.randomUUID(), 4), at.plusSeconds(8))
        assertTrue(store.hasWorn(award))
    }

    @Test fun `only the Crown's own claims unlock its titles and messages`() {
        CrownCosmetics.TIERS.forEach { tier ->
            fun claim(id: String, value: String = tier.tag, kind: String = "KOTH_TAG") =
                ProgressionClaim(id, player, kind, value, 1, "PENDING", "")
            assertEquals(tier, CrownCosmetics.describes(claim(CrownCosmetics.claimId(player, tier))))
            assertNull(CrownCosmetics.describes(claim(CrownCosmetics.claimId(UUID.randomUUID(), tier))))
            assertNull(CrownCosmetics.describes(claim(CrownCosmetics.claimId(player, tier), "koth_veteran")))
            assertNull(CrownCosmetics.describes(claim(CrownCosmetics.claimId(player, tier), kind = "TAG")))
        }
    }

    @Test fun `shipped settings are off and a mistake turns the event off with a reason`() {
        val shipped = YamlConfiguration.loadConfiguration(File("src/main/resources/config.yml"))
        assertNull(CrownMonthlyLoader.load(shipped) { fail<Unit>(it) })
        shipped.set("crown-monthly.enabled", true)
        val problems = mutableListOf<String>()
        assertNull(CrownMonthlyLoader.load(shipped, problems::add)); assertTrue(problems.single().contains("arena"))
        shipped.set("crown-monthly.arena", "crown")
        val loaded = CrownMonthlyLoader.load(shipped, problems::add)!!
        assertEquals(1, loaded.week); assertEquals(java.time.DayOfWeek.SATURDAY, loaded.day); assertEquals(LocalTime.of(17, 0), loaded.time)
        assertEquals(listOf(72, 24, 1), loaded.noticeHours)
        shipped.set("crown-monthly.week", "last"); assertEquals(0, CrownMonthlyLoader.load(shipped, problems::add)!!.week)
        for ((key, bad) in listOf("crown-monthly.week" to "6", "crown-monthly.day" to "SOMEDAY", "crown-monthly.time" to "5pm", "crown-recovery.enabled" to true)) {
            val copy = YamlConfiguration.loadConfiguration(java.io.StringReader(shipped.saveToString())); copy.set(key, bad)
            problems.clear(); assertNull(CrownMonthlyLoader.load(copy, problems::add), key); assertEquals(1, problems.size)
        }
    }
}
