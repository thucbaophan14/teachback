package app.viva.ui.topics

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import app.viva.model.TopicForStudent
import app.viva.ui.common.EmptyMessage
import app.viva.ui.common.ErrorCard
import app.viva.ui.common.LoadingBox
import app.viva.ui.common.VivaScaffold

@Composable
fun TopicsScreen(viewModel: TopicsViewModel, onTopic: (TopicForStudent) -> Unit, onLeft: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { viewModel.load() }
    LaunchedEffect(state.left) { if (state.left) onLeft() }

    VivaScaffold(
        title = if (state.isDemo) "Demo" else "Hi, ${state.studentName}",
        action = (if (state.isDemo) "Exit demo" else "Leave class") to viewModel::onLeaveClass,
    ) { padding ->
        when {
            state.isLoading && state.rows.isEmpty() -> LoadingBox(Modifier.padding(padding))

            else -> LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                state.error?.let { error ->
                    item { ErrorCard(error, actionLabel = "Try again", onAction = viewModel::load) }
                }
                if (state.canDraw) {
                    item {
                        Button(
                            onClick = { viewModel.draw()?.let(onTopic) },
                            modifier = Modifier.fillMaxWidth(),
                        ) { Text("Random draw") }
                    }
                }
                items(state.rows, key = { it.topic.id }) { row -> TopicCard(row, onClick = { onTopic(row.topic) }) }
                if (state.rows.isEmpty() && !state.canDraw && state.error == null) {
                    item { EmptyMessage("Your teacher has not published a topic yet.") }
                }
            }
        }
    }
}

@Composable
private fun TopicCard(row: TopicRow, onClick: () -> Unit) {
    Card(Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(row.topic.title, style = MaterialTheme.typography.titleMedium)
                Text(
                    "Up to ${row.topic.timeLimitSec / 60} min",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                row.bestScore?.let { "Best $it%" } ?: "Not tried",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}
