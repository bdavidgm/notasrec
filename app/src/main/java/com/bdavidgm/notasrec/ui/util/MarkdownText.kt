package com.bdavidgm.notasrec.ui.util

/**
 * compose-rich-editor 1.0.0-rc10 serializa párrafos vacíos consecutivos como
 * líneas `<br>`. Aunque HTML sea válido dentro de Markdown, las notas de esta
 * aplicación deben guardar Markdown puro.
 */
private val HTML_BR_LINE = Regex(
    pattern = """(?im)^[\t ]*<br[\t ]*/?>[\t ]*$""",
)
private val HTML_BR_INLINE = Regex(
    pattern = """(?i)<br[\t ]*/?>""",
)

/**
 * Elimina los `<br>` que ocupan una línea completa conservando los saltos de
 * línea circundantes. Un `<br>` incrustado se convierte en el salto duro
 * estándar de Markdown: dos espacios y nueva línea.
 */
fun ensurePureMarkdown(markdown: String): String =
    markdown
        .replace(HTML_BR_LINE, "")
        .replace(HTML_BR_INLINE, "  \n")

private val CODE_FENCE_LINE = Regex("""^\s*```[\p{L}\p{N}_+-]*\s*$""")

/**
 * El editor llegó a guardar cada línea de código en línea con una capa más de
 * comillas (``texto``, ```texto```…) y al abrirla se veían las sobrantes.
 * Devuelve esas líneas a `texto`; no toca bloques ``` ni líneas con varios
 * fragmentos de código.
 */
fun collapseInlineCodeLines(markdown: String): String {
    var inFence = false
    return markdown.lines().joinToString("\n") { line ->
        if (CODE_FENCE_LINE.matches(line)) {
            inFence = !inFence
            return@joinToString line
        }
        if (inFence) return@joinToString line
        val open = line.takeWhile { it == '`' }.length
        val close = line.takeLastWhile { it == '`' }.length
        if (open < 2 || open != close || open * 2 >= line.length) return@joinToString line
        val inner = line.substring(open, line.length - close)
        if ('`' in inner) line else "`$inner`"
    }
}

