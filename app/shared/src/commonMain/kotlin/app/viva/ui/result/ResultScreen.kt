package app.viva.ui.result

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.viva.model.AnalogyCheck
import app.viva.model.Evidence
import app.viva.model.FeedbackRating
import app.viva.model.FeedbackSubject
import app.viva.model.Mapping
import app.viva.model.Segment
import app.viva.model.Verdict
import app.viva.playback.formatMs
import app.viva.student.AttemptProgress
import app.viva.student.Calibration
import app.viva.student.NumberedPoint
import app.viva.student.PointChange
import app.viva.student.pointList
import app.viva.ui.common.AnalogyCard
import app.viva.ui.common.Callout
import app.viva.ui.common.ContentMaxWidth
import app.viva.ui.common.ErrorCard
import app.viva.ui.common.Eyebrow
import app.viva.ui.common.FollowUpCard
import app.viva.ui.common.LoadingBox
import app.viva.ui.common.PillTabs
import app.viva.ui.common.PlayIcon
import app.viva.ui.common.ProgressRing
import app.viva.ui.common.QuoteRow
import app.viva.ui.common.SecondaryButton
import app.viva.ui.common.Tag
import app.viva.ui.common.TagStyle
import app.viva.ui.common.VivaCard
import app.viva.ui.common.VivaColors
import app.viva.ui.common.VivaScaffold
import app.viva.ui.common.VivaShapes
import app.viva.ui.common.label
import app.viva.ui.common.tagStyle
import app.viva.ui.feedback.label
import app.viva.ui.feedback.question
import kotlinx.coroutines.flow.first

@Composable
fun ResultScreen(
    viewModel: ResultViewModel,
    onBack: () -> Unit,
    onAnswerFollowUp: (question: String) -> Unit,
    /** Opens the tutor; [point] is the card asked about, `null` for the whole result. */
    onAsk: (studentId: String, point: NumberedPoint?) -> Unit,
    /** Opens the feedback form with the answer the student tapped. */
    onFeedback: (studentId: String, rating: FeedbackRating) -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()

    // After answering the follow-up, its feedback is the last card: open the screen there.
    LaunchedEffect(state.scrollToFollowUp) {
        if (!state.scrollToFollowUp || state.tab != ResultTab.FEEDBACK) return@LaunchedEffect
        val count = snapshotFlow { listState.layoutInfo.totalItemsCount }.first { it > 0 }
        listState.animateScrollToItem(count - 1)
        viewModel.onScrolledToFollowUp()
    }

    VivaScaffold(title = "Your result", onBack = onBack) { padding ->
        when {
            state.isLoading -> LoadingBox(Modifier.padding(padding))

            state.error != null -> Box(Modifier.padding(padding).padding(24.dp)) {
                ErrorCard(state.error.orEmpty(), actionLabel = "Try again", onAction = viewModel::load)
            }

            else -> LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding),
                state = listState,
                contentPadding = PaddingValues(horizontal = 24.dp, vertical = 28.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                val width = Modifier.widthIn(max = ContentMaxWidth).fillMaxWidth()
                if (state.isDemo) item { DemoBanner(width) }
                item { ScoreHeader(state.scorePercent, state.summary, width) }
                state.selfCheck?.let { check -> item { SelfCheckCard(check, state.scorePercent, width) } }
                state.progress?.let { progress -> item { ProgressCard(progress, width) } }
                item {
                    PillTabs(
                        options = listOf("Feedback", "Transcript"),
                        selected = state.tab.ordinal,
                        onSelect = { viewModel.onTabSelected(ResultTab.entries[it]) },
                        modifier = width.padding(top = 8.dp),
                    )
                }
                state.playbackError?.let { item { ErrorCard(it, width) } }
                when (state.tab) {
                    ResultTab.FEEDBACK -> {
                        feedbackItems(state, viewModel, width, onAnswerFollowUp) { point ->
                            onAsk(state.studentId, point)
                        }
                        if (!state.isDemo) item { FairnessCard(width) { onFeedback(state.studentId, it) } }
                    }

                    ResultTab.TRANSCRIPT -> transcriptItems(state.segments, width)
                }
            }
        }
    }
}

private fun LazyListScope.feedbackItems(
    state: ResultUiState,
    viewModel: ResultViewModel,
    width: Modifier,
    onAnswerFollowUp: (question: String) -> Unit,
    onAsk: (NumberedPoint?) -> Unit,
) {
    items(state.cards, key = { it.result.keyPointId }) { card ->
        PointCard(
            card,
            change = state.changes[card.result.keyPointId],
            playing = state.playing,
            onPlay = viewModel::onPlay,
            onAsk = { onAsk(card) },
            modifier = width,
        )
    }
    items(state.analogies) { analogy ->
        AnalogyCard(analogy, state.playing?.quote == analogy.quote, { viewModel.onPlayAnalogy(analogy) }, width)
    }
    state.followUp?.let { followUp ->
        item {
            FollowUpCard(
                followUp.question,
                width,
                answer = followUp,
                onAnswer = {
                    viewModel.onAnswerFollowUp()
                    onAnswerFollowUp(followUp.question)
                },
                isSpeaking = state.isSpeakingFollowUp,
                onSpeak = viewModel::onSpeakFollowUp.takeIf { state.canSpeak },
            )
        }
    }
    item { SecondaryButton("Ask AI", onClick = { onAsk(null) }, modifier = width.padding(top = 8.dp)) }
}

