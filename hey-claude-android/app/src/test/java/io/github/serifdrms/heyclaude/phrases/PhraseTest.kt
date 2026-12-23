package io.github.serifdrms.heyclaude.phrases

import org.junit.Assert.assertEquals
import org.junit.Test

class PhraseTest {
    @Test
    fun phrasesSurviveStorageWithAwkwardCharacters() {
        val list = listOf(
            Phrase.HOME,
            Phrase("1", "Take me & \"them\"\nout", PhraseAction.NAVIGATE, "1 Main St, #2 = back", "Café"),
            Phrase("2", "Open it", PhraseAction.OPEN_APP, "com.example.app", ""),
        )
        assertEquals(list, Phrase.decode(Phrase.encode(list)))
    }

    @Test
    fun damagedOrEmptyStorageIsSkipped() {
        assertEquals(emptyList<Phrase>(), Phrase.decode(""))
        assertEquals(listOf(Phrase.HOME), Phrase.decode("junk\n" + Phrase.encode(listOf(Phrase.HOME)) + "\na&b&NOPE&d&e"))
    }
}
