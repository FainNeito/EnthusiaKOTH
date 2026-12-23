package net.badgersmc.ek.infrastructure.bukkit

import java.time.Duration
import java.time.Instant
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID
import java.util.concurrent.CompletionStage
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.logging.Level
import javax.sql.DataSource
import net.badgersmc.ek.application.*
import net.badgersmc.ek.config.EnthusiaKothConfig
import net.badgersmc.ek.domain.CrownEventPurpose
import net.badgersmc.ek.domain.KothArena
import net.badgersmc.ek.domain.KothEvent
import net.badgersmc.ek.domain.TeamMode
import net.badgersmc.ek.infrastructure.persistence.*
import net.enthusia.loreitems.api.v1.CrownFirstAwardV1
import net.enthusia.loreitems.api.v1.CrownReclamationV1
import net.enthusia.loreitems.api.v1.CrownRecoveryEventsV1
import org.bukkit.Bukkit
import org.bukkit.entity.Player
import org.bukkit.plugin.java.JavaPlugin

/** Where the monthly event's messages go; the wiring renders arena names and the clickable accept command. */
internal interface CrownMonthlyMessages {
    fun tell(player: Player, key: String, vararg values: Pair<String, String>)
    fun broadcast(key: String, vararg values: Pair<String, String>)
}

/**
 * Runs the monthly Crown KOTH: announces it, collects each player's agreement, and hands its verified winner the Crown.
 * Database work for settlement is on one worker thread; every LoreItems and Bukkit call is on the main thread.
 */
