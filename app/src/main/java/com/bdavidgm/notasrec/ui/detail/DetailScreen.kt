package com.bdavidgm.notasrec.ui.detail

import android.content.ActivityNotFoundException
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.relocation.BringIntoViewResponder
import androidx.compose.foundation.relocation.bringIntoViewResponder
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import kotlinx.coroutines.delay
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bdavidgm.notasrec.R
import com.bdavidgm.notasrec.data.NoteKind
import com.bdavidgm.notasrec.data.local.NoteEntity
import com.bdavidgm.notasrec.data.local.NoteWebPageEntity
import com.bdavidgm.notasrec.data.local.TagEntity
import com.bdavidgm.notasrec.ui.components.CelesteElevatedButton
import com.bdavidgm.notasrec.ui.components.NotasScaffold
import com.bdavidgm.notasrec.ui.components.TopBarTextButton
import com.bdavidgm.notasrec.ui.theme.Celeste
import com.bdavidgm.notasrec.ui.theme.CelesteClaro
import com.bdavidgm.notasrec.ui.theme.CelesteOscuro
import com.bdavidgm.notasrec.ui.theme.NegroTexto
import com.bdavidgm.notasrec.ui.util.NoteCopyOptions
import com.bdavidgm.notasrec.ui.util.HtmlNoteAudio
import com.bdavidgm.notasrec.ui.util.NoteExportFormat
import com.bdavidgm.notasrec.ui.util.buildHtmlNoteDocument
import com.bdavidgm.notasrec.ui.util.buildNoteCopyText
import com.bdavidgm.notasrec.ui.util.findMatchStarts
import com.bdavidgm.notasrec.ui.util.formatNoteInstant
import com.bdavidgm.notasrec.ui.util.noteTimestampLabel
import com.bdavidgm.notasrec.ui.util.suggestedNoteExportFileName
import com.bdavidgm.notasrec.ui.util.suggestedNoteExportPdfFileName
import com.bdavidgm.notasrec.ui.util.suggestedNoteExportZipFileName
import com.bdavidgm.notasrec.ui.util.textNoteStats
import kotlinx.coroutines.launch
import kotlinx.coroutines.yield
import java.io.File
import java.util.Locale
import kotlin.math.roundToInt

private fun String.toExportFormat(): NoteExportFormat? =
    runCatching { NoteExportFormat.valueOf(this) }.getOrNull()

