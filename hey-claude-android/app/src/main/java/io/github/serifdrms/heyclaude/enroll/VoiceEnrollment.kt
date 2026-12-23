package io.github.serifdrms.heyclaude.enroll

import android.content.Context
import android.util.Log
import io.github.serifdrms.heyclaude.audio.MicCapture
import io.github.serifdrms.heyclaude.wakeword.SampleResult
import io.github.serifdrms.heyclaude.wakeword.VoiceProfile
import io.github.serifdrms.heyclaude.wakeword.VoiceSample
import io.github.serifdrms.heyclaude.wakeword.WakeWordEngine
import io.github.serifdrms.heyclaude.wakeword.rms
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import kotlin.concurrent.thread

enum class RetryReason { QUIET, LONG, EARLY, DIFFERENT }

sealed interface EnrollState {
    data object Idle : EnrollState
    data class GetReady(val sample: Int, val retry: RetryReason?) : EnrollState
    data class Speak(val sample: Int) : EnrollState
    data object Done : EnrollState
    data object Failed : EnrollState

    /** Sounds like a phrase that is already in use, so the app would mix them up. */
    data object TooSimilar : EnrollState
}

/**
 * Records the owner saying a phrase a few times and stores a voice profile.
 * The audio stays in memory for a few seconds and is dropped once its embeddings are computed.
 */
class VoiceEnrollment(
    context: Context,
    private val profile: VoiceProfile,
    private val others: () -> List<VoiceProfile> = { emptyList() },
) {

    private val app = context.applicationContext
    private val _state = MutableStateFlow<EnrollState>(EnrollState.Idle)
    val state: StateFlow<EnrollState> = _state.asStateFlow()

    @Volatile private var worker: Thread? = null

    val isActive: Boolean get() = worker != null

    /** [onFinished] runs on the worker thread once the microphone is free again. */
    fun start(onFinished: () -> Unit) {
        if (worker != null) return
        _state.value = EnrollState.GetReady(1, null)
        worker = thread(name = "voice-enrollment") {
            try {
                _state.value = record()
            } catch (e: InterruptedException) {
                _state.value = EnrollState.Idle
            } catch (e: Exception) {
                Log.e(TAG, "Enrollment failed", e)
                _state.value = EnrollState.Failed
            } finally {
                worker = null
                onFinished()
            }
        }
    }

    fun cancel() {
        worker?.interrupt()
    }

    private fun record(): EnrollState {
        val queue = LinkedBlockingQueue<ShortArray>()
        val micError = AtomicReference<Throwable>()
        val mic = MicCapture(app, onChunk = { queue.put(it.copyOf()) }, onError = micError::set)
        val engine = WakeWordEngine.load(app, threshold = 1f)
        try {
            mic.start()
            val accepted = mutableListOf<Array<FloatArray>>()
            var retry: RetryReason? = null
            var attempts = 0
            while (accepted.size < SAMPLES) {
                if (++attempts > MAX_ATTEMPTS) return EnrollState.Failed
                val number = accepted.size + 1
                _state.value = EnrollState.GetReady(number, retry)
                // Time to read the screen, and for the last sample to die away.
                Thread.sleep(PAUSE_MS)
                queue.clear()

                engine.extractor.reset()
                val embeddings = mutableListOf<FloatArray>()
                val levels = mutableListOf<Float>()
                repeat(QUIET_CHUNKS + SPEECH_CHUNKS) { index ->
                    if (index == QUIET_CHUNKS) _state.value = EnrollState.Speak(number)
                    val chunk = queue.poll(2, TimeUnit.SECONDS)
                        ?: throw IllegalStateException("No audio from the microphone", micError.get())
                    engine.extractor.accept(chunk)
                    embeddings += requireNotNull(engine.extractor.latest(1))[0]
                    levels += rms(chunk)
                }

                retry = when (val result = VoiceSample.extract(embeddings, levels, QUIET_CHUNKS)) {
                    is SampleResult.Ok ->
                        if (VoiceSample.isConsistent(result.template, accepted)) {
                            accepted += result.template
                            null
                        } else {
                            // The odd one out may be the first sample, so start over.
                            accepted.clear()
                            RetryReason.DIFFERENT
                        }
                    SampleResult.TooQuiet -> RetryReason.QUIET
                    SampleResult.TooLong -> RetryReason.LONG
                    SampleResult.TooEarly -> RetryReason.EARLY
                }
            }
            val clash = others().mapNotNull { it.load() }.any { it.closeness(accepted) >= TOO_SIMILAR }
            if (clash) return EnrollState.TooSimilar
            profile.save(accepted)
            return EnrollState.Done
        } finally {
            mic.shutdown()
            engine.close()
        }
    }

    companion object {
        const val SAMPLES = 4
        private const val TAG = "VoiceEnrollment"
        private const val TOO_SIMILAR = 0.8f
        private const val MAX_ATTEMPTS = 12
        private const val PAUSE_MS = 900L
        private const val QUIET_CHUNKS = 14 // about 1.1 s
        private const val SPEECH_CHUNKS = 32 // about 2.6 s
    }
}
