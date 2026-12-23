package io.github.serifdrms.heyclaude.wakeword

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.random.Random

class VoiceTest {
    private val random = Random(1)
    /** Real embeddings are spread around the average speech embedding, so these are too. */
    private fun vector() = FloatArray(96) { SpeechMean.VALUES[it] + random.nextFloat() * 20f - 10f }

    @Test
    fun matcherScoresOwnSampleHighAndOthersLow() {
        val sample = Array(VoiceMatcher.WINDOW) { vector() }
        val matcher = VoiceMatcher(listOf(Array(sample.size) { VoiceMatcher.normalize(sample[it]) }))
        assertEquals(1f, matcher.score(sample), 1e-3f)
        assertTrue(matcher.score(Array(VoiceMatcher.WINDOW) { vector() }) < 0.4f)
    }

    @Test
    fun profileSurvivesARoundTripAndRejectsGarbage() {
        val file = File.createTempFile("voice", ".bin")
        val profile = VoiceProfile(file)
        val raw = Array(VoiceMatcher.WINDOW) { vector() }
        profile.save(listOf(Array(raw.size) { VoiceMatcher.normalize(raw[it]) }))
        assertEquals(1f, profile.load()!!.score(raw), 1e-3f)
        file.writeBytes(byteArrayOf(1, 2, 3))
        assertNull(profile.load())
        profile.delete()
        assertFalse(profile.exists())
        assertNull(profile.load())
    }

    private fun extract(levels: List<Float>) = VoiceSample.extract(levels.map { vector() }, levels, 14)
    private fun quiet(n: Int) = List(n) { 20f }

    @Test
    fun sampleIsCutAroundTheSpeech() {
        assertTrue(extract(quiet(18) + List(8) { 900f } + quiet(16)) is SampleResult.Ok)
        assertEquals(SampleResult.TooQuiet, extract(quiet(42)))
        assertEquals(SampleResult.TooEarly, extract(quiet(14) + List(8) { 900f } + quiet(16)))
        assertEquals(SampleResult.TooLong, extract(quiet(18) + List(24) { 900f }))
    }

    @Test
    fun gateSkipsSilenceAndReplaysWhenSoundReturns() {
        var calls = 0
        val seen = mutableListOf<Float>()
        val extractor = FeatureExtractor(
            melSpectrogram = { s -> calls++; seen += s.last(); Array(s.size / 160 - 3) { FloatArray(32) } },
            embedding = { FloatArray(96) },
        )
        val gate = SilenceGate(WakeWordDetector(extractor, listOf(WakeWord("a", 16) { 0f })))
        repeat(200) { gate.process(ShortArray(1280) { 2 }) }
        assertFalse(gate.isOpen)
        assertEquals(SilenceGate.HANG_CHUNKS, calls)

        seen.clear()
        gate.process(ShortArray(1280) { 1000 })
        assertTrue(gate.isOpen)
        assertEquals(List(SilenceGate.PRE_ROLL - 1) { 2f } + 1000f, seen)
    }

    @Test
    fun disabledGateNeverSkips() {
        var calls = 0
        val extractor = FeatureExtractor({ s -> calls++; Array(s.size / 160 - 3) { FloatArray(32) } }, { FloatArray(96) })
        val gate = SilenceGate(WakeWordDetector(extractor, listOf(WakeWord("a", 16) { 0f })), enabled = false)
        repeat(200) { gate.process(ShortArray(1280)) }
        assertEquals(200, calls)
        assertNotNull(gate)
    }
}
