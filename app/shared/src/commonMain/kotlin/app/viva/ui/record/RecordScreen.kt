package app.viva.ui.record

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.viva.playback.formatMs
import app.viva.ui.common.ErrorCard
import app.viva.ui.common.Eyebrow
import app.viva.ui.common.FollowUpCard
import app.viva.ui.common.LevelBar
import app.viva.ui.common.PrimaryButton
import app.viva.ui.common.ProgressRing
import app.viva.ui.common.ScreenColumn
import app.viva.ui.common.SecondaryButton
import app.viva.ui.common.Tag
import app.viva.ui.common.TagStyle
import app.viva.ui.common.VivaColors
import app.viva.ui.common.VivaScaffold

@Composable
fun RecordScreen(viewModel: RecordViewModel, onUploaded: (attemptId: String) -> Unit, onCancelled: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.uploadedAttemptId) { state.uploadedAttemptId?.let(onUploaded) }
    LaunchedEffect(state.cancelled) { if (state.cancelled) onCancelled() }

    VivaScaffold(title = state.title) { padding ->
        ScreenColumn(padding) {
            state.prompt?.let { FollowUpCard(it, Modifier.fillMaxWidth()) }
            Column(
                Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                Eyebrow(
                    when (state.phase) {
                        RecordPhase.STARTING -> "STARTING THE MICROPHONE"
                        RecordPhase.RECORDING -> "RECORDING"
                        RecordPhase.UPLOADING -> "SENDING YOUR RECORDING"
                        RecordPhase.FAILED -> "NOT SENT"
                    },
                )
                TimerRing(state)
                Text(
                    "${formatMs(state.countdown.elapsedMs)} so far",
                    style = MaterialTheme.typography.bodyLarge,
                    color = VivaColors.Muted,
                )
                LevelBar(state.level)
            }
            state.message?.let { message ->
                if (state.phase == RecordPhase.FAILED) {
                    ErrorCard(
                        message,
                        actionLabel = if (state.canRetryUpload) "Send again" else null,
                        onAction = viewModel::onRetryUpload,
                    )
                } else {
                    Tag(message, TagStyle.Attention)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                SecondaryButton(
                    "Cancel",
                    onClick = viewModel::onCancel,
                    enabled = state.phase != RecordPhase.UPLOADING,
                    modifier = Modifier.weight(1f),
                )
                PrimaryButton(
                    "Stop and send",
                    onClick = viewModel::onStop,
                    enabled = state.phase == RecordPhase.RECORDING,
                    loading = state.phase == RecordPhase.UPLOADING,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

/** Remaining time in a ring that empties as time passes and turns yellow at the warning time. */
@Composable
private fun TimerRing(state: RecordUiState) {
    val countdown = state.countdown
    val total = countdown.elapsedMs + countdown.remainingMs
    ProgressRing(
        progress = if (total == 0L) 0f else countdown.remainingMs.toFloat() / total,
        size = 220.dp,
        strokeWidth = 14.dp,
        color = if (countdown.isWarning) VivaColors.Yellow else VivaColors.Blue,
    ) {
        Text(formatMs(countdown.remainingMs), style = MaterialTheme.typography.displayLarge)
    }
}
