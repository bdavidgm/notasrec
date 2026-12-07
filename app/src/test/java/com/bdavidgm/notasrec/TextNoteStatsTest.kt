package com.bdavidgm.notasrec

import com.bdavidgm.notasrec.ui.util.textNoteStats
import org.junit.Assert.assertEquals
import org.junit.Test

class TextNoteStatsTest {

    @Test
    fun emptyContent() {
        val stats = textNoteStats("")
        assertEquals(0, stats.characters)
        assertEquals(0, stats.words)
        assertEquals(0, stats.paragraphs)
        assertEquals(0, stats.lineBreaks)
    }

    @Test
    fun singleParagraph() {
        val stats = textNoteStats("hola mundo")
        assertEquals(10, stats.characters)
        assertEquals(2, stats.words)
        assertEquals(1, stats.paragraphs)
        assertEquals(0, stats.lineBreaks)
    }

    @Test
    fun simpleLineBreakIsNotParagraph() {
        val stats = textNoteStats("hola\nmundo")
        assertEquals(1, stats.paragraphs)
        assertEquals(1, stats.lineBreaks)
        assertEquals(2, stats.words)
    }

    @Test
    fun doubleLineBreakCreatesParagraphs() {
        val stats = textNoteStats("hola\n\nmundo")
        assertEquals(2, stats.paragraphs)
        assertEquals(2, stats.lineBreaks)
    }

    @Test
    fun trailingDoubleBreakDoesNotAddExtraParagraph() {
        val stats = textNoteStats("hola\n\n")
        assertEquals(1, stats.paragraphs)
        assertEquals(2, stats.lineBreaks)
    }

    @Test
    fun consecutiveDoubleBreaksCountSeparately() {
        val stats = textNoteStats("a\n\n\n\nb")
        assertEquals(3, stats.paragraphs)
        assertEquals(4, stats.lineBreaks)
    }
}
