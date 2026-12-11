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
        assertTrue(CosmeticTrack.describes("koth_contender")!!.effects.contains("Standard Breaker"))
        assertEquals("Kill message: Beneath the Ice",CosmeticTrack.describes("koth_veteran")!!.extra)
        assertEquals(3,CosmeticTrack.bundles.size)
        assertNull(CosmeticTrack.describes("koth_sovereign_crown"))
    }

    @Test fun accuratelyLabelsOneArenaAndPreservesAlreadyEarnedBundles() {
        val rules=CosmeticTrack.optIn(ProgressionPolicy()).releaseChallenges
        assertTrue(CosmeticTrack.availability(rules[0],1,true,false).startsWith("Win"))
        assertTrue(CosmeticTrack.availability(rules[1],1,true,false).contains("Needs 2"))
        assertTrue(CosmeticTrack.availability(rules[2],1,true,false).contains("Needs 3"))
        assertTrue(CosmeticTrack.availability(rules[2],0,false,true).startsWith("Earned"))
        assertTrue(CosmeticTrack.availability(rules[0],1,false,false).startsWith("Unavailable"))
    }
}
