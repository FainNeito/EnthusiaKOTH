package net.badgersmc.ek.infrastructure.i18n

import net.badgersmc.nexus.i18n.LangService
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.ShadowColor
import net.kyori.adventure.text.format.Style
import net.kyori.adventure.text.format.TextColor
import net.kyori.adventure.text.minimessage.MiniMessage
import net.kyori.adventure.text.minimessage.tag.Tag
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer
import org.bukkit.configuration.file.YamlConfiguration
import kotlin.random.Random

/**
 * How the Crown KOTH talks: in the Watcher's colours, and partly in his words. A line in the lang file may hold several
 * versions, one per row, and one is picked each time. Text inside `<shiver>` and `<wound>` trembles for players whose
 * pack holds resource-pack/crown-text; the exact colours below are what its shader looks for. To everyone else it is
 * ordinary coloured text.
 */
class WatcherWords(private val lang: LangService, private val random: Random = Random.Default) {
    /** The lang file's own text for [key], or the bundled one when a saved file is older than this message. */
    private fun template(key: String): String? =
        lang.raw(key).takeUnless { it == key || it.isBlank() } ?: bundled.getString(key)

    fun has(key: String) = template(key) != null

    fun line(key: String, vararg values: Pair<String, Any?>): Component {
        val rows = (template(key) ?: return Component.text(key)).lines().filter { it.isNotBlank() }
        return render(rows.random(random), *values)
    }

    /** One version of [key] with its tags taken off, for titles that style each letter themselves. */
    fun plain(key: String, vararg values: Pair<String, Any?>): String =
        PlainTextComponentSerializer.plainText().serialize(line(key, *values))

    fun render(text: String, vararg values: Pair<String, Any?>): Component = mini.deserialize(text, TAGS,
        TagResolver.resolver("prefix") { _, _ -> Tag.selfClosingInserting(lang.msg("prefix")) },
        TagResolver.resolver(values.map { (name, value) -> Placeholder.component(name, value as? Component ?: Component.text(value.toString())) }))

    companion object {
        private val mini = MiniMessage.miniMessage()
        /** His skin and sleeve, his coat, the gold on his shoulder, and the grey of his mask. */
        val BONE: TextColor = TextColor.color(0xD0C6A4)
        val BLOOD: TextColor = TextColor.color(0xA63A2B)
        val OCHRE: TextColor = TextColor.color(0xC9A23F)
        val ASH: TextColor = TextColor.color(0x857D6C)
        /** Only these two colours tremble, with this shadow. Change them here and in resource-pack/crown-text together. */
        val SHIVER: TextColor = TextColor.color(0xDCD3B3)
        val WOUND: TextColor = TextColor.color(0xC4382C)
        val SHADOW: ShadowColor = ShadowColor.shadowColor(0xFF240A07.toInt())

        private val TAGS = TagResolver.resolver(
            tag("bone", Style.style(BONE)), tag("blood", Style.style(BLOOD)), tag("ochre", Style.style(OCHRE)), tag("ash", Style.style(ASH)),
            tag("shiver", trembling(SHIVER)), tag("wound", trembling(WOUND)),
            TagResolver.resolver("eye", Tag.selfClosingInserting(Component.text("\u25C9 ", BLOOD))),
        )
        /** How far the capture has come: the part that is taken trembles. */
        fun bar(progress: Double, character: String, length: Int): Component {
            val filled = (progress * length).toInt().coerceIn(0, length)
            return Component.text().append(Component.text(character.repeat(filled), trembling(WOUND)))
                .append(Component.text(character.repeat(length - filled), ASH)).build()
        }

        fun trembling(color: TextColor): Style = Style.style().color(color).shadowColor(SHADOW).build()
        private fun tag(name: String, style: Style) = TagResolver.resolver(name, Tag.styling { it.merge(style) })

        private val bundled by lazy {
            checkNotNull(WatcherWords::class.java.getResourceAsStream("/lang/en_US.yml")).reader(Charsets.UTF_8).use { YamlConfiguration.loadConfiguration(it) }
        }
    }
}
