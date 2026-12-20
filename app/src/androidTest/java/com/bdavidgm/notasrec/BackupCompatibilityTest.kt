package com.bdavidgm.notasrec

import android.net.Uri
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.bdavidgm.notasrec.data.NotasRepository
import com.bdavidgm.notasrec.data.NoteKind
import com.bdavidgm.notasrec.data.local.AppDatabase
import com.bdavidgm.notasrec.data.local.NoteEntity
import com.bdavidgm.notasrec.data.local.NoteWebPageEntity
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Copias ZIP: las de la versión 1 (app anterior) siguen entrando y las de la 2 no pierden nada. */
@RunWith(AndroidJUnit4::class)
class BackupCompatibilityTest {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val databases = mutableListOf<AppDatabase>()
    private val workDir = File(context.cacheDir, "backup-test").apply { mkdirs() }

    @Before
    fun setUp() {
        workDir.deleteRecursively()
        workDir.mkdirs()
    }

    @After
    fun tearDown() {
        databases.forEach { it.close() }
        workDir.deleteRecursively()
    }

    private fun newDatabase(): AppDatabase =
        Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .build()
            .also { databases += it }

    @Test
    fun importsVersion1Backup() = runBlocking {
        val zip = File(workDir, "v1.zip")
        ZipOutputStream(zip.outputStream()).use { zos ->
            zos.putNextEntry(ZipEntry("manifest.json"))
            zos.write(V1_MANIFEST.toByteArray())
            zos.closeEntry()
            zos.putNextEntry(ZipEntry("audios/uid-audio/0.m4a"))
            zos.write(byteArrayOf(1, 2, 3, 4))
            zos.closeEntry()
        }
        val db = newDatabase()
        val dao = db.notasDao()
        val repository = NotasRepository(dao, context)

        val imported = repository.importNotesFromZip(Uri.fromFile(zip))

        assertEquals(3, imported)
        val parentId = dao.getNoteIdByUid("uid-parent")!!
        val parent = dao.getNote(parentId)!!
        assertEquals("Compra", parent.title)
        assertEquals(NoteKind.CHECKLIST.name, parent.kind)
        assertEquals("[x] pan\n[ ] leche", parent.content)
        assertEquals("", parent.checklistContent)
        assertEquals(1, dao.countTagsForNote(parentId))

        val child = dao.getNote(dao.getNoteIdByUid("uid-child")!!)!!
        assertEquals(parentId, child.parentId)
        assertTrue(child.content.contains("notas://nota/uid-parent"))

        val audioId = dao.getNoteIdByUid("uid-audio")!!
        val track = dao.getAudiosForNoteExport(audioId).single()
        assertEquals("Pista", track.displayName)
        assertTrue(File(track.storedPath).isFile)
        assertNull(dao.getWebPage(audioId))
    }

    @Test
    fun version2RoundTripKeepsHtmlChecklistAndWebPage() = runBlocking {
        val sourceDb = newDatabase()
        val sourceDao = sourceDb.notasDao()
        val source = NotasRepository(sourceDao, context)
        val noteId = sourceDao.insertNote(
            NoteEntity(
                uid = "uid-html",
                title = "Receta",
                content = "# Paso 1\n\n**Mezclar**",
                kind = NoteKind.HTML.name,
                createdAtMillis = 10,
                updatedAtMillis = 20,
                checklistContent = "[ ] harina\n[x] huevos",
            ),
        )
        val root = source.webPageRoot(noteId)
        root.deleteRecursively()
        File(root, "receta_files").mkdirs()
        File(root, "receta.html").writeText("<html><head><title>Receta</title></head></html>")
        File(root, "receta_files/estilo.css").writeText("body{color:red}")
        sourceDao.upsertWebPage(
            NoteWebPageEntity(
                noteId = noteId,
                rootDir = "note_web/$noteId",
                entryPath = "receta.html",
                sourceName = "receta.html",
                isMhtml = false,
                importedAtMillis = 30,
            ),
        )

        val zip = File(workDir, "v2.zip")
        source.exportAllNotesToZip(Uri.fromFile(zip))
        root.deleteRecursively()

        val targetDb = newDatabase()
        val targetDao = targetDb.notasDao()
        val target = NotasRepository(targetDao, context)
        assertEquals(1, target.importNotesFromZip(Uri.fromFile(zip)))

        val restoredId = targetDao.getNoteIdByUid("uid-html")!!
        val restored = targetDao.getNote(restoredId)!!
        assertEquals(NoteKind.HTML.name, restored.kind)
        assertEquals("# Paso 1\n\n**Mezclar**", restored.content)
        assertEquals("[ ] harina\n[x] huevos", restored.checklistContent)

        val page = targetDao.getWebPage(restoredId)
        assertNotNull(page)
        assertEquals("receta.html", page!!.entryPath)
        assertEquals(30L, page.importedAtMillis)
        val restoredRoot = File(context.filesDir, page.rootDir)
        assertEquals("body{color:red}", File(restoredRoot, "receta_files/estilo.css").readText())
        assertTrue(File(restoredRoot, "receta.html").isFile)
        restoredRoot.deleteRecursively()
    }

    private companion object {
        val V1_MANIFEST = """
            {
              "schemaVersion": 1,
              "exportedAtMillis": 1,
              "notes": [
                {
                  "exportId": "uid-parent",
                  "title": "Compra",
                  "kind": "CHECKLIST",
                  "content": "[x] pan\n[ ] leche",
                  "bodyImages": [],
                  "createdAtMillis": 1,
                  "updatedAtMillis": 2,
                  "tags": ["casa"],
                  "images": [],
                  "audios": []
                },
                {
                  "exportId": "uid-child",
                  "title": "Detalle",
                  "kind": "TEXT",
                  "parentExportId": "uid-parent",
                  "content": "Ver [Compra](notas://nota/uid-parent)",
                  "bodyImages": [],
                  "createdAtMillis": 3,
                  "updatedAtMillis": 4,
                  "tags": [],
                  "images": [],
                  "audios": []
                },
                {
                  "exportId": "uid-audio",
                  "title": "Grabación",
                  "kind": "AUDIO",
                  "content": "",
                  "bodyImages": [],
                  "createdAtMillis": 5,
                  "updatedAtMillis": 6,
                  "tags": [],
                  "images": [],
                  "audios": [
                    {"path": "audios/uid-audio/0.m4a", "displayName": "Pista", "durationMillis": 1000, "sortOrder": 0}
                  ]
                }
              ]
            }
        """.trimIndent()
    }
}
