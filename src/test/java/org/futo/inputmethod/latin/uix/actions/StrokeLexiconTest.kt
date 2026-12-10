package org.futo.inputmethod.latin.uix.actions

import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.zip.GZIPOutputStream

class StrokeLexiconTest {
    @Test
    fun straightStrokeSkipsCrossedLetters() {
        val start = StrokePoint(0f, 0f)
        val end = StrokePoint(30f, 0f)
        assertEquals(
            listOf(start, end),
            strokeAnchors(listOf(start, StrokePoint(12f, 1f), StrokePoint(20f, -1f), end), 3f),
        )
    }

    @Test
    fun curvedStrokeKeepsTurnsAndCanReturnToStartingLetter() {
        val start = StrokePoint(0f, 0f)
        val turn = StrokePoint(12f, 14f)
        assertEquals(
            listOf(start, turn, start),
            strokeAnchors(listOf(start, StrokePoint(6f, 7f), turn, StrokePoint(6f, 7f), start), 3f),
        )
    }

    @Test
    fun endpointsAndOrderedMiddleLettersDecodeUnseenWords() {
        val dictionary = testDictionary(
            " word=construction,f=180,flags=,originalFreq=180",
            " word=communication,f=120,flags=,originalFreq=120",
            " word=convention,f=130,flags=,originalFreq=130",
            " word=combination,f=110,flags=,originalFreq=110",
            " word=confusion,f=150,flags=offensive,originalFreq=150",
            " word=constitution,f=20,flags=,originalFreq=20",
        )
        assertEquals(
            listOf("construction", "convention", "communication", "combination", "cn"),
            dictionary.candidates(StrokeLetters('c', 'n')),
        )
        assertEquals(
            listOf("communication", "cmun"),
            dictionary.candidates(StrokeLetters('c', 'n', "mu")),
        )
        assertEquals(listOf("cumn"), dictionary.candidates(StrokeLetters('c', 'n', "um")))
        assertEquals(
            listOf("communication", "construction", "convention", "combination", "cn"),
            dictionary.candidates(StrokeLetters('c', 'n'), listOf("communication", "confusion", "area")),
        )
    }

    @Test
    fun tappingSameLetterAllowsSingleLetterAndRepeatedEndpoints() {
        val dictionary = testDictionary(" word=area,f=160,flags=,originalFreq=160")
        val firstTap = StrokeLetters('a')
        assertEquals(listOf("a"), dictionary.candidates(firstTap))
        val lastTap = firstTap.withLetter('a')
        assertEquals(listOf("area", "a"), dictionary.candidates(lastTap))
        assertEquals(firstTap, lastTap.withLetter('r').withoutLetter()?.withoutLetter())
    }

    private fun testDictionary(vararg entries: String): StrokeLexicon {
        val bytes = ByteArrayOutputStream()
        GZIPOutputStream(bytes).use { it.write(entries.joinToString("\n").toByteArray()) }
        return StrokeLexicon.load(bytes.toByteArray().inputStream())
    }
}
