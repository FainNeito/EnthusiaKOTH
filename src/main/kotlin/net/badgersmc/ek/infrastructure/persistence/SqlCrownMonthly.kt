package net.badgersmc.ek.infrastructure.persistence

import java.sql.Connection
import java.time.Instant
import java.util.UUID
import javax.sql.DataSource
import net.badgersmc.ek.application.CosmeticTrack
import net.badgersmc.ek.application.CrownCosmetics
import net.badgersmc.ek.application.CrownMonthlyAward
import net.badgersmc.ek.application.CrownPossession

enum class CrownTenureChange { KNOWN, EARNED, HISTORY }

/** Durable side of the monthly Crown KOTH: acceptance, notices, unsettled wins and everyone who has worn the Crown. */
class SqlCrownMonthly(private val source: DataSource) {
    fun init() = source.connection.use { c -> c.createStatement().use { s ->
        s.execute("CREATE TABLE IF NOT EXISTS koth_crown_monthly_notices (occurrence TEXT NOT NULL, hours INTEGER NOT NULL, PRIMARY KEY(occurrence,hours))")
        s.execute("""CREATE TABLE IF NOT EXISTS koth_crown_monthly_awards (
            occurrence TEXT PRIMARY KEY, match_id TEXT NOT NULL UNIQUE, winner TEXT NOT NULL,
            scheduled_at INTEGER NOT NULL, operation TEXT, result TEXT)""")
        s.execute("""CREATE TABLE IF NOT EXISTS koth_crown_tenures (
            instance TEXT NOT NULL, generation INTEGER NOT NULL, holder TEXT NOT NULL, observed_at INTEGER NOT NULL,
            PRIMARY KEY(instance,generation))""")
        // One row once tracking has begun; until then an existing Crown is history, not a new award.
        s.execute("CREATE TABLE IF NOT EXISTS koth_crown_tenure_start (singleton INTEGER PRIMARY KEY CHECK(singleton=1), at INTEGER NOT NULL)")
    } }

    fun accept(occurrence: String, revision: String, player: UUID): Boolean = source.connection.use { c ->
        c.prepareStatement("""INSERT INTO koth_crown_final_consent(occurrence_id,player,policy_revision)
            SELECT occurrence_id,?,policy_revision FROM koth_crown_occurrences
            WHERE occurrence_id=? AND policy_revision=? AND state IN ('PLANNED','STARTED') AND purpose='MONTHLY_CROWN'
            ON CONFLICT(occurrence_id,player,policy_revision) DO UPDATE SET policy_revision=excluded.policy_revision""").use { s ->
            s.setString(1, player.toString()); s.setString(2, occurrence); s.setString(3, revision); s.executeUpdate() == 1
        }
    }

    fun accepted(occurrence: String): Set<UUID> = source.connection.use { c ->
        c.prepareStatement("""SELECT f.player FROM koth_crown_final_consent f JOIN koth_crown_occurrences o
            ON o.occurrence_id=f.occurrence_id AND o.policy_revision=f.policy_revision WHERE o.occurrence_id=?""").use { s ->
            s.setString(1, occurrence)
            s.executeQuery().use { r -> buildSet { while (r.next()) add(UUID.fromString(r.getString(1))) } }
        }
    }

    /** True exactly once per occurrence and hour mark, across restarts. */
    fun claimNotice(occurrence: String, hours: Int): Boolean = source.connection.use { c ->
        c.prepareStatement("INSERT OR IGNORE INTO koth_crown_monthly_notices VALUES(?,?)").use { s ->
            s.setString(1, occurrence); s.setInt(2, hours); s.executeUpdate() == 1
        }
    }

    /** A crash between the saved result and its callback leaves STARTED; the result is the proof that it finished. */
    fun reconcileResults() = source.connection.use { c -> c.createStatement().use { s ->
        s.executeUpdate("""UPDATE koth_crown_occurrences SET state='COMPLETED' WHERE state='STARTED' AND purpose='MONTHLY_CROWN'
            AND match_id IN (SELECT id FROM koth_matches)""")
    } }

    /** At startup nothing is being played, so a started event without a saved result was cut off and has no winner. */
    fun cancelInterrupted(): Int = source.connection.use { c -> c.createStatement().use { s ->
        s.executeUpdate("""UPDATE koth_crown_occurrences SET state='CANCELLED' WHERE state='STARTED' AND purpose='MONTHLY_CROWN'
            AND NOT EXISTS (SELECT 1 FROM koth_matches m WHERE m.id=koth_crown_occurrences.match_id)""")
    } }

