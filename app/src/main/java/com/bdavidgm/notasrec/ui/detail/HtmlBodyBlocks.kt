package com.bdavidgm.notasrec.ui.detail

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.MediaStore
import android.widget.VideoView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContract
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bdavidgm.notasrec.R
import com.bdavidgm.notasrec.ui.theme.CelesteOscuro
import com.bdavidgm.notasrec.ui.theme.NegroTexto
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** Audio incrustado en el cuerpo de una nota HTML, en el editor. */
@Composable
internal fun EmbeddedAudioBlock(
    viewModel: DetailViewModel,
    fileName: String,
    onRemoveBlock: () -> Unit,
) {
    val tracks by viewModel.audioTracks.collectAsStateWithLifecycle()
    val track = tracks.firstOrNull { File(it.storedPath).name == fileName }
    val playback = remember { AudioPlayback() }
    DisposableEffect(playback) {
        onDispose { playback.release() }
    }
    var renaming by remember { mutableStateOf(false) }
    if (renaming && track != null) {
        RenameAudioDialog(
            initialName = track.displayName,
            onDismiss = { renaming = false },
            onConfirm = { name ->
                viewModel.renameAudioTrack(track.id, name)
                renaming = false
            },
        )
    }

    Surface(
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, CelesteOscuro.copy(alpha = 0.45f)),
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            val playing = track != null && playback.playingId == track.id
            IconButton(
                onClick = { track?.let(playback::toggle) },
                enabled = track != null,
            ) {
                Icon(
                    imageVector = if (playing) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                    contentDescription = stringResource(
                        if (playing) R.string.cd_pause_audio else R.string.cd_play_audio,
                    ),
                    tint = CelesteOscuro,
                )
            }
            Column(Modifier.weight(1f)) {
                Text(
                    text = track?.displayName ?: stringResource(R.string.html_block_audio_missing),
                    style = MaterialTheme.typography.bodyLarge,
                    color = NegroTexto,
                )
                val duration = track?.let { formatAudioDuration(it.durationMillis) }.orEmpty()
                if (duration.isNotEmpty()) {
                    Text(
                        text = duration,
                        style = MaterialTheme.typography.bodySmall,
                        color = NegroTexto.copy(alpha = 0.65f),
                    )
                }
            }
            if (track != null) {
                IconButton(onClick = { renaming = true }) {
                    Icon(
                        imageVector = Icons.Filled.Edit,
                        contentDescription = stringResource(R.string.cd_rename_audio),
                        tint = NegroTexto.copy(alpha = 0.55f),
                    )
                }
            }
            IconButton(
                onClick = {
                    playback.release()
                    onRemoveBlock()
                },
            ) {
                Icon(
                    imageVector = Icons.Filled.Delete,
                    contentDescription = stringResource(R.string.cd_remove_audio),
                    tint = NegroTexto.copy(alpha = 0.55f),
                )
            }
        }
    }
}

/**
 * Vídeo incrustado en el cuerpo de una nota HTML, en el editor: fotograma de
 * portada y, al tocarlo, se reproduce en el sitio.
 */
