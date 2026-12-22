package net.badgersmc.ek.infrastructure.bukkit

import io.github.badgersmc.advancements.pilot.ProjectionService
import net.badgersmc.ek.config.EnthusiaKothConfig
import net.badgersmc.ek.infrastructure.persistence.SqlProgressionStore
import net.badgersmc.ek.infrastructure.persistence.SqlStatsRepository
import net.badgersmc.ek.application.ProgressionPolicy
import org.bukkit.Bukkit
import org.bukkit.entity.Player
import org.bukkit.plugin.java.JavaPlugin
import java.util.Collections
import java.util.UUID
import java.util.WeakHashMap

/** Owner-bound, silent reconciliation. No payout, commands, team grants, or join toasts. */
class KothAdvancementProjection(
    private val plugin: JavaPlugin,
    private val settings: ProgressionSettings,
    private val store: SqlProgressionStore,
    private val stats: SqlStatsRepository,
    private val config: () -> EnthusiaKothConfig,
    /** Everyone who has worn the Crown of Sorrow, or null while its advancement is not in this build. */
    private val crownWearers: () -> Set<UUID>? = { null },
) {
    /** Sessions that have been shown the Crown advancement as not earned yet; only those can be shown earning it. */
    private val unearned: MutableSet<Player> = Collections.newSetFromMap(WeakHashMap())

    private var provider: ProjectionService? = null
    private var incompatible: ProjectionService? = null
    private var lastTree: KothRewardTree? = null

    fun tick() {
        val current = runCatching { Bukkit.getServicesManager().load(ProjectionService::class.java) }
            .getOrNull() ?: run { provider = null; return }
        val policy = settings.policy()
        val cfg = config()
        val tree = KothRewardTree(policy, cfg.serverFirstsEnabled, cfg.schedule.weekly?.pioneerMode != null,
            stats.advancementHonors(), !policy.cosmeticTrack && store.hasCosmeticHistory(),
            cfg.fairness.contributorMinimumPercent, crownWearers())
        if (tree.nodes.isEmpty()) {
            if (provider === current) current.removeTree(plugin, "ekoth")
            provider = null
            return
        }
        // Never call registerTree on an older pilot: that would open a second tab.
        // The shared renderer handles equality and a Guilds-only provider reload.
        if (incompatible === current) return
        if (!bindBranch(current, plugin, tree.nodes) {
            incompatible = current
            plugin.logger.warning("KOTH cards need the shared Guild Mastery renderer; no separate tab was created.")
        }) return
        if (provider !== current) unearned.clear()
        provider = current
        lastTree = tree
        for (player in Bukkit.getOnlinePlayers()) {
            if (!current.ready(player)) continue
            if (project(current, tree, policy, player, false) && crownWearers()?.contains(player.uniqueId) == false) unearned.add(player)
        }
    }

    private fun project(current: ProjectionService, tree: KothRewardTree, policy: ProgressionPolicy, player: Player, crowned: Boolean): Boolean {
        val id = player.uniqueId
        // An unavailable read is NOT a reset. Leave the old projection in place and retry.
        val progress = if (policy.enabled) store.progress(id) ?: return false else emptyMap()
        val receipts = if (tree.collection) store.cosmeticReceipts(id) else emptyMap()
        val values = tree.values(id, progress, receipts)
        current.project(plugin, "ekoth", player, if (crowned) values + (KothRewardTree.CROWN to 1000) else values)
        return true
    }

    /**
     * Completes the Crown advancement for a player who has just received the Crown, with its toast and sound.
     * False when this session cannot show it: already earned before, still loading, or no advancement renderer.
     */
    fun crownEarned(player: Player): Boolean {
        val current = provider ?: return false
        val shown = lastTree ?: return false
        if (!unearned.remove(player) || !current.ready(player)) return false
        return runCatching {
            if (!project(current, shown, settings.policy(), player, true)) return@runCatching false
            current.celebrate(plugin, "ekoth", player, KothRewardTree.CROWN, false)
            true
        }.getOrElse { plugin.logger.warning("The Crown advancement could not be shown: ${it.message}"); false }
    }

    fun close() {
        runCatching { provider?.removeTree(plugin, "ekoth") }
        provider = null
        incompatible = null
    }
}

/** Keep builds using the previous compile-only renderer binary-safe and silent. */
internal fun bindBranch(
    service: ProjectionService,
    owner: org.bukkit.plugin.Plugin,
    nodes: List<ProjectionService.Node>,
    incompatible: () -> Unit,
): Boolean = try {
    service.registerKothBranch(owner, nodes)
} catch (_: NoSuchMethodError) {
    incompatible()
    false
}
