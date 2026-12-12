package net.badgersmc.ek.infrastructure.bukkit

import io.github.badgersmc.advancements.pilot.ProjectionService
import net.badgersmc.ek.config.EnthusiaKothConfig
import net.badgersmc.ek.infrastructure.persistence.SqlProgressionStore
import net.badgersmc.ek.infrastructure.persistence.SqlStatsRepository
import org.bukkit.Bukkit
import org.bukkit.Material
import org.bukkit.inventory.ItemStack
import org.bukkit.plugin.java.JavaPlugin

/** Owner-bound, silent reconciliation. No payout, commands, team grants, or join toasts. */
class KothAdvancementProjection(
    private val plugin: JavaPlugin,
    private val settings: ProgressionSettings,
    private val store: SqlProgressionStore,
    private val stats: SqlStatsRepository,
    private val config: () -> EnthusiaKothConfig,
) {
    private var provider: ProjectionService? = null
    private var signature: List<ProjectionService.Node> = emptyList()

    fun tick() {
        val current = runCatching { Bukkit.getServicesManager().load(ProjectionService::class.java) }
            .getOrNull() ?: run { provider = null; return }
        val policy = settings.policy()
        val cfg = config()
        val tree = KothRewardTree(policy, cfg.serverFirstsEnabled, cfg.schedule.weekly?.pioneerMode != null,
            stats.advancementHonors(), !policy.cosmeticTrack && store.hasCosmeticHistory())
        if (current !== provider || tree.nodes != signature) {
            if (tree.nodes.isEmpty()) current.removeTree(plugin, "ekoth")
            else current.registerTree(plugin, "ekoth", ItemStack(Material.NETHERITE_SWORD), tree.nodes)
            provider = current
            signature = tree.nodes
        }
        if (tree.nodes.isEmpty()) return
        for (player in Bukkit.getOnlinePlayers()) {
            if (!current.ready(player)) continue
            val id = player.uniqueId
            // An unavailable read is NOT a reset. Leave the old projection in place and retry.
            val progress = if (policy.enabled) store.progress(id) ?: continue else emptyMap()
            val receipts = if (tree.collection) store.cosmeticReceipts(id) else emptyMap()
            current.project(plugin, "ekoth", player, tree.values(id, progress, receipts))
        }
    }

    fun close() {
        runCatching { provider?.removeTree(plugin, "ekoth") }
        provider = null
        signature = emptyList()
    }
}
