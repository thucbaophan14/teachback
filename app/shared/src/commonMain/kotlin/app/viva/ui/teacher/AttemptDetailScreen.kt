package app.viva.ui.teacher

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.viva.model.Evidence
import app.viva.model.PointResult
import app.viva.model.Verdict
import app.viva.playback.formatMs
import app.viva.ui.common.AnalogyCard
import app.viva.ui.common.ErrorCard
import app.viva.ui.common.Eyebrow
import app.viva.ui.common.FollowUpCard
import app.viva.ui.common.LoadingBox
import app.viva.ui.common.PageHeader
import app.viva.ui.common.PillTabs
import app.viva.ui.common.ProgressRing
import app.viva.ui.common.QuoteRow
import app.viva.ui.common.ScreenColumn
import app.viva.ui.common.SecondaryButton
import app.viva.ui.common.Tag
import app.viva.ui.common.TagStyle
import app.viva.ui.common.VivaCard
import app.viva.ui.common.VivaColors
import app.viva.ui.common.VivaScaffold
import app.viva.ui.common.VivaShapes
import app.viva.ui.common.VivaTextField
import app.viva.ui.common.WideContentMaxWidth
import app.viva.ui.common.label
import app.viva.ui.common.tagStyle

/**
 * The teacher's choices, in the order the teacher sees them. `null` means "not checked", so the AI verdict
 * counts; picking the AI's own verdict records that the teacher agrees (SPEC 5.6).
 */
private val OverrideChoices: List<Verdict?> =
    listOf(null, Verdict.COVERED, Verdict.PARTIAL, Verdict.MISSING, Verdict.INCORRECT)

@Composable
fun AttemptDetailScreen(viewModel: AttemptDetailViewModel, onBack: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    VivaScaffold(title = "Attempt", onBack = onBack) { padding ->
        val attempt = state.attempt
        val review = attempt?.review
        if (state.isLoading || attempt == null || review == null) {
            if (state.isLoading) LoadingBox() else ErrorCard(state.error ?: "This attempt has no result yet.")
            return@VivaScaffold
        }
        ScreenColumn(padding, maxWidth = WideContentMaxWidth) {
            PageHeader(eyebrow = "ATTEMPT · ${formatMs(attempt.durationMs)}", title = state.studentName)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                ProgressRing(progress = review.scorePercent / 100f, size = 110.dp) {
                    Text(
                        "${review.scorePercent}%",
                        style = MaterialTheme.typography.headlineSmall,
                        color = VivaColors.Blue,
                    )
                }
                Text(review.summary, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            }
            state.error?.let { ErrorCard(it) }
            review.pointResults.forEachIndexed { index, result ->
                PointReview(index + 1, result, state, viewModel)
            }
            review.analogies.forEach { analogy ->
                AnalogyCard(analogy, state.playing?.quote == analogy.quote, {
                    viewModel.onPlay(Evidence(analogy.segmentId, analogy.quote, analogy.startMs))
                }, Modifier.fillMaxWidth())
            }
            attempt.followUp?.let { FollowUpCard(it.question, Modifier.fillMaxWidth(), answer = it) }
            Eyebrow("TRANSCRIPT")
            Transcript(state)
        }
    }
}

@Composable
private fun PointReview(
    number: Int,
    result: PointResult,
    state: AttemptDetailUiState,
    viewModel: AttemptDetailViewModel,
) {
    val statement = state.keyPoints.firstOrNull { it.id == result.keyPointId }?.statement
    VivaCard(borderColor = if (result.teacherOverride != null) VivaColors.Blue else VivaColors.Line) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Point $number", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            Tag("AI: ${result.verdict.label()}", result.verdict.tagStyle())
            result.teacherOverride?.let {
                Tag(if (it == result.verdict) "You agree" else "You: ${it.label()}", TagStyle.Ok)
            }
        }
        statement?.let { Text(it, style = MaterialTheme.typography.titleMedium) }
        Text(result.feedback, style = MaterialTheme.typography.bodyMedium, color = VivaColors.Muted)
        if (result.evidenceRejected) Tag("A quote from the AI was not found in the transcript", TagStyle.Quiet)
        result.evidence.forEach { evidence ->
            QuoteRow(evidence.quote, evidence.startMs, isPlaying = state.playing == evidence) {
                viewModel.onPlay(evidence)
            }
        }
        Eyebrow("YOUR VERDICT")
        Text(
            "Pick a verdict also when you agree, so the class page can show how often the AI matches you.",
            style = MaterialTheme.typography.bodySmall,
            color = VivaColors.Muted,
        )
        PillTabs(
            options = OverrideChoices.map { it?.label() ?: "Not checked" },
            selected = OverrideChoices.indexOf(result.teacherOverride),
            onSelect = { viewModel.onOverride(result.keyPointId, OverrideChoices[it]) },
        )
        VivaTextField(
            value = state.notes[result.keyPointId].orEmpty(),
            onValueChange = { viewModel.onNoteChange(result.keyPointId, it) },
            label = "Note for this point (saved with your verdict)",
        )
        val override = result.teacherOverride
        if (override != null) {
            SecondaryButton(
                if (state.savingPointId == result.keyPointId) "Saving…" else "Save note",
                onClick = { viewModel.onOverride(result.keyPointId, override) },
            )
        }
    }
}

/** The transcript, with the segments quoted as evidence highlighted. */
@Composable
private fun Transcript(state: AttemptDetailUiState) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        state.transcript.segments.forEach { segment ->
            val quoted = segment.id in state.quotedSegmentIds
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(if (quoted) VivaColors.Mist else VivaColors.Paper, VivaShapes.Small)
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Text(
                    formatMs(segment.startMs),
                    style = MaterialTheme.typography.labelMedium,
                    color = VivaColors.Blue,
                    modifier = Modifier.width(48.dp),
                )
                Text(
                    segment.text + if (segment.lowConfidence) "  (unclear)" else "",
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (segment.lowConfidence) VivaColors.Muted else VivaColors.Ink,
                )
            }
        }
    }
}
