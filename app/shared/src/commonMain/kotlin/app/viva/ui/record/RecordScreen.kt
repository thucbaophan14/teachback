package app.viva.ui.record

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.viva.playback.formatMs
import app.viva.ui.common.ErrorCard
import app.viva.ui.common.SmallSpinner
import app.viva.ui.common.VivaScaffold
import app.viva.ui.common.WarningColor

@Composable
fun RecordScreen(viewModel: RecordViewModel, onUploaded: (attemptId: String) -> Unit, onCancelled: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.uploadedAttemptId) { state.uploadedAttemptId?.let(onUploaded) }
    LaunchedEffect(state.cancelled) { if (state.cancelled) onCancelled() }

    VivaScaffold(title = state.title) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Column(
                Modifier.widthIn(max = 480.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                Text(
                    formatMs(state.countdown.remainingMs),
                    style = MaterialTheme.typography.displayLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = if (state.countdown.isWarning) WarningColor else MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    when (state.phase) {
                        RecordPhase.STARTING -> "Starting the microphone…"
                        RecordPhase.RECORDING -> "Recording · ${formatMs(state.countdown.elapsedMs)} so far"
                        RecordPhase.UPLOADING -> "Sending your recording…"
                        RecordPhase.FAILED -> "Not sent"
                    },
                    style = MaterialTheme.typography.titleMedium,
                )
                LinearProgressIndicator(
                    progress = { state.level },
                    modifier = Modifier.fillMaxWidth().height(10.dp),
                )
                state.message?.let { message ->
                    if (state.phase == RecordPhase.FAILED) {
                        ErrorCard(
                            message,
                            actionLabel = if (state.canRetryUpload) "Send again" else null,
                            onAction = viewModel::onRetryUpload,
                        )
                    } else {
                        Text(message, color = WarningColor)
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedButton(onClick = viewModel::onCancel, enabled = state.phase != RecordPhase.UPLOADING) {
                        Text("Cancel")
                    }
                    Button(onClick = viewModel::onStop, enabled = state.phase == RecordPhase.RECORDING) {
                        if (state.phase == RecordPhase.UPLOADING) SmallSpinner() else Text("Stop and send")
                    }
                }
            }
        }
    }
}
