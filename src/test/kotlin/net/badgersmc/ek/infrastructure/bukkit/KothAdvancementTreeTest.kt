package net.badgersmc.ek.infrastructure.bukkit

import io.github.badgersmc.advancements.pilot.ProjectionService
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.bukkit.plugin.Plugin
import net.badgersmc.ek.application.ChallengeRule
import net.badgersmc.ek.application.CosmeticTrack
import net.badgersmc.ek.application.LegacyCrownClaimPolicy
import net.badgersmc.ek.application.ProgressionPolicy
import net.badgersmc.ek.di.CrownRelease
import net.badgersmc.ek.infrastructure.persistence.KothHonors
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import java.util.UUID

class KothAdvancementTreeTest {
    private val me = UUID.randomUUID()
    private val other = UUID.randomUUID()
    private val track = CosmeticTrack.optIn(ProgressionPolicy())
    private val paused = ProgressionPolicy()
    private val honors = KothHonors(setOf(me), other, setOf(me))

    @Test fun fifteenCardsFitInFourRowsWithDistinctSlotsAndNoNewPayouts() {
        val tree = KothRewardTree(track, true, true, honors, false)
        val nodes = tree.nodes
        assertEquals(listOf("First Standard", "First Victor", "Blitz Pioneer",
            "First Ascent", "Rimefall", "Summit Call", "Frostline Farewell",
            "Contender", "Ember Sigil", "Emberwake", "Standard Breaker",
            "Warzone Veteran", "Black Banner", "Last Light", "Beneath the Ice"), nodes.map { it.title })
        assertEquals(4, nodes.map { it.y }.distinct().size)
        assertTrue(nodes.all { it.x in 1f..4f && it.y in 0f..4.5f })
        val seen = mutableSetOf<String>()
        nodes.forEachIndexed { index, node ->
            assertTrue(node.parentKey == null || node.parentKey in seen)
            assertTrue(seen.add(node.key))
            assertTrue(nodes.take(index).none { kotlin.math.abs(it.x - node.x) < 1f && kotlin.math.abs(it.y - node.y) < 1f })
            assertTrue(node.description.all { it.length <= 45 })
        }
        for (bundle in CosmeticTrack.bundles) {
            val parent = nodes.single { it.key == bundle.rule.id }
            val effects = nodes.filter { it.parentKey == parent.key }
            assertEquals(3, effects.size)
            assertTrue(effects.all { it.y == parent.y && it.x > parent.x })
        }
        val mine = tree.values(me, emptyMap(), emptyMap())
        val theirs = tree.values(other, emptyMap(), emptyMap())
        assertEquals(seen, mine.keys)
        assertEquals(setOf("honors/first_standard", "honors/blitz_pioneer"), mine.filterValues { it == 1000 }.keys)
        assertEquals(setOf("honors/first_victor"), theirs.filterValues { it == 1000 }.keys)
    }

    @Test fun relativeColumnsAndRowsMatchTheExistingGuildMasterySpine() {
        val cards = KothRewardTree(track, true, true, honors, false).nodes
        val rows = cards.groupBy { it.y }
        assertEquals(listOf(0f, 1.5f, 3f, 4.5f), rows.keys.toList())
        rows.forEach { (_, line) -> assertEquals((1..line.size).map(Int::toFloat), line.map { it.x }) }
        assertTrue(cards.filter { it.parentKey == null }.all { it.description.first().startsWith("KOTH ") })
        assertEquals(cards.size, cards.map { it.icon }.distinct().size)
        assertTrue(cards.all { node -> node.description.all { it.length <= 25 } })
        assertEquals(listOf("Scoring time: 2m", "Scoring time: 30m", "Scoring time: 3h"),
            cards.flatMap { it.description }.filter { it.startsWith("Scoring time:") })
    }

