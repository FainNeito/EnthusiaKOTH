package net.badgersmc.ek.infrastructure.i18n

import io.mockk.every
import io.mockk.mockk
import net.badgersmc.ek.application.WatcherTitle
import net.badgersmc.nexus.i18n.LangService
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.TextComponent
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer
import org.bukkit.configuration.file.YamlConfiguration
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.File
import kotlin.random.Random

class WatcherWordsTest {
    private val yaml = YamlConfiguration.loadConfiguration(File("src/main/resources/lang/en_US.yml"))
    /** A saved language file from before these messages existed: Nexus answers a missing key with the key. */
    private val old = mockk<LangService>().also { lang ->
        every { lang.raw(any()) } answers { firstArg() }
        every { lang.msg("prefix") } returns Component.text("[KOTH] ")
    }
    private val words = WatcherWords(old, Random(3))
    private fun plain(component: Component) = PlainTextComponentSerializer.plainText().serialize(component)
    private fun all(component: Component): List<Component> = listOf(component) + component.children().flatMap(::all)

    @Test fun `every line reads cleanly and says everything the usual one does`() {
        val placeholder = Regex("<([a-z_]+)>")
        val styles = setOf("eye", "bone", "blood", "ochre", "ash", "shiver", "wound")
        val keys = yaml.getConfigurationSection("watcher")!!.getKeys(true).filter { yaml.isString("watcher.$it") }
        assertTrue(keys.size > 30)
        for (key in keys) for (row in yaml.getString("watcher.$key")!!.lines().filter { it.isNotBlank() }) {
            val named = placeholder.findAll(row).map { it.groupValues[1] }.toSet() - styles
            val shown = plain(words.render(row, *named.map { it to "[$it]" }.toTypedArray()))
            assertFalse('<' in shown || '>' in shown, "$key: $shown")
            named.forEach { assertTrue("[$it]" in shown, "$key lost $it") }
            // The start location, the time left, who and where: the mood must never cost a player information.
            val usual = yaml.getString(key) ?: continue
            if (key.endsWith("title")) continue
            val needed = placeholder.findAll(usual).map { it.groupValues[1] }.toSet() - setOf("prefix", "bold")
            assertTrue(named.containsAll(needed - if (key.endsWith("contested")) setOf("koth_name") else emptySet()), "$key says $named, not $needed")
        }
    }

    @Test fun `an old saved language file still gets every line, and other messages keep their prefix`() {
        assertTrue(words.has("watcher.koth.capture") && !words.has("watcher.koth.nothing"))
        assertTrue("Glacier" in plain(words.line("watcher.koth.capture", "captured" to "Glacier", "koth_name" to "Summit")))
        assertTrue(plain(words.line("crown.announce-challenge", "arena" to "Summit")).startsWith("[KOTH] "))
        // A name is never read as markup.
        assertTrue("<red>x" in plain(words.line("watcher.koth.capture", "captured" to "<red>x", "koth_name" to "Summit")))
    }

    @Test fun `trembling text carries exactly what the shader looks for`() {
        val shaken = all(words.render("<bone>calm <shiver>one</shiver> <wound>two")).filterIsInstance<TextComponent>()
        fun style(text: String) = shaken.first { text in it.content() }.style()
        assertEquals(WatcherWords.SHIVER, style("one").color()); assertEquals(WatcherWords.SHADOW, style("one").shadowColor())
        assertEquals(WatcherWords.WOUND, style("two").color()); assertEquals(WatcherWords.SHADOW, style("two").shadowColor())
        val shader = File("resource-pack/crown-text/watcher_tremble.glsl").readText()
        for (color in listOf(WatcherWords.SHIVER, WatcherWords.WOUND)) assertTrue("ivec3(${color.red()}, ${color.green()}, ${color.blue()})" in shader)
        assertTrue("ivec3(${WatcherWords.SHADOW.red()}, ${WatcherWords.SHADOW.green()}, ${WatcherWords.SHADOW.blue()})" in shader)
    }

    @Test fun `a title comes out of static, can be read, and goes`() {
        val text = "don't take it off"
        for (tick in 0..WatcherTitle.LENGTH) assertEquals(text, plain(WatcherTitle.frame(text, tick, false)))
        fun hidden(tick: Int) = all(WatcherTitle.frame(text, tick, false)).count { it.style().hasDecoration(net.kyori.adventure.text.format.TextDecoration.OBFUSCATED) }
        assertTrue(hidden(0) > 8); assertTrue((26..58).all { hidden(it) <= 3 }); assertTrue(hidden(WatcherTitle.LENGTH) > 8)
    }
}
