package net.badgersmc.ek.application

import org.joml.Matrix4f
import org.joml.Quaternionf
import org.joml.Vector3f
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.round
import kotlin.math.sin

/**
 * How the Watcher arrives at the Crown arena while it builds itself. His limbs come together in the air with his back to
 * everyone. He glances over his shoulder as his eyes light, takes his time turning round, settles onto the hill and folds
 * his arms. While nobody owns the Crown it falls to him, he catches it without looking and holds it over himself. He does
 * not put it on: his neck cracks sideways, and then his head leaves his shoulders and goes up into it. The arm stays up,
 * forgotten, and drops. When somebody already wears the Crown his hand closes on nothing, he looks at it, and then he
 * points at whoever has it. All the while he is breaking up like a bad signal, and ignores it.
 *
 * He is a Minecraft player: six stiff boxes that turn where a player's do, only further than a player's would.
 *
 * Pure: the same tick always gives the same pose. Lengths are sixteenths of a block at a player's own size, measured from
 * the ground under him: x to his left, y up, z the way he faces. The models are made by resource-pack/watcher_model.py.
 *
 * @param crown whether he has the Crown to bring, because nobody wears it.
 * @param toward where he points when he has not: degrees to his left of the way he faces.
 */
class WatcherArrival(val crown: Boolean = true, toward: Float = 0f) {
    private val toward = toward.coerceIn(-70f, 70f)

    companion object {
        /** Ticks from the first limb to the last one gone. He leaves as the arena finishes and the KOTH goes live. */
        const val LENGTH = 278
        /** Ticks between poses; the client smooths the movement in between. */
        const val STEP = 2
        const val EYES_OPEN = 80
        const val LANDS = 126
        const val CAUGHT = 160
        /** His head reaches the Crown. */
        const val CROWNED = 212
        /** With no Crown to bring, he finds whoever has it. */
        const val FINDS = 206
        const val BECKONS = 246
        private const val LEAVES = 262
        private const val FIRST_SLIP = 30

        const val SHARDS = 6
        private val limbs = Part.entries.filter { it.tears }
        /** Model names in the order [frame] returns their placements. Those of his body end in the picture's number. */
        val models: List<String> = Part.entries.map { it.model } + List(SHARDS) { "shard_${it % 3}" } + limbs.map { it.model }
        /** The first of the torn copies of his limbs. */
        val ghosts = Part.entries.size + SHARDS
        val eyes = Part.EYES.ordinal

        private const val HOLDS = 172
        /** How far above his shoulders he holds it, and so how far his head has to go. */
        private const val LIFT = 7f

        private fun rad(degrees: Float) = degrees * PI.toFloat() / 180f

        /** 0 before [from], 1 after [to], easing in and out between. */
        private fun ease(t: Float, from: Float, to: Float): Float {
            val x = ((t - from) / (to - from)).coerceIn(0f, 1f)
            return x * x * (3 - 2 * x)
        }

        /** Most of the way there in a third of the time, a little too far, then settled. */
        private fun snap(x: Float): Float = if (x <= 0) 0f else 1 - exp(-4.6f * x) * cos(7f * x)

        private fun unit(a: Int, b: Int): Float {
            val v = sin(a * 12.9898 + b * 78.233) * 43758.5453
            return abs(v - floor(v)).toFloat()
        }

        private fun jitter(tick: Int, b: Int) = unit(tick / STEP, b) * 2 - 1
    }

    /** One box, turning at the joint [x], [y], [z] from its parent's joint, or from the ground under him. */
    enum class Part(val parent: Part?, val x: Float, val y: Float, val z: Float, val snapsIn: Float) {
        TORSO(null, 0f, 12f, 0f, 30f), LEG_L(null, 1.9f, 12f, 0f, 10f), LEG_R(null, -1.9f, 12f, 0f, 14f),
        HEAD(TORSO, 0f, 12f, 0f, 56f), ARM_L(TORSO, 5f, 10f, 0f, 42f), ARM_R(TORSO, -5f, 10f, 0f, 46f),
        EYES(HEAD, 0f, 2.5f, 4.55f, 56f), CROWN(HEAD, 0f, 0f, 0f, 160f);

        val model = name.lowercase()
        /** Whether this box has his torn pictures too. */
        val tears get() = this != EYES && this != CROWN
    }

    /** Where one piece is: [position] and [turn] relative to the ground under him, [scale] 0 when it can't be seen, [wide] how far it is pulled sideways. */
    class Placement(val position: Vector3f, val turn: Quaternionf, val scale: Float, val wide: Float = 1f)

