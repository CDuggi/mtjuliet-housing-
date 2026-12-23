package io.github.serifdrms.heyclaude.wakeword

/**
 * A wake word classifier: takes the last [inputFrames] embeddings and returns a score in 0..1.
 */
class WakeWord(
    val id: String,
    val inputFrames: Int,
    private val classify: (Array<FloatArray>) -> Float,
) {
    fun score(features: Array<FloatArray>): Float = classify(features)
}

/** An extra phrase, recognised only from the owner's own samples. */
class VoiceCommand(val id: String, val matcher: VoiceMatcher, val opensSomething: Boolean = true)

data class Detection(val wakeWordId: String, val score: Float)

/**
 * Runs every wake word on each chunk and reports a hit when a model stays above the
 * threshold for [patience] consecutive chunks. Requiring more than one chunk filters
 * out most single-frame spikes from TV or music.
 */
class WakeWordDetector(
    private val extractor: FeatureExtractor,
    private val wakeWords: List<WakeWord>,
    @Volatile var threshold: Float = DEFAULT_THRESHOLD,
    private val patience: Int = DEFAULT_PATIENCE,
    private val voice: VoiceMatcher? = null,
    private val commands: List<VoiceCommand> = emptyList(),
    @Volatile var voiceThreshold: Float = VoiceMatcher.DEFAULT_THRESHOLD,
) {
    private val streaks = IntArray(wakeWords.size)

    /** Highest score of the last processed chunk, for the level meter in the UI. */
    var lastScore: Float = 0f
        private set

    /** Similarity to the owner's samples for the last chunk; 0 without a voice profile. */
    var lastVoiceScore: Float = 0f
        private set

    /**
     * Set while a match could unlock the phone. "Hey Claude" and commands that open something
     * then need at least this score, and the general model, which reacts to any voice, is off.
     */
    @Volatile var strictThreshold: Float? = null

    @Volatile var commandThreshold: Float = VoiceMatcher.DEFAULT_THRESHOLD

    /** Best similarity to any of the extra phrases for the last chunk. */
    var lastCommandScore: Float = 0f
        private set

    private var chunksSeen = 0

    init {
        require(wakeWords.isNotEmpty()) { "At least one wake word model is required" }
        require(patience >= 1)
    }

    fun reset() {
        extractor.reset()
        streaks.fill(0)
        lastScore = 0f
        lastVoiceScore = 0f
        lastCommandScore = 0f
        chunksSeen = 0
    }

    fun process(chunk: ShortArray): Detection? {
        extractor.accept(chunk)
        if (chunksSeen < VOICE_WARM_UP) chunksSeen++

        var best: Detection? = null
        var top = 0f
        for ((index, wakeWord) in wakeWords.withIndex()) {
            val window = extractor.latest(wakeWord.inputFrames) ?: continue
            val score = wakeWord.score(window)
            if (score > top) top = score

            streaks[index] = if (score >= threshold) streaks[index] + 1 else 0
            if (strictThreshold == null && streaks[index] >= patience && (best == null || score > best.score)) {
                best = Detection(wakeWord.id, score)
            }
        }
        lastScore = top

        // The first embeddings still contain the padding of the mel buffer; don't match those.
        if (chunksSeen >= VOICE_WARM_UP && (voice != null || commands.isNotEmpty())) {
            val recent = extractor.latest(VoiceMatcher.WINDOW)
            if (recent != null) {
                if (voice != null) {
                    val score = voice.score(recent)
                    lastVoiceScore = score
                    if (score >= maxOf(voiceThreshold, strictThreshold ?: 0f)) best = Detection(VOICE_ID, score)
                }
                val closest = commands.map { it to it.matcher.score(recent) }.maxByOrNull { it.second }
                lastCommandScore = closest?.second ?: 0f
                if (best == null && closest != null) {
                    val (command, commandScore) = closest
                    val strict = strictThreshold.takeIf { command.opensSomething } ?: 0f
                    if (commandScore >= maxOf(commandThreshold, strict)) best = Detection(command.id, commandScore)
                }
            }
        }

        if (best != null) streaks.fill(0)
        return best
    }

    companion object {
        const val DEFAULT_THRESHOLD = 0.3f
        const val DEFAULT_PATIENCE = 2
        const val VOICE_ID = "my_voice"
        private const val VOICE_WARM_UP = 10 + VoiceMatcher.WINDOW
    }
}
