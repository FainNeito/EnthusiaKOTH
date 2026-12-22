package net.badgersmc.ek.application

import net.badgersmc.ek.domain.KothEvent
import net.badgersmc.ek.infrastructure.i18n.WatcherWords
import org.bukkit.entity.Player

/** What makes the Crown KOTH look and sound like the Watcher's rather than like any other KOTH. Null for the others. */
interface CrownTheme {
    val words: WatcherWords
    /** An unsettled title: [big] over [small], letter by letter. */
    fun title(viewers: List<Player>, big: String, small: String)
    /** The hill as somebody wins it, in place of fireworks. */
    fun won(event: KothEvent, viewers: List<Player>)
    /** Called every second of the match with everyone at the arena; now and then one of them is spoken to. */
    fun whisper(event: KothEvent, near: List<Player>)
}
