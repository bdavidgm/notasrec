package com.bdavidgm.notasrec.data

import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.util.zip.ZipInputStream

private val HTML_EXTENSIONS = setOf("html", "htm", "xhtml")
private val MHTML_EXTENSIONS = setOf("mhtml", "mht")

fun isHtmlFileName(name: String): Boolean =
    name.substringAfterLast('.', "").lowercase() in HTML_EXTENSIONS

fun isMhtmlFileName(name: String): Boolean =
    name.substringAfterLast('.', "").lowercase() in MHTML_EXTENSIONS

fun isZipFileName(name: String): Boolean =
    name.substringAfterLast('.', "").lowercase() == "zip"

fun isWebPageFileName(name: String): Boolean =
    isHtmlFileName(name) || isMhtmlFileName(name) || isZipFileName(name)

/** Nombre de archivo sin separadores ni caracteres que el sistema de archivos rechace. */
fun safeFileName(name: String, fallback: String = "pagina.html"): String =
    name.substringAfterLast('/')
        .substringAfterLast('\\')
        .replace(Regex("""[:*?"<>|\n\r\t]"""), "_")
        .trim()
        .trimStart('.')
        .take(120)
        .ifBlank { fallback }

/**
 * Hijo de [baseDir] para una ruta relativa que viene de fuera (ZIP, carpeta
 * elegida). Lanza si la ruta intenta salir de [baseDir].
 */
fun resolveInside(baseDir: File, relativePath: String): File {
    val child = File(baseDir, relativePath)
    val baseCanon = baseDir.canonicalPath + File.separator
    if (!child.canonicalPath.startsWith(baseCanon)) {
        throw SecurityException("Ruta no permitida: $relativePath")
    }
    return child
}

/** Descomprime [input] en [destDir] sin permitir entradas fuera de la carpeta. */
fun extractZipSafely(input: InputStream, destDir: File) {
    ZipInputStream(input).use { zis ->
        var entry = zis.nextEntry
        while (entry != null) {
            val target = resolveInside(destDir, entry.name)
            if (entry.isDirectory) {
                target.mkdirs()
            } else {
                target.parentFile?.mkdirs()
                FileOutputStream(target).use { out -> zis.copyTo(out) }
            }
            zis.closeEntry()
            entry = zis.nextEntry
        }
    }
}

/**
 * Archivo de entrada de una página copiada en [root], relativo a ella. Si la
 * raíz no tiene ningún HTML y solo contiene una carpeta (ZIP con carpeta
 * envolvente), se busca dentro de esa carpeta.
 */
fun detectWebEntryPath(root: File, preferredName: String? = null): String? {
    if (preferredName != null) {
        val preferred = File(root, preferredName)
        if (preferred.isFile) return preferredName
    }
    var dir = root
    var prefix = ""
    while (true) {
        val children = dir.listFiles()?.toList().orEmpty()
        val files = children.filter { it.isFile }
        val pick = pickEntryFile(files, children.filter { it.isDirectory })
        if (pick != null) return prefix + pick.name
        val dirs = children.filter { it.isDirectory }
        if (files.isNotEmpty() || dirs.size != 1) return null
        dir = dirs.single()
        prefix += dir.name + "/"
    }
}

private fun pickEntryFile(files: List<File>, dirs: List<File>): File? {
    val sorted = files.sortedBy { it.name.lowercase() }
    sorted.firstOrNull { it.name.lowercase() in setOf("index.html", "index.htm") }?.let { return it }
    val html = sorted.filter { isHtmlFileName(it.name) }
    if (html.isNotEmpty()) {
        // "Guardar página completa" deja `pagina.html` junto a `pagina_files/`.
        val dirNames = dirs.map { it.name.lowercase() }.toSet()
        return html.firstOrNull { file ->
            val base = file.nameWithoutExtension.lowercase()
            "${base}_files" in dirNames || "${base}-files" in dirNames || "${base}_archivos" in dirNames
        } ?: html.first()
    }
    return sorted.firstOrNull { isMhtmlFileName(it.name) }
}

private val RESOURCE_EXTENSIONS = setOf(
    "css", "js", "mjs", "png", "jpg", "jpeg", "gif", "webp", "svg", "ico", "bmp", "avif",
    "woff", "woff2", "ttf", "otf", "eot", "mp3", "ogg", "wav", "m4a", "mp4", "webm",
)

/**
 * Primer tramo de las rutas relativas que [htmlFile] cita y que no existen a su
 * lado: p. ej. `pagina_files` cuando "Abrir con" solo entregó el HTML. Se miran
 * las rutas dentro de una carpeta y los archivos sueltos que son recursos
 * (CSS, imágenes...), no los enlaces a otras páginas.
 */
