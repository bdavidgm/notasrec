package com.bdavidgm.notasrec.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.PrimaryKey

/**
 * Página web importada en una nota HTML. Los archivos están copiados en
 * `filesDir/[rootDir]` y nunca se modifican.
 */
@Entity(
    tableName = "note_web_pages",
    foreignKeys = [
        ForeignKey(
            entity = NoteEntity::class,
            parentColumns = ["id"],
            childColumns = ["noteId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class NoteWebPageEntity(
    @PrimaryKey
    val noteId: Long,
    /** Relativa a `filesDir`, p. ej. `note_web/12`. */
    val rootDir: String,
    /** Relativa a [rootDir], p. ej. `index.html` o `pagina.mhtml`. */
    val entryPath: String,
    val sourceName: String,
    val isMhtml: Boolean,
    val importedAtMillis: Long,
)
