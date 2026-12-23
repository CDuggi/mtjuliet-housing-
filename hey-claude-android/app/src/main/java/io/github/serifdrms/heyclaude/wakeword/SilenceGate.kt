package io.github.serifdrms.heyclaude.wakeword

import kotlin.math.max

/**
 * Skips the neural networks while the room is quiet, to save battery.
 *
 * The last [PRE_ROLL] chunks are always kept in memory. When sound returns they are replayed
 * through a freshly reset detector, so it sees the start of the phrase exactly as it would
 * have if it had been running all along.
 */
class SilenceGate(private val detector: WakeWordDetector, @Volatile var enabled: Boolean = true) {

    private val ring = Array(PRE_ROLL) { ShortArray(FeatureExtractor.CHUNK_SAMPLES) }
    private var next = 0
    private var filled = 0
    private var quietChunks = 0
    private var floor = INITIAL_FLOOR

    var isOpen = true
        private set

    fun reset() {
        detector.reset()
        next = 0
        filled = 0
        quietChunks = 0
        floor = INITIAL_FLOOR
        isOpen = true
    }

    fun process(chunk: ShortArray): Detection? {
        chunk.copyInto(ring[next])
        next = (next + 1) % PRE_ROLL
        if (filled < PRE_ROLL) filled++

        val level = rms(chunk)
        val loud = level > max(MIN_LEVEL, floor * OPEN_RATIO)
        // Falls quickly to the background level and climbs slowly, so speech barely moves it.
        floor = if (level < floor) floor + (level - floor) * 0.2f else minOf(level, max(floor, 1f) * 1.003f)

        if (isOpen) {
            quietChunks = if (loud) 0 else quietChunks + 1
            if (enabled && quietChunks > HANG_CHUNKS) {
                isOpen = false
                detector.reset()
                return null
            }
            return detector.process(chunk)
        }

        if (!loud && enabled) return null
        isOpen = true
        quietChunks = 0
        detector.reset()
        var hit: Detection? = null
        for (i in 0 until filled) {
            hit = detector.process(ring[(next - filled + i + PRE_ROLL) % PRE_ROLL]) ?: hit
        }
        return hit
    }

    companion object {
        /** Enough to refill the 760 ms mel window and the classifier's 16 embeddings. */
        const val PRE_ROLL = 26
        const val HANG_CHUNKS = 25
        private const val MIN_LEVEL = 20f
        private const val INITIAL_FLOOR = 20f
        private const val OPEN_RATIO = 1.5f
    }
}
