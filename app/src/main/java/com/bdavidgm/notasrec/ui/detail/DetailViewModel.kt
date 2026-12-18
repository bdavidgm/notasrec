package com.bdavidgm.notasrec.ui.detail

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.bdavidgm.notasrec.data.NoteKind
import com.bdavidgm.notasrec.data.NotasRepository
import com.bdavidgm.notasrec.data.NoteWithTags
import com.bdavidgm.notasrec.ui.util.FamilyExportNote
import com.bdavidgm.notasrec.ui.util.NoteExportFormat
import com.bdavidgm.notasrec.ui.util.buildFamilyExportDocument
import com.bdavidgm.notasrec.ui.util.buildFamilyExportPackage
import com.bdavidgm.notasrec.ui.util.checklistAsExportText
import com.bdavidgm.notasrec.ui.util.ensurePureMarkdown
import com.bdavidgm.notasrec.ui.util.hasExportablePhotos
import com.bdavidgm.notasrec.ui.util.suggestedNoteExportFileName
import com.bdavidgm.notasrec.ui.util.suggestedNotePhotosFolderName
import com.bdavidgm.notasrec.ui.util.ReplaceRangeResult
import com.bdavidgm.notasrec.ui.util.countOccurrences
import com.bdavidgm.notasrec.ui.util.replaceOccurrenceAt
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File
import com.bdavidgm.notasrec.data.NoteLinkCandidate

/** Carpeta de fotos dentro del ZIP de una nota. */
private const val ZIP_PHOTOS_FOLDER = "imagenes"

sealed interface NoteExportFeedback {
    data object Ok : NoteExportFeedback
    data object Fail : NoteExportFeedback
}

sealed interface NotePhotoFeedback {
    data object Error : NotePhotoFeedback
    data object NoCamera : NotePhotoFeedback
}

sealed interface NoteLinkFeedback {
    data object Missing : NoteLinkFeedback
}

