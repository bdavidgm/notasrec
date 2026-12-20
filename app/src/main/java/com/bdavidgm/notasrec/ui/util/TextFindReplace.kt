package com.bdavidgm.notasrec.ui.util

/**
 * Índices de inicio de cada coincidencia no solapada de [needle] en [haystack].
 * Con [matchCase] en falso no se distinguen mayúsculas de minúsculas.
 */
fun findMatchStarts(haystack: String, needle: String, matchCase: Boolean = true): List<Int> {
    if (needle.isEmpty()) return emptyList()
    val starts = mutableListOf<Int>()
    var i = 0
    while (i <= haystack.length - needle.length) {
        val at = haystack.indexOf(needle, i, ignoreCase = !matchCase)
        if (at < 0) break
        starts += at
        i = at + needle.length
    }
    return starts
}

fun countOccurrences(haystack: String, needle: String, matchCase: Boolean = true): Int =
    findMatchStarts(haystack, needle, matchCase).size

/** Sustituye todas las coincidencias no solapadas, respetando [matchCase]. */
fun replaceAllOccurrences(
    haystack: String,
    needle: String,
    replacement: String,
    matchCase: Boolean = true,
): String {
    val starts = findMatchStarts(haystack, needle, matchCase)
    if (starts.isEmpty()) return haystack
    val out = StringBuilder(haystack.length)
    var copied = 0
    for (start in starts) {
        out.append(haystack, copied, start)
        out.append(replacement)
        copied = start + needle.length
    }
    out.append(haystack, copied, haystack.length)
    return out.toString()
}

data class ReplaceRangeResult(
    val text: String,
    val nextMatchStarts: List<Int>,
    val nextActiveIndex: Int,
)

/**
 * Sustituye una única aparición en `[start, start + needle.length)` por [replacement]
 * y elige la siguiente coincidencia a partir del final del texto insertado
 * (dando la vuelta al inicio si no quedan más por debajo).
 */
fun replaceOccurrenceAt(
    haystack: String,
    start: Int,
    needle: String,
    replacement: String,
    matchCase: Boolean = true,
): ReplaceRangeResult? {
    if (needle.isEmpty()) return null
    val end = start + needle.length
    if (start < 0 || end > haystack.length) return null
    if (!haystack.regionMatches(start, needle, 0, needle.length, ignoreCase = !matchCase)) return null
    val updated = haystack.substring(0, start) + replacement + haystack.substring(end)
    val nextStarts = findMatchStarts(updated, needle, matchCase)
    val afterReplacement = start + replacement.length
    val nextIndex = when {
        nextStarts.isEmpty() -> -1
        else -> nextStarts.indexOfFirst { it >= afterReplacement }.let { if (it >= 0) it else 0 }
    }
    return ReplaceRangeResult(
        text = updated,
        nextMatchStarts = nextStarts,
        nextActiveIndex = nextIndex,
    )
}
