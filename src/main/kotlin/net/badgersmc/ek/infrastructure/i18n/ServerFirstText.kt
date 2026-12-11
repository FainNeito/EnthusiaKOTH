package net.badgersmc.ek.infrastructure.i18n

import net.badgersmc.ek.domain.ServerFirst
import net.badgersmc.ek.domain.TeamMode
import net.badgersmc.ek.infrastructure.bukkit.MenuStyle
import net.badgersmc.ek.infrastructure.bukkit.TextWidth
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.event.HoverEvent
import java.time.ZoneId

/** Literal components keep names out of markup and remain readable with older installed language files. */
internal fun ServerFirst.serverFirstAnnouncement(arena: String): Component {
    val kind = if (winner.mode == TeamMode.GUILD) "guild" else "solo player"
    return MenuStyle.hint("SERVER FIRST  |  ")
        .append(MenuStyle.text(displayName(null)))
        .append(MenuStyle.text(" is the first $kind to win a KOTH!  "))
        .append(MenuStyle.hint(title))
        .append(MenuStyle.text("  |  ")).append(arena.arenaComponent())
}

internal fun ServerFirst.serverFirstLine(current: String?, zone: ZoneId): Component {
    val full = displayName(current)
    val label = title + "  |  "
    val limit = 232 - TextWidth.of(label)
    var name = full
    if (TextWidth.of(full) > limit) {
        val clipped = StringBuilder()
        for (cluster in Regex("\\X").findAll(full)) {
            if (TextWidth.of(clipped.toString() + cluster.value + "...") > limit) break
            clipped.append(cluster.value)
        }
        name = clipped.toString() + "..."
    }
    val slot = if (winner.mode == TeamMode.GUILD) "guild" else "solo"
    val detail = "First $slot KOTH win on the server\n$full  |  " + wonAt.atZone(zone).toLocalDate()
    return MenuStyle.hint(label).append(MenuStyle.text(name)).hoverEvent(HoverEvent.showText(MenuStyle.text(detail)))
}
