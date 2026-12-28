package net.badgersmc.ek.application

import java.util.UUID

/**
 * The titles and messages monthly Crown KOTH winners keep, whoever wears the Crown later, earned by number of wins.
 * EnthusiaTags owns their text. One claim per player and tier.
 */
object CrownCosmetics {
    data class Tier(val wins: Int, val tag: String, val title: String, val unlocks: String, val key: String)

    val TIERS = listOf(
        Tier(1, "koth_crown_of_sorrow", "Crown of Sorrow", "Title only", "crown_of_sorrow"),
        Tier(2, "koth_crown_still_warm", "Still Warm", "Join and leave messages", "crown_still_warm"),
        Tier(3, "koth_crown_given", "Given to the Crown", "Kill message", "crown_given"),
    )

    fun claimId(player: UUID, tier: Tier): String = "challenge:${tier.key}:$player:tag"

    /** The tier this claim was issued for, if it is one of ours. */
    fun describes(claim: ProgressionClaim): Tier? = TIERS.firstOrNull {
        claim.kind == CosmeticTrack.CLAIM_KIND && claim.value == it.tag && claim.id == claimId(claim.player, it)
    }
}
