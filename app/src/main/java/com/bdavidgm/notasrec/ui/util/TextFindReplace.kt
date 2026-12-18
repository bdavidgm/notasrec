package com.bdavidgm.notasrec.ui.util

/** Índices de inicio de cada coincidencia no solapada de [needle] en [haystack]. */
fun findMatchStarts(haystack: String, needle: String): List<Int> {
    if (needle.isEmpty()) return emptyList()
    val starts = mutableListOf<Int>()
    var i = 0
    while (i <= haystack.length - needle.length) {
        val at = haystack.indexOf(needle, i)
        if (at < 0) break
        starts += at
        i = at + needle.length
    }
    return starts
}

fun countOccurrences(haystack: String, needle: String): Int =
    findMatchStarts(haystack, needle).size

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
): ReplaceRangeResult? {
    if (needle.isEmpty()) return null
    val end = start + needle.length
    if (start < 0 || end > haystack.length) return null
    if (!haystack.regionMatches(start, needle, 0, needle.length)) return null
    val updated = haystack.substring(0, start) + replacement + haystack.substring(end)
    val nextStarts = findMatchStarts(updated, needle)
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