    /**
     * Turns newly verified wins into open awards. The protected match is rechecked in full by [SqlCrownFinalObservation];
     * a match still held for staff review simply is not returned yet.
     */
    fun collectWins() = source.connection.use { c ->
        c.autoCommit = false
        try {
            // Take the write lock first: SQLite refuses at once, without waiting, when a read turns into a write mid-transaction.
            c.createStatement().use { it.executeUpdate("DELETE FROM koth_crown_monthly_awards WHERE 1=0") }
            val waiting = c.prepareStatement("""SELECT o.occurrence_id,o.policy_revision,o.scheduled_at FROM koth_crown_occurrences o
                WHERE o.purpose='MONTHLY_CROWN' AND o.state='COMPLETED'
                AND NOT EXISTS (SELECT 1 FROM koth_crown_monthly_awards a WHERE a.occurrence=o.occurrence_id)
                ORDER BY o.scheduled_at DESC LIMIT 24""").use { s ->
                s.executeQuery().use { r -> buildList { while (r.next()) add(Triple(r.getString(1), r.getString(2), Instant.parse(r.getString(3)))) } }
            }
            for ((id, revision, at) in waiting) {
                val seen = SqlCrownFinalObservation(source).read(c, id, revision) ?: continue
                c.prepareStatement("""INSERT INTO koth_crown_monthly_awards(occurrence,match_id,winner,scheduled_at)
                    SELECT ?,?,?,? WHERE EXISTS (SELECT 1 FROM koth_crown_final_consent WHERE occurrence_id=? AND policy_revision=? AND player=?)""").use { s ->
                    s.setString(1, id); s.setString(2, seen.eventId.toString()); s.setString(3, seen.winnerId.toString())
                    s.setLong(4, at.toEpochMilli()); s.setString(5, id); s.setString(6, revision); s.setString(7, seen.winnerId.toString())
                    if (s.executeUpdate() == 1) claimCosmetics(c, seen.winnerId)
                }
            }
            c.commit()
        } catch (failure: Exception) {
            runCatching { c.rollback() }
            throw failure
        }
    }

    /** Saved with the win itself, so a restart cannot lose it. It waits in /koth claims even if the Crown is never collected. */
    private fun claimCosmetics(c: Connection, winner: UUID) {
        val wins = c.prepareStatement("SELECT COUNT(*) FROM koth_crown_monthly_awards WHERE winner=?").use { s ->
            s.setString(1, winner.toString()); s.executeQuery().use { r -> r.next(); r.getInt(1) }
        }
        c.prepareStatement("INSERT OR IGNORE INTO koth_claims VALUES(?,?,?,?,1,'PENDING','')").use { s ->
            for (tier in CrownCosmetics.TIERS.filter { it.wins <= wins }) {
                s.setString(1, CrownCosmetics.claimId(winner, tier)); s.setString(2, winner.toString())
                s.setString(3, CosmeticTrack.CLAIM_KIND); s.setString(4, tier.tag)
                s.executeUpdate()
            }
        }
    }

    /** Completed Crown matches that still have no verified winner, with why, for staff. */
    fun unresolved(): List<Pair<String, String>> = source.connection.use { c -> c.createStatement().use { s ->
        s.executeQuery("""SELECT o.occurrence_id, CASE WHEN o.state='CANCELLED' THEN 'cancelled without a result' WHEN m.winner IS NULL THEN 'no winner' ELSE COALESCE(d.status,'no decision') END
            FROM koth_crown_occurrences o LEFT JOIN koth_matches m ON m.id=o.match_id LEFT JOIN koth_match_decisions d ON d.event=o.match_id
            WHERE o.purpose='MONTHLY_CROWN' AND o.state IN ('COMPLETED','CANCELLED')
            AND NOT EXISTS (SELECT 1 FROM koth_crown_monthly_awards a WHERE a.occurrence=o.occurrence_id)
            ORDER BY o.scheduled_at DESC LIMIT 3""").use { r -> buildList { while (r.next()) add(r.getString(1) to r.getString(2)) } }
    } }

    /** Oldest first. */
    fun open(): List<CrownMonthlyAward> = source.connection.use { c -> c.createStatement().use { s ->
        s.executeQuery("SELECT occurrence,match_id,winner,operation FROM koth_crown_monthly_awards WHERE result IS NULL ORDER BY scheduled_at,occurrence").use { r ->
            buildList { while (r.next()) add(CrownMonthlyAward(r.getString(1), UUID.fromString(r.getString(2)), UUID.fromString(r.getString(3)),
                r.getString(4)?.let(UUID::fromString))) }
        }
    } }

