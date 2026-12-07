package com.bdavidgm.notasrec.ui.util

data class TextNoteStats(
    val characters: Int,
    val words: Int,
    val paragraphs: Int,
    val lineBreaks: Int,
)

/**
 * Párrafos = cambios de línea dobles (`\n\n` sin solapar) + 1 si tras el último
 * queda texto. Los saltos de línea son todos los `\n`, incluidos los simples.
 */
fun textNoteStats(content: String): TextNoteStats {
    val characters = content.length
    val words = content.split(Regex("\\s+")).count { it.isNotEmpty() }
    val lineBreaks = content.count { it == '\n' }

    var doubleBreaks = 0
    var lastDoubleEnd = -1
    var i = 0
    while (i < content.length - 1) {
        if (content[i] == '\n' && content[i + 1] == '\n') {
            doubleBreaks++
            lastDoubleEnd = i + 2
            i += 2
        } else {
            i++
        }
    }
    val textAfterLastDouble = if (lastDoubleEnd < 0) {
        content.isNotEmpty()
    } else {
        lastDoubleEnd < content.length
    }
    val paragraphs = doubleBreaks + if (textAfterLastDouble) 1 else 0

    return TextNoteStats(
        characters = characters,
        words = words,
        paragraphs = paragraphs,
        lineBreaks = lineBreaks,
    )
}