@Composable
internal fun EmbeddedVideoBlock(
    viewModel: DetailViewModel,
    fileName: String,
    onRemoveBlock: () -> Unit,
) {
    val file = remember(fileName) { viewModel.videoFile(fileName) }
    val thumbnail by produceState<Bitmap?>(initialValue = null, file) {
        value = file?.let { videoFrame(it) }
    }
    var playing by remember { mutableStateOf(false) }

    Surface(
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, CelesteOscuro.copy(alpha = 0.45f)),
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
    ) {
        Column {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(220.dp)
                    .background(Color.Black),
            ) {
                when {
                    file == null -> Text(
                        text = stringResource(R.string.html_block_video_missing),
                        color = Color.White,
                    )
                    playing -> AndroidView(
                        modifier = Modifier.fillMaxSize(),
                        factory = { ctx ->
                            VideoView(ctx).apply {
                                setVideoPath(file.absolutePath)
                                setOnCompletionListener { playing = false }
                                setOnClickListener { if (isPlaying) pause() else start() }
                                start()
                            }
                        },
                        onRelease = { it.stopPlayback() },
                    )
                    else -> {
                        thumbnail?.let { frame ->
                            Image(
                                bitmap = frame.asImageBitmap(),
                                contentDescription = null,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                        IconButton(onClick = { playing = true }) {
                            Icon(
                                imageVector = Icons.Filled.PlayCircle,
                                contentDescription = stringResource(R.string.cd_play_video),
                                tint = Color.White,
                                modifier = Modifier.size(56.dp),
                            )
                        }
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Filled.Videocam,
                    contentDescription = null,
                    tint = CelesteOscuro,
                    modifier = Modifier.padding(start = 12.dp),
                )
                Text(
                    text = stringResource(R.string.html_block_video),
                    style = MaterialTheme.typography.bodyMedium,
                    color = NegroTexto,
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 8.dp),
                )
                IconButton(
                    onClick = {
                        playing = false
                        onRemoveBlock()
                    },
                ) {
                    Icon(
                        imageVector = Icons.Filled.Delete,
                        contentDescription = stringResource(R.string.cd_remove_video),
                        tint = NegroTexto.copy(alpha = 0.55f),
                    )
                }
            }
        }
    }
}

private suspend fun videoFrame(file: File): Bitmap? = withContext(Dispatchers.IO) {
    val retriever = MediaMetadataRetriever()
    try {
        retriever.setDataSource(file.absolutePath)
        retriever.getFrameAtTime(0)
    } catch (_: Exception) {
        null
    } finally {
        runCatching { retriever.release() }
    }
}

private data class CaptureVideoResult(val ok: Boolean, val returnedUri: Uri?)

/**
 * Como `CaptureVideo`, pero devuelve también la URI del resultado: algunas apps
 * de cámara ignoran `EXTRA_OUTPUT` en vídeo y guardan donde quieren.
 */
private class CaptureVideoContract : ActivityResultContract<Uri, CaptureVideoResult>() {
    override fun createIntent(context: Context, input: Uri): Intent =
        Intent(MediaStore.ACTION_VIDEO_CAPTURE)
            .putExtra(MediaStore.EXTRA_OUTPUT, input)
            .addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION or Intent.FLAG_GRANT_READ_URI_PERMISSION)

    override fun parseResult(resultCode: Int, intent: Intent?): CaptureVideoResult =
        CaptureVideoResult(ok = resultCode == Activity.RESULT_OK, returnedUri = intent?.data)
}

/**
 * Grabar con la cámara o elegir un vídeo del dispositivo para incrustarlo
 * donde está el cursor. [onInserted] recibe el nombre del fichero ya guardado.
 */
