package app.viva.ui.feedback

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.viva.model.FeedbackRating
import app.viva.model.FeedbackSubject
import app.viva.playback.formatMs
import app.viva.ui.common.ErrorCard
import app.viva.ui.common.PageHeader
import app.viva.ui.common.PillTabs
import app.viva.ui.common.PrimaryButton
import app.viva.ui.common.ScreenColumn
import app.viva.ui.common.SecondaryButton
import app.viva.ui.common.VivaColors
import app.viva.ui.common.VivaScaffold
import app.viva.ui.common.VivaTextField

@Composable
fun FeedbackScreen(viewModel: FeedbackViewModel, onDone: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    VivaScaffold(title = "Feedback", onBack = onDone) { padding ->
        ScreenColumn(padding) {
            if (state.sent) {
                PageHeader(title = "Thank you!")
                PrimaryButton("Done", onClick = onDone, large = true, modifier = Modifier.fillMaxWidth())
                return@ScreenColumn
            }
            PageHeader(title = state.subject.question())
            PillTabs(
                options = FeedbackRating.entries.map { it.label() },
                selected = state.rating?.ordinal ?: -1,
                onSelect = { viewModel.onRating(FeedbackRating.entries[it]) },
            )
            VivaTextField(
                value = state.text,
                onValueChange = viewModel::onTextChange,
                label = "Tell us more",
                minLines = 4,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            )
            VoiceNote(state, viewModel)
            state.error?.let { ErrorCard(it) }
            PrimaryButton(
                "Send",
                onClick = viewModel::onSend,
                enabled = state.canSend,
                loading = state.isSending,
                large = true,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

/** Record, stop, or remove a voice note, instead of or next to the written text. */
@Composable
private fun VoiceNote(state: FeedbackUiState, viewModel: FeedbackViewModel) {
    val length = formatMs(state.voiceSeconds * MS_PER_SECOND)
    when (state.voicePhase) {
        VoicePhase.NONE -> SecondaryButton("Record a voice note", onClick = viewModel::onRecordVoice)

        VoicePhase.RECORDING -> Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            SecondaryButton("Stop", onClick = viewModel::onStopVoice)
            Text("Recording $length", style = MaterialTheme.typography.titleMedium, color = VivaColors.Blue)
        }

        VoicePhase.RECORDED -> Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text("Voice note $length", style = MaterialTheme.typography.titleMedium)
            TextButton(onClick = viewModel::onDeleteVoice) {
                Text("Delete", style = MaterialTheme.typography.labelLarge, color = VivaColors.Blue)
            }
        }
    }
}

fun FeedbackSubject.question(): String = when (this) {
    FeedbackSubject.GRADING -> "Was your result fair?"
    FeedbackSubject.TUTOR -> "Were the AI's answers helpful?"
}

fun FeedbackRating.label(): String = when (this) {
    FeedbackRating.YES -> "Yes"
    FeedbackRating.PARTLY -> "Partly"
    FeedbackRating.NO -> "No"
}

private const val MS_PER_SECOND = 1_000L