    /** A spell of him coming apart: from [at] for [length] ticks, as hard as [strength], 0 to 1. */
    class Burst(val at: Int, val length: Int, val strength: Float)

    /** He breaks up hardest just after the moments that matter, so the catch and the crowning still read. Between them single limbs still slip. He never reacts to any of it. */
    val bursts = listOf(
        Burst(34, 4, .5f), Burst(60, 4, .6f), Burst(EYES_OPEN - 2, 8, 1f), Burst(106, 4, .6f), Burst(LANDS, 6, 1f),
        Burst(140, 4, .5f),
    ) + (if (crown) listOf(Burst(CAUGHT + 4, 6, 1f), Burst(CROWNED, 8, 1f), Burst(BECKONS + 4, 4, .5f)) else listOf(Burst(FINDS, 8, 1f), Burst(238, 4, .5f))) +
        Burst(LEAVES - 2, LENGTH - LEAVES + 2, 1f)

    /** When he stops moving altogether, faults and all. Nothing alive holds this still. */
    private val still = if (crown) 176..CROWNED - 2 else CAUGHT + 4..FINDS - 2

    private fun strength(tick: Int): Float = bursts.firstOrNull { tick in it.at until it.at + it.length }?.strength ?: 0f

    /** Whether this limb is wrong for this one pose. */
    private fun slips(part: Part, tick: Int): Boolean {
        val hard = strength(tick)
        return tick >= FIRST_SLIP && tick !in still && unit(tick / STEP, part.ordinal + 30) < if (hard > 0) .15f + .35f * hard else .04f
    }

    /** Whether the client should jump to this pose rather than glide to it: into a fault, and out of it again. */
    fun jumps(tick: Int) = faulty(tick) || faulty(tick - STEP)
    private fun faulty(tick: Int) = strength(tick) > 0 || limbs.any { slips(it, tick) }

    fun modelAt(index: Int, tick: Int): String {
        val torn = 1 + (tick / STEP + index) % 3
        if (index >= ghosts) return "${models[index]}_$torn"
        val part = Part.entries.getOrNull(index)
        return if (part?.tears == true) "${models[index]}_${if (slips(part, tick)) torn else 0}" else models[index]
    }

    /** A move that begins at [tick], and the value it lands on. Quick moves overshoot and settle; [slow] ones just ease. */
    private class Move(val tick: Float, val to: Float, val length: Float = 9f, val slow: Boolean = false)

    private fun track(t: Float, from: Float, vararg moves: Move): Float {
        var value = from; var last = from
        for (move in moves) {
            value += (move.to - last) * if (move.slow) ease(t, move.tick, move.tick + move.length) else snap((t - move.tick) / move.length)
            last = move.to
        }
        return value
    }

    fun frame(tick: Int): List<Placement> {
        val step = tick / STEP; val hard = strength(tick)
        // Hard faults skip him back to where he was a moment ago, or put him a stride to one side, for a single pose.
        val skipped = hard > 0 && unit(step, 51) < .25f * hard
        val aside = if (hard > .7f && unit(step, 52) < .25f) (if (unit(step, 53) < .5f) -1 else 1) * (4f + 4f * unit(step, 54)) else 0f
        val body = body(if (skipped) tick - 4f else tick.toFloat(), tick, aside)
        return body + List(SHARDS) { shard(it, tick.toFloat()) } + ghosts(tick, hard)
    }

    /** Torn copies of him that split off to both sides while he is breaking up, a little behind where he is now. */
    private fun ghosts(tick: Int, hard: Float): List<Placement> {
        val step = tick / STEP
        val shown = hard > .7f && unit(step, 61) < .5f
        val copy = body(tick - 6f, tick, (if (step % 2 == 0) -1 else 1) * (4f + 6f * unit(step, 62)))
        return limbs.map { limb ->
            val place = copy[limb.ordinal]
            Placement(place.position, place.turn, if (shown && unit(step, limb.ordinal + 70) < .6f) place.scale * .98f else 0f, place.wide)
        }
    }