@Composable
fun DetailScreen(
    viewModel: DetailViewModel,
    onNavigateBack: () -> Unit,
    onOpenNote: (Long) -> Unit,
) {
    val nwt by viewModel.noteWithTags.collectAsStateWithLifecycle()
    val isEditing by viewModel.isEditing.collectAsStateWithLifecycle()

    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    var overflowOpen by remember { mutableStateOf(false) }
    var showExportDialog by remember { mutableStateOf(false) }
    var showCopyDialog by remember { mutableStateOf(false) }
    var showPropertiesDialog by remember { mutableStateOf(false) }
    var isFinding by remember { mutableStateOf(false) }
    var isReplacing by remember { mutableStateOf(false) }
    var findQuery by remember { mutableStateOf("") }
    var replaceText by remember { mutableStateOf("") }
    var findMatchCase by remember { mutableStateOf(true) }
    var findMatchIndex by remember { mutableIntStateOf(-1) }
    var findNavToken by remember { mutableIntStateOf(0) }
    var showManageTags by remember { mutableStateOf(false) }
    var showReminderDialog by remember { mutableStateOf(false) }
    var exiting by remember { mutableStateOf(false) }
    var copyOptions by remember { mutableStateOf(NoteCopyOptions()) }
    // rememberSaveable: al abrir el selector el proceso puede morir y, sin esto,
    // al volver pendingExportFormat sería null y la exportación no arrancaría.
    var pendingExportFormat by rememberSaveable { mutableStateOf<String?>(null) }
    var packagingFormat by rememberSaveable { mutableStateOf<String?>(null) }

    fun launchCreateDocument(
        launcher: androidx.activity.result.ActivityResultLauncher<String>,
        fileName: String,
    ) {
        try {
            launcher.launch(fileName)
        } catch (_: ActivityNotFoundException) {
            pendingExportFormat = null
            scope.launch {
                snackbarHostState.showSnackbar(
                    context.getString(R.string.snackbar_no_document_picker),
                )
            }
        }
    }

    fun launchOpenTree(
        launcher: androidx.activity.result.ActivityResultLauncher<android.net.Uri?>,
    ) {
        try {
            launcher.launch(null)
        } catch (_: ActivityNotFoundException) {
            pendingExportFormat = null
            scope.launch {
                snackbarHostState.showSnackbar(
                    context.getString(R.string.snackbar_no_document_picker),
                )
            }
        }
    }

    LaunchedEffect(Unit) {
        viewModel.photoFeedback.collect { feedback ->
            val message = when (feedback) {
                NotePhotoFeedback.Error -> context.getString(R.string.snackbar_photo_error)
                NotePhotoFeedback.NoCamera -> context.getString(R.string.snackbar_no_camera)
            }
            snackbarHostState.showSnackbar(message)
        }
    }

    LaunchedEffect(Unit) {
        viewModel.exportFeedback.collect { feedback ->
            val message = when (feedback) {
                NoteExportFeedback.Ok -> context.getString(R.string.snackbar_note_export_ok)
                NoteExportFeedback.Fail -> context.getString(R.string.snackbar_note_export_error)
            }
            snackbarHostState.showSnackbar(message)
        }
    }

    LaunchedEffect(Unit) {
        viewModel.linkFeedback.collect {
            snackbarHostState.showSnackbar(
                context.getString(R.string.snackbar_note_link_missing),
            )
        }
    }

    LaunchedEffect(Unit) {
        viewModel.webFeedback.collect { feedback ->
            val message = when (feedback) {
                NoteWebFeedback.SaveFail -> R.string.snackbar_web_save_error
                NoteWebFeedback.ResourcesNotFound -> R.string.snackbar_web_resources_not_found
            }
            snackbarHostState.showSnackbar(context.getString(message))
        }
    }

    LaunchedEffect(Unit) {
        viewModel.navigateToNote.collect { targetId ->
            onOpenNote(targetId)
        }
    }

    val exportTxtLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(NoteExportFormat.TXT.mimeType),
    ) { uri ->
        val format = pendingExportFormat?.toExportFormat()
        pendingExportFormat = null
        if (uri != null && format == NoteExportFormat.TXT) {
            viewModel.exportNote(uri, NoteExportFormat.TXT)
        }
    }

    val exportMdLauncher = rememberLauncherForActivityResult(
        // Evita que el selector trate Markdown como texto plano y añada .txt.
        contract = ActivityResultContracts.CreateDocument("application/octet-stream"),
    ) { uri ->
        val format = pendingExportFormat?.toExportFormat()
        pendingExportFormat = null
        if (uri != null && format == NoteExportFormat.MD) {
            viewModel.exportNote(uri, NoteExportFormat.MD)
        }
    }

    val exportZipLauncher = rememberLauncherForActivityResult(
        // application/zip tumba el selector en algunos Xiaomi; */* + nombre .zip
        // es lo que SAF acepta de forma fiable.
        contract = ActivityResultContracts.CreateDocument("*/*"),
    ) { uri ->
        val format = pendingExportFormat?.toExportFormat()
        pendingExportFormat = null
        if (uri != null && format != null) {
            viewModel.exportNoteAsZip(uri, format)
        }
    }

    val exportHtmlLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(NoteExportFormat.HTML.mimeType),
    ) { uri ->
        if (uri != null) viewModel.exportNoteAsHtml(uri)
    }

    val exportHtmlZipLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("*/*"),
    ) { uri ->
        if (uri != null) viewModel.exportNoteAsHtmlZip(uri)
    }

    val exportPdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf"),
    ) { uri ->
        if (uri != null) viewModel.exportNotePdf(uri)
    }

    val exportFolderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree(),
    ) { treeUri ->
        val format = pendingExportFormat?.toExportFormat()
        pendingExportFormat = null
        if (treeUri != null && format != null) {
            viewModel.exportNoteToFolder(treeUri, format)
        }
    }

    LaunchedEffect(nwt?.note?.updatedAtMillis, isEditing) {
        val note = nwt ?: return@LaunchedEffect
        if (!isEditing && !isFinding) {
            viewModel.onLoadedNote(note)
        }
    }

    fun exitFind() {
        isFinding = false
        isReplacing = false
        findQuery = ""
        replaceText = ""
        findMatchIndex = -1
        findMatchCase = true
    }

    val findBody = if (isFinding) {
        viewModel.draftContent.collectAsStateWithLifecycle().value
    } else {
        ""
    }
    val findStarts = remember(isFinding, findQuery, findBody, findMatchCase) {
        if (!isFinding || findQuery.isEmpty()) {
            emptyList()
        } else {
            findMatchStarts(findBody, findQuery, findMatchCase)
        }
    }
    val effectiveFindIndex = when {
        findStarts.isEmpty() -> -1
        findMatchIndex in findStarts.indices -> findMatchIndex
        else -> 0
    }
    val findState = remember(isFinding, findQuery, findStarts, effectiveFindIndex, findNavToken, findMatchCase) {
        InNoteFindState(
            active = isFinding,
            query = findQuery,
            matchStarts = findStarts,
            activeIndex = effectiveFindIndex,
            navToken = findNavToken,
            matchCase = findMatchCase,
        )
    }

    fun exitNote() {
        if (exiting) return
        exiting = true
        scope.launch {
            viewModel.finishAndExit()
            onNavigateBack()
        }
    }

    BackHandler(enabled = showManageTags) {
        showManageTags = false
    }

    BackHandler(enabled = isFinding && !showManageTags) {
        exitFind()
    }

    BackHandler(enabled = !showManageTags && !isFinding) {
        exitNote()
    }

    val titleBar = nwt?.note?.title?.takeIf { it.isNotBlank() }
        ?: stringResource(R.string.detail_default_title)

    if (showManageTags) {
        ManageTagsScreen(
            viewModel = viewModel,
            noteTags = nwt?.tags.orEmpty(),
            onDismiss = { showManageTags = false },
        )
        return
    }

    if (showExportDialog) {
        val dialogActionColors = ButtonDefaults.textButtonColors(contentColor = CelesteOscuro)
        AlertDialog(
            onDismissRequest = { showExportDialog = false },
            title = { Text(stringResource(R.string.dialog_export_note_title)) },
            text = {
                Column {
                    if (NoteKind.fromStored(nwt?.note?.kind) == NoteKind.AUDIO) {
                        TextButton(
                            onClick = {
                                showExportDialog = false
                                pendingExportFormat = NoteExportFormat.TXT.name
                                scope.launch {
                                    yield()
                                    launchCreateDocument(
                                        exportZipLauncher,
                                        suggestedNoteExportZipFileName(viewModel.draftTitle.value),
                                    )
                                }
                            },
                            colors = dialogActionColors,
                        ) {
                            Text(stringResource(R.string.action_export_audio_zip))
                        }
                        TextButton(
                            onClick = {
                                showExportDialog = false
                                pendingExportFormat = NoteExportFormat.TXT.name
                                scope.launch {
                                    yield()
                                    launchOpenTree(exportFolderLauncher)
                                }
                            },
                            colors = dialogActionColors,
                        ) {
                            Text(stringResource(R.string.action_export_audio_folder))
                        }
                    } else if (NoteKind.fromStored(nwt?.note?.kind) == NoteKind.HTML) {
                        TextButton(
                            onClick = {
                                showExportDialog = false
                                scope.launch {
                                    if (viewModel.htmlExportNeedsZip()) {
                                        launchCreateDocument(
                                            exportHtmlZipLauncher,
                                            suggestedNoteExportZipFileName(viewModel.draftTitle.value),
                                        )
                                    } else {
                                        launchCreateDocument(
                                            exportHtmlLauncher,
                                            suggestedNoteExportFileName(
                                                viewModel.draftTitle.value,
                                                NoteExportFormat.HTML,
                                            ),
                                        )
                                    }
                                }
                            },
                            colors = dialogActionColors,
                        ) {
                            Text(stringResource(R.string.action_export_html))
                        }
                    } else {
                        TextButton(
                            onClick = {
                                showExportDialog = false
                                scope.launch {
                                    if (viewModel.exportIncludesPhotos()) {
                                        packagingFormat = NoteExportFormat.TXT.name
                                    } else {
                                        pendingExportFormat = NoteExportFormat.TXT.name
                                        launchCreateDocument(
                                            exportTxtLauncher,
                                            suggestedNoteExportFileName(
                                                viewModel.draftTitle.value,
                                                NoteExportFormat.TXT,
                                            ),
                                        )
                                    }
                                }
                            },
                            colors = dialogActionColors,
                        ) {
                            Text(stringResource(R.string.action_export_txt))
                        }
                        TextButton(
                            onClick = {
                                showExportDialog = false
                                scope.launch {
                                    if (viewModel.exportIncludesPhotos()) {
                                        packagingFormat = NoteExportFormat.MD.name
                                    } else {
                                        pendingExportFormat = NoteExportFormat.MD.name
                                        launchCreateDocument(
                                            exportMdLauncher,
                                            suggestedNoteExportFileName(
                                                viewModel.draftTitle.value,
                                                NoteExportFormat.MD,
                                            ),
                                        )
                                    }
                                }
                            },
                            colors = dialogActionColors,
                        ) {
                            Text(stringResource(R.string.action_export_md))
                        }
                        TextButton(
                            onClick = {
                                showExportDialog = false
                                launchCreateDocument(
                                    exportPdfLauncher,
                                    suggestedNoteExportPdfFileName(viewModel.draftTitle.value),
                                )
                            },
                            colors = dialogActionColors,
                        ) {
                            Text(stringResource(R.string.action_export_pdf))
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(
                    onClick = { showExportDialog = false },
                    colors = dialogActionColors,
                ) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }

    packagingFormat?.toExportFormat()?.let { format ->
        ExportPackagingDialog(
            onZip = {
                packagingFormat = null
                pendingExportFormat = format.name
                // Tras cerrar el diálogo, el siguiente frame evita choques con el
                // selector de documentos en algunos fabricantes (p. ej. Xiaomi).
                scope.launch {
                    yield()
                    launchCreateDocument(
                        exportZipLauncher,
                        suggestedNoteExportZipFileName(viewModel.draftTitle.value),
                    )
                }
            },
            onFiles = {
                packagingFormat = null
                pendingExportFormat = format.name
                scope.launch {
                    yield()
                    launchOpenTree(exportFolderLauncher)
                }
            },
            onDismiss = { packagingFormat = null },
        )
    }

    if (showCopyDialog) {
        AlertDialog(
            onDismissRequest = { showCopyDialog = false },
            title = { Text(stringResource(R.string.dialog_copy_note_title)) },
            text = {
                Column {
                    CopyOptionRow(
                        label = stringResource(R.string.copy_option_title),
                        checked = copyOptions.includeTitle,
                        onCheckedChange = { copyOptions = copyOptions.copy(includeTitle = it) },
                    )
                    CopyOptionRow(
                        label = stringResource(R.string.copy_option_body),
                        checked = copyOptions.includeBody,
                        onCheckedChange = { copyOptions = copyOptions.copy(includeBody = it) },
                    )
                    CopyOptionRow(
                        label = stringResource(R.string.copy_option_created),
                        checked = copyOptions.includeCreatedAt,
                        onCheckedChange = { copyOptions = copyOptions.copy(includeCreatedAt = it) },
                    )
                    CopyOptionRow(
                        label = stringResource(R.string.copy_option_updated),
                        checked = copyOptions.includeUpdatedAt,
                        onCheckedChange = { copyOptions = copyOptions.copy(includeUpdatedAt = it) },
                    )
                    CopyOptionRow(
                        label = stringResource(R.string.copy_option_tags),
                        checked = copyOptions.includeTags,
                        onCheckedChange = { copyOptions = copyOptions.copy(includeTags = it) },
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (!copyOptions.hasAny) {
                            scope.launch {
                                snackbarHostState.showSnackbar(
                                    context.getString(R.string.snackbar_note_copy_empty),
                                )
                            }
                            return@TextButton
                        }
                        val note = nwt?.note
                        val text = buildNoteCopyText(
                            title = viewModel.draftTitle.value,
                            createdAtMillis = note?.createdAtMillis ?: System.currentTimeMillis(),
                            updatedAtMillis = note?.updatedAtMillis ?: System.currentTimeMillis(),
                            content = viewModel.currentSharingBody(),
                            tagNames = nwt?.tags.orEmpty().map { it.name },
                            options = copyOptions,
                        )
                        clipboardManager.setText(AnnotatedString(text))
                        showCopyDialog = false
                        scope.launch {
                            snackbarHostState.showSnackbar(
                                context.getString(R.string.snackbar_note_copy_ok),
                            )
                        }
                    },
                ) {
                    Text(stringResource(R.string.action_copy))
                }
            },
            dismissButton = {
                TextButton(onClick = { showCopyDialog = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }

    if (showPropertiesDialog) {
        val note = nwt?.note
        val stats = remember {
            textNoteStats(viewModel.currentSharingBody())
        }
        AlertDialog(
            onDismissRequest = { showPropertiesDialog = false },
            title = { Text(stringResource(R.string.dialog_note_properties_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    PropertiesRow(
                        label = stringResource(R.string.properties_created),
                        value = formatNoteInstant(note?.createdAtMillis ?: 0L),
                    )
                    PropertiesRow(
                        label = stringResource(R.string.properties_updated),
                        value = formatNoteInstant(note?.updatedAtMillis ?: 0L),
                    )
                    PropertiesRow(
                        label = stringResource(R.string.properties_characters),
                        value = stats.characters.toString(),
                    )
                    PropertiesRow(
                        label = stringResource(R.string.properties_words),
                        value = stats.words.toString(),
                    )
                    PropertiesRow(
                        label = stringResource(R.string.properties_paragraphs),
                        value = stats.paragraphs.toString(),
                    )
                    PropertiesRow(
                        label = stringResource(R.string.properties_line_breaks),
                        value = stats.lineBreaks.toString(),
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showPropertiesDialog = false }) {
                    Text(stringResource(R.string.action_close))
                }
            },
        )
    }

    if (showReminderDialog) {
        val note = nwt?.note
        ReminderDialog(
            viewModel = viewModel,
            initialAtMillis = note?.reminderAtMillis,
            initialWithSound = note?.reminderWithSound == true,
            initialSoundUri = note?.reminderSoundUri,
            initialSoundName = note?.reminderSoundName,
            onDismiss = { showReminderDialog = false },
        )
    }

    NotasScaffold(
        title = titleBar,
        snackbarHostState = snackbarHostState,
        topBar = if (isFinding) {
            {
                FindTopBar(
                    query = findQuery,
                    replacement = replaceText,
                    showReplace = isReplacing,
                    matchCase = findMatchCase,
                    matchCount = findStarts.size,
                    activeIndex = effectiveFindIndex,
                    onMatchCaseChange = { checked ->
                        findMatchCase = checked
                        val nextStarts = if (findQuery.isEmpty()) {
                            emptyList()
                        } else {
                            findMatchStarts(viewModel.draftContent.value, findQuery, checked)
                        }
                        findMatchIndex = if (nextStarts.isEmpty()) -1 else 0
                        if (nextStarts.isNotEmpty()) findNavToken++
                    },
                    onQueryChange = { next ->
                        if (isEditing && next.isNotEmpty() && viewModel.contentDisplayMode.value != ContentDisplayMode.TXT) {
                            viewModel.setContentDisplayMode(ContentDisplayMode.TXT)
                        }
                        findQuery = next
                        val nextStarts = if (next.isEmpty()) {
                            emptyList()
                        } else {
                            findMatchStarts(viewModel.draftContent.value, next, findMatchCase)
                        }
                        findMatchIndex = if (nextStarts.isEmpty()) -1 else 0
                        if (nextStarts.isNotEmpty()) findNavToken++
                    },
                    onReplacementChange = { replaceText = it },
                    onPrevious = {
                        if (findStarts.isNotEmpty()) {
                            findMatchIndex = if (effectiveFindIndex <= 0) {
                                findStarts.lastIndex
                            } else {
                                effectiveFindIndex - 1
                            }
                            findNavToken++
                        }
                    },
                    onNext = {
                        if (findStarts.isNotEmpty()) {
                            findMatchIndex = (effectiveFindIndex + 1) % findStarts.size
                            findNavToken++
                        }
                    },
                    onReplaceCurrent = {
                        val start = findStarts.getOrNull(effectiveFindIndex)
                        if (start != null) {
                            val result = viewModel.replaceOccurrenceInBody(start, findQuery, replaceText, findMatchCase)
                            if (result != null) {
                                findMatchIndex = result.nextActiveIndex
                                findNavToken++
                            }
                        }
                    },
                    onReplaceAll = {
                        val count = viewModel.replaceAllInBody(findQuery, replaceText, findMatchCase)
                        if (count > 0) {
                            val remaining = findMatchStarts(viewModel.draftContent.value, findQuery, findMatchCase)
                            findMatchIndex = if (remaining.isEmpty()) -1 else 0
                            findNavToken++
                            scope.launch {
                                snackbarHostState.showSnackbar(
                                    context.getString(R.string.snackbar_replaced_count, count),
                                )
                            }
                        }
                    },
                    onClose = ::exitFind,
                )
            }
        } else {
            null
        },
        navigationIcon = {
            IconButton(onClick = ::exitNote) {
                Icon(
                    imageVector = Icons.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.cd_back),
                    tint = NegroTexto,
                )
            }
        },
        actions = {
            if (isEditing) {
                TopBarTextButton(
                    label = stringResource(R.string.action_done),
                    onClick = { viewModel.setEditing(false) },
                )
            } else {
                TopBarTextButton(
                    label = stringResource(R.string.action_edit),
                    onClick = { viewModel.setEditing(true) },
                )
            }
            Box {
                IconButton(onClick = { overflowOpen = true }) {
                    Icon(
                        imageVector = Icons.Filled.MoreVert,
                        contentDescription = stringResource(R.string.cd_overflow_menu),
                        tint = NegroTexto,
                    )
                }
                DropdownMenu(
                    expanded = overflowOpen,
                    onDismissRequest = { overflowOpen = false },
                ) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.action_add_reminder)) },
                        onClick = {
                            overflowOpen = false
                            showReminderDialog = true
                        },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.action_manage_tags_menu)) },
                        onClick = {
                            overflowOpen = false
                            showManageTags = true
                        },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.action_copy_note)) },
                        onClick = {
                            overflowOpen = false
                            copyOptions = NoteCopyOptions()
                            showCopyDialog = true
                        },
                    )
                    if (NoteKind.fromStored(nwt?.note?.kind) == NoteKind.TEXT) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.action_find_in_note)) },
                            onClick = {
                                overflowOpen = false
                                viewModel.currentBodyText()
                                findQuery = ""
                                replaceText = ""
                                findMatchIndex = -1
                                findMatchCase = true
                                isReplacing = false
                                isFinding = true
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.action_replace_in_note)) },
                            onClick = {
                                overflowOpen = false
                                viewModel.currentBodyText()
                                findQuery = ""
                                replaceText = ""
                                findMatchIndex = -1
                                findMatchCase = true
                                isReplacing = true
                                isFinding = true
                            },
                        )
                    }
                    if (NoteKind.fromStored(nwt?.note?.kind) in setOf(NoteKind.TEXT, NoteKind.HTML)) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.action_note_properties)) },
                            onClick = {
                                overflowOpen = false
                                showPropertiesDialog = true
                            },
                        )
                    }
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.action_export_note)) },
                        onClick = {
                            overflowOpen = false
                            showExportDialog = true
                        },
                    )
                }
            }
        },
    ) { padding ->
        val note = nwt?.note
        if (note == null) {
            Box(
                Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.Center,
            ) {
                Text(stringResource(R.string.loading))
            }
            return@NotasScaffold
        }

        val layoutDirection = LocalLayoutDirection.current
        DetailNoteBody(
            viewModel = viewModel,
            note = note,
            tags = nwt?.tags.orEmpty(),
            isEditing = isEditing,
            findState = findState,
            onEditReminder = { showReminderDialog = true },
            modifier = Modifier
                .fillMaxSize()
                // El inferior lo aplica el cuerpo con ime ∪ navigationBars. Si aquí
                // también se deja la barra, al abrir el teclado queda una franja
                // vacía encima del teclado.
                .padding(
                    PaddingValues(
                        start = padding.calculateStartPadding(layoutDirection),
                        top = padding.calculateTopPadding(),
                        end = padding.calculateEndPadding(layoutDirection),
                    ),
                ),
        )
    }
}

