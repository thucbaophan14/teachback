package app.viva.ui.intro

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
            PageHeader(title = topic.title)
            state.headings.forEachIndexed { index, heading -> HeadingRow(index + 1, heading) }
            if (state.permissionDenied) {
                ErrorCard("Allow microphone access for TeachBack in your device settings, then try again.")
            }
            PrimaryButton(
                "Start",
                onClick = viewModel::onStart,
                loading = state.isAsking,
                large = true,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun HeadingRow(number: Int, heading: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(28.dp).background(VivaColors.Ink, CircleShape), contentAlignment = Alignment.Center) {
            Text(number.toString(), style = MaterialTheme.typography.labelLarge, color = VivaColors.Yellow)
        }
        Text(heading, style = MaterialTheme.typography.titleMedium)
    }
}
