package com.bdavidgm.notasrec

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.bdavidgm.notasrec.data.local.AppDatabase
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Crea a mano una base de datos con el esquema de la versión 6 (la instalada
 * hoy en el teléfono), la abre con Room y comprueba que la migración a la 7
 * conserva todo y añade lo nuevo vacío.
 */
@RunWith(AndroidJUnit4::class)
class Migration6To7Test {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val dbName = "migration-6-7-test.db"

    @Before
    fun setUp() {
        context.deleteDatabase(dbName)
    }

    @After
    fun tearDown() {
        context.deleteDatabase(dbName)
    }

    @Test
    fun migrationKeepsExistingNotesTagsAudiosAndReminders() = runBlocking {
        createVersion6Database()

        val db = Room.databaseBuilder(context, AppDatabase::class.java, dbName)
            .addMigrations(*AppDatabase.ALL_MIGRATIONS)
            .build()
        try {
            val dao = db.notasDao()
            val note = dao.getNote(1)
            assertNotNull(note)
            assertEquals("uid-1", note!!.uid)
            assertEquals("Compra", note.title)
            assertEquals("[x] pan\n[ ] leche", note.content)
            assertEquals("CHECKLIST", note.kind)
            assertEquals(1_700_000_000_000L, note.reminderAtMillis)
            assertEquals("", note.checklistContent)

            val child = dao.getNote(2)
            assertEquals(1L, child!!.parentId)
            assertEquals("TEXT", child.kind)

            assertEquals("casa", dao.getTagByName("casa")?.name)
            assertEquals(1, dao.countTagsForNote(1))
            assertEquals("Pista 1", dao.getAudiosForNoteExport(2).single().displayName)
            assertEquals(1, dao.getImagesForNoteExport(2).size)
            assertNull(dao.getWebPage(1))
        } finally {
            db.close()
        }
    }

    private fun createVersion6Database() {
        val file = context.getDatabasePath(dbName)
        file.parentFile?.mkdirs()
        val db = SQLiteDatabase.openOrCreateDatabase(file, null)
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `notes` (
                `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                `uid` TEXT NOT NULL,
                `title` TEXT NOT NULL,
                `content` TEXT NOT NULL,
                `kind` TEXT NOT NULL,
                `createdAtMillis` INTEGER NOT NULL,
                `updatedAtMillis` INTEGER NOT NULL,
                `parentId` INTEGER,
                `reminderAtMillis` INTEGER,
                `reminderWithSound` INTEGER NOT NULL,
                `reminderSoundUri` TEXT,
                `reminderSoundName` TEXT
            )
            """.trimIndent(),
        )
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_notes_uid` ON `notes` (`uid`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_notes_parentId` ON `notes` (`parentId`)")
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `tags` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL)",
        )
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_tags_name` ON `tags` (`name`)")
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `note_tags` (
                `noteId` INTEGER NOT NULL,
                `tagId` INTEGER NOT NULL,
                PRIMARY KEY(`noteId`, `tagId`),
                FOREIGN KEY(`noteId`) REFERENCES `notes`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE,
                FOREIGN KEY(`tagId`) REFERENCES `tags`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
            )
            """.trimIndent(),
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_note_tags_noteId` ON `note_tags` (`noteId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_note_tags_tagId` ON `note_tags` (`tagId`)")
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `note_images` (
                `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                `noteId` INTEGER NOT NULL,
                `storedPath` TEXT NOT NULL,
                `sortOrder` INTEGER NOT NULL,
                FOREIGN KEY(`noteId`) REFERENCES `notes`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
            )
            """.trimIndent(),
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_note_images_noteId` ON `note_images` (`noteId`)")
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `note_links` (
                `sourceNoteId` INTEGER NOT NULL,
                `targetUid` TEXT NOT NULL,
                PRIMARY KEY(`sourceNoteId`, `targetUid`),
                FOREIGN KEY(`sourceNoteId`) REFERENCES `notes`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
            )
            """.trimIndent(),
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_note_links_sourceNoteId` ON `note_links` (`sourceNoteId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_note_links_targetUid` ON `note_links` (`targetUid`)")
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `note_audios` (
                `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                `noteId` INTEGER NOT NULL,
                `storedPath` TEXT NOT NULL,
                `displayName` TEXT NOT NULL,
                `durationMillis` INTEGER NOT NULL,
                `sortOrder` INTEGER NOT NULL,
                FOREIGN KEY(`noteId`) REFERENCES `notes`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
            )
            """.trimIndent(),
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_note_audios_noteId` ON `note_audios` (`noteId`)")

        db.insert(
            "notes",
            null,
            ContentValues().apply {
                put("id", 1L)
                put("uid", "uid-1")
                put("title", "Compra")
                put("content", "[x] pan\n[ ] leche")
                put("kind", "CHECKLIST")
                put("createdAtMillis", 1L)
                put("updatedAtMillis", 2L)
                put("reminderAtMillis", 1_700_000_000_000L)
                put("reminderWithSound", 0)
            },
        )
        db.insert(
            "notes",
            null,
            ContentValues().apply {
                put("id", 2L)
                put("uid", "uid-2")
                put("title", "Hija")
                put("content", "texto ![](file:///x.jpg)")
                put("kind", "TEXT")
                put("createdAtMillis", 3L)
                put("updatedAtMillis", 4L)
                put("parentId", 1L)
                put("reminderWithSound", 0)
            },
        )
        db.insert("tags", null, ContentValues().apply { put("id", 1L); put("name", "casa") })
        db.insert("note_tags", null, ContentValues().apply { put("noteId", 1L); put("tagId", 1L) })
        db.insert(
            "note_images",
            null,
            ContentValues().apply {
                put("noteId", 2L)
                put("storedPath", "/x.jpg")
                put("sortOrder", 0)
            },
        )
        db.insert(
            "note_audios",
            null,
            ContentValues().apply {
                put("noteId", 2L)
                put("storedPath", "/a.m4a")
                put("displayName", "Pista 1")
                put("durationMillis", 1000L)
                put("sortOrder", 0)
            },
        )
        db.version = 6
        db.close()
    }
}