@Composable
private fun DetailNoteBody(
    viewModel: DetailViewModel,
    note: NoteEntity,
    tags: List<TagEntity>,
    isEditing: Boolean,
    findState: InNoteFindState,
    onEditReminder: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val removeTag = remember(viewModel) { viewModel::removeTag }
    val scrollState = rememberScrollState()
    val density = LocalDensity.current
    // El rect de bring-into-view llega en el espacio del contenido (ya desplazado
    // por el scroll). Guardamos las coordenadas de la zona visible y las del
    // contenido para compararlos en coordenadas de ventana, que es lo único que
    // dice de verdad si el cursor está fuera de pantalla.
    var viewportCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var contentCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    // El editor pide traer a la vista el campo entero (alto enorme) al recibir el
    // foco; solo atendemos peticiones del tamaño del cursor.
    val maxCursorBringPx = with(density) { 64.dp.toPx() }
    val scrollMarginPx = with(density) { 12.dp.toPx() }
    val kind = NoteKind.fromStored(note.kind)
    // El visor web de las notas HTML se queda con los gestos y no deja bajar
    // hasta el final de la columna: sus etiquetas van fijas debajo.
    val pinTags = kind == NoteKind.HTML && tags.isNotEmpty()

    Column(
        modifier = modifier
            // El máximo de teclado y barra de navegación: sumarlos deja un hueco
            // del alto de la barra justo encima del teclado.
            .windowInsetsPadding(
                WindowInsets.ime.union(WindowInsets.navigationBars).only(WindowInsetsSides.Bottom),
            )
            .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
    ) {
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                // Fuera del scroll: es exactamente el hueco visible del editor.
                .onPlaced { viewportCoords = it },
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(scrollState)
                    .padding(top = 16.dp)
                    // Dentro del scroll y pegados: comparten coordenadas con el
                    // contenido, el mismo espacio en que llega el rect del cursor.
                    .onPlaced { contentCoords = it }
                    .cursorFollowBringIntoView(
                        scrollState = scrollState,
                        viewport = { viewportCoords },
                        content = { contentCoords },
                        maxRequestHeightPx = maxCursorBringPx,
                        marginPx = scrollMarginPx,
                    ),
            ) {
                Text(
                    text = noteTimestampLabel(note.createdAtMillis, note.updatedAtMillis),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                )
                note.reminderAtMillis?.let { at ->
                    Spacer(Modifier.height(8.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClick = onEditReminder)
                            .padding(vertical = 4.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Notifications,
                            contentDescription = stringResource(R.string.cd_reminder),
                            tint = CelesteOscuro,
                        )
                        Text(
                            text = buildString {
                                append(stringResource(R.string.reminder_scheduled, formatNoteInstant(at)))
                                if (note.reminderWithSound) {
                                    val sound = note.reminderSoundName?.takeIf { it.isNotBlank() }
                                        ?: stringResource(R.string.reminder_sound_default)
                                    append(" · ")
                                    append(sound)
                                }
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = NegroTexto,
                            modifier = Modifier.padding(start = 8.dp),
                        )
                    }
                }

                Spacer(Modifier.height(12.dp))

                when (kind) {
                    NoteKind.CHECKLIST -> ChecklistNoteSection(viewModel = viewModel, isEditing = isEditing)
                    NoteKind.AUDIO -> AudioNoteSection(viewModel = viewModel, isEditing = isEditing)
                    NoteKind.HTML -> HtmlNoteSection(
                        viewModel = viewModel,
                        isEditing = isEditing,
                        scrollState = scrollState,
                        scrollContent = { contentCoords },
                        viewportCoords = { viewportCoords },
                        scrollMarginPx = scrollMarginPx,
                        findState = findState,
                    )
                    NoteKind.TEXT -> {
                        DetailContentModeRow(viewModel)
                        Spacer(Modifier.height(12.dp))
                        if (isEditing) {
                            DraftTitleField(viewModel)
                            Spacer(Modifier.height(8.dp))
                            DraftContentEditor(
                                viewModel = viewModel,
                                scrollState = scrollState,
                                scrollContent = { contentCoords },
                                viewportCoords = { viewportCoords },
                                scrollMarginPx = scrollMarginPx,
                                findState = findState,
                            )
                        } else {
                            ReadOnlyNoteBody(
                                viewModel = viewModel,
                                scrollState = scrollState,
                                viewportCoords = { viewportCoords },
                                scrollMarginPx = scrollMarginPx,
                                findState = findState,
                            )
                        }
                    }
                }
                if (isEditing) {
                    // Hueco extra para poder subir la última línea por encima del teclado.
                    Spacer(Modifier.height(48.dp))
                }

                if (tags.isNotEmpty() && !pinTags) {
                    Spacer(Modifier.height(20.dp))
                    NoteTagsRow(
                        tags = tags,
                        isEditing = isEditing,
                        onRemoveTag = removeTag,
                    )
                }
            }
        }
        if (pinTags) {
            Spacer(Modifier.height(8.dp))
            NoteTagsRow(
                tags = tags,
                isEditing = isEditing,
                onRemoveTag = removeTag,
            )
        }
    }
}

