package io.github.serifdrms.heyclaude.wakeword

import kotlin.math.max
import kotlin.math.sqrt

/**
 * Compares live audio with a few recordings of the owner saying the wake word.
 *
 * The bundled classifier was trained on synthetic voices and misses some real ones. This
 * matcher uses the same speech embeddings, but compares them with the owner's own samples:
 * the score is the average cosine similarity over the last [WINDOW] embeddings, taking the
 * best-matching sample. It recognises a phrase, not a person, so it is not a security feature.
 */
class VoiceMatcher(private val templates: List<Array<FloatArray>>) {

    init {
        require(templates.isNotEmpty())
        require(templates.all { t -> t.size == WINDOW && t.all { it.size == FeatureExtractor.EMBEDDING_SIZE } })
    }

    /** How close any of [samples] comes to this phrase; used to keep phrases apart. */
    fun closeness(samples: List<Array<FloatArray>>): Float =
        samples.maxOf { sample -> templates.maxOf { similarity(it, sample) } }

    /** Similarity in 0..1 for [features], the last [WINDOW] raw embeddings. */
    fun score(features: Array<FloatArray>): Float {
        require(features.size == WINDOW)
        val live = Array(WINDOW) { normalize(features[it]) }
        return templates.maxOf { similarity(it, live) }.coerceIn(0f, 1f)
    }

    companion object {
        const val WINDOW = 10
        const val DEFAULT_THRESHOLD = 0.78f

        /** Removes what all speech has in common, then scales to unit length. */
        fun normalize(embedding: FloatArray): FloatArray {
            val out = FloatArray(embedding.size) { embedding[it] - SpeechMean.VALUES[it] }
            var sum = 0f
            for (v in out) sum += v * v
            val norm = max(sqrt(sum), 1e-6f)
            for (i in out.indices) out[i] /= norm
            return out
        }

        fun similarity(a: Array<FloatArray>, b: Array<FloatArray>): Float {
            var total = 0f
            for (i in a.indices) for (j in a[i].indices) total += a[i][j] * b[i][j]
            return total / a.size
        }
    }
}