fun missingLocalResources(htmlFile: File): List<String> {
    val html = htmlFile.readText(Charsets.UTF_8)
    val dir = htmlFile.parentFile ?: return emptyList()
    val refs = mutableSetOf<String>()
    Regex("""(?i)\b(?:src|href|poster|data-src)\s*=\s*["']([^"']+)["']""")
        .findAll(html).forEach { refs += it.groupValues[1] }
    Regex("""(?i)\bsrcset\s*=\s*["']([^"']+)["']""").findAll(html).forEach { match ->
        match.groupValues[1].split(',').forEach { refs += it.trim().substringBefore(' ') }
    }
    Regex("""(?i)url\(\s*['"]?([^'")]+)['"]?\s*\)""")
        .findAll(html).forEach { refs += it.groupValues[1] }

    val missing = sortedSetOf<String>()
    for (raw in refs) {
        val path = localRelativePath(raw) ?: continue
        val isResource = '/' in path ||
            path.substringAfterLast('.', "").lowercase() in RESOURCE_EXTENSIONS
        if (!isResource) continue
        val top = path.substringBefore('/')
        if (top.isEmpty() || top == "..") continue
        if (!File(dir, path).exists()) missing += top
    }
    return missing.toList()
}

/** Ruta relativa decodificada o null si es absoluta, de otro esquema o un ancla. */
private fun localRelativePath(raw: String): String? {
    val value = decodeBasicHtmlEntities(raw.trim()).substringBefore('#').substringBefore('?')
    if (value.isEmpty() || value.startsWith('/') || value.startsWith('\\')) return null
    if (Regex("""^[a-zA-Z][a-zA-Z0-9+.-]*:""").containsMatchIn(value)) return null
    return decodePercent(value).replace('\\', '/').removePrefix("./").ifEmpty { null }
}

/** `%20` y compañía; `URLDecoder` convertiría también `+` en espacio. */
private fun decodePercent(text: String): String {
    if ('%' !in text) return text
    val bytes = java.io.ByteArrayOutputStream()
    var i = 0
    while (i < text.length) {
        val c = text[i]
        val hex = if (c == '%' && i + 2 < text.length) text.substring(i + 1, i + 3).toIntOrNull(16) else null
        if (hex != null) {
            bytes.write(hex)
            i += 3
        } else {
            val end = i + Character.charCount(text.codePointAt(i))
            bytes.write(text.substring(i, end).toByteArray(Charsets.UTF_8))
            i = end
        }
    }
    return String(bytes.toByteArray(), Charsets.UTF_8)
}

/**
 * Id de documento de `ExternalStorageProvider` (`primary:Download/x.html`) para
 * una ruta absoluta del almacenamiento compartido, o null si no lo es.
 */
fun storagePathToDocumentId(path: String): String? {
    Regex("""^/(?:storage/emulated/\d+|sdcard)/(.+)$""").find(path)?.let {
        return "primary:" + it.groupValues[1]
    }
    Regex("""^/storage/([0-9A-Fa-f]{4}-[0-9A-Fa-f]{4})/(.+)$""").find(path)?.let {
        return it.groupValues[1] + ":" + it.groupValues[2]
    }
    return null
}

/** Carpeta que contiene el documento [documentId] (`primary:a/b.html` → `primary:a`). */
fun parentDocumentId(documentId: String): String {
    val slash = documentId.lastIndexOf('/')
    return if (slash >= 0) documentId.substring(0, slash) else documentId.substringBefore(':') + ":"
}

fun childDocumentId(parentId: String, name: String): String =
    if (parentId.endsWith(':')) parentId + name else "$parentId/$name"

/** ¿[documentId] es [treeId] o está dentro de esa carpeta? */
fun isDocumentInside(documentId: String, treeId: String): Boolean =
    documentId == treeId ||
        documentId.startsWith(if (treeId.endsWith(':')) treeId else "$treeId/")

/** `<title>` de un HTML o `Subject:` de un MHTML, para titular la nota. */
fun extractWebPageTitle(head: String, isMhtml: Boolean): String? {
    val raw = if (isMhtml) {
        Regex("""(?im)^Subject:\s*(.+)$""").find(head)?.groupValues?.get(1)
            ?.let(::decodeMimeEncodedWord)
    } else {
        Regex("""(?is)<title[^>]*>(.*?)</title>""").find(head)?.groupValues?.get(1)
            ?.let(::decodeBasicHtmlEntities)
    }
    return raw?.replace(Regex("""\s+"""), " ")?.trim()?.takeIf { it.isNotEmpty() }?.take(200)
}

private fun decodeBasicHtmlEntities(text: String): String =
    text.replace("&amp;", "&")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .replace("&#39;", "'")
        .replace("&nbsp;", " ")

