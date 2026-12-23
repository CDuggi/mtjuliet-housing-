package io.github.serifdrms.heyclaude.phrases

import java.net.URLDecoder
import java.net.URLEncoder

enum class PhraseAction { NAVIGATE, OPEN_APP, DEVICE }

/**
 * A phrase the owner says by itself to do something on the phone.
 *
 * @param target an address for [PhraseAction.NAVIGATE], a package name for [PhraseAction.OPEN_APP],
 *   a [DeviceAction] name for [PhraseAction.DEVICE]
 * @param targetLabel what to show for [target]
 */
data class Phrase(
    val id: String,
    val text: String,
    val action: PhraseAction,
    val target: String,
    val targetLabel: String = target,
) {
    val deviceAction: DeviceAction?
        get() = if (action == PhraseAction.DEVICE) DeviceAction.entries.firstOrNull { it.name == target } else null

    val fileName: String get() = "phrase_$id.bin"

    companion object {
        /** Google Maps resolves "home" to the Home address saved in Maps. */
        val HOME = Phrase("home", "Take me home", PhraseAction.NAVIGATE, "home", "Home saved in Google Maps")
        const val MAX_PHRASES = 12

        fun encode(phrases: List<Phrase>): String = phrases.joinToString("\n") { p ->
            listOf(p.id, p.text, p.action.name, p.target, p.targetLabel)
                .joinToString("&") { URLEncoder.encode(it, "UTF-8") }
        }

        /** Skips lines that can't be read. */
        fun decode(stored: String): List<Phrase> = stored.lines().mapNotNull { line ->
            val f = line.split("&").map { URLDecoder.decode(it, "UTF-8") }
            val action = PhraseAction.entries.firstOrNull { it.name == f.getOrNull(2) }
            if (f.size == 5 && action != null) Phrase(f[0], f[1], action, f[3], f[4]) else null
        }
    }
}