/**
 * Sigue al cursor y nada más: atiende solo peticiones del tamaño del cursor y
 * desplaza lo mínimo para descubrirlo. Las del campo entero se ignoran, que son
 * las que mandaban la vista al final —o al principio— del texto al tocarlo.
 */
@OptIn(ExperimentalFoundationApi::class)
private fun Modifier.cursorFollowBringIntoView(
    scrollState: ScrollState,
    viewport: () -> LayoutCoordinates?,
    content: () -> LayoutCoordinates?,
    maxRequestHeightPx: Float,
    marginPx: Float,
): Modifier {
    fun visibleBounds(): Rect? = viewport()?.takeIf { it.isAttached }?.boundsInWindow()
    fun attachedContent(): LayoutCoordinates? = content()?.takeIf { it.isAttached }

    return bringIntoViewResponder(
        object : BringIntoViewResponder {
            /**
             * El padre de este responder es el propio `verticalScroll`: si le
             * pasáramos el rect tal cual volvería a desplazarse por su cuenta. Le
             * decimos que lo pedido ya está en el centro del hueco visible para que
             * no mueva nada; de lo que haga falta ya se encarga [bringChildIntoView].
             */
            override fun calculateRectForParent(localRect: Rect): Rect {
                val visible = visibleBounds() ?: return localRect
                val contentCoords = attachedContent() ?: return localRect
                return Rect(contentCoords.windowToLocal(visible.center), 0f)
            }

            override suspend fun bringChildIntoView(localRect: () -> Rect?) {
                val rect = localRect() ?: return
                if (rect.height > maxRequestHeightPx) return
                val visible = visibleBounds()?.takeIf { it.height > 0f } ?: return
                val contentCoords = attachedContent() ?: return

                val top = contentCoords.localToWindow(rect.topLeft).y
                val bottom = contentCoords.localToWindow(rect.bottomLeft).y
                val delta = when {
                    bottom > visible.bottom - marginPx -> bottom - visible.bottom + marginPx
                    top < visible.top + marginPx -> top - visible.top - marginPx
                    else -> return
                }
                scrollState.scrollBy(delta.coerceIn(-visible.height, visible.height))
            }
        },
    )
}

@Composable
private fun DetailContentModeRow(viewModel: DetailViewModel) {
    val contentMode by viewModel.contentDisplayMode.collectAsStateWithLifecycle()
    ContentModeSelector(
        mode = contentMode,
        onModeChange = viewModel::setContentDisplayMode,
    )
}

/**
 * Nota HTML. Creada en la app: en edición, el editor con formato (sin selector
 * MD/TXT) y la barra con checklists, audios y vídeos; en lectura, todo
 * mezclado en un visor web. Página importada: en lectura se ve tal cual y en
 * edición se edita sobre la propia página (la copia de la app).
 */
