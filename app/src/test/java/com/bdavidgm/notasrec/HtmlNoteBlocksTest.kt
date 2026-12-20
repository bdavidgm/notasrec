package com.bdavidgm.notasrec

import com.bdavidgm.notasrec.ui.util.HtmlNoteSegment
import com.bdavidgm.notasrec.ui.util.audioBlockMarkdown
import com.bdavidgm.notasrec.ui.util.audioFileNamesIn
import com.bdavidgm.notasrec.ui.util.checklistBlockMarkdown
import com.bdavidgm.notasrec.ui.util.htmlBlocksAsPlainMarkdown
import com.bdavidgm.notasrec.ui.util.joinHtmlNoteSegments
import com.bdavidgm.notasrec.ui.util.splitHtmlNoteSegments
import com.bdavidgm.notasrec.ui.util.videoBlockMarkdown
import com.bdavidgm.notasrec.ui.util.videoFileNamesIn
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HtmlNoteBlocksTest {

    @Test
    fun splitsBlocksInPlaceAndJoinsBack() {
        val body = listOf(
            "# Título",
            checklistBlockMarkdown("[ ] uno\n[x] dos"),
            "texto ![foto](file:///a.jpg)",
            audioBlockMarkdown("pista.m4a"),
            checklistBlockMarkdown("[ ] otro"),
        ).joinToString("\n\n")

        val segments = splitHtmlNoteSegments(body)

        assertEquals(
            listOf(
                HtmlNoteSegment.Markdown("# Título"),
                HtmlNoteSegment.Checklist("[ ] uno\n[x] dos"),
                HtmlNoteSegment.Markdown("texto ![foto](file:///a.jpg)"),
                HtmlNoteSegment.Audio("pista.m4a"),
                HtmlNoteSegment.Checklist("[ ] otro"),
            ),
            segments,
        )
        assertEquals(body, joinHtmlNoteSegments(segments))
        assertEquals(listOf("pista.m4a"), audioFileNamesIn(body))
    }

    @Test
    fun videoBlocksSplitAndJoinBack() {
        val body = "Antes\n\n" + videoBlockMarkdown("clip.mp4") + "\n\nDespués"
        val segments = splitHtmlNoteSegments(body)
        assertEquals(
            listOf(
                HtmlNoteSegment.Markdown("Antes"),
                HtmlNoteSegment.Video("clip.mp4"),
                HtmlNoteSegment.Markdown("Después"),
            ),
            segments,
        )
        assertEquals(body, joinHtmlNoteSegments(segments))
        assertEquals(listOf("clip.mp4"), videoFileNamesIn(body))
        assertTrue(audioFileNamesIn(body).isEmpty())
    }

    @Test
    fun ordinaryCodeAndUnclosedBlocksStayAsText() {
        val body = "```kotlin\nval x = 1\n```\n\n```checklist\n[ ] sin cerrar"
        val segments = splitHtmlNoteSegments(body)
        assertEquals(listOf(HtmlNoteSegment.Markdown(body)), segments)
    }

    @Test
    fun plainMarkdownForPdfAndSharing() {
        val body = "Hola\n\n" + checklistBlockMarkdown("[x] hecho") + "\n\n" + audioBlockMarkdown("a.m4a")
        val plain = htmlBlocksAsPlainMarkdown(body) { "Pista 1" }
        assertEquals("Hola\n\n- [x] ~~hecho~~\n\n🔊 Pista 1", plain)
        assertTrue(htmlBlocksAsPlainMarkdown("solo texto") { "" } == "solo texto")
    }
}
