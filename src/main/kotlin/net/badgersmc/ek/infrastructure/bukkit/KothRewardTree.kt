package net.badgersmc.ek.infrastructure.bukkit

import io.github.badgersmc.advancements.pilot.ProjectionService.Node
import net.badgersmc.ek.application.ChallengeRule
import net.badgersmc.ek.application.CosmeticTrack
import net.badgersmc.ek.application.ProgressionPolicy
import net.badgersmc.ek.infrastructure.persistence.KothHonors
import org.bukkit.Material
import java.util.UUID

/**
 * Display only. Each row starts with a qualifying milestone, then the three delivered
 * cosmetics in its Tags bundle. Server firsts are siblings, never prerequisites.
 * Coordinates are relative to the existing Guild Mastery spine, never a new root.
 */
internal class KothRewardTree(
    policy: ProgressionPolicy,
    firsts: Boolean,
    pioneer: Boolean,
    private val honors: KothHonors,
    history: Boolean,
) {
    private data class Effect(val id: String, val title: String, val type: String, val icon: Material)
    private data class Row(val icon: Material, val effects: List<Effect>)

    private val rules = if (policy.enabled && !policy.cosmeticTrack) policy.releaseChallenges else emptyList()
    private val active = policy.enabled && policy.cosmeticTrack
    val collection = active || history
    private val tiers = if (collection) CosmeticTrack.bundles else emptyList()
    private val showStandard = firsts || honors.firstStandard != null
    private val showVictor = firsts || honors.firstVictor != null
    private val showPioneer = pioneer || honors.blitzPioneer != null

    // Historical grants may coexist with a different custom challenge using the same ID.
    private fun milestone(id: String) = if (rules.any { it.id == id }) "archive/$id" else id

    val nodes = buildList {
        var column = 1f
        fun honor(id: String, title: String, icon: Material, vararg lines: String) {
            add(Node(id, null, title, listOf("KOTH server first") + lines, icon, "CHALLENGE", column, 0f))
            column += 1f
        }
        if (showStandard) honor(STANDARD, "First Standard", Material.RED_BANNER,
            "Score for the first guild", "to win a ranked KOTH.")
        if (showVictor) honor(VICTOR, "First Victor", Material.GOLDEN_SWORD,
            "Be the first to win", "a ranked solo KOTH.")
        if (showPioneer) honor(PIONEER, "Blitz Pioneer", Material.CLOCK,
            "Win the first full", "ranked Blitz series.", "Guild credit requires", "scoring in a round", "your guild wins.")

        // Match the existing white-banner tree: one column per icon, with
        // one and a half grid units between rows along its vertical spine.
        var y = if (isEmpty()) 0f else ROW_STEP
        for ((rule, title) in tiers) {
            val row = rows.getValue(rule.id)
            val parent = milestone(rule.id)
            val info = if (active) requirements(rule) + "Claim via /koth claims."
                else listOf("Past KOTH collection.", "New unlocks paused.", "Check /koth claims.")
            add(Node(parent, null, title, listOf("KOTH collection") + info, row.icon, if (rule.id == "veteran") "CHALLENGE" else "GOAL", 1f, y))
            row.effects.forEachIndexed { index, effect ->
                add(Node("cosmetics/${effect.id}", parent, effect.title,
                    listOf(effect.type, "$title set.", "One claim unlocks all."),
                    effect.icon, "TASK", 2f + index, y))
            }
            y += ROW_STEP
        }
        // Preserve custom challenges and their saved keys. The unreleased Crown is not
        // in releaseChallenges and neither tag claims nor queue acks are issuance proof.
        rules.forEachIndexed { index, rule ->
            add(Node(rule.id, if (index % 5 == 0) null else rules[index - 1].id,
                rule.id.replace('_', ' '), requirements(rule) +
                    if (rule.exclusive) "Relic: one recipient ever" else "Rewards owned by KOTH",
                if (rule.id.endsWith("crown")) Material.NETHERITE_HELMET else Material.NETHERITE_SWORD,
                if (rule.exclusive) "CHALLENGE" else "GOAL", 1f + index % 5, y + (index / 5) * ROW_STEP))
        }
    }

    /** Missing proof never becomes 100%. Send explicit zeros to correct stale client state. */
    fun values(player: UUID, progress: Map<String, Int>, receipts: Map<String, Boolean>) = buildMap {
        if (showStandard) put(STANDARD, complete(player in honors.firstStandard.orEmpty()))
        if (showVictor) put(VICTOR, complete(player == honors.firstVictor))
        if (showPioneer) put(PIONEER, complete(player in honors.blitzPioneer.orEmpty()))
        for ((rule) in tiers) {
            val id = rule.id
            val receipt = receipts[id]
            val partial = if (active) (progress[id] ?: 0).coerceIn(0, 99) * 10 else 0
            put(milestone(id), if (receipt != null) 1000 else partial)
            for (effect in rows.getValue(id).effects) put("cosmetics/${effect.id}", complete(receipt == true))
        }
        for (rule in rules) put(rule.id, (progress[rule.id] ?: 0).coerceIn(0, 100) * 10)
    }

    private fun complete(value: Boolean) = if (value) 1000 else 0

    private fun requirements(rule: ChallengeRule) = listOf(
        "Protected wins: ${rule.wins}",
        "Opposing sides: ${rule.opponents}",
        "Arenas: ${rule.arenas} | UTC days: ${rule.days}",
        "Scoring time: ${duration(rule.seconds)}",
    )

    private fun duration(seconds: Long) = when {
        seconds > 0 && seconds % 3600L == 0L -> "${seconds / 3600}h"
        seconds > 0 && seconds % 60L == 0L -> "${seconds / 60}m"
        else -> "${seconds}s"
    }

    private companion object {
        const val ROW_STEP = 1.5f
        const val STANDARD = "honors/first_standard"
        const val VICTOR = "honors/first_victor"
        const val PIONEER = "honors/blitz_pioneer"

        // IDs match EnthusiaTags.KothCollection. The parent KOTH_TAG is the one receipt.
        val rows = mapOf(
            "first_ascent" to Row(Material.IRON_HELMET, listOf(
                Effect("koth_rimefall", "Rimefall", "Kill animation", Material.SNOWBALL),
                Effect("koth_summit_call", "Summit Call", "Join message", Material.GOAT_HORN),
                Effect("koth_frostline_farewell", "Frostline Farewell", "Leave message", Material.FEATHER),
            )),
            "contender" to Row(Material.GOLDEN_HELMET, listOf(
                Effect("koth_ember_sigil", "Ember Sigil", "Kill animation", Material.FIRE_CHARGE),
                Effect("koth_emberwake", "Emberwake", "Death effect", Material.CAMPFIRE),
                Effect("koth_standard_breaker", "Standard Breaker", "Kill message", Material.ORANGE_BANNER),
            )),
            "veteran" to Row(Material.NETHERITE_HELMET, listOf(
                Effect("koth_black_banner", "Black Banner", "Kill animation", Material.BLACK_BANNER),
                Effect("koth_last_light", "Last Light", "Death effect", Material.GLOW_BERRIES),
                Effect("koth_beneath_the_ice", "Beneath the Ice", "Kill message", Material.PACKED_ICE),
            )),
        )
    }
}
