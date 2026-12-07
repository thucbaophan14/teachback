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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.viva.playback.formatMs
import app.viva.ui.common.BottomActions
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

    VivaScaffold(
        title = state.title,
        // Pinned: the outline above changes height while the student talks.
        bottomBar = {
            BottomActions {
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
        },
    ) { padding ->
        ScreenColumn(padding) {
            state.prompt?.let { FollowUpCard(it, Modifier.fillMaxWidth()) }
            if (state.outline.sections.isEmpty()) {
                Column(
                    Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(18.dp),
                ) {
                    Eyebrow(phaseLabel(state.phase))
                    TimerRing(state, size = 220.dp)
                    Text(
                        "${formatMs(state.countdown.elapsedMs)} so far",
                        style = MaterialTheme.typography.bodyLarge,
                        color = VivaColors.Muted,
                    )
                    LevelBar(state.level)
                }
                state.outline.notice?.let { Tag(it, TagStyle.Quiet) }
            } else {
                CompactTimer(state)
                OutlinePanel(state.outline, onSection = viewModel::onOutlineSection)
            }
        }
    }
}

private fun phaseLabel(phase: RecordPhase) = when (phase) {
    RecordPhase.STARTING -> "STARTING THE MICROPHONE"
    RecordPhase.RECORDING -> "RECORDING"
    RecordPhase.UPLOADING -> "SENDING YOUR RECORDING"
    RecordPhase.FAILED -> "NOT SENT"
}

/** A small timer beside the phase and level meter, so the outline gets most of the screen. */
@Composable
private fun CompactTimer(state: RecordUiState) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TimerRing(state, size = 104.dp)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Eyebrow(phaseLabel(state.phase))
            Text(
                "${formatMs(state.countdown.elapsedMs)} so far",
                style = MaterialTheme.typography.bodyMedium,
                color = VivaColors.Muted,
            )
            LevelBar(state.level)
        }
    }
}

/** Remaining time in a ring that empties as time passes and turns yellow at the warning time. */
@Composable
private fun TimerRing(state: RecordUiState, size: Dp) {
    val countdown = state.countdown
    val total = countdown.elapsedMs + countdown.remainingMs
    ProgressRing(
        progress = if (total == 0L) 0f else countdown.remainingMs.toFloat() / total,
        size = size,
        strokeWidth = size / 16,
        color = if (countdown.isWarning) VivaColors.Yellow else VivaColors.Blue,
    ) {
        Text(
            formatMs(countdown.remainingMs),
            style = if (size > 150.dp) MaterialTheme.typography.displayLarge else MaterialTheme.typography.titleLarge,
        )
    }
}
