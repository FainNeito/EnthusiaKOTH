package net.badgersmc.ek.infrastructure.bukkit

import org.bukkit.Bukkit
import org.bukkit.entity.Player
import org.enthusia.tags.TagService

/** Tags owns the private sample and its navigation guard. KOTH only rebuilds its own views. */
internal object KothPreview {
    fun tag(player: Player, id: String, resume: () -> Unit) {
        play(player, 48L, resume) { service ->
            val tag = service?.registry?.get(id) ?: return@play false
            if (!service.canSample(player, tag)) return@play false
            service.previewTags(player, listOf(tag))
            true
        }
    }

    fun cosmetic(player: Player, id: String, index: Int, resume: () -> Unit) {
        play(player, 40L, resume) { it?.previewKothCosmetic(player, id, index) == true }
    }

    fun guild(player: Player, id: String, resume: () -> Unit, show: (String) -> Unit) {
        play(player, if (id == "dynasty") 57L else 40L, resume) {
            player.closeInventory()
            show(id)
            true
        }
    }

    private fun play(player: Player, ticks: Long, resume: () -> Unit, sample: (TagService?) -> Boolean) {
        val service = try {
            Bukkit.getServicesManager().load(TagService::class.java)
        } catch (_: NoClassDefFoundError) { null }
        var started = false
        var shown = false
        val play = Runnable {
            started = true
            shown = sample(service)
        }
        try {
            if (service == null) play.run() else try {
                service.previewMenu(player, ticks, play, Runnable { if (shown) resume() })
            } catch (legacy: NoSuchMethodError) {
                // A rolling update with the old provider can still play, just not auto-return.
                if (started) throw legacy
                play.run()
            }
        } catch (_: LinkageError) {
            shown = false
        } catch (_: RuntimeException) {
            shown = false
        }
        if (!shown) player.sendMessage(MenuStyle.text("Preview unavailable. Check your Tags and Cosmetics access."))
    }
}