@Composable
private fun HtmlNoteSection(
    viewModel: DetailViewModel,
    isEditing: Boolean,
    scrollState: ScrollState,
    scrollContent: () -> LayoutCoordinates?,
    viewportCoords: () -> LayoutCoordinates?,
    scrollMarginPx: Float,
    findState: InNoteFindState,
) {
    val webState by viewModel.webPageState.collectAsStateWithLifecycle()
    val followLink = remember(viewModel) { viewModel::followNoteLink }
    val state = webState ?: return
    val page = state.page

    if (page != null) {
        if (isEditing) {
            DraftTitleField(viewModel)
            Spacer(Modifier.height(8.dp))
            ImportedWebPageEditor(page = page, onSave = viewModel::saveWebPageHtml)
        } else {
            val revision by viewModel.webPageRevision.collectAsStateWithLifecycle()
            MissingWebResourcesNotice(viewModel, page)
            ImportedWebPageReader(page = page, revision = revision, onNoteLink = followLink)
        }
        return
    }

    if (isEditing) {
        DraftTitleField(viewModel)
        Spacer(Modifier.height(8.dp))
        DraftContentEditor(
            viewModel = viewModel,
            scrollState = scrollState,
            scrollContent = scrollContent,
            viewportCoords = viewportCoords,
            scrollMarginPx = scrollMarginPx,
            findState = findState,
            htmlBlocks = true,
        )
    } else {
        val title by viewModel.draftTitle.collectAsStateWithLifecycle()
        val body by viewModel.draftContent.collectAsStateWithLifecycle()
        val tracks by viewModel.audioTracks.collectAsStateWithLifecycle()
        val filesDir = LocalContext.current.filesDir
        val noteId = viewModel.id
        val html = remember(title, body, tracks) {
            buildHtmlNoteDocument(
                title = title,
                markdown = body,
                resolveAudio = { fileName ->
                    tracks.firstOrNull { File(it.storedPath).name == fileName }
                        ?.let { HtmlNoteAudio(src = it.storedPath, title = it.displayName) }
                },
                resolveVideo = { fileName -> viewModel.videoFile(fileName)?.absolutePath },
                mapUrl = { url -> noteAssetUrl(filesDir, noteId, url) },
            )
        }
        HtmlDocumentView(
            html = html,
            noteId = noteId,
            onNoteLink = followLink,
        )
    }
}

/**
 * "Abrir con" solo da acceso al HTML, no a su carpeta `pagina_files`; sin ella
 * la página sale sin estilos ni imágenes. Se ofrece elegirla para copiarla.
 */
@Composable
private fun MissingWebResourcesNotice(viewModel: DetailViewModel, page: NoteWebPageEntity) {
    LaunchedEffect(page.importedAtMillis) {
        viewModel.refreshMissingWebResources()
    }
    val missing by viewModel.missingWebResources.collectAsStateWithLifecycle()
    if (missing.isEmpty()) return
    val pickFolder = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree(),
    ) { uri ->
        if (uri != null) viewModel.addWebPageResources(uri)
    }
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = CelesteClaro.copy(alpha = 0.45f),
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 8.dp),
    ) {
        Column(Modifier.padding(12.dp)) {
            Text(
                text = stringResource(
                    R.string.web_resources_missing_message,
                    missing.joinToString(", ") { "«$it»" },
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = NegroTexto,
            )
            TextButton(
                onClick = { runCatching { pickFolder.launch(null) } },
                modifier = Modifier.align(Alignment.End),
            ) {
                Text(stringResource(R.string.action_choose_web_resources), color = CelesteOscuro)
            }
        }
    }
}

/** Tipos que el selector ofrece al importar una página guardada. */
internal val WEB_PAGE_MIME_TYPES = arrayOf(
    "text/html",
    "application/xhtml+xml",
    "multipart/related",
    "application/x-mimearchive",
    "message/rfc822",
    "application/zip",
    "application/x-zip-compressed",
    "application/octet-stream",
)

@Composable
private fun ChecklistNoteSection(
    viewModel: DetailViewModel,
    isEditing: Boolean,
) {
    if (isEditing) {
        DraftTitleField(viewModel)
        Spacer(Modifier.height(8.dp))
    } else {
        val draftTitle by viewModel.draftTitle.collectAsStateWithLifecycle()
        Text(
            text = draftTitle.ifBlank { stringResource(R.string.untitled_note) },
            style = MaterialTheme.typography.titleLarge,
        )
        Spacer(Modifier.height(8.dp))
    }
    ChecklistEditor(
        viewModel = viewModel,
        isEditing = isEditing,
    )
}

@Composable
private fun DraftTitleField(viewModel: DetailViewModel) {
    val draftTitle by viewModel.draftTitle.collectAsStateWithLifecycle()
    OutlinedTextField(
        value = draftTitle,
        onValueChange = viewModel::updateDraftTitle,
        modifier = Modifier.fillMaxWidth(),
        label = { Text(stringResource(R.string.field_title)) },
        singleLine = true,
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = Celeste,
            unfocusedBorderColor = Celeste,
            cursorColor = NegroTexto,
        ),
    )
}

@Composable
private fun DraftContentEditor(
    viewModel: DetailViewModel,
    scrollState: ScrollState,
    scrollContent: () -> LayoutCoordinates?,
    viewportCoords: () -> LayoutCoordinates?,
    scrollMarginPx: Float,
    findState: InNoteFindState,
    htmlBlocks: Boolean = false,
) {
    // Ojo: aquí NO se colecta draftContent. Si se leyera en composición, cada
    // pulsación recompondría el editor completo (y su toolbar).
    val contentMode by viewModel.contentDisplayMode.collectAsStateWithLifecycle()

    // Las notas HTML no tienen selector MD/TXT: siempre se editan con formato.
    when (if (htmlBlocks) ContentDisplayMode.MD else contentMode) {
        ContentDisplayMode.TXT -> PlainTextDraftEditor(
            viewModel = viewModel,
            scrollState = scrollState,
            viewportCoords = viewportCoords,
            scrollMarginPx = scrollMarginPx,
            findState = findState,
        )
        ContentDisplayMode.MD -> RichMarkdownDraftEditor(
            viewModel = viewModel,
            scrollState = scrollState,
            scrollContent = scrollContent,
            htmlBlocks = htmlBlocks,
        )
    }
}

@Composable
private fun PlainTextDraftEditor(
    viewModel: DetailViewModel,
    scrollState: ScrollState,
    viewportCoords: () -> LayoutCoordinates?,
    scrollMarginPx: Float,
    findState: InNoteFindState,
) {
    // userEdited se activa también al recibir el foco: desde ese momento la
    // selección es del usuario y ninguna recarga vuelve a llevarla al inicio.
    var userEdited by remember { mutableStateOf(false) }
    var localField by remember {
        mutableStateOf(TextFieldValue(viewModel.draftContent.value, TextRange.Zero))
    }
    val focusRequester = remember { FocusRequester() }
    var textLayout by remember { mutableStateOf<TextLayoutResult?>(null) }
    var textCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }

    // Al abrir la edición el cursor se coloca en el primer carácter del cuerpo.
    LaunchedEffect(Unit) {
        if (findState.active || localField.text.isBlank()) return@LaunchedEffect
        // En la primera composición el nodo puede no estar colocado todavía.
        if (runCatching { focusRequester.requestFocus() }.isFailure) {
            withFrameNanos { }
            runCatching { focusRequester.requestFocus() }
        }
    }

    LaunchedEffect(viewModel) {
        viewModel.draftContent.collect { remote ->
            if (userEdited || remote == localField.text) return@collect
            localField = TextFieldValue(remote, TextRange.Zero)
        }
    }

    val currentFindState by rememberUpdatedState(findState)

    LaunchedEffect(viewModel) {
        viewModel.forcedBodyContent.collect { remote ->
            userEdited = true
            val selection = currentFindState.activeRange
                ?.takeIf { it.min in 0..remote.length && it.max in 0..remote.length }
                ?: TextRange.Zero
            localField = TextFieldValue(remote, selection)
        }
    }

    LaunchedEffect(findState.navToken, findState.activeRange) {
        val range = findState.activeRange ?: return@LaunchedEffect
        if (range.min in 0..localField.text.length && range.max in 0..localField.text.length) {
            localField = localField.copy(selection = range)
        }
    }

    var lastScrolledToken by remember { mutableIntStateOf(-1) }
    LaunchedEffect(findState.navToken, findState.activeRange, textLayout, textCoords) {
        val range = findState.activeRange ?: return@LaunchedEffect
        val layout = textLayout ?: return@LaunchedEffect
        if (findState.navToken == lastScrolledToken) return@LaunchedEffect
        if (range.max > layout.layoutInput.text.length) return@LaunchedEffect
        scrollToTextOffset(
            offset = range.start,
            layout = layout,
            textCoords = textCoords,
            viewportCoords = viewportCoords(),
            scrollState = scrollState,
            marginPx = scrollMarginPx,
        )
        lastScrolledToken = findState.navToken
    }

    // El campo pinta en local. El borrador del ViewModel se actualiza al dejar
    // de escribir, para no despertar el autoguardado en cada tecla.
    LaunchedEffect(localField.text, userEdited) {
        if (!userEdited) return@LaunchedEffect
        delay(400)
        viewModel.updateDraftContent(localField.text)
    }

    DisposableEffect(viewModel) {
        viewModel.setBodySnapshotProvider { localField.text }
        onDispose {
            viewModel.updateDraftContent(localField.text)
            viewModel.setBodySnapshotProvider(null)
        }
    }

    val visualTransformation = remember(findState.active, findState.query, findState.activeIndex, findState.matchCase) {
        if (findState.active && findState.query.isNotEmpty()) {
            FindHighlightTransformation(findState.query, findState.activeIndex, findState.matchCase)
        } else {
            VisualTransformation.None
        }
    }

    Text(
        text = stringResource(R.string.field_body),
        style = MaterialTheme.typography.labelMedium,
        color = NegroTexto.copy(alpha = 0.75f),
    )
    Spacer(Modifier.height(4.dp))
    BasicTextField(
        value = localField,
        onValueChange = { updated ->
            userEdited = true
            localField = updated
        },
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 160.dp)
            .onPlaced { textCoords = it }
            .focusRequester(focusRequester)
            .onFocusChanged { if (it.isFocused) userEdited = true },
        textStyle = MaterialTheme.typography.bodyLarge.copy(color = NegroTexto),
        cursorBrush = SolidColor(NegroTexto),
        visualTransformation = visualTransformation,
        onTextLayout = { textLayout = it },
    )
}

