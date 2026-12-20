package com.bdavidgm.notasrec.ui.util

/**
 * Las notas HTML guardan checklists, audios y vídeos dentro del Markdown, en el
 * sitio donde se insertaron, como bloques de código con etiqueta:
 *
 * ```checklist
 * [ ] pan
 * [x] leche
 * ```
 *
 * ```audio
 * 3f2c….m4a
 * ```
 *
 * ```video
 * 9a1b….mp4
 * ```
 *
 * Audio y vídeo se nombran solo por el fichero dentro de `note_audio/<id>/` o
 * `note_video/<id>/`, así el texto no depende del id de la nota (cambia al
 * restaurar una copia).
 */
sealed interface HtmlNoteSegment {
    data class Markdown(val text: String) : HtmlNoteSegment
    data class Checklist(val content: String) : HtmlNoteSegment
    data class Audio(val fileName: String) : HtmlNoteSegment
    data class Video(val fileName: String) : HtmlNoteSegment
}

private const val FENCE = "```"
const val CHECKLIST_BLOCK_TAG = "checklist"
const val AUDIO_BLOCK_TAG = "audio"
const val VIDEO_BLOCK_TAG = "video"

fun checklistBlockMarkdown(content: String): String = "$FENCE$CHECKLIST_BLOCK_TAG\n$content\n$FENCE"

fun audioBlockMarkdown(fileName: String): String = "$FENCE$AUDIO_BLOCK_TAG\n$fileName\n$FENCE"

fun videoBlockMarkdown(fileName: String): String = "$FENCE$VIDEO_BLOCK_TAG\n$fileName\n$FENCE"

private fun blockTagOf(line: String): String? {
    val trimmed = line.trim()
    if (!trimmed.startsWith(FENCE)) return null
    return when (trimmed.removePrefix(FENCE).trim().lowercase()) {
        CHECKLIST_BLOCK_TAG -> CHECKLIST_BLOCK_TAG
        AUDIO_BLOCK_TAG -> AUDIO_BLOCK_TAG
        VIDEO_BLOCK_TAG -> VIDEO_BLOCK_TAG
        else -> null
    }
}

/** Trocea el cuerpo; un bloque sin cerrar se deja como texto. */
fun splitHtmlNoteSegments(markdown: String): List<HtmlNoteSegment> {
    val lines = markdown.replace("\r\n", "\n").split('\n')
    val out = mutableListOf<HtmlNoteSegment>()
    val prose = mutableListOf<String>()
    fun flushProse() {
        val text = prose.joinToString("\n").trim('\n')
        prose.clear()
        if (text.isNotBlank()) out += HtmlNoteSegment.Markdown(text)
    }
    var i = 0
    while (i < lines.size) {
        val tag = blockTagOf(lines[i])
        val close = if (tag != null) {
            (i + 1 until lines.size).firstOrNull { lines[it].trim() == FENCE }
        } else {
            null
        }
        if (tag == null || close == null) {
            prose += lines[i]
            i++
            continue
        }
        flushProse()
        val body = lines.subList(i + 1, close)
        val fileName = body.firstOrNull { it.isNotBlank() }?.trim().orEmpty()
        out += when (tag) {
            CHECKLIST_BLOCK_TAG -> HtmlNoteSegment.Checklist(body.joinToString("\n"))
            VIDEO_BLOCK_TAG -> HtmlNoteSegment.Video(fileName)
            else -> HtmlNoteSegment.Audio(fileName)
        }
        i = close + 1
    }
    flushProse()
    return out
}

fun joinHtmlNoteSegments(segments: List<HtmlNoteSegment>): String =
    segments.joinToString("\n\n") { segment ->
        when (segment) {
            is HtmlNoteSegment.Markdown -> segment.text
            is HtmlNoteSegment.Checklist -> checklistBlockMarkdown(segment.content)
            is HtmlNoteSegment.Audio -> audioBlockMarkdown(segment.fileName)
            is HtmlNoteSegment.Video -> videoBlockMarkdown(segment.fileName)
        }
    }

/** Ficheros de audio citados en el cuerpo, en orden de aparición. */
fun audioFileNamesIn(markdown: String): List<String> =
    splitHtmlNoteSegments(markdown)
        .filterIsInstance<HtmlNoteSegment.Audio>()
        .map { it.fileName }
        .filter { it.isNotEmpty() }

/** Ficheros de vídeo citados en el cuerpo, en orden de aparición. */
fun videoFileNamesIn(markdown: String): List<String> =
    splitHtmlNoteSegments(markdown)
        .filterIsInstance<HtmlNoteSegment.Video>()
        .map { it.fileName }
        .filter { it.isNotEmpty() }

/**
 * Markdown corriente para PDF y para copiar: checklist como lista de tareas y
 * audio o vídeo como una línea con su nombre.
 */
fun htmlBlocksAsPlainMarkdown(markdown: String, audioTitle: (String) -> String): String {
    val segments = splitHtmlNoteSegments(markdown)
    if (segments.none { it !is HtmlNoteSegment.Markdown }) return markdown
    return segments.mapNotNull { segment ->
        when (segment) {
            is HtmlNoteSegment.Markdown -> segment.text
            is HtmlNoteSegment.Checklist -> checklistAsExportText(segment.content).ifBlank { null }
            is HtmlNoteSegment.Audio -> "🔊 ${audioTitle(segment.fileName)}"
            is HtmlNoteSegment.Video -> "🎬 ${segment.fileName}"
        }
    }.joinToString("\n\n")
}
