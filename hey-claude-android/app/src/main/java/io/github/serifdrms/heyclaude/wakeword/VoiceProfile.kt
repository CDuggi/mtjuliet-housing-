package io.github.serifdrms.heyclaude.wakeword

import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.IOException

/**
 * Stores the owner's voice samples in the app's private folder.
 * Only the numeric embeddings are kept. The recordings themselves are never written anywhere.
 */
class VoiceProfile(private val file: File) {

    fun exists(): Boolean = file.exists()

    fun delete() {
        file.delete()
    }

    fun save(templates: List<Array<FloatArray>>) {
        val temp = File(file.path + ".tmp")
        DataOutputStream(temp.outputStream().buffered()).use { out ->
            out.writeInt(FORMAT)
            out.writeInt(templates.size)
            templates.forEach { t -> t.forEach { row -> row.forEach(out::writeFloat) } }
        }
        if (!temp.renameTo(file)) throw IOException("Could not save the voice profile")
    }

    /** Null if there is no profile or it can't be read. */
    fun load(): VoiceMatcher? {
        if (!file.exists()) return null
        return try {
            DataInputStream(file.inputStream().buffered()).use { input ->
                if (input.readInt() != FORMAT) return null
                val count = input.readInt()
                if (count !in 1..MAX_TEMPLATES) return null
                VoiceMatcher(
                    List(count) {
                        Array(VoiceMatcher.WINDOW) { FloatArray(FeatureExtractor.EMBEDDING_SIZE) { input.readFloat() } }
                    },
                )
            }
        } catch (e: IOException) {
            null
        }
    }

    companion object {
        const val FILE_NAME = "voice_profile.bin"
        private const val FORMAT = 0x48435631 // "HCV1"
        private const val MAX_TEMPLATES = 16
    }
}
