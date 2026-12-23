package io.github.serifdrms.heyclaude.wakeword

import kotlin.math.max
import kotlin.math.sqrt

/** Root mean square level of a chunk of 16-bit audio. */
fun rms(chunk: ShortArray): Float {
    var sum = 0.0
    for (s in chunk) sum += s.toDouble() * s
    return sqrt(sum / chunk.size).toFloat()
}

sealed interface SampleResult {
    class Ok(val template: Array<FloatArray>) : SampleResult
    data object TooQuiet : SampleResult
    data object TooLong : SampleResult
    data object TooEarly : SampleResult
}

/** Cuts the wake word out of one short recording. */
object VoiceSample {
    /** Embeddings trail the audio, so the window ends a little after the speech does. */
    const val TAIL_CHUNKS = 3
    private const val MIN_SPEECH_CHUNKS = 3
    private const val MAX_SPEECH_CHUNKS = 18

    /**
     * @param embeddings one raw embedding per chunk
     * @param levels RMS level of each chunk
     * @param quietChunks number of leading chunks recorded before the user was asked to speak
     */
    fun extract(embeddings: List<FloatArray>, levels: List<Float>, quietChunks: Int): SampleResult {
        require(embeddings.size == levels.size && quietChunks in 1 until levels.size)
        val background = levels.take(quietChunks).sorted()[quietChunks / 2]
        val spoken = levels.drop(quietChunks)
        val peak = spoken.max()
        if (peak < MIN_PEAK || peak < background * 4f) return SampleResult.TooQuiet

        val cutoff = max(60f, max(peak * 0.12f, background * 2f))
        val first = quietChunks + spoken.indexOfFirst { it > cutoff }
        val last = quietChunks + spoken.indexOfLast { it > cutoff }
        val length = last - first + 1
        if (length < MIN_SPEECH_CHUNKS) return SampleResult.TooQuiet
        // Talking right up to the end of the recording means the phrase may be cut off.
        if (length > MAX_SPEECH_CHUNKS || last + TAIL_CHUNKS >= embeddings.size) return SampleResult.TooLong
        // Already speaking while we were still measuring the background.
        if (first == quietChunks) return SampleResult.TooEarly

        val end = last + TAIL_CHUNKS + 1
        return SampleResult.Ok(
            Array(VoiceMatcher.WINDOW) { VoiceMatcher.normalize(embeddings[end - VoiceMatcher.WINDOW + it]) },
        )
    }

    /** True if [candidate] sounds like the samples accepted so far. */
    fun isConsistent(candidate: Array<FloatArray>, accepted: List<Array<FloatArray>>): Boolean =
        accepted.isEmpty() || accepted.any { VoiceMatcher.similarity(candidate, it) >= MIN_CONSISTENCY }

    private const val MIN_PEAK = 150f
    private const val MIN_CONSISTENCY = 0.5f
}
