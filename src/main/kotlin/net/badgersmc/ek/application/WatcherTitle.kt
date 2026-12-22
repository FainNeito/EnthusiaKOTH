package net.badgersmc.ek.application

import net.badgersmc.ek.infrastructure.i18n.WatcherWords
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.TextDecoration.BOLD
import net.kyori.adventure.text.format.TextDecoration.OBFUSCATED
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.sin

/**
 * A title that does not hold still: letters come out of static one at a time, stand, and now and then one is wrong for a
 * moment. Works on any client. Pure: the same tick always gives the same text.
 */
object WatcherTitle {
    const val STEP = 2
    const val LENGTH = 70
    private const val SETTLES = 24

    /** [text] as it looks [tick] ticks in. [loud] is the big line. */
    fun frame(text: String, tick: Int, loud: Boolean): Component {
        val letters = text.map { it }
        val out = Component.text()
        letters.forEachIndexed { i, letter ->
            val seed = i + if (loud) 0 else 400
            if (letter == ' ') { out.append(Component.space()); return@forEachIndexed }
            val hidden = tick < unit(seed, 3) * SETTLES || tick > LENGTH - 8 && unit(seed, 5) < (tick - LENGTH + 8) / 8f
            val wrong = !hidden && tick < LENGTH - 8 && unit(tick / 4, seed + 11) < .035f
            val style = WatcherWords.trembling(if (loud || wrong) WatcherWords.WOUND else WatcherWords.SHIVER)
                .decoration(OBFUSCATED, hidden || wrong).decoration(BOLD, loud)
            out.append(Component.text(letter.toString(), if (hidden) style.color(WatcherWords.ASH) else style))
        }
        return out.build()
    }

    private fun unit(a: Int, b: Int): Float { val v = sin(a * 12.9898 + b * 78.233) * 43758.5453; return abs(v - floor(v)).toFloat() }
}
