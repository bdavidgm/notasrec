package com.bdavidgm.notasrec.ui.util

import org.commonmark.Extension
import org.commonmark.ext.gfm.strikethrough.StrikethroughExtension
import org.commonmark.ext.gfm.tables.TablesExtension
import org.commonmark.ext.task.list.items.TaskListItemsExtension
import org.commonmark.node.Image
import org.commonmark.node.Link
import org.commonmark.parser.Parser
import org.commonmark.renderer.html.AttributeProvider
import org.commonmark.renderer.html.HtmlRenderer

/** Pista de audio incrustada en el HTML de una nota. */
data class HtmlNoteAudio(
    val src: String,
    val title: String,
)

private val markdownExtensions = listOf<Extension>(
    TablesExtension.create(),
    StrikethroughExtension.create(),
    TaskListItemsExtension.create(),
)

private val markdownParser: Parser = Parser.builder().extensions(markdownExtensions).build()

private val UNSAFE_URL = Regex("""^\s*(javascript|vbscript):""", RegexOption.IGNORE_CASE)

/**
 * Cuerpo Markdown → fragmento HTML. El HTML crudo del Markdown se escapa: las
 * notas guardan Markdown puro y el visor tiene un puente JavaScript.
 * [mapUrl] reescribe las rutas de fotos (p. ej. al servidor interno del visor).
 */
fun markdownToHtmlFragment(markdown: String, mapUrl: (String) -> String = { it }): String {
    val renderer = HtmlRenderer.builder()
        .extensions(markdownExtensions)
        .escapeHtml(true)
        .softbreak("<br>\n")
        .attributeProviderFactory {
            AttributeProvider { node, _, attributes ->
                when (node) {
                    is Image -> attributes["src"]?.let { attributes["src"] = mapUrl(it) }
                    is Link -> attributes["href"]?.let { href ->
                        if (UNSAFE_URL.containsMatchIn(href)) attributes["href"] = "#"
                    }
                }
            }
        }
        .build()
    val clean = removeRichLinkBoundaries(ensurePureMarkdown(markdown))
    return renderer.render(markdownParser.parse(clean))
}

fun escapeHtml(text: String): String =
    buildString(text.length) {
        for (c in text) {
            when (c) {
                '&' -> append("&amp;")
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                '"' -> append("&quot;")
                '\'' -> append("&#39;")
                else -> append(c)
            }
        }
    }

/**
 * Documento HTML completo de una nota HTML: el título y el cuerpo, con los
 * checklists y audios en el sitio donde se insertaron. Las casillas solo se
 * marcan en edición, así que aquí van deshabilitadas.
 * [resolveAudio] da el `src` y el nombre de cada fichero de audio del cuerpo;
 * [resolveVideo], el `src` de cada vídeo.
 */
