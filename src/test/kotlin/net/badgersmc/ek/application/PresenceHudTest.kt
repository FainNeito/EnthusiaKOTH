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

    @Test fun scoreFeedback() {
        assertEquals("GUILD  •  24 pts  •  +1/s", plain.serialize(PresenceHud.score(true, 24)))
        assertEquals("SOLO  •  1 pt  •  +1/s", plain.serialize(PresenceHud.score(false, 1)))
        assertEquals("GUILD  •  Ineligible to score", plain.serialize(PresenceHud.score(true, null)))
    }
}