/** Las fotos de la nota no caben en un solo .txt/.md: o van en un ZIP o al lado. */
@Composable
private fun ExportPackagingDialog(
    onZip: () -> Unit,
    onFiles: () -> Unit,
    onDismiss: () -> Unit,
) {
    val dialogActionColors = ButtonDefaults.textButtonColors(contentColor = CelesteOscuro)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.dialog_export_photos_title)) },
        text = {
            Column {
                Text(stringResource(R.string.dialog_export_photos_message))
                Spacer(Modifier.height(12.dp))
                TextButton(
                    onClick = onZip,
                    modifier = Modifier.fillMaxWidth(),
                    colors = dialogActionColors,
                ) {
                    Text(stringResource(R.string.action_export_zip))
                }
                TextButton(
                    onClick = onFiles,
                    modifier = Modifier.fillMaxWidth(),
                    colors = dialogActionColors,
                ) {
                    Text(stringResource(R.string.action_export_files))
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                colors = dialogActionColors,
            ) {
                Text(stringResource(R.string.action_cancel))
            }
        },
    )
}

@Composable
private fun ReadOnlyNoteBody(
    viewModel: DetailViewModel,
    scrollState: ScrollState,
    viewportCoords: () -> LayoutCoordinates?,
    scrollMarginPx: Float,
    findState: InNoteFindState,
) {
    val draftTitle by viewModel.draftTitle.collectAsStateWithLifecycle()
    val draftContent by viewModel.draftContent.collectAsStateWithLifecycle()
    val contentMode by viewModel.contentDisplayMode.collectAsStateWithLifecycle()
    val followLink = remember(viewModel) { viewModel::followNoteLink }

    Text(
        text = draftTitle.ifBlank { stringResource(R.string.untitled_note) },
        style = MaterialTheme.typography.titleLarge,
    )
    Spacer(Modifier.height(8.dp))
    if (findState.active && findState.query.isNotEmpty() && draftContent.isNotBlank()) {
        var textLayout by remember { mutableStateOf<TextLayoutResult?>(null) }
        var textCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
        val highlighted = remember(draftContent, findState.matchStarts, findState.query.length, findState.activeIndex) {
            buildFindHighlightedString(
                text = draftContent,
                matchStarts = findState.matchStarts,
                queryLength = findState.query.length,
                activeIndex = findState.activeIndex,
            )
        }
        var lastScrolledToken by remember { mutableIntStateOf(-1) }
        LaunchedEffect(findState.navToken, findState.activeRange, textLayout, textCoords) {
            val range = findState.activeRange ?: return@LaunchedEffect
            val layout = textLayout ?: return@LaunchedEffect
            if (findState.navToken == lastScrolledToken) return@LaunchedEffect
            if (range.max > layout.layoutInput.text.length) return@LaunchedEffect
            scrollToTextOffset(
                offset = range.start,
                layout = layout,
                textCoords = textCoords,
                viewportCoords = viewportCoords(),
                scrollState = scrollState,
                marginPx = scrollMarginPx,
            )
            lastScrolledToken = findState.navToken
        }
        Text(
            text = highlighted,
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier
                .fillMaxWidth()
                .onPlaced { textCoords = it },
            onTextLayout = { textLayout = it },
        )
    } else {
        when (contentMode) {
            ContentDisplayMode.TXT -> {
                Text(
                    text = draftContent.ifBlank { stringResource(R.string.empty_body_hint) },
                    style = MaterialTheme.typography.bodyLarge,
                )
            }
            ContentDisplayMode.MD -> {
                ReadOnlyRichMarkdownBody(
                    markdown = draftContent,
                    onNoteLink = followLink,
                )
            }
        }
    }
}

@Composable
private fun NoteTagsRow(
    tags: List<TagEntity>,
    isEditing: Boolean,
    onRemoveTag: (Long) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        tags.forEach { tag ->
            NoteTagChip(
                tag = tag,
                isEditing = isEditing,
                onRemoveTag = onRemoveTag,
            )
        }
    }
}

@Composable
private fun NoteTagChip(
    tag: TagEntity,
    isEditing: Boolean,
    onRemoveTag: (Long) -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Surface(
            color = Celeste,
            shape = RoundedCornerShape(20.dp),
        ) {
            Text(
                text = tag.name,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                style = MaterialTheme.typography.labelLarge,
                color = NegroTexto,
            )
        }
        if (isEditing) {
            IconButton(onClick = { onRemoveTag(tag.id) }) {
                Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = stringResource(R.string.cd_remove_tag),
                    tint = NegroTexto,
                )
            }
        }
    }
}

