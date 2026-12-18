package com.bdavidgm.notasrec

import com.bdavidgm.notasrec.ui.util.countOccurrences
import com.bdavidgm.notasrec.ui.util.findMatchStarts
import com.bdavidgm.notasrec.ui.util.replaceOccurrenceAt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TextFindReplaceTest {

    @Test
    fun findsNonOverlappingMatches() {
        assertEquals(listOf(0, 4), findMatchStarts("abc abc", "abc"))
        assertEquals(1, countOccurrences("aaa", "aa"))
        assertEquals(0, countOccurrences("hola", ""))
        assertEquals(0, countOccurrences("hola", "xyz"))
    }

    @Test
    fun replacesSingleOccurrenceAndAdvancesToNext() {
        val r1 = replaceOccurrenceAt("hola mundo hola sol hola", 11, "hola", "adiós")!!
        assertEquals("hola mundo adiós sol hola", r1.text)
        assertEquals(listOf(0, 21), r1.nextMatchStarts)
        assertEquals(1, r1.nextActiveIndex)

        val r2 = replaceOccurrenceAt(r1.text, 21, "hola", "adiós")!!
        assertEquals("hola mundo adiós sol adiós", r2.text)
        assertEquals(listOf(0), r2.nextMatchStarts)
        assertEquals(0, r2.nextActiveIndex)

        val r3 = replaceOccurrenceAt(r2.text, 0, "hola", "adiós")!!
        assertEquals("adiós mundo adiós sol adiós", r3.text)
        assertEquals(emptyList<Int>(), r3.nextMatchStarts)
        assertEquals(-1, r3.nextActiveIndex)
    }

    @Test
    fun replacementContainingNeedleSkipsInsertedText() {
        val r = replaceOccurrenceAt("hola mundo hola", 0, "hola", "hola!")!!
        assertEquals("hola! mundo hola", r.text)
        assertEquals(listOf(0, 12), r.nextMatchStarts)
        assertEquals(1, r.nextActiveIndex)
    }

    @Test
    fun invalidRangeReturnsNull() {
        assertNull(replaceOccurrenceAt("hola", 1, "hola", "x"))
        assertNull(replaceOccurrenceAt("hola", -1, "h", "x"))
        assertNull(replaceOccurrenceAt("hola", 0, "", "x"))
    }
}