    private fun body(t: Float, tick: Int, aside: Float): List<Placement> {
        val joints = arrayOfNulls<Matrix4f>(Part.entries.size)
        // He hangs in the air until he can be bothered to come down, and at the end simply drifts up out of it.
        val height = 7f * (1 - ease(t, 100f, LANDS + 2f)) + sin(t * .09f) * (1 - ease(t, 108f, LANDS.toFloat())) + 12f * ease(t, LEAVES - 4f, LENGTH - 2f)
        val root = Matrix4f().translate(aside, height, 0f).rotateY(rad(facing(t)))
        return Part.entries.map { part ->
            // Until his head reaches it the Crown stays where his hand holds it, whatever his head is doing.
            val held = part == Part.CROWN && t < CROWNED
            val joint = Matrix4f(if (held) joints[Part.TORSO.ordinal]!! else part.parent?.let { joints[it.ordinal]!! } ?: root)
            if (held) { joint.translate(Part.HEAD.x, Part.HEAD.y, Part.HEAD.z); turn(Part.HEAD, minOf(t, HOLDS.toFloat()), joint) }
            joint.translate(part.x, part.y, part.z)
            turn(part, t, joint)
            if (part.tears && part != Part.TORSO && slips(part, tick)) wrench(part, tick, joint)
            joints[part.ordinal] = joint
            place(part, t, joint, tick)
        }
    }

    /** The joint is at an angle it was never moved to. His head gets the worst of it. */
    private fun wrench(part: Part, tick: Int, m: Matrix4f) {
        val by = jitter(tick, part.ordinal + 80)
        if (part == Part.HEAD) m.rotateY(rad(by * 30f)).rotateZ(rad(jitter(tick, 90) * 16f)) else m.rotateX(rad(by * 26f))
    }

    private fun slow(tick: Float, to: Float, length: Float) = Move(tick, to, length, true)

    /** The way his body faces, in degrees. */
    private fun facing(t: Float) = track(t, 180f, Move(76f, 146f, 12f), slow(98f, 0f, 28f), slow(140f, 9f, 12f)) +
        if (crown) 0f else (toward * .5f - 9f) * ease(t, 214f, 236f)

    /** Three dry clicks of the neck, each further than it should go. */
    private fun cracks(at: Float, by: Float) = arrayOf(Move(at, by * .3f, 3f), Move(at + 4, by * .62f, 3f), Move(at + 9, by, 3f))

