package com.bdavidgm.notasrec.ui.detail

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.bdavidgm.notasrec.data.NoteKind
import com.bdavidgm.notasrec.data.NotasRepository
import com.bdavidgm.notasrec.data.NoteWithTags
import com.bdavidgm.notasrec.data.local.NoteWebPageEntity
import com.bdavidgm.notasrec.ui.util.FamilyExportNote
import com.bdavidgm.notasrec.ui.util.HtmlNoteAudio
import com.bdavidgm.notasrec.ui.util.NoteExportFormat
import com.bdavidgm.notasrec.ui.util.NoteExportPhoto
import com.bdavidgm.notasrec.ui.util.audioFileNamesIn
import com.bdavidgm.notasrec.ui.util.videoFileNamesIn
import com.bdavidgm.notasrec.ui.util.buildHtmlNoteDocument
import com.bdavidgm.notasrec.ui.util.htmlBlocksAsPlainMarkdown
import com.bdavidgm.notasrec.ui.util.relocateBodyPhotos
import com.bdavidgm.notasrec.ui.util.stripInternalNoteLinks
import com.bdavidgm.notasrec.ui.util.buildFamilyExportDocument
import com.bdavidgm.notasrec.ui.util.buildFamilyExportPackage
import com.bdavidgm.notasrec.ui.util.checklistAsExportText
import com.bdavidgm.notasrec.ui.util.ensurePureMarkdown
import com.bdavidgm.notasrec.ui.util.hasExportablePhotos
import com.bdavidgm.notasrec.ui.util.suggestedNoteExportFileName
import com.bdavidgm.notasrec.ui.util.suggestedNotePhotosFolderName
import com.bdavidgm.notasrec.ui.util.ReplaceRangeResult
import com.bdavidgm.notasrec.ui.util.countOccurrences
import com.bdavidgm.notasrec.ui.util.replaceAllOccurrences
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
import kotlinx.coroutines.flow.map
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

sealed interface NoteWebFeedback {
    data object SaveFail : NoteWebFeedback
    data object ResourcesNotFound : NoteWebFeedback
}

data class WebPageState(val page: NoteWebPageEntity?)

