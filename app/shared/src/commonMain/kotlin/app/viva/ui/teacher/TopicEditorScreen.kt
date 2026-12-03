package app.viva.ui.teacher

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.viva.model.Language
import app.viva.model.TopicMode
import app.viva.model.TopicStatus
import app.viva.ui.common.ErrorCard
import app.viva.ui.common.Eyebrow
import app.viva.ui.common.LoadingBox
import app.viva.ui.common.PageHeader
import app.viva.ui.common.PillTabs
import app.viva.ui.common.PrimaryButton
import app.viva.ui.common.ScreenColumn
import app.viva.ui.common.SecondaryButton
import app.viva.ui.common.Tag
import app.viva.ui.common.TagStyle
import app.viva.ui.common.VivaCard
import app.viva.ui.common.VivaColors
import app.viva.ui.common.VivaScaffold
import app.viva.ui.common.VivaTextField
import app.viva.ui.common.WideContentMaxWidth

@Composable
fun TopicEditorScreen(viewModel: TopicEditorViewModel, onBack: () -> Unit, onDone: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.done) { if (state.done) onDone() }

    VivaScaffold(title = if (state.topicId == null) "New topic" else "Edit topic", onBack = onBack) { padding ->
        if (state.isLoading) {
            LoadingBox()
            return@VivaScaffold
        }
        ScreenColumn(padding, maxWidth = WideContentMaxWidth) {
            PageHeader(
                eyebrow = if (state.status == TopicStatus.PUBLISHED) "PUBLISHED TOPIC" else "DRAFT",
                title = state.title.ifBlank { "New topic" },
            )
            SourceCard(state, viewModel)
            KeyPointsSection(state, viewModel)
            OutlineSectionEditor(state, viewModel)
            SettingsCard(state, viewModel)
            state.error?.let { ErrorCard(it) }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                if (state.status == TopicStatus.DRAFT) {
                    SecondaryButton("Save draft", onClick = {
                        viewModel.onSave(publish = false)
                    }, enabled = state.canSave)
                    PrimaryButton(
                        "Publish",
                        onClick = { viewModel.onSave(publish = true) },
                        enabled = state.canSave,
                        loading = state.isSaving,
                    )
                } else {
                    PrimaryButton(
                        "Save changes",
                        onClick = { viewModel.onSave(publish = false) },
                        enabled = state.canSave,
                        loading = state.isSaving,
                    )
                }
            }
        }
    }
}

@Composable
private fun SourceCard(state: TopicEditorUiState, viewModel: TopicEditorViewModel) {
    VivaCard {
        Eyebrow("TOPIC")
        VivaTextField(value = state.title, onValueChange = { viewModel.onEdit(TopicEdit.Title(it)) }, label = "Title")
        PillTabs(
            options = listOf("English", "Vietnamese"),
            selected = state.language.ordinal,
            onSelect = { viewModel.onEdit(TopicEdit.SetLanguage(Language.entries[it])) },
        )
        VivaTextField(
            value = state.sourceText,
            onValueChange = { viewModel.onEdit(TopicEdit.SourceText(it)) },
            label = "Your lesson notes",
            minLines = 5,
        )
        SecondaryButton(
            if (state.isExtracting) "Extracting…" else "Extract key points",
            onClick = viewModel::onExtract,
            enabled = state.canExtract,
        )
    }
}

