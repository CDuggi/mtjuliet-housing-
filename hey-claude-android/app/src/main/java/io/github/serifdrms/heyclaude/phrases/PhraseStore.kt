package io.github.serifdrms.heyclaude.phrases

import android.content.Context
import androidx.core.content.edit
import io.github.serifdrms.heyclaude.wakeword.VoiceProfile
import java.io.File

/** The owner's phrases and their voice samples, in the app's private storage. */
class PhraseStore(context: Context) {

    private val app = context.applicationContext
    private val prefs = app.getSharedPreferences("phrases", Context.MODE_PRIVATE)

    fun all(): List<Phrase> = prefs.getString(KEY, null)?.let(Phrase::decode) ?: listOf(Phrase.HOME)

    fun find(id: String): Phrase? = all().firstOrNull { it.id == id }

    fun add(phrase: Phrase) = save(all() + phrase)

    fun remove(phrase: Phrase) {
        profile(phrase).delete()
        save(all().filter { it.id != phrase.id })
    }

    fun profile(phrase: Phrase) = VoiceProfile(File(app.filesDir, phrase.fileName))

    fun wakeWordProfile() = VoiceProfile(File(app.filesDir, VoiceProfile.FILE_NAME))

    private fun save(phrases: List<Phrase>) = prefs.edit { putString(KEY, Phrase.encode(phrases)) }

    private companion object {
        const val KEY = "list"
    }
}