private const val ZIP_AUDIO_FOLDER = "audios"
private const val ZIP_VIDEO_FOLDER = "videos"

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

    /** Null mientras se consulta; luego dice si la nota HTML es una página importada. */
    val webPageState: StateFlow<WebPageState?> = repository.observeWebPage(noteId)
        .map { WebPageState(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Sube cada vez que se guarda la página editada, para recargar el visor. */
    private val _webPageRevision = MutableStateFlow(0)
    val webPageRevision: StateFlow<Int> = _webPageRevision.asStateFlow()

    private val _webFeedback = Channel<NoteWebFeedback>(Channel.BUFFERED)
    val webFeedback = _webFeedback.receiveAsFlow()

    val id: Long get() = noteId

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

    /** Carpetas o archivos que la página importada cita y no se pudieron copiar. */
    private val _missingWebResources = MutableStateFlow<List<String>>(emptyList())
    val missingWebResources: StateFlow<List<String>> = _missingWebResources.asStateFlow()

    fun refreshMissingWebResources() {
        viewModelScope.launch {
            _missingWebResources.value = repository.missingWebPageResources(noteId)
        }
    }

    /** Copia a la nota los recursos que faltan desde la carpeta elegida. */
    fun addWebPageResources(treeUri: Uri) {
        viewModelScope.launch {
            val before = _missingWebResources.value
            try {
                val remaining = repository.addWebPageResources(noteId, treeUri)
                _missingWebResources.value = remaining
                _webPageRevision.value++
                if (remaining == before) _webFeedback.send(NoteWebFeedback.ResourcesNotFound)
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                _webFeedback.send(NoteWebFeedback.ResourcesNotFound)
            }
        }
    }

    /** HTML de la página importada tal como quedó en el editor web. */
    fun saveWebPageHtml(html: String) {
        viewModelScope.launch {
            try {
                repository.saveWebPageHtml(noteId, html)
                _webPageRevision.value++
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                _webFeedback.send(NoteWebFeedback.SaveFail)
            }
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
        return when (NoteKind.fromStored(noteWithTags.value?.note?.kind)) {
            NoteKind.CHECKLIST -> checklistAsExportText(raw)
            NoteKind.HTML -> htmlBlocksAsPlainMarkdown(raw, ::audioTitle)
            else -> raw
        }
    }

    /** Nombre visible de un audio citado en el cuerpo de una nota HTML. */
    fun audioTitle(fileName: String): String =
        audioTracks.value.firstOrNull { File(it.storedPath).name == fileName }?.displayName ?: "Audio"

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
        matchCase: Boolean,
    ): ReplaceRangeResult? {
        if (find.isEmpty()) return null
        syncDraftContentFromEditor()
        val result = replaceOccurrenceAt(_draftContent.value, start, find, replacement, matchCase) ?: return null
        applyExternalBodyChange(result.text)
        return result
    }

    /**
     * Sustituye todas las apariciones literales. En edición solo actualiza el
     * borrador; fuera de edición también persiste para que se vea al instante.
     */
    fun replaceAllInBody(find: String, replacement: String, matchCase: Boolean): Int {
        if (find.isEmpty()) return 0
        syncDraftContentFromEditor()
        val current = _draftContent.value
        val count = countOccurrences(current, find, matchCase)
        if (count == 0) return 0
        applyExternalBodyChange(replaceAllOccurrences(current, find, replacement, matchCase))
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

    /** Audio elegido para incrustarlo en el cuerpo; devuelve el nombre del fichero. */
    suspend fun addBodyAudioFromUri(uri: Uri): String? =
        repository.addAudioFileFromUri(noteId, uri)?.name

    /** Grabación para incrustar en el cuerpo; null si salió vacía. */
    suspend fun registerBodyAudioRecording(file: File): String? {
        repository.registerAudioRecording(noteId, file)
        return file.name.takeIf { file.isFile }
    }

    suspend fun discardAudioFile(file: File) {
        repository.discardAudioFile(file)
    }

    fun deleteAudioTrack(trackId: Long) {
        viewModelScope.launch { repository.deleteAudioTrack(trackId) }
    }

    /** Audio quitado del cuerpo de una nota HTML: fuera de la tabla y del disco. */
    fun removeBodyAudio(fileName: String) {
        val track = audioTracks.value.firstOrNull { File(it.storedPath).name == fileName } ?: return
        deleteAudioTrack(track.id)
    }

    suspend fun newVideoRecordingFile(): File = repository.newVideoRecordingFile(noteId)

    /** Vídeo elegido para incrustarlo en el cuerpo; devuelve el nombre del fichero. */
    suspend fun addBodyVideoFromUri(uri: Uri): String? =
        repository.addVideoFileFromUri(noteId, uri)?.name

    suspend fun discardVideoFile(file: File) {
        repository.discardVideoFile(file)
    }

    fun videoFile(fileName: String): File? = repository.noteVideoFile(noteId, fileName)

    /** Vídeo quitado del cuerpo de una nota HTML: fuera del disco. */
    fun removeBodyVideo(fileName: String) {
        viewModelScope.launch { repository.deleteNoteVideo(noteId, fileName) }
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
                    val body = when (note.kind) {
                        NoteKind.CHECKLIST -> checklistAsExportText(note.content)
                        NoteKind.HTML -> htmlBlocksAsPlainMarkdown(note.content, ::audioTitle)
                        else -> note.content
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

    /** ¿El HTML exportado necesita ZIP (fotos, audios o página importada con sus archivos)? */
    suspend fun htmlExportNeedsZip(): Boolean {
        syncDraftContentFromEditor()
        return hasExportablePhotos(_draftContent.value) ||
            audioFileNamesIn(_draftContent.value).isNotEmpty() ||
            videoFileNamesIn(_draftContent.value).isNotEmpty() ||
            repository.getWebPage(noteId) != null
    }

    /** Nota HTML como un único .html (sin archivos que la acompañen). */
    fun exportNoteAsHtml(destinationUri: Uri) {
        viewModelScope.launch {
            runExport {
                repository.writeTextExport(destinationUri, buildHtmlExport().document)
            }
        }
    }

    /**
     * Nota HTML en un ZIP: index.html con sus fotos y audios. Una página
     * importada sale tal como está guardada en la app (con las ediciones).
     */
    fun exportNoteAsHtmlZip(destinationUri: Uri) {
        viewModelScope.launch {
            runExport {
                if (repository.getWebPage(noteId) != null) {
                    repository.writeWebPageZip(noteId, destinationUri)
                    return@runExport
                }
                val packaged = buildHtmlExport()
                repository.writeNoteExportZip(
                    destinationUri = destinationUri,
                    documentName = "index.html",
                    document = packaged.document,
                    photosFolderName = ZIP_PHOTOS_FOLDER,
                    photos = packaged.photos,
                    audios = packaged.audios,
                    videos = packaged.videos,
                )
            }
        }
    }

    private data class HtmlExport(
        val document: String,
        val photos: List<NoteExportPhoto>,
        val audios: List<NoteExportPhoto>,
        val videos: List<NoteExportPhoto>,
    )

    private suspend fun buildHtmlExport(): HtmlExport {
        syncDraftContentFromEditor()
        if (_isEditing.value) {
            repository.persistDraftIfChanged(
                noteId = noteId,
                title = _draftTitle.value,
                content = _draftContent.value,
            )
        }
        val body = relocateBodyPhotos(stripInternalNoteLinks(_draftContent.value), ZIP_PHOTOS_FOLDER)
        val tracks = repository.observeAudios(noteId).first()
        val cited = audioFileNamesIn(body.content).toSet()
        val audioFiles = repository.exportAudioFiles(noteId, includeChildren = false)
            .filter { it.source.name in cited }
        val videoFiles = videoFileNamesIn(body.content).distinct().mapNotNull { fileName ->
            repository.noteVideoFile(noteId, fileName)?.let { NoteExportPhoto(fileName = fileName, source = it) }
        }
        val document = buildHtmlNoteDocument(
            title = _draftTitle.value,
            markdown = body.content,
            resolveAudio = { fileName ->
                val file = audioFiles.firstOrNull { it.source.name == fileName } ?: return@buildHtmlNoteDocument null
                val track = tracks.firstOrNull { File(it.storedPath).name == fileName }
                HtmlNoteAudio(
                    src = "$ZIP_AUDIO_FOLDER/${file.fileName}",
                    title = track?.displayName ?: file.fileName,
                )
            },
            resolveVideo = { fileName ->
                videoFiles.firstOrNull { it.fileName == fileName }?.let { "$ZIP_VIDEO_FOLDER/${it.fileName}" }
            },
        )
        return HtmlExport(document = document, photos = body.photos, audios = audioFiles, videos = videoFiles)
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
            val body = if (isOpenNote) _draftContent.value else note.content
            FamilyExportNote(
                title = if (isOpenNote) _draftTitle.value else note.title,
                createdAtMillis = note.createdAtMillis,
                updatedAtMillis = note.updatedAtMillis,
                content = body,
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
