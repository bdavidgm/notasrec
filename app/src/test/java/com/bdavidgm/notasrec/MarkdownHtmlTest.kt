package com.bdavidgm.notasrec

import com.bdavidgm.notasrec.ui.util.ChecklistLine
import com.bdavidgm.notasrec.ui.util.HtmlNoteAudio
import com.bdavidgm.notasrec.ui.util.audioBlockMarkdown
import com.bdavidgm.notasrec.ui.util.buildHtmlNoteDocument
import com.bdavidgm.notasrec.ui.util.checklistBlockMarkdown
import com.bdavidgm.notasrec.ui.util.encodeChecklist
import com.bdavidgm.notasrec.ui.util.markdownToHtmlFragment
import com.bdavidgm.notasrec.ui.util.videoBlockMarkdown
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MarkdownHtmlTest {

    @Test
    fun rendersMarkdownFormatting() {
        val html = markdownToHtmlFragment(
            """
            # Título

            **negrita** *cursiva* ~~tachado~~ `código`

            > cita

            - uno
            - dos

            1. primero

            ```
            bloque
            ```
            """.trimIndent(),
        )
        assertTrue(html.contains("<h1>Título</h1>"))
        assertTrue(html.contains("<strong>negrita</strong>"))
        assertTrue(html.contains("<em>cursiva</em>"))
        assertTrue(html.contains("<del>tachado</del>"))
        assertTrue(html.contains("<code>código</code>"))
        assertTrue(html.contains("<blockquote>"))
        assertTrue(html.contains("<ul>"))
        assertTrue(html.contains("<ol>"))
        assertTrue(html.contains("<pre><code>bloque"))
    }

    @Test
    fun rawHtmlAndScriptLinksAreNeutralized() {
        val html = markdownToHtmlFragment("<script>alert(1)</script>\n\n[x](javascript:alert(1))")
        assertFalse(html.contains("<script>"))
        assertTrue(html.contains("&lt;script&gt;"))
        assertFalse(html.contains("javascript:"))
    }

    @Test
    fun noteLinksAndImagesAreMapped() {
        val html = markdownToHtmlFragment(
            "[Otra](notas://nota/abc)\n\n![foto](file:///data/note_images/1/a.jpg)",
            mapUrl = { it.replace("file:///data/note_images/1/", "https://appassets.androidplatform.net/images/") },
        )
        assertTrue(html.contains("href=\"notas://nota/abc\""))
        assertTrue(html.contains("src=\"https://appassets.androidplatform.net/images/a.jpg\""))
    }

    @Test
    fun documentMixesTextChecklistAndAudioInOrder() {
        val markdown = listOf(
            "Antes",
            checklistBlockMarkdown(
                encodeChecklist(listOf(ChecklistLine("harina", false), ChecklistLine("huevos", true))),
            ),
            "Entre medias",
            audioBlockMarkdown("a1.m4a"),
            "Después",
        ).joinToString("\n\n")
        val doc = buildHtmlNoteDocument(
            title = "Receta <1>",
            markdown = markdown,
            resolveAudio = { name ->
                if (name == "a1.m4a") HtmlNoteAudio(src = "audios/a1.m4a", title = "Pista 1") else null
            },
        )
        assertTrue(doc.startsWith("<!DOCTYPE html>"))
        assertTrue(doc.contains("<title>Receta &lt;1&gt;</title>"))
        val body = doc.substringAfter("<body>")
        val before = body.indexOf("Antes")
        val checklist = body.indexOf("<ul class=\"note-checklist\">")
        val middle = body.indexOf("Entre medias")
        val audio = body.indexOf("<audio")
        val after = body.indexOf("Después")
        assertTrue(before in 0 until checklist)
        assertTrue(checklist < middle && middle < audio && audio < after)
        assertTrue(doc.contains("<li class=\"done\">"))
        assertTrue(doc.contains("src=\"audios/a1.m4a\""))
        assertTrue(doc.contains("Pista 1"))
        // Las casillas solo se marcan en edición.
        assertTrue(doc.contains(" disabled"))
        assertFalse(doc.contains("NotasBridge"))
        assertFalse(doc.contains("```"))
    }

    @Test
    fun missingAudioIsShownAsUnavailable() {
        val doc = buildHtmlNoteDocument(
            title = "T",
            markdown = audioBlockMarkdown("borrado.m4a"),
            resolveAudio = { null },
        )
        assertFalse(doc.contains("<audio"))
        assertTrue(doc.contains("Audio no disponible"))
    }

    @Test
    fun videoBlockRendersPlayerOrUnavailable() {
        val doc = buildHtmlNoteDocument(
            title = "T",
            markdown = videoBlockMarkdown("clip.mp4") + "\n\n" + videoBlockMarkdown("borrado.mp4"),
            resolveAudio = { null },
            resolveVideo = { name -> if (name == "clip.mp4") "videos/clip.mp4" else null },
        )
        assertTrue(doc.contains("<video controls playsinline preload=\"metadata\" src=\"videos/clip.mp4\">"))
        assertTrue(doc.contains("Vídeo no disponible"))
    }
}