    @Test fun oldOrUnavailableRendererNeverGetsAStandaloneFallback() {
        val renderer = mockk<ProjectionService>()
        val plugin = mockk<Plugin>()
        val nodes = KothRewardTree(track, true, true, honors, false).nodes
        var incompatible = 0
        every { renderer.registerKothBranch(plugin, nodes) } throws NoSuchMethodError()
        assertFalse(bindBranch(renderer, plugin, nodes) { incompatible++ })
        every { renderer.registerKothBranch(plugin, nodes) } returns false andThen true
        assertFalse(bindBranch(renderer, plugin, nodes) { incompatible++ })
        assertTrue(bindBranch(renderer, plugin, nodes) { incompatible++ })
        assertEquals(1, incompatible)
        verify(exactly = 0) { renderer.registerTree(any(), any(), any(), any()) }
    }

    @Test fun earnedAndClaimedAreSeparateAndMissingProofDoesNotComplete() {
        val tree = KothRewardTree(track, false, false, KothHonors(), false)
        val progress = mapOf("first_ascent" to 100, "contender" to 37, "veteran" to 11)
        val noEvidence = tree.values(me, progress, emptyMap())
        assertEquals(990, noEvidence["first_ascent"])
        assertEquals(370, noEvidence["contender"])
        assertEquals(110, noEvidence["veteran"])
        val earned = tree.values(me, progress, mapOf("first_ascent" to false))
        assertEquals(setOf("first_ascent"), earned.filterValues { it == 1000 }.keys)
        val claimed = tree.values(me, progress, mapOf("first_ascent" to true))
        assertEquals(setOf("first_ascent", "cosmetics/koth_rimefall", "cosmetics/koth_summit_call",
            "cosmetics/koth_frostline_farewell"), claimed.filterValues { it == 1000 }.keys)
        assertEquals(12, tree.values(me, emptyMap(), CosmeticTrack.bundles.associate { it.rule.id to true })
            .count { it.value == 1000 })
    }

    @Test fun ordinaryOpenerAndBlitzSwitchesAreIndependentOfCosmeticProgression() {
        assertTrue(KothRewardTree(paused, false, false, KothHonors(), false).nodes.isEmpty())
        val opener = KothRewardTree(paused, true, false, KothHonors(), false)
        assertEquals(listOf("First Standard", "First Victor"), opener.nodes.map { it.title })
        val blitz = KothRewardTree(paused, false, true, KothHonors(), false)
        assertEquals("Blitz Pioneer", blitz.nodes.single().title)
        val historical = KothRewardTree(paused, false, false, honors, true)
        assertEquals(15, historical.nodes.size)
        assertTrue(historical.nodes.first { it.key == "first_ascent" }.description.contains("New unlocks paused."))
        val values = historical.values(me, emptyMap(), mapOf("first_ascent" to true))
        assertEquals(6, values.count { it.value == 1000 })
        assertEquals(0, values["veteran"])
    }

    @Test fun customRulesCannotAliasCosmeticHistoryOrUnhideAnUnreleasedCrown() {
        val legacy = ChallengeRule("contender", 5, 3, 2, 3, 1800)
        val crown = legacy.copy(id = LegacyCrownClaimPolicy.CHALLENGE_ID, exclusive = true)
        val custom = ProgressionPolicy(enabled = true, challenges = listOf(legacy, crown))
        val tree = KothRewardTree(custom, true, true, KothHonors(), true)
        assertFalse(CrownRelease.requested(quest = true, recovery = true))
        assertTrue(tree.nodes.none { it.key.contains("crown") || it.title.contains("Crown") })
        val values = tree.values(me, mapOf(legacy.id to 45, crown.id to 100), mapOf(legacy.id to true, crown.id to true))
        assertEquals(450, values[legacy.id])
        assertEquals(1000, values["archive/contender"])
        assertEquals(1000, values["cosmetics/koth_emberwake"])
        assertEquals(tree.nodes.size, values.size)
        assertFalse(values.containsKey(crown.id))
        assertTrue(KothRewardTree(custom.copy(challenges = listOf(crown)), false, false, KothHonors(), false).nodes.isEmpty())
    }
}
