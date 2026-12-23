package io.github.serifdrms.heyclaude.service

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

sealed interface ListenerStatus {
    data object Stopped : ListenerStatus
    data object Listening : ListenerStatus
    data object PausedLocked : ListenerStatus
    data object PausedCooldown : ListenerStatus
    data object PausedMicBusy : ListenerStatus
    data object RetryingMic : ListenerStatus
    data class Error(val reason: ErrorReason, val detail: String? = null) : ListenerStatus

    val isRunning: Boolean get() = this != Stopped && this !is Error
}

enum class ErrorReason { MODELS, MICROPHONE, PERMISSION }

/** The last phrase that was recognised, and whether its action is known to have worked. */
data class LastHeard(val phrase: String, val worked: Boolean, val atMillis: Long = System.currentTimeMillis())

/** Shared between the service and the UI; both live in the same process. */
object ListenerState {
    private val _status = MutableStateFlow<ListenerStatus>(ListenerStatus.Stopped)
    val status: StateFlow<ListenerStatus> = _status.asStateFlow()

    private val _level = MutableStateFlow(0f)
    val level: StateFlow<Float> = _level.asStateFlow()

    private val _phrases = MutableStateFlow<List<String>>(emptyList())
    val phrases: StateFlow<List<String>> = _phrases.asStateFlow()

    private val _voiceLevel = MutableStateFlow(0f)
    val voiceLevel: StateFlow<Float> = _voiceLevel.asStateFlow()

    /** Best phrase match of the last few seconds, held so it can be read after speaking. */
    private val _phrasePeak = MutableStateFlow(0f)
    val phrasePeak: StateFlow<Float> = _phrasePeak.asStateFlow()
    private var peakAt = 0L

    private val _lastHeard = MutableStateFlow<LastHeard?>(null)
    val lastHeard: StateFlow<LastHeard?> = _lastHeard.asStateFlow()

    internal fun setLastHeard(value: LastHeard) {
        _lastHeard.value = value
    }

    internal fun setStatus(value: ListenerStatus) {
        _status.value = value
        if (value != ListenerStatus.Listening) {
            _level.value = 0f
            _voiceLevel.value = 0f
        }
    }

    internal fun setLevel(value: Float, voice: Float, phrase: Float) {
        val now = System.currentTimeMillis()
        if (phrase >= _phrasePeak.value || now - peakAt > PEAK_HOLD_MS) {
            _phrasePeak.value = phrase
            peakAt = now
        }
        _level.value = value
        _voiceLevel.value = voice
    }

    internal fun setPhrases(value: List<String>) {
        _phrases.value = value
    }

    private const val PEAK_HOLD_MS = 5_000L
}