/** Chrome codifica el asunto como `=?utf-8?Q?...?=`; se decodifica lo básico. */
private fun decodeMimeEncodedWord(text: String): String {
    val pattern = Regex("""=\?([^?]+)\?([QqBb])\?([^?]*)\?=""")
    return pattern.replace(text) { match ->
        val charset = runCatching { charset(match.groupValues[1]) }.getOrDefault(Charsets.UTF_8)
        val payload = match.groupValues[3]
        runCatching {
            if (match.groupValues[2].equals("B", ignoreCase = true)) {
                String(decodeBase64(payload), charset)
            } else {
                val bytes = java.io.ByteArrayOutputStream()
                var i = 0
                while (i < payload.length) {
                    val c = payload[i]
                    when {
                        c == '_' -> bytes.write(' '.code)
                        c == '=' && i + 2 < payload.length -> {
                            bytes.write(payload.substring(i + 1, i + 3).toInt(16))
                            i += 2
                        }
                        else -> bytes.write(c.code)
                    }
                    i++
                }
                String(bytes.toByteArray(), charset)
            }
        }.getOrDefault(match.value)
    }
}

private class MimePart(
    val mime: String,
    val charset: String?,
    val location: String?,
    val contentId: String?,
    val bytes: ByteArray,
)

private val MIME_EXTENSIONS = mapOf(
    "text/html" to "html",
    "text/css" to "css",
    "text/javascript" to "js",
    "application/javascript" to "js",
    "image/png" to "png",
    "image/jpeg" to "jpg",
    "image/gif" to "gif",
    "image/webp" to "webp",
    "image/svg+xml" to "svg",
    "image/x-icon" to "ico",
    "image/vnd.microsoft.icon" to "ico",
    "font/woff" to "woff",
    "font/woff2" to "woff2",
    "application/font-woff" to "woff",
    "font/ttf" to "ttf",
    "font/otf" to "otf",
)

/**
 * Convierte un MHTML (lo que guarda Chrome en Android) en una carpeta normal:
 * el HTML principal en [destDir] y el resto en `recursos/`, con las URL
 * originales reescritas a rutas relativas. Así la página se sirve, edita y
 * exporta igual que una guardada como "página completa".
 * Devuelve el nombre del HTML principal o null si el archivo no es MHTML válido.
 */
fun convertMhtmlToFolder(source: File, destDir: File): String? {
    val raw = String(source.readBytes(), Charsets.ISO_8859_1)
    val headerEnd = blankLineEnd(raw, 0) ?: return null
    val headers = parseMimeHeaders(raw.substring(0, headerEnd))
    val boundary = Regex("""boundary\s*=\s*"?([^";\r\n]+)"?""", RegexOption.IGNORE_CASE)
        .find(headers["content-type"].orEmpty())
        ?.groupValues?.get(1)?.trim()
        ?: return null
    val delimiter = "--$boundary"
    val parts = mutableListOf<MimePart>()
    var pos = raw.indexOf(delimiter, headerEnd)
    while (pos >= 0) {
        var start = pos + delimiter.length
        if (raw.startsWith("--", start)) break
        while (start < raw.length && (raw[start] == '\r' || raw[start] == '\n')) start++
        val next = raw.indexOf(delimiter, start)
        val end = if (next < 0) raw.length else next
        parseMimePart(raw.substring(start, end))?.let { parts += it }
        pos = next
    }
    val main = parts.firstOrNull { it.mime == "text/html" } ?: return null

    val resourceDir = "recursos"
    val names = HashMap<MimePart, String>()
    parts.filter { it !== main }.forEachIndexed { index, part ->
        val fromLocation = part.location
            ?.substringBefore('?')?.substringBefore('#')
            ?.substringAfterLast('/')
            ?.substringAfterLast('.', "")
            ?.lowercase()
            ?.takeIf { it.length in 1..5 && it.all(Char::isLetterOrDigit) }
        val extension = MIME_EXTENSIONS[part.mime] ?: fromLocation ?: "bin"
        names[part] = "$resourceDir/$index.$extension"
    }

    fun rewrite(text: String, fromResourceDir: Boolean): String {
        val replacements = mutableListOf<Pair<String, String>>()
        for ((part, path) in names) {
            val target = if (fromResourceDir) path.removePrefix("$resourceDir/") else path
            part.location?.takeIf { it.isNotBlank() }?.let { url ->
                replacements += url to target
                if ('&' in url) replacements += url.replace("&", "&amp;") to target
            }
            part.contentId?.takeIf { it.isNotBlank() }?.let { id -> replacements += "cid:$id" to target }
        }
        var out = text
        for ((from, to) in replacements.sortedByDescending { it.first.length }) {
            out = out.replace(from, to)
        }
        return out
    }

    fun isText(part: MimePart) =
        part.mime == "text/html" || part.mime == "text/css" || part.mime == "image/svg+xml"

    fun textOf(part: MimePart): String {
        val charset = part.charset?.let { runCatching { charset(it) }.getOrNull() } ?: Charsets.UTF_8
        return String(part.bytes, charset)
    }

    destDir.mkdirs()
    for ((part, path) in names) {
        val target = resolveInside(destDir, path)
        target.parentFile?.mkdirs()
        if (isText(part)) {
            target.writeText(rewrite(textOf(part), fromResourceDir = true), Charsets.UTF_8)
        } else {
            target.writeBytes(part.bytes)
        }
    }
    val mainName = if (File(destDir, "index.html").exists()) "pagina_mhtml.html" else "index.html"
    val html = rewrite(textOf(main), fromResourceDir = false)
        .replace(Regex("""(<meta[^>]*charset\s*=\s*["']?)[\w-]+""", RegexOption.IGNORE_CASE), "$1utf-8")
    File(destDir, mainName).writeText(html, Charsets.UTF_8)
    return mainName
}

