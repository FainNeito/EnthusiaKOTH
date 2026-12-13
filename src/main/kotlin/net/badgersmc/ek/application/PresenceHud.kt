package net.badgersmc.ek.application

import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.TextColor
import net.kyori.adventure.text.format.TextDecoration.BOLD

internal object PresenceHud {
    private val gold = TextColor.color(0xffcf1f)
    private val cream = TextColor.color(0xfff6e0)
    private val coral = TextColor.color(0xff6649)
    private val ranks = listOf(gold, TextColor.color(0xd6e3ee), TextColor.color(0xf59956))
    private val divider = Component.text("  •  ", TextColor.color(0xbfae98))

    fun standings(time: String, leaders: List<Pair<String, Int>>): Component {
        val bar = Component.text()
        if (time.startsWith("OVERTIME • ")) {
            bar.append(Component.text("OVERTIME", coral, BOLD))
                .append(Component.text(" • ", TextColor.color(0xbfae98)))
        }
        bar.append(Component.text(time.removePrefix("OVERTIME • "), gold))
        leaders.take(ranks.size).forEachIndexed { i, (name, points) ->
            val short = if (name.codePointCount(0, name.length) > 10)
                name.substring(0, name.offsetByCodePoints(0, 9)) + "…" else name
            bar.append(divider).append(Component.text("#${i + 1}", ranks[i], BOLD))
                .append(Component.text(" $short ", cream)).append(Component.text(points, gold))
        }
        return bar.build()
    }

    fun score(guild: Boolean, points: Int?): Component {
        val line = Component.text().append(Component.text(if (guild) "GUILD" else "SOLO", gold, BOLD))
            .append(divider)
        if (points == null) return line.append(Component.text("Ineligible to score", coral)).build()
        return line.append(Component.text("$points " + if (points == 1) "pt" else "pts", cream))
            .append(divider).append(Component.text("+1/s", gold, BOLD)).build()
    }
}
