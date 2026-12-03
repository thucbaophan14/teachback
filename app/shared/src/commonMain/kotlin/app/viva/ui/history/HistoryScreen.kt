package app.viva.ui.history

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.viva.model.AttemptStatus
import app.viva.playback.formatMs
import app.viva.student.HistoryEntry
import app.viva.ui.common.ContentMaxWidth
import app.viva.ui.common.EmptyMessage
import app.viva.ui.common.ErrorCard
import app.viva.ui.common.Eyebrow
import app.viva.ui.common.LoadingBox
import app.viva.ui.common.PageHeader
import app.viva.ui.common.Tag
import app.viva.ui.common.TagStyle
import app.viva.ui.common.VivaCard
import app.viva.ui.common.VivaColors
import app.viva.ui.common.VivaScaffold
import app.viva.ui.common.label
import app.viva.ui.common.tagStyle

@Composable
fun HistoryScreen(viewModel: HistoryViewModel, onBack: () -> Unit, onOpen: (attemptId: String) -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    VivaScaffold(title = "History", onBack = onBack) { padding ->
        if (state.isLoading && state.topics.isEmpty()) {
            LoadingBox(Modifier.padding(padding))
            return@VivaScaffold
        }
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(horizontal = 24.dp, vertical = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val width = Modifier.widthIn(max = ContentMaxWidth).fillMaxWidth()
            item { Column(width.padding(bottom = 8.dp)) { PageHeader("Your attempts", lead = "Newest first.") } }
            state.error?.let { error ->
                item { ErrorCard(error, width, actionLabel = "Try again", onAction = viewModel::load) }
            }
            state.topics.forEach { topic ->
                item(key = "topic-${topic.topicId}") {
                    Eyebrow(topic.title.uppercase(), modifier = width.padding(top = 12.dp))
                }
                items(topic.entries, key = { it.attemptId }) { entry ->
                    EntryCard(entry, width, onOpen = { onOpen(entry.attemptId) })
                }
            }
            if (state.topics.isEmpty() && state.error == null) {
                item { EmptyMessage("No attempts yet. Pick a topic and explain it out loud.", width) }
            }
        }
    }
}

@Composable
private fun EntryCard(entry: HistoryEntry, modifier: Modifier, onOpen: () -> Unit) {
    VivaCard(modifier, onClick = if (entry.canOpen) onOpen else null) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Attempt ${entry.number}", style = MaterialTheme.typography.titleMedium)
                Text(formatMs(entry.durationMs), style = MaterialTheme.typography.bodyMedium, color = VivaColors.Muted)
                entry.followUpVerdict?.let { Tag("Follow-up: ${it.label()}", it.tagStyle()) }
            }
            val score = entry.scorePercent
            when {
                score != null -> Text(
                    "$score%",
                    style = MaterialTheme.typography.headlineMedium,
                    color = VivaColors.Blue,
                )

                entry.status == AttemptStatus.FAILED -> Tag("Not checked", TagStyle.Strong)

                else -> Tag("Being checked", TagStyle.Info)
            }
        }
    }
}
