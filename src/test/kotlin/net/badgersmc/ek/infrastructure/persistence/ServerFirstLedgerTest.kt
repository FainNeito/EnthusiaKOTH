package net.badgersmc.ek.infrastructure.persistence

import net.badgersmc.ek.domain.ServerFirst
import net.badgersmc.ek.domain.TeamId
import net.badgersmc.ek.domain.TeamMode
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import org.sqlite.SQLiteDataSource
import java.io.File
import java.sql.SQLException
import java.time.Instant
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

class ServerFirstLedgerTest {
    @TempDir lateinit var directory: File
    private val data by lazy { SQLiteDataSource().apply { url = "jdbc:sqlite:" + directory.resolve("history.db") } }
    private fun stats() = SqlStatsRepository(data).apply { init() }
    private fun candidate(mode: TeamMode) = ServerFirst(
        UUID.randomUUID(), TeamId(mode, UUID.randomUUID()), "koth2", Instant.parse("2026-12-12T20:15:00Z"),
        if (mode == TeamMode.GUILD) "Evergreen" else "Vale",
    )

    private fun sql(statement: String) = data.connection.use { it.createStatement().use { s -> s.execute(statement) } }

    @Test fun `independent slots survive restart replay and arena changes`() {
        val original = stats()
        val guild = candidate(TeamMode.GUILD)
        val solo = candidate(TeamMode.SOLO).copy(winner = guild.winner.copy(mode = TeamMode.SOLO))
        assertTrue(original.recordCandidate(guild))
        assertFalse(original.recordCandidate(guild))
        assertFalse(original.recordCandidate(solo.copy(eventId = guild.eventId)))
        assertTrue(original.recordCandidate(solo))
        val restarted = stats()
        assertEquals(guild, restarted.serverFirst(TeamMode.GUILD))
        assertEquals(solo, restarted.serverFirst(TeamMode.SOLO))
        assertFalse(restarted.recordCandidate(guild))
        val next = candidate(TeamMode.GUILD).copy(arenaId = "other", wonAt = Instant.EPOCH)
        assertFalse(restarted.recordCandidate(next))
        assertEquals(1, restarted.totalWins(guild.winner.storageKey()))
        assertEquals(1, restarted.totalWins(solo.winner.storageKey()))
        assertEquals(1, restarted.totalWins(next.winner.storageKey()))
        assertEquals(guild, stats().serverFirst(TeamMode.GUILD))
    }

    @Test fun `two writers with identical completion times create one announceable guild win`() {
        val connections = listOf(stats(), stats())
        val candidates = listOf(candidate(TeamMode.GUILD), candidate(TeamMode.GUILD))
        val go = CountDownLatch(1)
        val pool = Executors.newFixedThreadPool(2)
        try {
            val tasks = connections.mapIndexed { index, repo ->
                pool.submit<Boolean> { go.await(); repo.recordCandidate(candidates[index]) }
            }
            go.countDown()
            val receipts = tasks.map { it.get(10, TimeUnit.SECONDS) }
            val after = stats()
            assertEquals(1, receipts.count { it })
            assertEquals(candidates[receipts.indexOf(true)], after.serverFirst(TeamMode.GUILD))
            assertEquals(2, after.allWins().values.sum())
        } finally { pool.shutdownNow() }
    }

    @Test fun `pre-feature history blocks only its mode and is never backfilled`() {
        val repo = stats()
        val old = candidate(TeamMode.SOLO)
        repo.recordWin(old.eventId, old.winner.storageKey(), old.arenaId, old.wonAt)
        val next = stats()
        assertNull(next.serverFirst(TeamMode.SOLO))
        assertFalse(next.recordCandidate(old))
        assertFalse(next.recordCandidate(candidate(TeamMode.SOLO)))
        assertNull(stats().serverFirst(TeamMode.SOLO))
        assertTrue(next.recordCandidate(candidate(TeamMode.GUILD)))
    }

    @Test fun `an undated legacy guild total blocks future firsts in that mode`() {
        val repo = stats()
        sql("INSERT INTO koth_totals VALUES('guild:legacy', 1)")
        assertFalse(repo.recordCandidate(candidate(TeamMode.GUILD)))
        assertTrue(repo.recordCandidate(candidate(TeamMode.SOLO)))
        assertNull(stats().serverFirst(TeamMode.GUILD))
    }

    @Test fun `ambiguous legacy import suppresses recognition without losing the ordinary win`() {
        val file = directory.resolve("stats.yml").apply { writeText("guilds:\n  bad-id:\n    all: 7\n") }
        val repo = SqlStatsRepository(data, legacyStatsFile = file).apply { init() }
        val guild = candidate(TeamMode.GUILD)
        assertFalse(repo.recordCandidate(guild))
        assertEquals(1, repo.totalWins(guild.winner.storageKey()))
        assertFalse(SqlStatsRepository(data, legacyStatsFile = file).apply { init() }.recordCandidate(candidate(TeamMode.SOLO)))
    }

    @Test fun `counter rollback also reverts recognition and replay cannot duplicate`() {
        val repo = stats()
        val guild = candidate(TeamMode.GUILD)
        sql("CREATE TRIGGER fail_total BEFORE INSERT ON koth_totals BEGIN SELECT RAISE(ABORT, 'fixture'); END")
        assertThrows(SQLException::class.java) { repo.recordCandidate(guild) }
        assertNull(repo.serverFirst(TeamMode.GUILD))
        assertNull(stats().serverFirst(TeamMode.GUILD))
        sql("DROP TRIGGER fail_total")
        assertTrue(repo.recordCandidate(guild))
        assertFalse(stats().recordCandidate(guild))
        assertEquals(1, stats().totalWins(guild.winner.storageKey()))
    }
}
