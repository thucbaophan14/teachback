package app.viva.ui.teacher

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.viva.model.Topic
import app.viva.model.TopicStatus
import app.viva.ui.common.EmptyMessage
import app.viva.ui.common.ErrorCard
import app.viva.ui.common.PageHeader
import app.viva.ui.common.PrimaryButton
import app.viva.ui.common.ScreenColumn
import app.viva.ui.common.SmallSpinner
import app.viva.ui.common.Tag
import app.viva.ui.common.TagStyle
import app.viva.ui.common.VivaCard
import app.viva.ui.common.VivaColors
import app.viva.ui.common.VivaScaffold
import app.viva.ui.common.VivaShapes
import app.viva.ui.common.WideContentMaxWidth

@Composable
fun TeacherTopicsScreen(
    viewModel: TeacherTopicsViewModel,
    onNewTopic: () -> Unit,
    onTopic: (Topic) -> Unit,
    onClosed: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { viewModel.load() }
    LaunchedEffect(state.closed) { if (state.closed) onClosed() }

    VivaScaffold(title = "Teacher", action = "Switch class" to viewModel::onCloseClass) { padding ->
        ScreenColumn(padding, maxWidth = WideContentMaxWidth) {
            PageHeader(eyebrow = state.className.uppercase(), title = "Topics")
            JoinCodeStrip(state.joinCode, state.teacherKey)
            PrimaryButton("New topic", onClick = onNewTopic)
            state.error?.let { ErrorCard(it, actionLabel = "Try again", onAction = viewModel::load) }
            if (state.isLoading && state.rows.isEmpty()) SmallSpinner()
            state.rows.forEach { row -> TopicRow(row, onClick = { onTopic(row.topic) }) }
            if (!state.isLoading && state.rows.isEmpty() && state.error == null) {
                EmptyMessage("No topics yet. Paste your lesson notes and TeachBack suggests the key points.")
            }
        }
    }
}

/** The join code students type, large, with the teacher key in small print. */
@Composable
private fun JoinCodeStrip(joinCode: String, teacherKey: String) {
    Column(
        Modifier.fillMaxWidth().background(
            VivaColors.Ink,
            VivaShapes.Medium,
        ).padding(horizontal = 20.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Text("Students join with", style = MaterialTheme.typography.bodyLarge, color = VivaColors.Paper)
            Text(joinCode, style = MaterialTheme.typography.headlineMedium, color = VivaColors.Yellow)
        }
        Text("Teacher key: $teacherKey", style = MaterialTheme.typography.bodySmall, color = VivaColors.Line)
    }
}

@Composable
private fun TopicRow(row: TeacherTopicRow, onClick: () -> Unit) {
    VivaCard(onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(row.topic.title, style = MaterialTheme.typography.titleMedium)
                val topic = row.topic
                Text(
                    "${topic.keyPoints.size} key points · ${topic.timeLimitSec / 60} min · ${topic.language.name}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = VivaColors.Muted,
                )
            }
            if (row.topic.status == TopicStatus.DRAFT) {
                Tag("Draft", TagStyle.Quiet)
            } else {
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        row.averageScore?.let { "$it%" } ?: "–",
                        style = MaterialTheme.typography.headlineMedium,
                        color = VivaColors.Blue,
                    )
                    Text(
                        "${row.attemptCount ?: 0} attempts",
                        style = MaterialTheme.typography.bodySmall,
                        color = VivaColors.Muted,
                    )
                }
            }
        }
    }
}
