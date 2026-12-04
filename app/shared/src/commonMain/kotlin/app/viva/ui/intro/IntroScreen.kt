package app.viva.ui.intro

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.viva.audio.AudioFormat
import app.viva.model.OutlineSection
import app.viva.playback.formatMs
import app.viva.ui.common.Callout
import app.viva.ui.common.ErrorCard
import app.viva.ui.common.Eyebrow
import app.viva.ui.common.LoadingBox
import app.viva.ui.common.PageHeader
import app.viva.ui.common.PrimaryButton
import app.viva.ui.common.ScreenColumn
import app.viva.ui.common.Tag
import app.viva.ui.common.TagStyle
import app.viva.ui.common.VivaCard
import app.viva.ui.common.VivaColors
import app.viva.ui.common.VivaScaffold
import app.viva.ui.record.RecordingTopic

@Composable
fun IntroScreen(topic: RecordingTopic, viewModel: IntroViewModel, onBack: () -> Unit, onReady: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.ready) {
        if (state.ready) {
            viewModel.onNavigated()
            onReady()
        }
    }

    VivaScaffold(title = "Get ready", onBack = onBack) { padding ->
        ScreenColumn(padding) {
            PageHeader(
                eyebrow = "TOPIC",
                title = topic.title,
                lead = "Take your time here: the timer starts only when you tap the button at the bottom.",
            )
            OutlinePreview(state)
            NextScreenGuide(topic, hasOutline = state.sections.isNotEmpty())
            Callout {
                Text("Tip", style = MaterialTheme.typography.titleSmall)
                Text(
                    "Explain it as if to a classmate who missed the lesson. Use your own words, say why " +
                        "things happen, and give an example or a comparison.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = VivaColors.Muted,
                )
            }
            if (state.permissionDenied) {
                ErrorCard(
                    "Viva needs the microphone to hear your explanation. " +
                        "Allow microphone access for Viva in your device settings, then try again.",
                )
            }
            PrimaryButton(
                "I'm ready: start the timer",
                onClick = viewModel::onStart,
                loading = state.isAsking,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

/** The parts to explain, in order, so the student can plan before the clock runs. */
@Composable
private fun OutlinePreview(state: IntroUiState) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        when {
            state.isLoadingOutline -> LoadingBox()

            state.outlineError != null -> Tag(state.outlineError, TagStyle.Quiet)

            state.sections.isNotEmpty() -> {
                Eyebrow("WHAT TO EXPLAIN")
                Text(
                    "Cover these parts in order. You will see the same list while you talk.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = VivaColors.Muted,
                )
                state.sections.forEachIndexed { index, section -> SectionCard(index + 1, section) }
            }
        }
    }
}

@Composable
private fun SectionCard(number: Int, section: OutlineSection) {
    VivaCard {
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Box(
                Modifier.size(28.dp).background(VivaColors.Ink, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Text(number.toString(), style = MaterialTheme.typography.labelLarge, color = VivaColors.Yellow)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(section.heading, style = MaterialTheme.typography.titleSmall)
                section.prompts.forEach { prompt ->
                    Text("• $prompt", style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}

/** What the recording screen shows, so nothing on it is a surprise. */
@Composable
private fun NextScreenGuide(topic: RecordingTopic, hasOutline: Boolean) {
    val minimum = formatMs(AudioFormat.MIN_DURATION_MS)
    val steps = listOfNotNull(
        "The ring counts down your ${formatMs(topic.timeLimitSec * MS_PER_SECOND)}. " +
            "It turns yellow when ${formatMs((topic.timeLimitSec - topic.warnAtSec) * MS_PER_SECOND)} are left.",
        "The bar under it moves when the microphone hears you.",
        if (hasOutline) {
            "The part you are talking about turns yellow. If it does not follow you, tap the part you are on."
        } else {
            null
        },
        "Tap \"Stop and send\" when you are done (after at least $minimum). " +
            "At the time limit it stops and sends by itself.",
    )
    VivaCard(background = VivaColors.Mist, borderColor = VivaColors.Mist) {
        Eyebrow("ON THE NEXT SCREEN")
        steps.forEach { step -> Text("• $step", style = MaterialTheme.typography.bodyMedium) }
    }
}

private const val MS_PER_SECOND = 1_000L
