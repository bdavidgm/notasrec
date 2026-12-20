package com.bdavidgm.notasrec.data

enum class NoteKind {
    TEXT,
    CHECKLIST,
    AUDIO,
    /** Cuerpo Markdown mostrado como HTML, con checklist, audios y página web importada opcionales. */
    HTML,
    ;

    companion object {
        fun fromStored(value: String?): NoteKind =
            entries.firstOrNull { it.name == value } ?: TEXT
    }
}