private fun LazyListScope.transcriptItems(segments: List<Segment>, width: Modifier) {
    if (segments.any { it.lowConfidence }) {
        item {
            Text(
                "Grey lines were hard to hear and may contain mistakes.",
                style = MaterialTheme.typography.bodySmall,
                color = VivaColors.Muted,
                modifier = width,
            )
        }
    }
    items(segments, key = { it.id }) { segment ->
        Column(width) {
            Row(Modifier.padding(vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Text(
                    formatMs(segment.startMs),
                    style = MaterialTheme.typography.labelMedium,
                    color = VivaColors.Blue,
                    modifier = Modifier.width(48.dp).padding(top = 3.dp),
                )
                Text(
                    segment.text,
                    style = MaterialTheme.typography.bodyLarge,
                    fontStyle = if (segment.lowConfidence) FontStyle.Italic else FontStyle.Normal,
                    color = if (segment.lowConfidence) VivaColors.Muted else VivaColors.Ink,
                )
            }
            HorizontalDivider(color = VivaColors.Line)
        }
    }
}

/** Black strip with a yellow highlight, so the prepared result is never mistaken for a real one. */
@Composable
private fun DemoBanner(modifier: Modifier) {
    Column(
        modifier.background(VivaColors.Ink, VivaShapes.Medium).padding(horizontal = 18.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text("Demo mode", style = MaterialTheme.typography.labelLarge, color = VivaColors.Yellow)
        Text(
            "For demonstration only. This result is prepared, not graded from your recording.",
            style = MaterialTheme.typography.bodyMedium,
            color = VivaColors.Paper,
        )
    }
}

@Composable
private fun ScoreHeader(scorePercent: Int, summary: String, modifier: Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(20.dp)) {
        ProgressRing(progress = scorePercent / 100f, size = 120.dp) {
            Text("$scorePercent%", style = MaterialTheme.typography.headlineMedium, color = VivaColors.Blue)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Eyebrow("SUMMARY")
            Text(summary, style = MaterialTheme.typography.bodyLarge)
        }
    }
}

/** The guess made while waiting, next to the real score. */
@Composable
private fun SelfCheckCard(check: SelfCheck, scorePercent: Int, modifier: Modifier) {
    Callout(modifier) {
        Eyebrow("YOUR GUESS")
        Text(
            "You guessed ${check.estimate.label().lowercase()}. You got $scorePercent%.",
            style = MaterialTheme.typography.titleMedium,
        )
        Text(
            when (check.calibration) {
                Calibration.OVERESTIMATED ->
                    "An explanation often feels more complete than it is. Look at the points below that you " +
                        "thought you had covered."

                Calibration.ON_TARGET -> "Close. You have a good sense of what you know."

                Calibration.UNDERESTIMATED -> "You know more than you thought. Trust it next time."
            },
            style = MaterialTheme.typography.bodyLarge,
        )
    }
}

/** "Since your last try": score before and now, and which points got better, worse or still need work. */
@Composable
private fun ProgressCard(progress: AttemptProgress, modifier: Modifier) {
    VivaCard(modifier) {
        Eyebrow("SINCE YOUR LAST TRY")
        Text(
            "${progress.previousScore}% → ${progress.currentScore}%",
            style = MaterialTheme.typography.headlineSmall,
            color = VivaColors.Blue,
        )
        listOf(
            "Better on" to progress.better,
            "Slipped on" to progress.worse,
            "Still to fix" to progress.stillToFix,
        ).filter { it.second.isNotEmpty() }.forEach { (label, numbers) ->
            Text("$label: ${pointList(numbers)}", style = MaterialTheme.typography.bodyLarge)
        }
        if (progress.better.isEmpty() && progress.worse.isEmpty() && progress.stillToFix.isEmpty()) {
            Text("Same result on every point as last time.", style = MaterialTheme.typography.bodyLarge)
        }
    }
}

@Composable
private fun PointCard(
    card: NumberedPoint,
    change: PointChange?,
    playing: Evidence?,
    onPlay: (Evidence) -> Unit,
    onAsk: () -> Unit,
    modifier: Modifier,
) {
    val verdict = card.result.effectiveVerdict
    VivaCard(
        modifier = modifier,
        borderColor = when (verdict) {
            Verdict.INCORRECT -> VivaColors.Ink
            Verdict.PARTIAL -> VivaColors.Yellow
            else -> VivaColors.Line
        },
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Point ${card.number}", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            when (change) {
                PointChange.BETTER -> Tag("Better than last time", TagStyle.Ok)
                PointChange.WORSE -> Tag("Worse than last time", TagStyle.Strong)
                else -> Unit
            }
            Tag(verdict.label(), verdict.tagStyle())
        }
        Text(card.result.feedback, style = MaterialTheme.typography.bodyLarge)
        card.result.evidence.forEach { evidence ->
            QuoteRow(evidence.quote, evidence.startMs, isPlaying = playing == evidence) { onPlay(evidence) }
        }
        TextButton(onClick = onAsk, contentPadding = PaddingValues(0.dp)) {
            Text("Ask about this", style = MaterialTheme.typography.labelLarge, color = VivaColors.Blue)
        }
    }
}

/** One tap rates the grading; the feedback form then opens for more detail. */
@Composable
private fun FairnessCard(modifier: Modifier, onRating: (FeedbackRating) -> Unit) {
    VivaCard(modifier.padding(top = 8.dp)) {
        Text(FeedbackSubject.GRADING.question(), style = MaterialTheme.typography.titleMedium)
        PillTabs(
            options = FeedbackRating.entries.map { it.label() },
            selected = -1,
            onSelect = { onRating(FeedbackRating.entries[it]) },
        )
    }
}