@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
class DetailViewModel(
    private val noteId: Long,
    private val repository: NotasRepository,
) : ViewModel() {

    private val _isEditing = MutableStateFlow(false)
    val isEditing: StateFlow<Boolean> = _isEditing.asStateFlow()

    private val _draftTitle = MutableStateFlow("")
    val draftTitle: StateFlow<String> = _draftTitle.asStateFlow()

    private val _draftContent = MutableStateFlow("")
    val draftContent: StateFlow<String> = _draftContent.asStateFlow()

    private val _contentDisplayMode = MutableStateFlow(ContentDisplayMode.MD)
    val contentDisplayMode: StateFlow<ContentDisplayMode> = _contentDisplayMode.asStateFlow()

    private val _exportFeedback = Channel<NoteExportFeedback>(Channel.BUFFERED)
    val exportFeedback = _exportFeedback.receiveAsFlow()

    private val _photoFeedback = Channel<NotePhotoFeedback>(Channel.BUFFERED)
    val photoFeedback = _photoFeedback.receiveAsFlow()

    private val _linkFeedback = Channel<NoteLinkFeedback>(Channel.BUFFERED)
    val linkFeedback = _linkFeedback.receiveAsFlow()

    val audioTracks = repository.observeAudios(noteId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _navigateToNote = Channel<Long>(Channel.BUFFERED)
    val navigateToNote = _navigateToNote.receiveAsFlow()

    private val _linkSearch = MutableStateFlow("")
    val linkSearch: StateFlow<String> = _linkSearch.asStateFlow()

    val linkCandidates: StateFlow<List<NoteLinkCandidate>> = _linkSearch
        .debounce(300)
        .flatMapLatest { query ->
            repository.observeNotesForLink(query, excludeNoteId = noteId)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val noteWithTags = repository.observeNoteWithTags(noteId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val allTags = repository.observeAllTags()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private var draftLoaded = false

    init {
        viewModelScope.launch {
            val first = repository.observeNoteWithTags(noteId).filterNotNull().first()
            if (first.note.title.isEmpty() && first.note.content.isEmpty()) {
                _isEditing.value = true
            }
            _draftTitle.value = first.note.title
            _draftContent.value = first.note.content
            draftLoaded = true
        }
    }

    fun onLoadedNote(note: NoteWithTags) {
        if (!_isEditing.value) {
            _draftTitle.value = note.note.title
            _draftContent.value = note.note.content
        }
    }

    fun setEditing(value: Boolean) {
        if (!value && _isEditing.value) {
            // Incluye la serialización viva y ya normalizada del rich editor;
            // no dependemos de que haya vencido el debounce de escritura.
            syncDraftContentFromEditor()
            viewModelScope.launch {
                repository.persistDraftIfChanged(
                    noteId = noteId,
                    title = _draftTitle.value,
                    content = _draftContent.value,
                )
                _isEditing.value = false
            }
        } else if (value) {
            _isEditing.value = true
        }
    }

    /** Guarda el borrador si estaba editando y descarta la nota si quedó vacía. */
    suspend fun finishAndExit() {
        if (draftLoaded && _isEditing.value) {
            syncDraftContentFromEditor()
            repository.persistDraftIfChanged(
                noteId = noteId,
                title = _draftTitle.value,
                content = _draftContent.value,
            )
            _isEditing.value = false
        }
        repository.deleteNoteIfEmpty(noteId)
    }

    fun updateDraftTitle(v: String) {
        _draftTitle.value = v
    }

    fun updateDraftContent(v: String) {
        _draftContent.value = v
    }

    /** Guarda el cuerpo ya, también fuera del modo edición (casillas del checklist). */
    fun commitDraftContent(content: String) {
        _draftContent.value = content
        viewModelScope.launch {
            repository.persistDraftIfChanged(
                noteId = noteId,
                title = _draftTitle.value,
                content = content,
            )
        }
    }

    /**
     * Reescribe el cuerpo desde fuera del editor (buscar/reemplazar). Los editores
     * lo aplican aunque el usuario ya haya escrito, porque draftContent solo lo
     * ignoran tras la primera edición.
     */
    private val _forcedBodyContent = MutableSharedFlow<String>(extraBufferCapacity = 1)
    val forcedBodyContent = _forcedBodyContent.asSharedFlow()

    /** Cuerpo listo para copiar: el checklist sale como lista, no como el formato interno. */
    fun currentSharingBody(): String {
        syncDraftContentFromEditor()
        val raw = _draftContent.value
        val kind = noteWithTags.value?.note?.kind
        return if (NoteKind.fromStored(kind) == NoteKind.CHECKLIST) {
            checklistAsExportText(raw)
        } else {
            raw
        }
    }

    fun currentBodyText(): String {
        syncDraftContentFromEditor()
        return _draftContent.value
    }

    /**
     * Sustituye la aparición en `[start, start + find.length)`. En edición solo
     * actualiza el borrador; fuera de edición también persiste al momento.
     */
    fun replaceOccurrenceInBody(
        start: Int,
        find: String,
        replacement: String,
    ): ReplaceRangeResult? {
        if (find.isEmpty()) return null
        syncDraftContentFromEditor()
        val result = replaceOccurrenceAt(_draftContent.value, start, find, replacement) ?: return null
        applyExternalBodyChange(result.text)
        return result
    }

    /**
     * Sustituye todas las apariciones literales. En edición solo actualiza el
     * borrador; fuera de edición también persiste para que se vea al instante.
     */
    fun replaceAllInBody(find: String, replacement: String): Int {
        if (find.isEmpty()) return 0
        syncDraftContentFromEditor()
        val current = _draftContent.value
        val count = countOccurrences(current, find)
        if (count == 0) return 0
        applyExternalBodyChange(current.replace(find, replacement))
        return count
    }

    private fun applyExternalBodyChange(next: String) {
        _draftContent.value = next
        if (_isEditing.value) {
            _forcedBodyContent.tryEmit(next)
        } else {
            viewModelScope.launch {
                repository.persistDraftIfChanged(
                    noteId = noteId,
                    title = _draftTitle.value,
                    content = next,
                )
            }
        }
    }

    /**
     * Proveedor del cuerpo “vivo” del editor actual (MD/TXT).
     * Se consulta al cambiar de modo para no perder texto aún no volcado al StateFlow.
     */
    private var bodySnapshotProvider: (() -> String)? = null

    fun setBodySnapshotProvider(provider: (() -> String)?) {
        bodySnapshotProvider = provider
    }

    fun setContentDisplayMode(mode: ContentDisplayMode) {
        if (mode == _contentDisplayMode.value) return
        bodySnapshotProvider?.invoke()?.let { snapshot ->
            _draftContent.value = snapshot
        }
        _contentDisplayMode.value = mode
    }

    fun addTag(rawName: String) {
        val name = rawName.trim()
        if (name.isEmpty()) return
        viewModelScope.launch {
            repository.addTagToNote(noteId, name)
        }
    }

    fun addTags(rawNames: Collection<String>) {
        val names = rawNames.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        if (names.isEmpty()) return
        viewModelScope.launch {
            for (name in names) {
                repository.addTagToNote(noteId, name)
            }
        }
    }

    fun removeTag(tagId: Long) {
        viewModelScope.launch {
            repository.removeTagFromNote(noteId, tagId)
        }
    }

    fun deleteTag(tagId: Long) {
        viewModelScope.launch {
            repository.deleteTag(tagId)
        }
    }

    /** Foto elegida en la galería para incrustar en el cuerpo; devuelve su ruta. */
    suspend fun importBodyPhoto(uri: Uri): String? =
        repository.copyImageIntoNoteBody(noteId, uri)

    /** Fichero donde la app de cámara escribirá la captura. */
    suspend fun newBodyPhotoFile(): File =
        repository.newNoteBodyImageFile(noteId)

    /** La captura salió bien: la foto pasa a la tabla de imágenes. */
    suspend fun registerBodyPhoto(file: File) {
        repository.registerNoteBodyImage(noteId, file)
    }

    suspend fun discardBodyPhoto(file: File) {
        repository.deleteBodyImageFile(file)
    }

    suspend fun addAudioFromUri(uri: Uri): Boolean =
        repository.addAudioFromUri(noteId, uri)

    suspend fun newAudioRecordingFile(): File =
        repository.newAudioRecordingFile(noteId)

    suspend fun registerAudioRecording(file: File) {
        repository.registerAudioRecording(noteId, file)
    }

    suspend fun discardAudioFile(file: File) {
        repository.discardAudioFile(file)
    }

    fun deleteAudioTrack(trackId: Long) {
        viewModelScope.launch { repository.deleteAudioTrack(trackId) }
    }

    fun renameAudioTrack(trackId: Long, displayName: String) {
        viewModelScope.launch { repository.renameAudioTrack(trackId, displayName) }
    }

    fun saveReminder(
        triggerAtMillis: Long,
        withSound: Boolean,
        soundUri: String?,
        soundName: String?,
    ) {
        viewModelScope.launch {
            repository.setReminder(
                noteId = noteId,
                triggerAtMillis = triggerAtMillis,
                withSound = withSound,
                soundUri = soundUri,
                soundName = soundName,
            )
        }
    }

    fun clearReminder() {
        viewModelScope.launch { repository.clearReminder(noteId) }
    }

    suspend fun copyReminderSound(uri: Uri): Pair<String, String>? =
        repository.copyReminderSound(noteId, uri)

    /** Foto quitada del cuerpo: fuera de la tabla y del disco. */
    fun removeBodyPhoto(url: String) {
        val path = url.removePrefix("file://")
        viewModelScope.launch { repository.removeNoteBodyImage(noteId, path) }
    }

    fun reportPhotoError() {
        viewModelScope.launch { _photoFeedback.send(NotePhotoFeedback.Error) }
    }

    fun reportCameraMissing() {
        viewModelScope.launch { _photoFeedback.send(NotePhotoFeedback.NoCamera) }
    }

    fun setLinkSearch(query: String) {
        _linkSearch.value = query
    }

    fun clearLinkSearch() {
        _linkSearch.value = ""
    }

    /**
     * Toque en un enlace interno en la vista de lectura: navega a la nota o
     * avisa si ya no existe.
     */
    fun followNoteLink(uid: String) {
        viewModelScope.launch {
            val targetId = repository.getNoteIdByUid(uid)
            if (targetId == null) {
                _linkFeedback.send(NoteLinkFeedback.Missing)
                return@launch
            }
            if (targetId == noteId) return@launch
            _navigateToNote.send(targetId)
        }
    }

    /** ¿La nota o alguna hija lleva fotos que haya que empaquetar al exportar? */
    suspend fun exportIncludesPhotos(): Boolean {
        return familyExportNotes().any { hasExportablePhotos(it.content) }
    }

    /** PDF con el mismo cuerpo que pinta la vista Markdown, fotos incluidas. */
    fun exportNotePdf(destinationUri: Uri) {
        viewModelScope.launch {
            runExport {
                val notes = familyExportNotes().map { note ->
                    val body = if (note.kind == NoteKind.CHECKLIST) {
                        checklistAsExportText(note.content)
                    } else {
                        note.content
                    }
                    note.copy(content = ensurePureMarkdown(body))
                }
                repository.writeNotePdf(destinationUri, notes)
            }
        }
    }

    /** Solo texto: fotos como url; enlaces internos aplanados al texto visible. */
    fun exportNote(destinationUri: Uri, format: NoteExportFormat) {
        viewModelScope.launch {
            runExport {
                val notes = familyExportNotes()
                val realDestination = if (format == NoteExportFormat.MD) {
                    repository.normalizeMarkdownDestination(destinationUri)
                } else {
                    destinationUri
                }
                repository.writeTextExport(
                    destinationUri = realDestination,
                    text = buildFamilyExportDocument(notes, format),
                )
            }
        }
    }

    /** Nota, hijas y fotos en un único ZIP. */
    fun exportNoteAsZip(destinationUri: Uri, format: NoteExportFormat) {
        viewModelScope.launch {
            runExport {
                val notes = familyExportNotes()
                val packaged = buildFamilyExportPackage(notes, format, ZIP_PHOTOS_FOLDER)
                val audios = repository.exportAudioFiles(noteId)
                repository.writeNoteExportZip(
                    destinationUri = destinationUri,
                    documentName = suggestedNoteExportFileName(notes.firstOrNull()?.title.orEmpty(), format),
                    document = packaged.document,
                    photosFolderName = ZIP_PHOTOS_FOLDER,
                    photos = packaged.photos,
                    audios = audios,
                )
            }
        }
    }

    /** Nota, hijas y carpeta de fotos como archivos sueltos en la carpeta elegida. */
    fun exportNoteToFolder(treeUri: Uri, format: NoteExportFormat) {
        viewModelScope.launch {
            runExport {
                val notes = familyExportNotes()
                val title = notes.firstOrNull()?.title.orEmpty()
                val folderName = suggestedNotePhotosFolderName(title)
                val audios = repository.exportAudioFiles(noteId)
                repository.writeNoteExportFiles(
                    treeUri = treeUri,
                    documentName = suggestedNoteExportFileName(title, format),
                    mimeType = format.mimeType,
                    photosFolderName = folderName,
                    photos = buildFamilyExportPackage(notes, format, folderName).photos,
                    audios = audios,
                    buildDocument = { realFolderName ->
                        buildFamilyExportPackage(notes, format, realFolderName).document
                    },
                )
            }
        }
    }

    private suspend fun runExport(block: suspend () -> Unit) {
        try {
            block()
            _exportFeedback.send(NoteExportFeedback.Ok)
        } catch (e: Exception) {
            // CancellationException no debe tragarse: el scope se cancela al salir.
            if (e is kotlinx.coroutines.CancellationException) throw e
            _exportFeedback.send(NoteExportFeedback.Fail)
        }
    }

    /** El editor vuelca el cuerpo con retardo; exportar necesita el texto de ahora. */
    private fun syncDraftContentFromEditor() {
        bodySnapshotProvider?.invoke()?.let { _draftContent.value = it }
    }

    private suspend fun familyExportNotes(): List<FamilyExportNote> {
        syncDraftContentFromEditor()
        if (_isEditing.value) {
            repository.persistDraftIfChanged(
                noteId = noteId,
                title = _draftTitle.value,
                content = _draftContent.value,
            )
        }
        return repository.noteFamilyForExport(noteId).map { member ->
            val note = member.note.note
            val isOpenNote = note.id == noteId
            FamilyExportNote(
                title = if (isOpenNote) _draftTitle.value else note.title,
                createdAtMillis = note.createdAtMillis,
                updatedAtMillis = note.updatedAtMillis,
                content = if (isOpenNote) _draftContent.value else note.content,
                tagNames = member.note.tags.map { it.name },
                kind = NoteKind.fromStored(note.kind),
                depth = member.depth,
            )
        }
    }

    companion object {
        fun factory(noteId: Long, repository: NotasRepository) = object : ViewModelProvider.Factory {
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                require(modelClass.isAssignableFrom(DetailViewModel::class.java))
                @Suppress("UNCHECKED_CAST")
                return DetailViewModel(noteId, repository) as T
            }
        }
    }
}
