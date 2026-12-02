package app.viva.ui.intro

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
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
import app.viva.ui.common.SmallSpinner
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

    VivaScaffold(title = topic.title, onBack = onBack) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(Modifier.widthIn(max = 520.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Text(topic.title, style = MaterialTheme.typography.headlineMedium)
                Text(
                    "You have ${formatMs(topic.timeLimitSec * 1_000L)} to explain this topic out loud. " +
                        "The timer turns amber at ${formatMs(topic.warnAtSec * 1_000L)}.",
                    style = MaterialTheme.typography.bodyLarge,
                )
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Tip", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "Explain it as if to a classmate who missed the lesson. Use your own words, " +
                                "say why things happen, and give an example or a comparison.",
                        )
                    }
                }
                if (state.permissionDenied) {
                    ErrorCard(
                        "Viva needs the microphone to hear your explanation. " +
                            "Allow it in Settings › Privacy › Microphone, then try again.",
                    )
                }
                Button(onClick = viewModel::onStart, enabled = !state.isAsking, modifier = Modifier.fillMaxWidth()) {
                    if (state.isAsking) SmallSpinner() else Text("Start recording")
                }
            }
        }
    }
}
