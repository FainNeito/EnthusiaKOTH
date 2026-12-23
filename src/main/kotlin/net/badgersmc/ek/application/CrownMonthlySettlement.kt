package net.badgersmc.ek.application

import java.util.UUID

/** One physical Crown: who holds it and which exact custody generation that is. */
data class CrownPossession(val instance: UUID, val holder: UUID, val generation: Long)

/**
 * Whoever has just lost the Crown, or null. [before] is the last wearer seen and [aside] whether it had already been taken off
 * them, so a removal and the handover after it count once. Nothing seen before, as after a restart, is no loss.
 */
fun crownLoser(before: CrownPossession?, aside: Boolean, now: CrownCustody): UUID? =
    before?.holder?.takeIf { !aside && (now.held || it != now.possession.holder) }

/** What LoreItems reports for the one Crown. */
data class CrownCustody(
    val possession: CrownPossession,
    val reclaim: UUID?,
    val held: Boolean,
    val movingToKiller: Boolean,
    val deliveryEnabled: Boolean,
)

/** [operation] is the LoreItems request made for this win: the match itself for a first award, otherwise a removal. */
data class CrownMonthlyAward(val occurrence: String, val match: UUID, val winner: UUID, val operation: UUID? = null)

sealed interface CrownMonthlyStep {
    /** Nobody has the Crown yet. LoreItems itself refuses if one was ever issued. */
    data object AwardFirst : CrownMonthlyStep
    /** Fence this exact holder and generation. Repeating it resumes the same removal. */
    data class Take(val operation: UUID, val from: CrownPossession) : CrownMonthlyStep
    /** The same Crown is in escrow; bind it to this match and winner. */
    data class Give(val operation: UUID, val from: CrownPossession) : CrownMonthlyStep
    data object Finished : CrownMonthlyStep
    data class Wait(val reason: String) : CrownMonthlyStep
}

/**
 * Decides the next custody request for a verified monthly winner. It only ever asks for one Crown to be created when
 * none exists; every later month moves that same Crown, and an unclear state waits instead of guessing.
 */
object CrownMonthlySettlement {
    /** Stable for one win over one holder, so a retry or restart resumes the same removal. */
    fun operation(match: UUID, from: CrownPossession): UUID =
        UUID.nameUUIDFromBytes("crown-monthly:$match:${from.instance}:${from.generation}".toByteArray())

    /** An award whose removal has begun must finish first; otherwise only the latest monthly win counts. [open] is oldest first. */
    fun current(open: List<CrownMonthlyAward>, custody: CrownCustody?): CrownMonthlyAward? =
        open.firstOrNull { it.operation != null && it.operation == custody?.reclaim } ?: open.lastOrNull()

    /** [orphaned] are removals begun for wins that expired unclaimed: the Crown they set aside goes to the next winner. */
    fun next(award: CrownMonthlyAward, custody: CrownCustody?, orphaned: Set<UUID> = emptySet()): CrownMonthlyStep {
        if (custody == null) return if (award.operation == null || award.operation == award.match) CrownMonthlyStep.AwardFirst
            else CrownMonthlyStep.Wait("the Crown's custody record is unavailable")
        val from = custody.possession
        if (from.holder == award.winner && custody.reclaim == null) return CrownMonthlyStep.Finished
        if (custody.movingToKiller && custody.reclaim != null && custody.reclaim == award.operation)
            return CrownMonthlyStep.Wait("the Crown is set aside for the winner and arrives when they are online")
        if (custody.movingToKiller) return CrownMonthlyStep.Wait("the Crown is moving to the player who killed its holder")
        if (custody.reclaim == null) return when {
            !custody.deliveryEnabled -> CrownMonthlyStep.Wait("LoreItems crown-recovery-events-enabled is off")
            else -> CrownMonthlyStep.Take(operation(award.match, from), from)
        }
        if (custody.reclaim != award.operation && custody.reclaim !in orphaned) return CrownMonthlyStep.Wait("the Crown is held by another operation, ${custody.reclaim}")
        return if (custody.held) CrownMonthlyStep.Give(custody.reclaim, from) else CrownMonthlyStep.Take(custody.reclaim, from)
    }
}
