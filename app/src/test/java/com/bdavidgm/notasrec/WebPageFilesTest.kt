package com.bdavidgm.notasrec

import com.bdavidgm.notasrec.data.childDocumentId
import com.bdavidgm.notasrec.data.convertMhtmlToFolder
import com.bdavidgm.notasrec.data.detectWebEntryPath
import com.bdavidgm.notasrec.data.extractWebPageTitle
import com.bdavidgm.notasrec.data.extractZipSafely
import com.bdavidgm.notasrec.data.isDocumentInside
import com.bdavidgm.notasrec.data.isWebPageFileName
import com.bdavidgm.notasrec.data.missingLocalResources
import com.bdavidgm.notasrec.data.parentDocumentId
import com.bdavidgm.notasrec.data.resolveInside
import com.bdavidgm.notasrec.data.safeFileName
import com.bdavidgm.notasrec.data.storagePathToDocumentId
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class WebPageFilesTest {

    @get:Rule
    val temp = TemporaryFolder()

    @Test
    fun detectsMissingFilesFolderNextToHtml() {
        val root = temp.newFolder("open_with")
        val html = File(root, "Receta.html")
        html.writeText(
            """
            <link rel="stylesheet" href="Receta_files/estilo.css">
            <img src="Receta%20fotos/a.jpg" srcset="Receta_files/b.png 2x">
            <div style="background:url('fondo.png')"></div>
            <a href="otra.html">otra</a>
            <a href="https://example.com/x.css">x</a>
            <img src="data:image/png;base64,AAAA">
            <script src="local.js"></script>
            """.trimIndent(),
        )
        File(root, "local.js").writeText("")
        assertEquals(listOf("Receta fotos", "Receta_files", "fondo.png"), missingLocalResources(html))
    }

    @Test
    fun noMissingResourcesWhenFolderWasCopied() {
        val root = temp.newFolder("complete")
        val html = File(root, "p.html")
        html.writeText("""<img src="p_files/a.png">""")
        File(root, "p_files").mkdirs()
        File(root, "p_files/a.png").writeText("x")
        assertTrue(missingLocalResources(html).isEmpty())
    }

    @Test
    fun storagePathsMapToExternalDocumentIds() {
        assertEquals("primary:Download/p.html", storagePathToDocumentId("/storage/emulated/0/Download/p.html"))
        assertEquals("primary:Download/p.html", storagePathToDocumentId("/sdcard/Download/p.html"))
        assertEquals("1A2B-3C4D:Web/p.html", storagePathToDocumentId("/storage/1A2B-3C4D/Web/p.html"))
        assertNull(storagePathToDocumentId("/data/user/0/app/p.html"))
        assertEquals("primary:Download", parentDocumentId("primary:Download/p.html"))
        assertEquals("primary:", parentDocumentId("primary:p.html"))
        assertEquals("primary:p_files", childDocumentId("primary:", "p_files"))
        assertEquals("primary:Download/p_files", childDocumentId("primary:Download", "p_files"))
        assertTrue(isDocumentInside("primary:Download/Web", "primary:Download"))
        assertTrue(isDocumentInside("primary:Download", "primary:"))
        assertFalse(isDocumentInside("primary:Downloads", "primary:Download"))
    }

    @Test
    fun prefersIndexHtml() {
        val root = temp.newFolder("site")
        File(root, "about.html").writeText("a")
        File(root, "index.html").writeText("i")
        assertEquals("index.html", detectWebEntryPath(root))
    }

    @Test
    fun picksHtmlWithItsFilesFolder() {
        val root = temp.newFolder("saved")
        File(root, "aaa.html").writeText("otra")
        File(root, "Receta.html").writeText("<html/>")
        File(root, "Receta_files").mkdirs()
        assertEquals("Receta.html", detectWebEntryPath(root))
    }

    @Test
    fun descendsIntoSingleWrapperFolder() {
        val root = temp.newFolder("zip")
        val inner = File(root, "pagina").apply { mkdirs() }
        File(inner, "index.htm").writeText("x")
        assertEquals("pagina/index.htm", detectWebEntryPath(root))
    }

    @Test
    fun usesPreferredNameAndFallsBackToMhtml() {
        val root = temp.newFolder("mix")
        File(root, "copia.mhtml").writeText("x")
        assertEquals("copia.mhtml", detectWebEntryPath(root))
        File(root, "elegida.html").writeText("x")
        assertEquals("elegida.html", detectWebEntryPath(root, preferredName = "elegida.html"))
    }

    @Test
    fun noEntryWhenThereIsNoPage() {
        val root = temp.newFolder("empty")
        File(root, "foto.jpg").writeText("x")
        assertNull(detectWebEntryPath(root))
    }

    @Test(expected = SecurityException::class)
    fun resolveInsideRejectsParentTraversal() {
        resolveInside(temp.newFolder("base"), "../fuera.txt")
    }

    @Test
    fun resolveInsideAcceptsNestedPaths() {
        val base = temp.newFolder("base2")
        assertEquals(File(base, "a/b.css").canonicalPath, resolveInside(base, "a/b.css").canonicalPath)
    }

    @Test(expected = SecurityException::class)
    fun zipSlipIsRejected() {
        val bytes = ByteArrayOutputStream().also { buffer ->
            ZipOutputStream(buffer).use { zos ->
                zos.putNextEntry(ZipEntry("../../evil.txt"))
                zos.write("x".toByteArray())
                zos.closeEntry()
            }
        }.toByteArray()
        extractZipSafely(ByteArrayInputStream(bytes), temp.newFolder("dest"))
    }

    @Test
    fun zipIsExtractedKeepingFolders() {
        val bytes = ByteArrayOutputStream().also { buffer ->
            ZipOutputStream(buffer).use { zos ->
                zos.putNextEntry(ZipEntry("web/index.html"))
                zos.write("<html/>".toByteArray())
                zos.closeEntry()
                zos.putNextEntry(ZipEntry("web/css/s.css"))
                zos.write("body{}".toByteArray())
                zos.closeEntry()
            }
        }.toByteArray()
        val dest = temp.newFolder("out")
        extractZipSafely(ByteArrayInputStream(bytes), dest)
        assertEquals("body{}", File(dest, "web/css/s.css").readText())
        assertEquals("web/index.html", detectWebEntryPath(dest))
    }

    @Test
    fun titlesFromHtmlAndMhtml() {
        assertEquals(
            "Pan & vino",
            extractWebPageTitle("<head><title>\n Pan &amp; vino </title></head>", isMhtml = false),
        )
        assertEquals(
            "Canción",
            extractWebPageTitle("From: <x>\nSubject: =?utf-8?Q?Canci=C3=B3n?=\n", isMhtml = true),
        )
        assertEquals(
            "Hola",
            extractWebPageTitle("Subject: =?utf-8?B?SG9sYQ==?=\n", isMhtml = true),
        )
        assertNull(extractWebPageTitle("<head></head>", isMhtml = false))
    }

    @Test
    fun mhtmlBecomesFolderWithLocalResources() {
        val boundary = "----MultipartBoundary--abc----"
        val mhtml = """
            From: <Saved by Blink>
            Subject: Prueba
            MIME-Version: 1.0
            Content-Type: multipart/related;
            	type="text/html";
            	boundary="$boundary"

            --$boundary
            Content-Type: text/html
            Content-ID: <frame-1@mhtml.blink>
            Content-Transfer-Encoding: quoted-printable
            Content-Location: https://ejemplo.com/pagina

            <html><head><meta charset=3D"windows-1252"><link rel=3D"stylesheet" href=3D"https://ejemplo.c=
            om/s.css?a=1&amp;b=2"></head><body><img src=3D"https://ejemplo.com/f.png">Caf=C3=A9</body></html>
            --$boundary
            Content-Type: text/css
            Content-Transfer-Encoding: quoted-printable
            Content-Location: https://ejemplo.com/s.css?a=1&b=2

            body { background: url("https://ejemplo.com/f.png"); }
            --$boundary
            Content-Type: image/png
            Content-Transfer-Encoding: base64
            Content-Location: https://ejemplo.com/f.png

            AQID
            --$boundary--
        """.trimIndent().replace("\n", "\r\n")
        val dir = temp.newFolder("mhtml")
        val source = File(dir, "copia.mhtml").apply { writeText(mhtml, Charsets.ISO_8859_1) }

        val entry = convertMhtmlToFolder(source, dir)

        assertEquals("index.html", entry)
        val html = File(dir, "index.html").readText()
        assertTrue(html.contains("Café"))
        assertTrue(html.contains("charset=\"utf-8\""))
        assertFalse(html.contains("https://ejemplo.com"))
        val cssPath = Regex("""href="(recursos/[^"]+)"""").find(html)!!.groupValues[1]
        val imgPath = Regex("""src="(recursos/[^"]+)"""").find(html)!!.groupValues[1]
        val css = File(dir, cssPath).readText()
        assertEquals("url(\"${imgPath.removePrefix("recursos/")}\")", Regex("""url\("[^"]+"\)""").find(css)!!.value)
        assertEquals(listOf<Byte>(1, 2, 3), File(dir, imgPath).readBytes().toList())
    }

    @Test
    fun nonMhtmlIsRejected() {
        val dir = temp.newFolder("bad")
        val source = File(dir, "x.mhtml").apply { writeText("<html></html>") }
        assertNull(convertMhtmlToFolder(source, dir))
    }

    @Test
    fun fileNamesAreSanitized() {
        assertEquals("pagina.html", safeFileName("../../"))
        assertEquals("a_b.html", safeFileName("dir/a:b.html"))
        assertTrue(isWebPageFileName("X.MHT"))
        assertFalse(isWebPageFileName("foto.png"))
    }
}