    private fun turn(part: Part, t: Float, m: Matrix4f) {
        val sway = sin(t * .08f) * (1 - ease(t, still.first - 8f, still.first.toFloat()) + ease(t, still.last + 2f, still.last + 14f))
        when (part) {
            Part.TORSO -> m.rotateY(rad(track(t, 0f, Move(76f, -6f, 12f), slow(98f, 0f, 24f), slow(BECKONS - 4f, if (crown) 12f else 0f, 8f), slow(LEAVES - 4f, 0f, 10f))))
                .rotateX(rad(track(t, 7f, slow(98f, 2f, 20f), Move(LANDS.toFloat(), 5f, 10f), slow(134f, -7f, 12f), slow(LEAVES - 4f, -12f, 14f)) + sway))
            // Bowed; a look over the shoulder; then chin up, looking down at them past his own nose, head a little to one side.
            Part.HEAD -> if (crown) m.rotateY(rad(track(t, 0f, Move(76f, -92f, 9f), slow(100f, 0f, 26f), slow(BECKONS - 6f, -10f, 8f))))
                .rotateX(rad(track(t, 34f, Move(76f, 8f, 9f), slow(106f, 20f, 16f), slow(134f, -9f, 12f), slow(LEAVES - 2f, -24f, 12f))))
                .rotateZ(rad(track(t, 0f, slow(136f, 9f, 12f), *cracks(182f, -34f), slow(198f, 9f, 11f), Move(236f, 24f, 3f), slow(BECKONS - 6f, -8f, 10f))))
                // Off his shoulders in three pulls, into the Crown, and later back down, a little too far.
                .translate(0f, track(t, 0f, Move(197f, 2.2f, 3f), Move(202f, 4.6f, 3f), Move(207f, LIFT, 4f), slow(222f, -1.4f, 9f), Move(233f, 0f, 5f)), 0f)
            // Up at the empty hand in two clicks, down with it, and then straight at them.
            else m.rotateY(rad(track(t, 0f, Move(76f, -92f, 9f), slow(100f, 0f, 26f)) + (toward - facing(t)) * snap((t - FINDS) / 3f)))
                .rotateX(rad(track(t, 34f, Move(76f, 8f, 9f), slow(106f, 20f, 16f), slow(134f, -9f, 12f), Move(178f, -28f, 3f), Move(183f, -50f, 3f), slow(188f, 20f, 13f), Move(FINDS.toFloat(), -3f, 3f), slow(LEAVES - 2f, -24f, 12f))))
                .rotateZ(rad(track(t, 0f, slow(136f, 9f, 12f), slow(188f, 0f, 12f), *cracks(222f, 44f), slow(LEAVES - 2f, 0f, 10f))))
            // Folded across his chest from when he lands. The left stays there: he only needs one hand for the rest.
            Part.ARM_L -> m.rotateY(rad(track(t, 0f, Move(132f, -50f, 11f), slow(LEAVES - 6f, 0f, 10f))))
                .rotateX(rad(track(t, 5f, Move(132f, -64f, 11f), slow(LEAVES - 6f, 12f, 10f)) + 2f * sway))
                .rotateZ(rad(track(t, 7f, slow(98f, 14f, 14f), slow(116f, 4f, 10f), Move(132f, 0f, 11f), slow(LEAVES - 6f, 26f, 12f)) + 1.5f * sway))
            // Up for the Crown, then straight above him with it, and left there after his head has taken it. It falls dead.
            Part.ARM_R -> if (crown) m.translate(0f, track(t, 0f, Move(CAUGHT - 9f, 2f, 8f), Move(CAUGHT.toFloat(), .8f, 5f), slow(174f, 2f, 16f), Move(236f, 0f, 6f)), 0f)
                .rotateY(rad(track(t, 0f, Move(132f, 50f, 11f), Move(CAUGHT - 9f, 0f, 8f))))
                .rotateX(rad(track(t, 5f, Move(132f, -78f, 11f), Move(CAUGHT - 9f, -176f, 8f), Move(236f, 6f, 9f),
                    slow(BECKONS.toFloat(), -96f, 7f), slow(BECKONS + 7f, -122f, 4f), slow(BECKONS + 11f, -84f, 4f), slow(LEAVES - 2f, 10f, 12f)) - 2f * sway))
                .rotateZ(rad(-track(t, 7f, slow(98f, 14f, 14f), slow(116f, 4f, 10f), Move(132f, 0f, 11f), Move(CAUGHT - 9f, 26f, 8f), slow(174f, 0f, 16f), Move(236f, 5f, 9f), slow(LEAVES - 2f, 26f, 12f)) - 1.5f * sway))
            // Up for a Crown that does not come, down in front of his face, and slowly out at whoever has it.
            else m.translate(0f, track(t, 0f, Move(CAUGHT - 9f, 2f, 8f), slow(188f, 0f, 13f)), 0f)
                .rotateY(rad(track(t, 0f, Move(132f, 50f, 11f), Move(CAUGHT - 9f, 0f, 8f), slow(188f, 24f, 13f), slow(212f, 0f, 22f)) + (toward - facing(t)) * ease(t, 212f, 234f)))
                .rotateX(rad(track(t, 5f, Move(132f, -78f, 11f), Move(CAUGHT - 9f, -176f, 8f), slow(188f, -112f, 13f), slow(212f, -92f, 22f), slow(LEAVES - 2f, 10f, 12f)) - 2f * sway))
                .rotateZ(rad(-track(t, 7f, slow(98f, 14f, 14f), slow(116f, 4f, 10f), Move(132f, 0f, 11f), Move(CAUGHT - 9f, 14f, 8f), slow(188f, 0f, 13f), slow(LEAVES - 2f, 26f, 12f)) - 1.5f * sway))
            // One leg trails while he floats; he comes down on the other, and stands with his weight on it.
            Part.LEG_L -> m.rotateX(rad(track(t, 7f, slow(104f, -14f, 12f), slow(LANDS - 6f, 0f, 8f), slow(LEAVES - 2f, 10f, 12f)) + 3f * sway * (1 - ease(t, 108f, 122f))))
                .rotateZ(rad(track(t, 1f, slow(LANDS.toFloat(), 6f, 8f))))
            Part.LEG_R -> m.rotateX(rad(track(t, -16f, slow(104f, 20f, 12f), slow(LANDS - 4f, 0f, 10f), slow(LEAVES - 2f, 26f, 14f)) - 3f * sway * (1 - ease(t, 108f, 122f))))
                .rotateZ(rad(-track(t, 1f, slow(LANDS.toFloat(), 4f, 8f))))
            Part.EYES -> Unit
            // Falls past him into his hand, is held up over him, and is where his head ends up.
            Part.CROWN -> if (t < CROWNED) m.translate(-11f * (1 - ease(t, 174f, 190f)), 40f * (1 - ((t - 146f) / (CAUGHT - 146f)).coerceIn(0f, 1f).pow(2)) +
                    track(t, 9f, Move(CAUGHT.toFloat(), 7.5f, 4f), Move(CAUGHT + 5f, 9f, 4f), slow(174f, LIFT, 16f)), 0f)
                .rotateY(rad(track(t, 250f, slow(146f, 0f, CAUGHT - 146f))))
        }
    }

