package net.badgersmc.ek.application

/** Keep the historical Crown identity while its dedicated quest and custody path are held. */
object LegacyCrownClaimPolicy {
    const val CHALLENGE_ID = "sovereign_crown"
    const val DISPLAY_NAME = "Crown of Sorrow"

    fun isLegacyRelicClaim(claim: ProgressionClaim): Boolean = claim.kind == "LORE" &&
        claim.id.startsWith("challenge:$CHALLENGE_ID:") && claim.id.endsWith(":relic")
}
