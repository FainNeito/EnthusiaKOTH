package net.badgersmc.ek.application

import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class CosmeticTrackTest {
    @Test fun refusesCompetingPayoutsAndCustomOrWeakerRules() {
        listOf(ProgressionPolicy(enabled=true), ProgressionPolicy(poolCents=1),
            ProgressionPolicy(guildXpCommand="xp"),ProgressionPolicy(minimumOppositionSeconds=0),
            ProgressionPolicy(minimumScoringSeconds=119),ProgressionPolicy(packageUnits=1),
            ProgressionPolicy(challenges=listOf(ChallengeRule("custom",2,2,2,2,2))),
            ProgressionPolicy(challenges=listOf(ChallengeRule("contender",1,1,1,1,1)))).forEach { policy ->
            assertThrows(IllegalArgumentException::class.java) { CosmeticTrack.optIn(policy) }
        }
        val opted=CosmeticTrack.optIn(ProgressionPolicy())
        assertThrows(IllegalArgumentException::class.java) { opted.copy(poolCents=1).validate() }
        assertThrows(IllegalArgumentException::class.java) { opted.copy(challenges=emptyList()).validate() }
        assertFalse(ProgressionPolicy().enabled)
    }

    @Test fun messagesAreSeparateChoicesNotAdditionalClaims() {
        val contender = requireNotNull(CosmeticTrack.describes("koth_contender"))
        assertEquals("Ember Sigil + Emberwake", contender.effects)
        assertEquals("Kill message: Standard Breaker", contender.extra)
        assertEquals("Kill message: Beneath the Ice",CosmeticTrack.describes("koth_veteran")!!.extra)
        assertEquals(3,CosmeticTrack.bundles.size)
        assertNull(CosmeticTrack.describes("koth_sovereign_crown"))
    }

    @Test fun scheduledHillsAreNotLoadedHillsOrPromisesOfDynamicStarts() {
        val centers = mapOf("winter" to 1,"alias" to 1,"second" to 2,"third" to 3)
        val one = CosmeticTrack.rotation(centers, setOf("winter","alias","missing"), false)
        assertEquals(CosmeticTrack.Rotation(3,1,false), one)
        val rules = CosmeticTrack.bundles.map { it.rule }
        assertTrue(CosmeticTrack.availability(rules[1],one,true,false).contains("Not in rotation"))
        assertTrue(CosmeticTrack.availability(rules[2],one.copy(dynamic=true),true,false).contains("unconfirmed"))
        assertTrue(CosmeticTrack.availability(rules[0],one.copy(scheduled=null),true,false).contains("unavailable"))
        assertTrue(CosmeticTrack.availability(rules[1],one,true,true).startsWith("Earned"))
    }

    @Test fun accuratelyLabelsOneArenaAndPreservesAlreadyEarnedBundles() {
        val rules=CosmeticTrack.optIn(ProgressionPolicy()).releaseChallenges
        assertTrue(CosmeticTrack.availability(rules[0],CosmeticTrack.Rotation(1,1,false),true,false).startsWith("Win"))
        assertTrue(CosmeticTrack.availability(rules[1],CosmeticTrack.Rotation(1,1,false),true,false).contains("Needs 2"))
        assertTrue(CosmeticTrack.availability(rules[2],CosmeticTrack.Rotation(1,1,false),true,false).contains("Needs 3"))
        assertTrue(CosmeticTrack.availability(rules[2],CosmeticTrack.Rotation(0,0,false),false,true).startsWith("Earned"))
        assertTrue(CosmeticTrack.availability(rules[0],CosmeticTrack.Rotation(1,1,false),false,false).startsWith("Unavailable"))
    }
}