    /** Dark until they light. They widen while he stands still, and he does not blink. */
    private fun lid(t: Float): Float = (if (crown) track(t, 0f, Move(EYES_OPEN.toFloat(), 1f, 5f), slow(178f, 1.3f, 18f), Move(CROWNED.toFloat(), 1.6f, 4f), slow(236f, 1.1f, 8f))
        else track(t, 0f, Move(EYES_OPEN.toFloat(), 1f, 5f), slow(186f, .5f, 10f), Move(FINDS.toFloat(), 1.6f, 3f))).coerceIn(.02f, 1.7f)

    /** Brings each box home from where it was hanging, and lets it drift apart again at the end. */
    private fun place(part: Part, t: Float, joint: Matrix4f, tick: Int): Placement {
        val n = part.ordinal
        val position = joint.getTranslation(Vector3f())
        val turn = joint.getNormalizedRotation(Quaternionf())
        val whole = part == Part.EYES || part == Part.CROWN
        val seen = ease(t, part.snapsIn - 16f, part.snapsIn - 6f)
        val away = 1 - ((t - part.snapsIn + 4f) / 5f).coerceIn(0f, 1f).pow(2)
        if (away > 0 && !whole) {
            // It hangs a little way out, turning slowly, then is there within a few ticks.
            val side = when { part.x > 0 -> 1f; part.x < 0 -> -1f; else -> 0f }
            position.add(away * side * 15f, away * (if (part == Part.HEAD) 16f else 5f + 3f * sin(t * .1f + n)), away * (if (side == 0f) -12f else 4f))
            turn.rotateXYZ(away * (.7f + t * .02f), away * side * .9f, away * .5f)
        }
        // The head goes last, still looking down at them.
        val order = when (part) { Part.LEG_L -> 0f; Part.LEG_R -> 1f; Part.ARM_L -> 2f; Part.ARM_R -> 3f; Part.TORSO -> 4f; else -> 6f }
        val gone = ((t - LEAVES - order) / (LENGTH - 3f - LEAVES - order)).coerceIn(0f, 1f).pow(1.6f)
        if (gone > 0) {
            // His face, eyes and Crown leave as one.
            val key = if (part == Part.EYES || part == Part.CROWN) Part.HEAD.ordinal else n
            val out = sin(gone * PI.toFloat()) * 9f; val angle = unit(key, 9) * 2 * PI.toFloat()
            position.add(cos(angle) * out - position.x * gone, 34f * gone, sin(angle) * out - position.z * gone)
            if (key != Part.HEAD.ordinal) turn.rotateXYZ(gone * 5f * (unit(key, 6) - .5f), gone * 4f, 0f)
        }
        // A slipping limb is shoved sideways by whole pixels and smeared. His eyes and Crown go with his head.
        val limb = if (whole) Part.HEAD else part
        val slips = slips(limb, tick); val hard = strength(tick)
        if (slips) position.add(round(jitter(tick, limb.ordinal + 10) * (1.5f + 2f * hard)), 0f, 0f)
        val lost = slips && part.x != 0f && hard > .7f && unit(tick / STEP, n + 40) < .1f
        return Placement(position, turn, if (tick < 1 || tick >= LENGTH - 1 || lost || part == Part.CROWN && !crown) 0f else seen * (1 - gone).pow(.5f),
            if (slips && !whole) 1f + .3f * hard * unit(tick / STEP, n + 20) else 1f)
    }

    /** How open the eyes are at [tick], as a height of their model. */
    fun eyeHeight(tick: Int) = lid(tick.toFloat())

    /** A few crumbs of him that never settle. */
    private fun shard(index: Int, t: Float): Placement {
        val seed = index + 100
        val shown = ease(t, 4f + 6 * index, 16f + 6 * index)
        val gone = ease(t, LEAVES + 2f * index, LENGTH - 2f)
        val angle = 2 * PI.toFloat() * index / SHARDS + t * .022f + gone * 3
        val reach = (11f + 5f * unit(seed, 5)) * (1 - gone)
        val height = 6f + 24f * unit(seed, 6) + 1.5f * sin(t * .08f + index) + 40f * gone
        return Placement(Vector3f(cos(angle) * reach, height, sin(angle) * reach), Quaternionf().rotateXYZ(t * .04f, t * .03f + index, 0f),
            if (t >= LENGTH - 1) 0f else shown * (1 - gone) * (.6f + .5f * unit(seed, 8)))
    }
}