fun buildHtmlNoteDocument(
    title: String,
    markdown: String,
    resolveAudio: (fileName: String) -> HtmlNoteAudio?,
    resolveVideo: (fileName: String) -> String? = { null },
    includeTitle: Boolean = true,
    mapUrl: (String) -> String = { it },
): String {
    val displayTitle = title.ifBlank { "Sin título" }
    return buildString {
        appendLine("<!DOCTYPE html>")
        appendLine("<html lang=\"es\">")
        appendLine("<head>")
        appendLine("<meta charset=\"utf-8\">")
        appendLine("<meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">")
        appendLine("<title>${escapeHtml(displayTitle)}</title>")
        appendLine("<style>")
        appendLine(HTML_NOTE_CSS)
        appendLine("</style>")
        appendLine("</head>")
        appendLine("<body>")
        if (includeTitle) appendLine("<h1 class=\"note-title\">${escapeHtml(displayTitle)}</h1>")
        appendLine("<div class=\"note-body\">")
        for (segment in splitHtmlNoteSegments(markdown)) {
            when (segment) {
                is HtmlNoteSegment.Markdown -> append(markdownToHtmlFragment(segment.text, mapUrl))
                is HtmlNoteSegment.Checklist -> appendChecklistHtml(segment.content)
                is HtmlNoteSegment.Audio -> appendAudioHtml(resolveAudio(segment.fileName), mapUrl)
                is HtmlNoteSegment.Video -> appendVideoHtml(resolveVideo(segment.fileName), mapUrl)
            }
        }
        appendLine("</div>")
        appendLine("</body>")
        appendLine("</html>")
    }
}

private fun StringBuilder.appendChecklistHtml(content: String) {
    val items = parseChecklist(content).filter { it.text.isNotBlank() || it.checked }
    if (items.isEmpty()) return
    appendLine("<ul class=\"note-checklist\">")
    for (line in items) {
        val checked = if (line.checked) " checked" else ""
        val doneClass = if (line.checked) " class=\"done\"" else ""
        val text = escapeHtml(line.text).replace("\n", "<br>")
        appendLine(
            "<li$doneClass><label><input type=\"checkbox\"$checked disabled> <span>$text</span></label></li>",
        )
    }
    appendLine("</ul>")
}

private fun StringBuilder.appendAudioHtml(audio: HtmlNoteAudio?, mapUrl: (String) -> String) {
    if (audio == null) {
        appendLine("<p class=\"note-audio-missing\">Audio no disponible</p>")
        return
    }
    appendLine("<figure class=\"note-audio\">")
    appendLine("<figcaption>${escapeHtml(audio.title)}</figcaption>")
    appendLine("<audio controls preload=\"metadata\" src=\"${escapeHtml(mapUrl(audio.src))}\"></audio>")
    appendLine("</figure>")
}

private fun StringBuilder.appendVideoHtml(src: String?, mapUrl: (String) -> String) {
    if (src == null) {
        appendLine("<p class=\"note-video-missing\">Vídeo no disponible</p>")
        return
    }
    appendLine("<figure class=\"note-video\">")
    appendLine(
        "<video controls playsinline preload=\"metadata\" src=\"${escapeHtml(mapUrl(src))}\"></video>",
    )
    appendLine("</figure>")
}

/** Imita la vista Markdown de la app: citas con barra celeste y código con fondo azulado. */
private val HTML_NOTE_CSS = """
    body { font-family: sans-serif; color: #000; background: #fff; margin: 12px; line-height: 1.45; word-wrap: break-word; }
    h1.note-title { font-size: 1.4em; margin: 0 0 12px; }
    img { max-width: 100%; height: auto; border-radius: 8px; }
    a { color: #3D95C6; }
    blockquote { margin: 8px 0; padding: 2px 0 2px 12px; border-left: 4px solid #3D95C6; color: #222; }
    code { font-family: monospace; background: #DCE8EE; border-radius: 4px; padding: 1px 4px; }
    pre { background: #DCE8EE; border: 1px solid #9FBAC8; border-radius: 6px; padding: 10px; overflow-x: auto; }
    pre code { background: none; padding: 0; }
    table { border-collapse: collapse; }
    th, td { border: 1px solid #9FBAC8; padding: 4px 8px; }
    ul.note-checklist { list-style: none; padding-left: 0; margin: 16px 0; }
    ul.note-checklist li { margin: 6px 0; }
    ul.note-checklist li.done span { text-decoration: line-through; color: #555; }
    ul.note-checklist input { transform: scale(1.3); margin-right: 8px; }
    li.task-list-item { list-style: none; }
    figure.note-audio { margin: 12px 0; padding: 8px; border: 1px solid #9FBAC8; border-radius: 8px; }
    .note-audio-missing { color: #777; font-style: italic; }
    figure.note-audio figcaption { font-size: 0.9em; margin-bottom: 4px; }
    figure.note-audio audio { width: 100%; }
    figure.note-video { margin: 12px 0; }
    figure.note-video video { width: 100%; max-height: 480px; border-radius: 8px; background: #000; }
    .note-video-missing { color: #777; font-style: italic; }
""".trimIndent()