/** Fin de la cabecera MIME que empieza en [from] (tras la línea en blanco). */
private fun blankLineEnd(text: String, from: Int): Int? {
    val crlf = text.indexOf("\r\n\r\n", from)
    val lf = text.indexOf("\n\n", from)
    return when {
        crlf >= 0 && (lf < 0 || crlf < lf) -> crlf + 4
        lf >= 0 -> lf + 2
        else -> null
    }
}

/** Cabeceras en minúsculas, con las líneas de continuación ya unidas. */
private fun parseMimeHeaders(block: String): Map<String, String> {
    val out = mutableMapOf<String, String>()
    var lastKey: String? = null
    for (line in block.replace("\r\n", "\n").split('\n')) {
        if (line.isEmpty()) continue
        if ((line[0] == ' ' || line[0] == '\t') && lastKey != null) {
            out[lastKey] = out[lastKey] + " " + line.trim()
            continue
        }
        val colon = line.indexOf(':')
        if (colon <= 0) continue
        val key = line.substring(0, colon).trim().lowercase()
        out[key] = line.substring(colon + 1).trim()
        lastKey = key
    }
    return out
}

private fun parseMimePart(text: String): MimePart? {
    val headerEnd = blankLineEnd(text, 0) ?: return null
    val headers = parseMimeHeaders(text.substring(0, headerEnd))
    val body = text.substring(headerEnd).trimEnd('\r', '\n')
    val contentType = headers["content-type"].orEmpty()
    val mime = contentType.substringBefore(';').trim().lowercase().ifEmpty { "application/octet-stream" }
    val charset = Regex("""charset\s*=\s*"?([^";\s]+)"?""", RegexOption.IGNORE_CASE)
        .find(contentType)?.groupValues?.get(1)
    val bytes = when (headers["content-transfer-encoding"]?.trim()?.lowercase()) {
        "base64" -> decodeBase64(body)
        "quoted-printable" -> decodeQuotedPrintable(body)
        else -> body.toByteArray(Charsets.ISO_8859_1)
    }
    return MimePart(
        mime = mime,
        charset = charset,
        location = headers["content-location"]?.trim(),
        contentId = headers["content-id"]?.trim()?.removePrefix("<")?.removeSuffix(">"),
        bytes = bytes,
    )
}

private fun decodeQuotedPrintable(text: String): ByteArray {
    val out = java.io.ByteArrayOutputStream(text.length)
    var i = 0
    while (i < text.length) {
        val c = text[i]
        if (c == '=') {
            when {
                text.startsWith("\r\n", i + 1) -> { i += 3; continue }
                text.startsWith("\n", i + 1) -> { i += 2; continue }
                i + 2 < text.length -> {
                    val hex = text.substring(i + 1, i + 3).toIntOrNull(16)
                    if (hex != null) {
                        out.write(hex)
                        i += 3
                        continue
                    }
                }
            }
        }
        out.write(c.code and 0xFF)
        i++
    }
    return out.toByteArray()
}

/** `java.util.Base64` exige API 26 y `android.util.Base64` no existe en los tests JVM. */
private fun decodeBase64(text: String): ByteArray {
    val alphabet = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/"
    val out = java.io.ByteArrayOutputStream()
    var buffer = 0
    var bits = 0
    for (c in text) {
        val value = alphabet.indexOf(c)
        if (value < 0) continue
        buffer = (buffer shl 6) or value
        bits += 6
        if (bits >= 8) {
            bits -= 8
            out.write((buffer shr bits) and 0xFF)
        }
    }
    return out.toByteArray()
}