    /**
     * Unclaimed wins whose time is up: the next monthly event has started. Its winner, whoever that is, comes first now.
     * An event that was started and then cancelled still ended the wait.
     */
    fun overdue(): List<CrownMonthlyAward> = source.connection.use { c -> c.createStatement().use { s ->
        s.executeQuery("""SELECT a.occurrence,a.match_id,a.winner,a.operation FROM koth_crown_monthly_awards a
            JOIN koth_crown_occurrences o ON o.occurrence_id=a.occurrence
            WHERE a.result IS NULL AND EXISTS (SELECT 1 FROM koth_crown_occurrences n WHERE n.purpose='MONTHLY_CROWN'
            AND n.state IN ('STARTED','COMPLETED','CANCELLED') AND n.match_id IS NOT NULL AND n.scheduled_at>o.scheduled_at) ORDER BY a.scheduled_at""").use { r ->
            buildList { while (r.next()) add(CrownMonthlyAward(r.getString(1), UUID.fromString(r.getString(2)), UUID.fromString(r.getString(3)),
                r.getString(4)?.let(UUID::fromString))) }
        }
    } }

    fun orphanedRemovals(): Set<UUID> = source.connection.use { c -> c.createStatement().use { s ->
        s.executeQuery("SELECT operation FROM koth_crown_monthly_awards WHERE result='EXPIRED' AND operation IS NOT NULL").use { r ->
            buildSet { while (r.next()) add(UUID.fromString(r.getString(1))) }
        }
    } }

    /** The winner was the wearer when the match ended, or became it afterwards, even if they have lost the Crown since. */
    fun hasWorn(award: CrownMonthlyAward): Boolean = source.connection.use { c ->
        c.prepareStatement("""SELECT 1 FROM koth_matches m JOIN koth_crown_tenures t ON t.holder=? WHERE m.id=?
            AND (t.observed_at>=m.at OR t.observed_at=(SELECT MAX(p.observed_at) FROM koth_crown_tenures p WHERE p.observed_at<m.at))""").use { s ->
            s.setString(1, award.winner.toString()); s.setString(2, award.match.toString()); s.executeQuery().use { it.next() }
        }
    }

    /** Saved before LoreItems is asked, so a restart recognises its own removal. */
    fun begin(award: CrownMonthlyAward, operation: UUID): Boolean = update(
        "UPDATE koth_crown_monthly_awards SET operation=? WHERE occurrence=? AND result IS NULL", operation.toString(), award.occurrence)

    fun close(award: CrownMonthlyAward, result: String): Boolean = update(
        "UPDATE koth_crown_monthly_awards SET result=? WHERE occurrence=? AND result IS NULL", result, award.occurrence)

    private fun update(sql: String, value: String, occurrence: String) = source.connection.use { c ->
        c.prepareStatement(sql).use { s -> s.setString(1, value); s.setString(2, occurrence); s.executeUpdate() == 1 }
    }

    /** Called once LoreItems has reliably said that no Crown exists. */
    fun startTracking(at: Instant) = source.connection.use { c ->
        c.prepareStatement("INSERT OR IGNORE INTO koth_crown_tenure_start VALUES(1,?)").use { s -> s.setLong(1, at.toEpochMilli()); s.executeUpdate() }
    }

    /** EARNED is returned once per holder change, however many times or restarts later it is observed. */
    fun observe(possession: CrownPossession, at: Instant): CrownTenureChange = source.connection.use { c ->
        c.autoCommit = false
        try {
            val added = c.prepareStatement("INSERT OR IGNORE INTO koth_crown_tenures VALUES(?,?,?,?)").use { s ->
                s.setString(1, possession.instance.toString()); s.setLong(2, possession.generation)
                s.setString(3, possession.holder.toString()); s.setLong(4, at.toEpochMilli()); s.executeUpdate() == 1
            }
            val tracking = c.prepareStatement("INSERT OR IGNORE INTO koth_crown_tenure_start VALUES(1,?)").use { s ->
                s.setLong(1, at.toEpochMilli()); s.executeUpdate() == 0
            }
            c.commit()
            if (!added) CrownTenureChange.KNOWN else if (tracking) CrownTenureChange.EARNED else CrownTenureChange.HISTORY
        } catch (failure: Exception) {
            runCatching { c.rollback() }
            throw failure
        }
    }

    fun wearers(): Set<UUID> = source.connection.use { c -> c.createStatement().use { s ->
        s.executeQuery("SELECT DISTINCT holder FROM koth_crown_tenures").use { r -> buildSet { while (r.next()) add(UUID.fromString(r.getString(1))) } }
    } }
}
