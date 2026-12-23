package io.github.serifdrms.heyclaude.settings

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import io.github.serifdrms.heyclaude.launch.LaunchMethod
import io.github.serifdrms.heyclaude.wakeword.VoiceMatcher
import io.github.serifdrms.heyclaude.wakeword.WakeWordDetector

enum class LockedListening { OFF, CHARGING, ALWAYS }

class AppSettings(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences("settings", Context.MODE_PRIVATE)

    var threshold: Float
        get() = prefs.getFloat(KEY_THRESHOLD, WakeWordDetector.DEFAULT_THRESHOLD)
        set(value) = prefs.edit { putFloat(KEY_THRESHOLD, value.coerceIn(MIN_THRESHOLD, MAX_THRESHOLD)) }

    var launchMethod: LaunchMethod
        get() = prefs.getString(KEY_LAUNCH_METHOD, null)
            ?.let { name -> LaunchMethod.entries.firstOrNull { it.name == name } }
            ?: LaunchMethod.ASSIST_KEY
        set(value) = prefs.edit { putString(KEY_LAUNCH_METHOD, value.name) }

    /** How long to stay quiet after a detection, so Claude gets the microphone to itself. */
    var cooldownSeconds: Int
        get() = prefs.getInt(KEY_COOLDOWN, DEFAULT_COOLDOWN)
        set(value) = prefs.edit { putInt(KEY_COOLDOWN, value.coerceIn(MIN_COOLDOWN, MAX_COOLDOWN)) }

    /** How closely speech has to match the owner's samples. Only used with a voice profile. */
    var voiceThreshold: Float
        get() = prefs.getFloat(KEY_VOICE_THRESHOLD, VoiceMatcher.DEFAULT_THRESHOLD)
        set(value) = prefs.edit {
            putFloat(KEY_VOICE_THRESHOLD, value.coerceIn(MIN_VOICE_THRESHOLD, MAX_VOICE_THRESHOLD))
        }

    /** How closely speech has to match one of the owner's own phrases. */
    var phraseThreshold: Float
        get() = prefs.getFloat(KEY_PHRASE_THRESHOLD, VoiceMatcher.DEFAULT_THRESHOLD)
        set(value) = prefs.edit {
            putFloat(KEY_PHRASE_THRESHOLD, value.coerceIn(MIN_VOICE_THRESHOLD, MAX_VOICE_THRESHOLD))
        }

    var lockedListening: LockedListening
        get() = prefs.getString(KEY_LOCKED, null)
            ?.let { name -> LockedListening.entries.firstOrNull { it.name == name } }
            ?: LockedListening.OFF
        set(value) = prefs.edit { putString(KEY_LOCKED, value.name) }

    /** Type the saved PIN when a phrase is recognised on a locked phone. */
    var voiceUnlock: Boolean
        get() = prefs.getBoolean(KEY_VOICE_UNLOCK, false)
        set(value) = prefs.edit { putBoolean(KEY_VOICE_UNLOCK, value) }

    var unlockFailures: Int
        get() = prefs.getInt(KEY_UNLOCK_FAILURES, 0)
        set(value) = prefs.edit { putInt(KEY_UNLOCK_FAILURES, value) }

    var vibrate: Boolean
        get() = prefs.getBoolean(KEY_VIBRATE, true)
        set(value) = prefs.edit { putBoolean(KEY_VIBRATE, value) }

    /** Skip the neural networks while the room is quiet. */
    var batterySaver: Boolean
        get() = prefs.getBoolean(KEY_BATTERY_SAVER, true)
        set(value) = prefs.edit { putBoolean(KEY_BATTERY_SAVER, value) }

    /** True from the moment listening is started until the user stops it; survives reboots. */
    var wantsListening: Boolean
        get() = prefs.getBoolean(KEY_WANTS_LISTENING, false)
        set(value) = prefs.edit { putBoolean(KEY_WANTS_LISTENING, value) }

    private var changeListener: SharedPreferences.OnSharedPreferenceChangeListener? = null

    /** Lets the running service pick up changes without a restart. */
    fun onChanged(block: (() -> Unit)?) {
        changeListener?.let(prefs::unregisterOnSharedPreferenceChangeListener)
        changeListener = block?.let { callback ->
            SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> callback() }.also(prefs::registerOnSharedPreferenceChangeListener)
        }
    }

    companion object {
        private const val KEY_THRESHOLD = "threshold"
        private const val KEY_LAUNCH_METHOD = "launch_method"
        private const val KEY_COOLDOWN = "cooldown_seconds"

        private const val KEY_VOICE_THRESHOLD = "voice_threshold"
        private const val KEY_PHRASE_THRESHOLD = "phrase_threshold"
        private const val KEY_LOCKED = "locked_listening"
        private const val KEY_VOICE_UNLOCK = "voice_unlock"
        private const val KEY_UNLOCK_FAILURES = "unlock_failures"

        /** Match needed before the PIN is typed; stricter than the normal setting. */
        const val UNLOCK_THRESHOLD = 0.84f
        private const val KEY_VIBRATE = "vibrate"
        private const val KEY_BATTERY_SAVER = "battery_saver"
        private const val KEY_WANTS_LISTENING = "wants_listening"


        const val MIN_VOICE_THRESHOLD = 0.6f
        const val MAX_VOICE_THRESHOLD = 0.95f
        const val MIN_THRESHOLD = 0.1f
        const val MAX_THRESHOLD = 0.9f
        const val DEFAULT_COOLDOWN = 10
        const val MIN_COOLDOWN = 3
        const val MAX_COOLDOWN = 60
    }
}
