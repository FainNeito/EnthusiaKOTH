package net.badgersmc.ek.application

import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class PresenceHudTest {
    private val plain = PlainTextComponentSerializer.plainText()

    @Test fun compactStandings() {
        val bar = PresenceHud.standings("24s", listOf("Glacier" to 18, "Summit" to 12, "Alpine" to 9, "Extra" to 2))
        assertEquals("24s  •  #1 Glacier 18  •  #2 Summit 12  •  #3 Alpine 9", plain.serialize(bar))
        assertTrue(bar.children().mapNotNull { it.color() }.distinct().size >= 4)
    }

    @Test fun literalNamesAndOvertime() {
        val bar = PresenceHud.standings("OVERTIME • 1m 20s", listOf("<red>" to 8, "A".repeat(32) to 7))
        assertEquals("OVERTIME • 1m 20s  •  #1 <red> 8  •  #2 AAAAAAAAA… 7", plain.serialize(bar))
    }

    @Test fun formattedGuildsCountOnlyVisibleCharacters() {
        val bar = PresenceHud.standings("42s", listOf(
            "<gradient:#ff0000:#0000ff>Enthusiast</gradient>" to 51,
            "<color:#55ff55><bold>IceBreakers</bold></color>" to 9), guild = true)
        assertEquals("42s  •  #1 Enthusiast 51  •  #2 IceBreake… 9", plain.serialize(bar))
        val colors = bar.iterator(net.kyori.adventure.text.ComponentIteratorType.DEPTH_FIRST)
            .asSequence().mapNotNull { it.color()?.value() }.toSet()
        assertTrue(colors.containsAll(setOf(0xff0000, 0x0000ff, 0x55ff55)))
    }

    @Test fun guildStylesCannotAddActionsAndKeepWholeCodePoints() {
        val label = PresenceHud.teamLabel("<click:run_command:'/test'><red>Tag</red></click>", true)
        assertFalse(label.iterator(net.kyori.adventure.text.ComponentIteratorType.DEPTH_FIRST)
            .asSequence().any { it.clickEvent() != null })
        val bar = PresenceHud.standings("1s", listOf("<bold>12345678🌟AB</bold>" to 2), guild = true)
        assertEquals("1s  •  #1 12345678🌟… 2", plain.serialize(bar))
    }

    @Test fun mixedLegacyAndMiniMessageTagsRemainReadable() {
        assertEquals("R & D", plain.serialize(PresenceHud.teamLabel("R & D", true)))
        assertEquals("Frost", plain.serialize(PresenceHud.teamLabel("§a<bold>Frost</bold>", true)))
    }

    @Test fun scoreFeedback() {
        assertEquals("GUILD  •  24 pts  •  +1/s", plain.serialize(PresenceHud.score(true, 24)))
        assertEquals("SOLO  •  1 pt  •  +1/s", plain.serialize(PresenceHud.score(false, 1)))
        assertEquals("GUILD  •  Ineligible to score", plain.serialize(PresenceHud.score(true, null)))
    }
}
