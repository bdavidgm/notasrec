package com.bdavidgm.notasrec.ui.detail

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bdavidgm.notasrec.R
import com.bdavidgm.notasrec.ui.theme.CelesteOscuro
import com.bdavidgm.notasrec.ui.theme.NegroTexto
import kotlinx.coroutines.launch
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
