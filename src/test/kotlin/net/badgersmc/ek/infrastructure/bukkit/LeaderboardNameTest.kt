package net.badgersmc.ek.infrastructure.bukkit

import net.kyori.adventure.text.ComponentIteratorType
import net.kyori.adventure.text.format.TextDecoration
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class LeaderboardNameTest {
    private val plain = PlainTextComponentSerializer.plainText()

    @Test fun `guild legacy hex appears as colors rather than raw leaderboard text`() {
        val label = leaderboardName(LeaderboardRow(3, "&#FFFFFFB&#FF0000ed Nation", 1, false, "guild:g"))
        assertEquals("Bed Nation", plain.serialize(label))
        assertTrue(label.iterator(ComponentIteratorType.DEPTH_FIRST).asSequence()
            .mapNotNull { it.color()?.value() }.toSet().containsAll(setOf(0xffffff, 0xff0000)))
    }

    @Test fun `guild gradient retains style without allowing actions`() {
        val label = leaderboardName(LeaderboardRow(1,
            "<click:run_command:'/example'><gradient:#a94100:#ffdd33>Enthusiast</gradient></click>", 1, false, "guild:g"))
        val nodes = label.iterator(ComponentIteratorType.DEPTH_FIRST).asSequence().toList()
        assertTrue(plain.serialize(label).contains("Enthusiast"))
        assertTrue(!plain.serialize(label).contains("<gradient"))
        assertTrue(nodes.none { it.clickEvent() != null })
    }

    @Test fun `plain names remain literal and viewer highlight is unchanged`() {
        val guild = leaderboardName(LeaderboardRow(3, "R & D", 1, false, "guild:g"))
        assertEquals("R & D", plain.serialize(guild))
        assertEquals(MenuStyle.CREAM, guild.color())
        val viewer = leaderboardName(LeaderboardRow(1, "FainNeito", 2, true, "solo:p"))
        assertEquals("FainNeito", plain.serialize(viewer))
        assertEquals(MenuStyle.GOLD, viewer.color())
        assertEquals(TextDecoration.State.TRUE, viewer.decoration(TextDecoration.BOLD))
    }
}