@Composable
internal fun InsertVideoDialog(
    viewModel: DetailViewModel,
    onInserted: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    // Ruta y no File: sobrevive si el sistema recrea la actividad mientras se graba.
    var captureTarget by rememberSaveable { mutableStateOf<String?>(null) }
    var captureUri by rememberSaveable { mutableStateOf<String?>(null) }
    val importError = stringResource(R.string.snackbar_video_import_error)
    val cameraMissing = stringResource(R.string.snackbar_video_camera_missing)

    val captureVideo = rememberLauncherForActivityResult(CaptureVideoContract()) { result ->
        val file = captureTarget?.let(::File)
        val ownUri = captureUri
        captureTarget = null
        captureUri = null
        if (file == null) return@rememberLauncherForActivityResult
        scope.launch {
            when {
                file.isFile && file.length() > 0 -> onInserted(file.name)
                result.ok && result.returnedUri != null && result.returnedUri.toString() != ownUri -> {
                    viewModel.discardVideoFile(file)
                    busy = true
                    val name = viewModel.addBodyVideoFromUri(result.returnedUri)
                    busy = false
                    if (name != null) onInserted(name) else message = importError
                }
                else -> viewModel.discardVideoFile(file)
            }
        }
    }

    val pickVideo = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        busy = true
        message = null
        scope.launch {
            val name = viewModel.addBodyVideoFromUri(uri)
            busy = false
            if (name != null) onInserted(name) else message = importError
        }
    }

    fun record() {
        message = null
        scope.launch {
            val file = viewModel.newVideoRecordingFile()
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            captureTarget = file.absolutePath
            captureUri = uri.toString()
            // Sin app de cámara el launcher lanza ActivityNotFoundException.
            runCatching { captureVideo.launch(uri) }.onFailure {
                captureTarget = null
                captureUri = null
                viewModel.discardVideoFile(file)
                message = cameraMissing
            }
        }
    }

    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text(stringResource(R.string.dialog_insert_video_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(
                        if (busy) R.string.video_copying else R.string.dialog_insert_video_message,
                    ),
                    color = if (busy) CelesteOscuro else NegroTexto,
                )
                message?.let { text ->
                    Text(
                        text = text,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        confirmButton = {
            if (!busy) {
                Row {
                    TextButton(onClick = ::record) {
                        Text(stringResource(R.string.video_record), color = CelesteOscuro)
                    }
                    TextButton(
                        onClick = {
                            runCatching {
                                pickVideo.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly),
                                )
                            }
                        },
                    ) {
                        Text(stringResource(R.string.video_pick), color = CelesteOscuro)
                    }
                }
            }
        },
        dismissButton = {
            if (!busy) {
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        },
    )
}

/**
 * Grabar o elegir un audio para incrustarlo donde está el cursor.
 * [onInserted] recibe el nombre del fichero ya guardado en la nota.
 */
@Composable
internal fun InsertAudioDialog(
    viewModel: DetailViewModel,
    onInserted: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val recording = remember { RecordingSession() }
    var isRecording by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    val recordError = stringResource(R.string.snackbar_audio_record_error)
    val importError = stringResource(R.string.snackbar_audio_import_error)
    val permissionError = stringResource(R.string.snackbar_audio_permission)

    DisposableEffect(recording) {
        onDispose { recording.stop()?.delete() }
    }

    val pickAudio = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val name = viewModel.addBodyAudioFromUri(uri)
            if (name != null) onInserted(name) else message = importError
        }
    }

    fun beginRecording() {
        message = null
        scope.launch {
            val file = viewModel.newAudioRecordingFile()
            val recorder = runCatching { startAudioRecorder(context, file) }.getOrElse {
                file.delete()
                message = recordError
                return@launch
            }
            recording.recorder = recorder
            recording.file = file
            isRecording = true
        }
    }

    fun finishRecording() {
        val file = recording.stop() ?: return
        isRecording = false
        scope.launch {
            val name = viewModel.registerBodyAudioRecording(file)
            if (name != null) onInserted(name) else message = recordError
        }
    }

    val requestMic = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) beginRecording() else message = permissionError
    }

    AlertDialog(
        onDismissRequest = { if (!isRecording) onDismiss() },
        title = { Text(stringResource(R.string.dialog_insert_audio_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(
                        if (isRecording) R.string.audio_recording else R.string.dialog_insert_audio_message,
                    ),
                    color = if (isRecording) CelesteOscuro else NegroTexto,
                )
                message?.let { text ->
                    Text(
                        text = text,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        confirmButton = {
            if (isRecording) {
                TextButton(onClick = ::finishRecording) {
                    Text(stringResource(R.string.audio_stop), color = CelesteOscuro)
                }
            } else {
                Row {
                    TextButton(onClick = { requestMic.launch(Manifest.permission.RECORD_AUDIO) }) {
                        Text(stringResource(R.string.audio_record), color = CelesteOscuro)
                    }
                    TextButton(onClick = { runCatching { pickAudio.launch(arrayOf("audio/*")) } }) {
                        Text(stringResource(R.string.audio_pick), color = CelesteOscuro)
                    }
                }
            }
        },
        dismissButton = {
            TextButton(
                onClick = {
                    recording.stop()?.delete()
                    isRecording = false
                    onDismiss()
                },
            ) {
                Text(stringResource(R.string.action_cancel))
            }
        },
    )
}
