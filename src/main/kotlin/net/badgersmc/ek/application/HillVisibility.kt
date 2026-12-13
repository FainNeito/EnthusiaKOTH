package net.badgersmc.ek.application

import org.bukkit.GameMode
import org.bukkit.entity.Player

internal fun Player.subjectToHillVisibility() =
    (gameMode == GameMode.SURVIVAL || gameMode == GameMode.ADVENTURE) &&
        getMetadata("vanished").none { it.asBoolean() }
