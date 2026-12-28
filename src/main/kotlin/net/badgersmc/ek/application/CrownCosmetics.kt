package net.badgersmc.ek.application

import java.util.UUID

/**
 * The title and the kill, join and leave messages a monthly Crown KOTH winner keeps, whoever wears the Crown later.
 * EnthusiaTags owns their text. One claim per player, however often they win.
 */
object CrownCosmetics {
    const val TAG = "koth_crown_of_sorrow"
    const val TITLE = "Crown of Sorrow"
    const val CLAIM_PREFIX = "challenge:crown_of_sorrow:"

    fun claimId(player: UUID): String = "$CLAIM_PREFIX$player:tag"

    fun describes(claim: ProgressionClaim): Boolean =
        claim.kind == CosmeticTrack.CLAIM_KIND && claim.value == TAG && claim.id == claimId(claim.player)
}
