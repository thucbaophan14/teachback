package app.viva.ui.topics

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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.viva.model.TopicForStudent
import app.viva.ui.common.ContentMaxWidth
import app.viva.ui.common.EmptyMessage
import app.viva.ui.common.ErrorCard
import app.viva.ui.common.LoadingBox
import app.viva.ui.common.PageHeader
import app.viva.ui.common.SecondaryButton
import app.viva.ui.common.Tag
import app.viva.ui.common.TagStyle
import app.viva.ui.common.VivaCard
import app.viva.ui.common.VivaColors
import app.viva.ui.common.VivaScaffold

@Composable
fun TopicsScreen(
    viewModel: TopicsViewModel,
    onTopic: (TopicForStudent) -> Unit,
    onHistory: () -> Unit,
    onLeft: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { viewModel.load() }
    LaunchedEffect(state.left) { if (state.left) onLeft() }

    VivaScaffold(
        title = if (state.isDemo) "Demo" else "TeachBack",
        action = (if (state.isDemo) "Exit demo" else "Switch class") to viewModel::onLeaveClass,
    ) { padding ->
        if (state.isLoading && state.rows.isEmpty()) {
            LoadingBox(Modifier.padding(padding))
            return@VivaScaffold
        }
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(horizontal = 24.dp, vertical = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val width = Modifier.widthIn(max = ContentMaxWidth).fillMaxWidth()
            item {
                Column(width.padding(bottom = 8.dp)) {
                    PageHeader(
                        eyebrow = if (state.isDemo) "DEMO MODE" else "HI, ${state.studentName.uppercase()}",
                        title = "Topics",
                        lead = if (state.isDemo) {
                            "For demonstration only. Results are prepared, not graded."
                        } else {
                            "Pick a topic and explain it out loud."
                        },
                    )
                }
            }
            state.error?.let { error ->
                item { ErrorCard(error, width, actionLabel = "Try again", onAction = viewModel::load) }
            }
            if (state.canDraw) {
                item {
                    SecondaryButton(
                        "Random draw",
                        onClick = { viewModel.draw()?.let(onTopic) },
                        modifier = width,
                    )
                }
            }
            items(state.rows, key = { it.topic.id }) { row ->
                TopicCard(row, width, onClick = { onTopic(row.topic) })
            }
            if (state.rows.isEmpty() && !state.canDraw && state.error == null) {
                item { EmptyMessage("Your teacher has not published a topic yet.", width) }
            }
            if (state.rows.any { it.bestScore != null }) {
                item { SecondaryButton("Your attempts", onClick = onHistory, modifier = width.padding(top = 8.dp)) }
            }
        }
    }
}

@Composable
private fun TopicCard(row: TopicRow, modifier: Modifier, onClick: () -> Unit) {
    VivaCard(modifier, onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(row.topic.title, style = MaterialTheme.typography.titleMedium)
                Text(
                    "Up to ${row.topic.timeLimitSec / 60} min · ${row.topic.language.name}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = VivaColors.Muted,
                )
            }
            val best = row.bestScore
            if (best == null) {
                Tag("Not tried", TagStyle.Quiet)
            } else {
                Column(horizontalAlignment = Alignment.End) {
                    Text("$best%", style = MaterialTheme.typography.headlineMedium, color = VivaColors.Blue)
                    Text("best", style = MaterialTheme.typography.bodySmall, color = VivaColors.Muted)
                }
            }
        }
    }
}