internal class CrownMonthlyRuntime(
    private val plugin: JavaPlugin,
    source: DataSource,
    private val events: SqlCrownEventStore,
    private val cfg: () -> EnthusiaKothConfig,
    private val policy: () -> ProgressionPolicy,
    private val arenas: () -> Map<String, KothArena>,
    private val liveEvents: () -> List<KothEvent>,
    private val inArena: (KothArena, org.bukkit.Location) -> Boolean,
    private val messages: CrownMonthlyMessages,
    private val now: () -> Instant,
) : AutoCloseable, CrownMonthlyCommands {
    private val store = SqlCrownMonthly(source).also {
        it.init()
        if (it.cancelInterrupted() > 0) plugin.logger.warning("The last monthly Crown KOTH was cut off by a server stop. It has no winner and the Crown stays where it is; set a new crown-monthly day and time to play it again")
    }
    private val worker = Executors.newSingleThreadExecutor { Thread(it, "koth-crown-monthly").apply { isDaemon = true } }
    private val settling = AtomicBoolean()
    private val watching = AtomicBoolean()
    @Volatile private var closed = false
    private val accepted = mutableMapOf<String, MutableSet<UUID>>()
    private val prompted = mutableMapOf<UUID, Instant>()
    @Volatile private var lastSeen: CrownPossession? = null
    /** The Crown was taken off its last wearer and nobody has it yet. */
    @Volatile private var setAside = false
    /** Whoever wears the Crown now, online or not. Null while nobody does. */
    val wearer: UUID? get() = if (setAside) null else lastSeen?.holder
    private var emptyReads = 0
    private var custodyText = "not read yet"
    private var waiting: String? = null
    private var ticks = 0
    @Volatile var wearers: Set<UUID> = store.wearers(); private set
    /** Set once the ceremony exists; called on the main thread for each newly confirmed wearer who is online. */
    var crowned: (Player) -> Unit = {}
    /** The same for whoever has just lost it, if they are online. */
    var bereft: (Player) -> Unit = {}
    private val task = plugin.server.scheduler.runTaskTimer(plugin, Runnable { tick() }, 60L, 20L)

    private fun report(error: Throwable) = plugin.logger.log(Level.WARNING, "The monthly Crown needs review", error).let { }
    private fun main(action: () -> Unit) {
        if (!closed && plugin.isEnabled) plugin.server.scheduler.runTask(plugin, Runnable { if (!closed) runCatching(action).onFailure(::report) })
    }
    private fun work(done: () -> Unit = {}, action: () -> Unit) {
        try {
            worker.execute { try { if (!closed) action() } catch (error: Exception) { report(error) } finally { done() } }
        } catch (rejected: Exception) { done(); if (!closed) report(rejected) }
    }

    private fun tick() {
        runCatching { ticks++; notices(); prompts() }.onFailure(::report)
        // Other plugins register their services a moment after startup, so a check at enable time would cry wolf.
        if (ticks == 15) runCatching { issues().forEach { plugin.logger.warning("Monthly Crown KOTH: $it") } }.onFailure(::report)
        watchCustody()
        if (ticks % 5 == 0) settle()
    }

    // ---- Announcements and acceptance ----

    /** The event players can agree to now: the one being played, otherwise the next one once it has been announced. */
    private fun current(): ScheduledOccurrence? {
        liveEvents().firstOrNull { CrownMonthly.owns(it.occurrenceId) }?.let { live ->
            return events.read(live.occurrenceId!!)?.let { ScheduledOccurrence(it.occurrenceId, it.arenaId, it.scheduledAt) }
        }
        val at = now(); val config = cfg()
        // Between its start time and the arena going live the slot is already past, so look back over the start window.
        val slot = CrownMonthly.next(config, at.minus(CrownMonthly.START_WINDOW)) ?: return null
        val state = events.read(slot.id)?.state
        if (slot.instant <= at && state != null && state != CrownOccurrenceState.PLANNED) return null
        val lead = config.crownMonthly?.noticeHours?.maxOrNull()?.coerceAtLeast(1) ?: 1
        return slot.takeIf { at >= it.instant.minus(Duration.ofHours(lead.toLong())) }
    }

    private fun plan(slot: ScheduledOccurrence): Boolean {
        val revision = cfg().crownMonthly?.revision ?: return false
        val planned = CrownOccurrence(slot.id, slot.arenaId, slot.instant, CrownEventPurpose.MONTHLY_CROWN, revision)
        return events.plan(planned) != CrownOccurrenceWrite.CONFLICT
    }

    private fun notices() {
        val config = cfg(); val monthly = config.crownMonthly ?: return
        val at = now()
        val slot = CrownMonthly.next(config, at) ?: return
        val left = Duration.between(at, slot.instant)
        // Only the nearest mark is announced, so a restart never replays the earlier ones.
        val hours = monthly.noticeHours.filter { left <= Duration.ofHours(it.toLong()) }.minOrNull() ?: return
        if (!plan(slot) || !store.claimNotice(slot.id, hours)) return
        val start = slot.instant.atZone(config.schedule.zone).format(DateTimeFormatter.ofPattern("EEEE 'at' h:mm a z", Locale.ENGLISH))
        val holder = lastSeen?.holder
        val owed = store.open().lastOrNull()
        if (owed != null && setAside) {
            messages.broadcast("crown.monthly-notice-owed", "arena" to slot.arenaId, "when" to start, "holder" to name(owed.winner))
            return
        }
        messages.broadcast(if (holder == null || setAside) "crown.monthly-notice-unclaimed" else "crown.monthly-notice-held",
            "arena" to slot.arenaId, "when" to start, "holder" to name(holder))
    }

    private fun prompts() {
        val slot = current() ?: return
        val arena = arenas()[slot.arenaId] ?: return
        val at = now(); val agreed = acceptedFor(slot.id)
        prompted.values.removeIf { Duration.between(it, at) > Duration.ofMinutes(10) }
        for (player in plugin.server.onlinePlayers) {
            if (player.uniqueId in agreed || player.world.name != arena.zone.worldName || !inArena(arena, player.location)) continue
            // Standing on the point without scoring is confusing, so say why more often there.
            val quiet = if (arena.zone.contains(player.location)) 10L else 45L
            if (prompted[player.uniqueId]?.let { Duration.between(it, at).seconds < quiet } == true) continue
            if (!plan(slot)) return
            prompted[player.uniqueId] = at
            messages.tell(player, "crown.monthly-prompt", "command" to ACCEPT)
        }
    }

    private fun acceptedFor(id: String): MutableSet<UUID> = accepted.getOrPut(id) {
        accepted.clear()
        store.accepted(id).toMutableSet()
    }

    override fun accept(player: Player) {
        val slot = current()
        val occurrence = slot?.takeIf { plan(it) || events.read(it.id) != null }?.let { events.read(it.id) }
        if (occurrence == null || !store.accept(occurrence.occurrenceId, occurrence.policyRevision, player.uniqueId)) {
            messages.tell(player, "crown.monthly-closed")
            return
        }
        acceptedFor(occurrence.occurrenceId).add(player.uniqueId)
        messages.tell(player, "crown.monthly-accepted", "arena" to occurrence.arenaId)
    }

    /** Every other KOTH is unaffected. */
    fun mayScore(event: KothEvent, player: Player): Boolean =
        !CrownMonthly.owns(event.occurrenceId) || player.uniqueId in acceptedFor(event.occurrenceId!!)

    // ---- Match lifecycle ----

    /** Records the slot before its match can start, even if no announcement ever ran. */
    fun prepare(queued: QueuedEvent): Boolean {
        if (!CrownMonthly.owns(queued.occurrenceId)) return true
        if (cfg().crownMonthly == null || queued.teamMode != TeamMode.SOLO) return false
        return plan(ScheduledOccurrence(queued.occurrenceId!!, queued.arenaId, queued.scheduledAt)) ||
            events.read(queued.occurrenceId)?.purpose == CrownEventPurpose.MONTHLY_CROWN
    }

    fun complete(match: UUID) = settle()

    // ---- Custody ----

    private inline fun <reified T : Any> service(): T? = try { plugin.server.servicesManager.load(T::class.java) } catch (_: NoClassDefFoundError) { null }

    private fun custody(then: (CrownCustody?) -> Unit, failed: (Throwable?) -> Unit) {
        val provider = service<CrownRecoveryEventsV1>() ?: return failed(null)
        provider.current().whenComplete { status, error ->
            if (error != null) failed(error) else then(status?.orElse(null)?.let {
                CrownCustody(CrownPossession(it.instance(), it.holder(), it.generation()), it.recoveryOperation(), it.held(),
                    it.transferPending(), it.deliveryEnabled())
            })
        }
    }

    /** Notices every way the Crown changes hands, including a holder being killed. */
    private fun watchCustody() {
        if (!watching.compareAndSet(false, true)) return
        try {
            custody({ custody -> work({ watching.set(false) }) {
                custodyText = custody?.let { describe(it) } ?: "no equipped Crown"
                val loser = custody?.let { crownLoser(lastSeen, setAside, it) }
                setAside = custody?.held == true
                if (loser != null) main { plugin.server.getPlayer(loser)?.let(bereft) }
                if (custody == null) {
                    lastSeen = null
                    // One empty answer may be a provider that is still starting.
                    if (emptyReads < EMPTY_READS && ++emptyReads == EMPTY_READS) store.startTracking(now())
                    return@work
                }
                emptyReads = 0
                if (custody.possession == lastSeen) return@work
                val change = store.observe(custody.possession, now())
                lastSeen = custody.possession
                if (change == CrownTenureChange.KNOWN) return@work
                if (change == CrownTenureChange.HISTORY) wearers = store.wearers()
                else main {
                    val player = plugin.server.getPlayer(custody.possession.holder)
                    // The ceremony compares against the wearers known before this award.
                    if (player != null) crowned(player)
                    wearers = wearers + custody.possession.holder
                }
            } }, { error ->
                watching.set(false); custodyText = "LoreItems is not answering"
                if (error != null) report(error)
            })
        } catch (error: Exception) { watching.set(false); report(error) }
    }

    private fun describe(custody: CrownCustody) = name(custody.possession.holder) + when {
        custody.reclaim != null -> if (custody.held) " (removed, waiting for its next holder)" else " (being removed)"
        custody.movingToKiller -> " (moving to the player who killed them)"
        else -> ""
    }

    private fun settle() {
        if (!settling.compareAndSet(false, true)) return
        val finish = { settling.set(false) }
        work(finish) {
            store.reconcileResults()
            store.collectWins()
            if (store.open().isEmpty()) { waiting = null; return@work }
            main { custody({ custody -> work { step(custody) } }, { error -> waiting = "LoreItems is not answering"; error?.let(::report) }) }
        }
    }

    /**
     * The next event has started, so an older win nobody came back for is over. What was set aside stays in escrow for
     * the next winner. When LoreItems says a handover has begun, that one is finished instead and later wins wait for it.
     */
    private fun expire(award: CrownMonthlyAward, custody: CrownCustody?) {
        val done = {
            if (store.close(award, "EXPIRED")) {
                plugin.logger.warning("Monthly Crown win ${award.match} expired unclaimed")
                main { messages.broadcast("crown.monthly-expired", "player" to name(award.winner)) }
            }
        }
        val operation = award.operation ?: return done()
        main {
            val answer = if (operation == award.match) service<CrownFirstAwardV1>()?.neverStarted(award.match, award.winner)
                else service<CrownRecoveryEventsV1>()?.withdraw(operation, award.match, award.winner)
            if (answer == null) { waiting = "LoreItems is not answering"; return@main }
            answer.whenComplete { free, error ->
                if (error != null) report(error) else work { if (free == true) done() else settle(award, custody) }
            }
        }
    }

    private fun step(custody: CrownCustody?) {
        val overdue = store.overdue().firstOrNull()
        if (overdue != null && !store.hasWorn(overdue)) { expire(overdue, custody); return }
        val open = store.open()
        val award = CrownMonthlySettlement.current(open, custody) ?: return
        open.filter { it.scheduledBefore(award, open) }.forEach {
            if (store.close(it, "SUPERSEDED")) plugin.logger.warning("Monthly Crown win ${it.match} was never delivered and is replaced by the later win ${award.match}")
        }
        settle(award, custody)
    }

    private fun settle(award: CrownMonthlyAward, custody: CrownCustody?) {
        // A winner killed moments after receiving the Crown was still given it; it now belongs to the killer.
        // A Crown set aside for an expired win was taken off its last wearer, so having worn it before counts for nothing.
        val orphaned = store.orphanedRemovals()
        val step = if (custody?.reclaim !in orphaned && store.hasWorn(award)) CrownMonthlyStep.Finished
            else CrownMonthlySettlement.next(award, custody, orphaned)
        if (step !is CrownMonthlyStep.Finished && plugin.server.getOfflinePlayer(award.winner).isOnline.not() && store.claimNotice(award.occurrence, CLAIM_NOTICE))
            main { messages.broadcast("crown.monthly-unclaimed", "player" to name(award.winner)) }
        if (step is CrownMonthlyStep.Wait) {
            if (waiting != step.reason) plugin.logger.warning("Monthly Crown win ${award.match} is waiting: ${step.reason}")
            waiting = step.reason
            return
        }
        waiting = null
        when (step) {
            is CrownMonthlyStep.Finished -> {
                // Nothing was ever asked of LoreItems for this win, so the winner was already wearing it.
                val kept = award.operation == null
                if (store.close(award, if (kept) "KEPT" else "GIVEN")) main {
                    messages.broadcast(if (kept) "crown.monthly-kept" else "crown.monthly-won", "player" to name(award.winner))
                }
            }
            is CrownMonthlyStep.AwardFirst -> main {
                // Nothing is started for a winner who is away, so their win can still expire cleanly.
                if (plugin.server.getPlayer(award.winner)?.isDead != false) return@main
                work { if (award.operation == award.match || store.begin(award, award.match)) main { awardFirst(award) } }
            }
            is CrownMonthlyStep.Take -> if (award.operation == step.operation || store.begin(award, step.operation)) main {
                service<CrownReclamationV1>()?.reserve(step.operation, step.from.instance, step.from.holder, step.from.generation)
                    ?.log("Crown removal ${step.operation}") { it != CrownReclamationV1.Result.UNAVAILABLE }
            }
            is CrownMonthlyStep.Give -> if (award.operation == step.operation || store.begin(award, step.operation)) main {
                service<CrownRecoveryEventsV1>()?.deliver(step.operation, step.from.instance, step.from.holder, step.from.generation, award.match, award.winner)
                    ?.log("Crown delivery ${step.operation}") { it != CrownRecoveryEventsV1.Result.CONFLICT }
            }
            is CrownMonthlyStep.Wait -> Unit
        }
    }

    private fun awardFirst(award: CrownMonthlyAward) {
        val winner = plugin.server.getPlayer(award.winner)?.takeIf { !it.isDead } ?: return
        val provider = service<CrownFirstAwardV1>()
        if (provider == null) { waiting = "LoreItems crown-first-award-enabled is off"; return }
        provider.stageVerifiedWinner(award.match, winner.uniqueId).log("First Crown award ${award.match}") { it == true }
    }

    private fun CrownMonthlyAward.scheduledBefore(other: CrownMonthlyAward, open: List<CrownMonthlyAward>) = open.indexOf(this) < open.indexOf(other)
    private fun <T> CompletionStage<T>.log(what: String, fine: (T) -> Boolean) = whenComplete { result, error ->
        if (error != null) report(error) else if (!fine(result)) plugin.logger.warning("$what was not accepted yet; it is retried")
    }

    // ---- Staff ----

    /** Settings that would let the event run but never deliver the Crown. */
    fun issues(): List<String> = buildList {
        val config = cfg(); val monthly = config.crownMonthly ?: return listOf("crown-monthly is off or its settings are invalid")
        val rules = policy()
        if (!config.schedule.enabled) add("schedule.enabled is off")
        if (monthly.arena !in arenas()) add("arena '${monthly.arena}' is missing, disabled or its world is not loaded")
        if (!config.rewardProtection.enabled) add("reward-protection.enabled is off")
        if (!rules.enabled) add("progression is off")
        if (monthly.arena !in rules.integrity.acceptedArenas) add("arena '${monthly.arena}' is not in the progression integrity accepted arenas")
        if (!rules.integrity.requireContest || !rules.integrity.requireReadiness || !rules.integrity.holdSuspicious)
            add("progression integrity must require contests and readiness, and hold suspicious matches")
        if (service<CrownFirstAwardV1>() == null) add("LoreItems crown-first-award-enabled is off")
        if (service<CrownReclamationV1>() == null || service<CrownRecoveryEventsV1>() == null) add("LoreItems Crown services are missing")
    }

    override fun status(send: (String) -> Unit) {
        val config = cfg()
        val slot = current() ?: CrownMonthly.next(config, now())
        send("Next: " + (slot?.let { "${it.instant.atZone(config.schedule.zone).format(DateTimeFormatter.ofPattern("EEE, MMM d yyyy 'at' h:mm a z", Locale.ENGLISH))} in ${it.arenaId}" } ?: "not scheduled"))
        if (slot != null) send("Accepted: ${acceptedFor(slot.id).size}")
        send("Crown: $custodyText")
        val until = slot?.let { ", theirs until the next one starts" }.orEmpty()
        store.open().forEach { send("Owed to ${name(it.winner)} for match ${it.match}$until" + (waiting?.let { why -> ": waiting, $why" } ?: ": in progress")) }
        store.unresolved().forEach { (id, why) -> send("No award for $id: $why") }
        issues().forEach { send("Problem: $it") }
    }

    private fun name(player: UUID?): String = player?.let { Bukkit.getOfflinePlayer(it).name ?: it.toString() } ?: ""

    override fun close() { closed = true; task.cancel(); worker.shutdown() }

    companion object {
        const val ACCEPT = "/ekoth crown accept"
        private const val EMPTY_READS = 5
        /** Stored beside the hour marks: the one message saying an absent winner must come back. */
        private const val CLAIM_NOTICE = 0
    }
}