@Composable
private fun KeyPointsSection(state: TopicEditorUiState, viewModel: TopicEditorViewModel) {
    Eyebrow("KEY POINTS · WHAT A GOOD EXPLANATION SAYS")
    state.topicWarnings.forEach { Tag(it, TagStyle.Attention) }
    state.points.forEachIndexed { index, point ->
        VivaCard(borderColor = if (point.warnings.isEmpty()) VivaColors.Line else VivaColors.Yellow) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Point ${index + 1}", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                TextButton(onClick = {
                    viewModel.onEdit(TopicEdit.MovePoint(index, -1))
                }, enabled = index > 0) { Text("Up") }
                TextButton(
                    onClick = { viewModel.onEdit(TopicEdit.MovePoint(index, 1)) },
                    enabled =
                    index < state.points.lastIndex,
                ) {
                    Text("Down")
                }
                TextButton(onClick = { viewModel.onEdit(TopicEdit.DeletePoint(index)) }) { Text("Delete") }
            }
            VivaTextField(
                value = point.statement,
                onValueChange = { viewModel.onEdit(TopicEdit.PointText(index, it)) },
                label = "One fact the student should say",
                minLines = 2,
            )
            VivaTextField(
                value = point.mistakes,
                onValueChange = { viewModel.onEdit(TopicEdit.PointMistakes(index, it)) },
                label = "Common mistakes, separated by ;",
            )
            point.warnings.forEach { Tag(it, TagStyle.Attention) }
        }
    }
    SecondaryButton("Add a point", onClick = {
        viewModel.onEdit(TopicEdit.AddPoint)
    }, modifier = Modifier.fillMaxWidth())
}

@Composable
private fun OutlineSectionEditor(state: TopicEditorUiState, viewModel: TopicEditorViewModel) {
    Eyebrow("OUTLINE · WHAT STUDENTS FOLLOW WHILE RECORDING")
    Text(
        "Students see each part's heading and prompts, and the part they are explaining turns yellow. " +
            "Cue words are not shown: the app listens for them to move the highlight.",
        style = MaterialTheme.typography.bodySmall,
        color = VivaColors.Muted,
    )
    val warnings = state.sectionWarnings
    state.sections.forEachIndexed { index, section ->
        val sectionWarnings = warnings.getOrElse(index) { emptyList() }
        VivaCard(borderColor = if (sectionWarnings.isEmpty()) VivaColors.Line else VivaColors.Yellow) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Part ${index + 1}", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                TextButton(
                    onClick = { viewModel.onEdit(TopicEdit.MoveSection(index, -1)) },
                    enabled = index > 0,
                ) { Text("Up") }
                TextButton(
                    onClick = { viewModel.onEdit(TopicEdit.MoveSection(index, 1)) },
                    enabled = index < state.sections.lastIndex,
                ) { Text("Down") }
                TextButton(onClick = { viewModel.onEdit(TopicEdit.DeleteSection(index)) }) { Text("Delete") }
            }
            VivaTextField(
                value = section.heading,
                onValueChange = { viewModel.onEdit(TopicEdit.SectionHeading(index, it)) },
                label = "Heading",
            )
            VivaTextField(
                value = section.prompts,
                onValueChange = { viewModel.onEdit(TopicEdit.SectionPrompts(index, it)) },
                label = "Prompts for the student, separated by ;",
                minLines = 2,
            )
            VivaTextField(
                value = section.cues,
                onValueChange = { viewModel.onEdit(TopicEdit.SectionCues(index, it)) },
                label = "Cue words the student is likely to say, separated by ;",
            )
            sectionWarnings.forEach { Tag(it, TagStyle.Attention) }
        }
    }
    SecondaryButton("Add a part", onClick = {
        viewModel.onEdit(TopicEdit.AddSection)
    }, modifier = Modifier.fillMaxWidth())
}

@Composable
private fun SettingsCard(state: TopicEditorUiState, viewModel: TopicEditorViewModel) {
    VivaCard {
        Eyebrow("TIME LIMIT")
        PillTabs(
            options = TopicEditorUiState.MinuteChoices.map { "$it min" },
            selected = TopicEditorUiState.MinuteChoices.indexOf(state.timeLimitMinutes),
            onSelect = { viewModel.onEdit(TopicEdit.TimeLimit(TopicEditorUiState.MinuteChoices[it])) },
        )
        Text(
            "The timer turns yellow one minute before the end.",
            style = MaterialTheme.typography.bodySmall,
            color = VivaColors.Muted,
        )
        Eyebrow("HOW STUDENTS GET THIS TOPIC")
        PillTabs(
            options = listOf("Student chooses", "Random draw"),
            selected = state.mode.ordinal,
            onSelect = { viewModel.onEdit(TopicEdit.Mode(TopicMode.entries[it])) },
        )
    }
}