@Composable
private fun ManageTagsScreen(
    viewModel: DetailViewModel,
    noteTags: List<TagEntity>,
    onDismiss: () -> Unit,
) {
    val allTags by viewModel.allTags.collectAsStateWithLifecycle()
    var query by remember { mutableStateOf("") }
    var pendingTagNames by remember { mutableStateOf<List<String>>(emptyList()) }
    // null = sin diálogo; id null = solo pendiente de teclado (aún no en BD).
    var tagPendingDelete by remember { mutableStateOf<Pair<Long?, String>?>(null) }

    val onRemoveNoteTag = remember(viewModel) { viewModel::removeTag }
    val onDeleteTag = remember(viewModel) { viewModel::deleteTag }

    fun applyPending() {
        viewModel.addTags(pendingTagNames)
        pendingTagNames = emptyList()
        query = ""
        onDismiss()
    }

    tagPendingDelete?.let { (tagId, tagName) ->
        AlertDialog(
            onDismissRequest = { tagPendingDelete = null },
            title = { Text(stringResource(R.string.dialog_delete_tag_title)) },
            text = {
                Text(stringResource(R.string.dialog_delete_tag_message, tagName))
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (tagId != null) {
                            onDeleteTag(tagId)
                        }
                        val key = tagName.lowercase(Locale.getDefault())
                        pendingTagNames = pendingTagNames.filterNot {
                            it.lowercase(Locale.getDefault()) == key
                        }
                        tagPendingDelete = null
                    },
                ) {
                    Text(stringResource(R.string.action_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { tagPendingDelete = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }

    NotasScaffold(
        title = stringResource(R.string.manage_tags_title),
        navigationIcon = {
            IconButton(onClick = onDismiss) {
                Icon(
                    imageVector = Icons.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.cd_back),
                    tint = NegroTexto,
                )
            }
        },
        actions = {
            TopBarTextButton(
                label = stringResource(R.string.action_apply_tags),
                enabled = pendingTagNames.isNotEmpty(),
                onClick = { applyPending() },
            )
        },
    ) { padding ->
        ManageTagsList(
            noteTags = noteTags,
            allTags = allTags,
            query = query,
            pendingTagNames = pendingTagNames,
            onQueryChange = { query = it },
            onPendingChange = { pendingTagNames = it },
            onRemoveNoteTag = onRemoveNoteTag,
            onRequestDeleteTag = { id, name -> tagPendingDelete = id to name },
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp),
        )
    }
}

@Composable
private fun ManageTagsList(
    noteTags: List<TagEntity>,
    allTags: List<TagEntity>,
    query: String,
    pendingTagNames: List<String>,
    onQueryChange: (String) -> Unit,
    onPendingChange: (List<String>) -> Unit,
    onRemoveNoteTag: (Long) -> Unit,
    onRequestDeleteTag: (id: Long?, name: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val noteTagIds = remember(noteTags) { noteTags.map { it.id }.toSet() }
    val noteTagNames = remember(noteTags) {
        noteTags.map { it.name.lowercase(Locale.getDefault()) }.toSet()
    }
    val pendingLower = remember(pendingTagNames) {
        pendingTagNames.map { it.lowercase(Locale.getDefault()) }.toSet()
    }
    val trimmedQuery = query.trim()
    // Las pendientes se muestran arriba, en "En esta nota", así que salen de aquí.
    val availableTags = remember(allTags, noteTagIds, pendingLower) {
        allTags.filter { tag ->
            tag.id !in noteTagIds &&
                tag.name.lowercase(Locale.getDefault()) !in pendingLower
        }
    }
    val suggestions = remember(availableTags, trimmedQuery) {
        availableTags.filter { tag ->
            trimmedQuery.isEmpty() ||
                tag.name.lowercase(Locale.getDefault())
                    .contains(trimmedQuery.lowercase(Locale.getDefault()))
        }
    }
    val canSelectTyped = trimmedQuery.isNotEmpty() &&
        trimmedQuery.lowercase(Locale.getDefault()) !in noteTagNames &&
        trimmedQuery.lowercase(Locale.getDefault()) !in pendingLower

    val togglePendingName = remember(pendingTagNames, onPendingChange) {
        { name: String ->
            val key = name.lowercase(Locale.getDefault())
            onPendingChange(
                if (pendingTagNames.any { it.lowercase(Locale.getDefault()) == key }) {
                    pendingTagNames.filterNot { it.lowercase(Locale.getDefault()) == key }
                } else {
                    pendingTagNames + name
                },
            )
        }
    }

    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(vertical = 12.dp),
    ) {
        item(key = "input") {
            ManageTagsQueryField(
                query = query,
                onQueryChange = onQueryChange,
                canSelectTyped = canSelectTyped,
                onSelectTyped = {
                    onPendingChange(pendingTagNames + trimmedQuery)
                    onQueryChange("")
                },
            )
        }

        item(key = "on_note_header") {
            Text(
                text = stringResource(R.string.manage_tags_on_note),
                style = MaterialTheme.typography.titleSmall,
                color = NegroTexto,
            )
            Spacer(Modifier.height(8.dp))
            if (noteTags.isEmpty() && pendingTagNames.isEmpty()) {
                Text(
                    text = stringResource(R.string.manage_tags_on_note_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f),
                )
                Spacer(Modifier.height(12.dp))
            }
        }

        items(noteTags, key = { "note-${it.id}" }) { tag ->
            ManageNoteTagRow(
                tag = tag,
                onRemoveNoteTag = onRemoveNoteTag,
                onRequestDeleteTag = onRequestDeleteTag,
            )
        }

        // Pendientes de aplicar: ya se ven aquí, pero no se guardan hasta "Aplicar".
        items(
            pendingTagNames,
            key = { "pending-${it.lowercase(Locale.getDefault())}" },
        ) { name ->
            val existingId = allTags.firstOrNull {
                it.name.lowercase(Locale.getDefault()) == name.lowercase(Locale.getDefault())
            }?.id
            ManagePendingTagRow(
                name = name,
                tagId = existingId,
                onRemovePending = togglePendingName,
                onRequestDeleteTag = onRequestDeleteTag,
            )
        }

        item(key = "existing_header") {
            Spacer(Modifier.height(20.dp))
            Text(
                text = stringResource(R.string.manage_tags_existing),
                style = MaterialTheme.typography.titleSmall,
                color = NegroTexto,
            )
            Spacer(Modifier.height(8.dp))
            when {
                availableTags.isEmpty() && trimmedQuery.isEmpty() -> {
                    Text(
                        text = stringResource(R.string.manage_tags_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f),
                    )
                }
                suggestions.isEmpty() -> {
                    Text(
                        text = stringResource(R.string.manage_tags_no_matches),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f),
                    )
                }
            }
        }

        if (suggestions.isNotEmpty()) {
            items(suggestions, key = { "avail-${it.id}" }) { tag ->
                ManageAvailableTagRow(
                    tag = tag,
                    onToggle = togglePendingName,
                    onRequestDeleteTag = onRequestDeleteTag,
                )
            }
        }
    }
}

@Composable
private fun ManageTagsQueryField(
    query: String,
    onQueryChange: (String) -> Unit,
    canSelectTyped: Boolean,
    onSelectTyped: () -> Unit,
) {
    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        modifier = Modifier.fillMaxWidth(),
        singleLine = true,
        label = { Text(stringResource(R.string.field_new_tag)) },
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(
            onDone = { if (canSelectTyped) onSelectTyped() },
        ),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = Celeste,
            unfocusedBorderColor = Celeste,
            cursorColor = NegroTexto,
        ),
    )
    Spacer(Modifier.height(8.dp))
    CelesteElevatedButton(
        onClick = onSelectTyped,
        enabled = canSelectTyped,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(stringResource(R.string.action_select_tag))
    }
    Spacer(Modifier.height(20.dp))
}

/** Etiqueta ya asociada: casilla marcada; desmarcarla la quita de la nota. */
@Composable
private fun ManageNoteTagRow(
    tag: TagEntity,
    onRemoveNoteTag: (Long) -> Unit,
    onRequestDeleteTag: (id: Long?, name: String) -> Unit,
) {
    ManageTagCheckRow(
        name = tag.name,
        checked = true,
        onClick = { onRemoveNoteTag(tag.id) },
        onDelete = { onRequestDeleteTag(tag.id, tag.name) },
        contentDescription = stringResource(R.string.cd_remove_tag),
    )
}

/** Etiqueta escrita o elegida que se guardará al pulsar "Aplicar". */
@Composable
private fun ManagePendingTagRow(
    name: String,
    tagId: Long?,
    onRemovePending: (String) -> Unit,
    onRequestDeleteTag: (id: Long?, name: String) -> Unit,
) {
    ManageTagCheckRow(
        name = name,
        checked = true,
        onClick = { onRemovePending(name) },
        onDelete = { onRequestDeleteTag(tagId, name) },
        contentDescription = stringResource(R.string.cd_remove_pending_tag),
    )
}

/** Etiqueta no asociada: marcarla la pasa a pendiente, arriba. */
@Composable
private fun ManageAvailableTagRow(
    tag: TagEntity,
    onToggle: (String) -> Unit,
    onRequestDeleteTag: (id: Long?, name: String) -> Unit,
) {
    ManageTagCheckRow(
        name = tag.name,
        checked = false,
        onClick = { onToggle(tag.name) },
        onDelete = { onRequestDeleteTag(tag.id, tag.name) },
    )
}

