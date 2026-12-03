package app.viva.ui.intro

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.viva.playback.formatMs
import app.viva.ui.common.Callout
import app.viva.ui.common.ErrorCard
import app.viva.ui.common.PageHeader
import app.viva.ui.common.PrimaryButton
import app.viva.ui.common.ScreenColumn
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
                lead = "You have ${formatMs(topic.timeLimitSec * 1_000L)} to explain it. " +
                    "The timer turns yellow at ${formatMs(topic.warnAtSec * 1_000L)}.",
            )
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
                "Start recording",
                onClick = viewModel::onStart,
                loading = state.isAsking,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