@Composable
private fun ManageTagCheckRow(
    name: String,
    checked: Boolean,
    onClick: () -> Unit,
    onDelete: () -> Unit,
    contentDescription: String? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .clickable(onClickLabel = contentDescription, onClick = onClick)
                .padding(vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Checkbox(
                checked = checked,
                onCheckedChange = null,
            )
            Text(
                text = name,
                style = MaterialTheme.typography.bodyLarge,
                color = NegroTexto,
                modifier = Modifier.padding(start = 4.dp),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        IconButton(onClick = onDelete) {
            Icon(
                imageVector = Icons.Filled.Close,
                contentDescription = stringResource(R.string.cd_delete_tag),
                tint = NegroTexto,
            )
        }
    }
    HorizontalDivider()
}

private val FindMatchBackground = Color(0xFFFFF59D)
private val FindActiveMatchBackground = Color(0xFFFFB74D)

private data class InNoteFindState(
    val active: Boolean = false,
    val query: String = "",
    val matchStarts: List<Int> = emptyList(),
    val activeIndex: Int = -1,
    val navToken: Int = 0,
    val matchCase: Boolean = true,
) {
    val activeRange: TextRange?
        get() {
            if (!active || query.isEmpty() || activeIndex !in matchStarts.indices) return null
            val start = matchStarts[activeIndex]
            return TextRange(start, start + query.length)
        }
}

private data class FindHighlightTransformation(
    val query: String,
    val activeIndex: Int,
    val matchCase: Boolean,
) : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        if (query.isEmpty()) return TransformedText(text, OffsetMapping.Identity)
        val starts = findMatchStarts(text.text, query, matchCase)
        if (starts.isEmpty()) return TransformedText(text, OffsetMapping.Identity)
        val highlighted = buildFindHighlightedString(
            text = text.text,
            matchStarts = starts,
            queryLength = query.length,
            activeIndex = activeIndex.coerceIn(0, starts.lastIndex),
        )
        return TransformedText(highlighted, OffsetMapping.Identity)
    }
}

private fun buildFindHighlightedString(
    text: String,
    matchStarts: List<Int>,
    queryLength: Int,
    activeIndex: Int,
): AnnotatedString {
    if (queryLength <= 0 || matchStarts.isEmpty()) return AnnotatedString(text)
    return buildAnnotatedString {
        append(text)
        matchStarts.forEachIndexed { index, start ->
            val end = (start + queryLength).coerceAtMost(text.length)
            if (start in 0 until end) {
                addStyle(
                    style = SpanStyle(
                        background = if (index == activeIndex) {
                            FindActiveMatchBackground
                        } else {
                            FindMatchBackground
                        },
                    ),
                    start = start,
                    end = end,
                )
            }
        }
    }
}

private suspend fun scrollToTextOffset(
    offset: Int,
    layout: TextLayoutResult,
    textCoords: LayoutCoordinates?,
    viewportCoords: LayoutCoordinates?,
    scrollState: ScrollState,
    marginPx: Float,
) {
    val text = textCoords?.takeIf { it.isAttached } ?: return
    val viewport = viewportCoords?.takeIf { it.isAttached } ?: return
    val textLength = layout.layoutInput.text.length
    if (textLength == 0) return
    val safeOffset = offset.coerceIn(0, textLength - 1)
    val box = layout.getBoundingBox(safeOffset)
    val visible = viewport.boundsInWindow()
    if (visible.height <= 0f) return
    val matchTop = text.localToWindow(Offset(0f, box.top)).y
    val matchBottom = text.localToWindow(Offset(0f, box.bottom)).y
    if (matchTop >= visible.top + marginPx && matchBottom <= visible.bottom - marginPx) return
    val desiredTop = visible.top + visible.height * 0.25f
    val delta = matchTop - desiredTop
    val target = (scrollState.value + delta).roundToInt().coerceIn(0, scrollState.maxValue)
    scrollState.animateScrollTo(target)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FindTopBar(
    query: String,
    replacement: String,
    showReplace: Boolean,
    matchCase: Boolean,
    matchCount: Int,
    activeIndex: Int,
    onMatchCaseChange: (Boolean) -> Unit,
    onQueryChange: (String) -> Unit,
    onReplacementChange: (String) -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onReplaceCurrent: () -> Unit,
    onReplaceAll: () -> Unit,
    onClose: () -> Unit,
) {
    val queryFocusRequester = remember { FocusRequester() }
    val replaceFocusRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        if (runCatching { queryFocusRequester.requestFocus() }.isFailure) {
            withFrameNanos { }
            runCatching { queryFocusRequester.requestFocus() }
        }
    }

    Surface(
        color = Celeste,
        contentColor = NegroTexto,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .windowInsetsPadding(TopAppBarDefaults.windowInsets)
                .fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(if (showReplace) 56.dp else 64.dp)
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onClose) {
                    Icon(
                        imageVector = Icons.Filled.ArrowBack,
                        contentDescription = stringResource(
                            if (showReplace) R.string.cd_close_replace else R.string.cd_close_find,
                        ),
                        tint = NegroTexto,
                    )
                }
                TopBarSearchInput(
                    value = query,
                    onValueChange = onQueryChange,
                    placeholder = stringResource(
                        if (showReplace) R.string.field_replace_target else R.string.field_find,
                    ),
                    clearContentDescription = stringResource(R.string.cd_clear_find),
                    focusRequester = queryFocusRequester,
                    imeAction = if (showReplace) ImeAction.Next else ImeAction.Search,
                    onImeAction = {
                        if (showReplace) {
                            runCatching { replaceFocusRequester.requestFocus() }
                        } else if (matchCount > 0) {
                            onNext()
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 12.dp),
                )
            }
            if (showReplace) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 52.dp, end = 16.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TopBarSearchInput(
                        value = replacement,
                        onValueChange = onReplacementChange,
                        placeholder = stringResource(R.string.field_replace_with),
                        clearContentDescription = stringResource(R.string.cd_clear_replace),
                        focusRequester = replaceFocusRequester,
                        imeAction = ImeAction.Done,
                        onImeAction = {},
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 8.dp, end = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Checkbox(
                    checked = matchCase,
                    onCheckedChange = onMatchCaseChange,
                )
                Text(
                    text = stringResource(R.string.find_match_case),
                    style = MaterialTheme.typography.bodyMedium,
                    color = NegroTexto,
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 8.dp, bottom = if (showReplace) 0.dp else 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = when {
                        query.isEmpty() -> ""
                        matchCount == 0 -> stringResource(R.string.find_no_matches)
                        activeIndex in 0 until matchCount -> stringResource(
                            R.string.find_match_position,
                            activeIndex + 1,
                            matchCount,
                        )
                        else -> stringResource(R.string.find_matches_count, matchCount)
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = NegroTexto.copy(alpha = 0.8f),
                    modifier = Modifier.weight(1f),
                )
                TopBarTextButton(
                    label = stringResource(R.string.action_find_previous),
                    onClick = onPrevious,
                    enabled = matchCount > 0,
                )
                TopBarTextButton(
                    label = stringResource(R.string.action_find_next),
                    onClick = onNext,
                    enabled = matchCount > 0,
                )
            }
            if (showReplace) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 8.dp, end = 8.dp, bottom = 4.dp),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TopBarTextButton(
                        label = stringResource(R.string.action_replace_current),
                        onClick = onReplaceCurrent,
                        enabled = matchCount > 0,
                    )
                    TopBarTextButton(
                        label = stringResource(R.string.action_replace_all),
                        onClick = onReplaceAll,
                        enabled = matchCount > 0,
                    )
                }
            }
        }
    }
}

@Composable
private fun TopBarSearchInput(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    clearContentDescription: String,
    focusRequester: FocusRequester,
    imeAction: ImeAction,
    onImeAction: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .height(40.dp)
            .background(Color.White.copy(alpha = 0.85f), RoundedCornerShape(20.dp))
            .padding(start = 14.dp, end = if (value.isNotEmpty()) 4.dp else 14.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (value.isEmpty()) {
                    Text(
                        text = placeholder,
                        style = MaterialTheme.typography.bodyLarge,
                        color = NegroTexto.copy(alpha = 0.5f),
                        maxLines = 1,
                    )
                }
                BasicTextField(
                    value = value,
                    onValueChange = onValueChange,
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focusRequester),
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = NegroTexto),
                    cursorBrush = SolidColor(NegroTexto),
                    keyboardOptions = KeyboardOptions(imeAction = imeAction),
                    keyboardActions = KeyboardActions(
                        onSearch = { onImeAction() },
                        onNext = { onImeAction() },
                        onDone = { onImeAction() },
                    ),
                )
            }
            if (value.isNotEmpty()) {
                IconButton(
                    onClick = { onValueChange("") },
                    modifier = Modifier.size(32.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = clearContentDescription,
                        tint = NegroTexto.copy(alpha = 0.65f),
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun PropertiesRow(
    label: String,
    value: String,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = NegroTexto.copy(alpha = 0.7f),
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyLarge,
            color = NegroTexto,
        )
    }
}

@Composable
private fun CopyOptionRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(
            checked = checked,
            onCheckedChange = onCheckedChange,
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier
                .weight(1f)
                .padding(start = 4.dp),
        )
    }
}
