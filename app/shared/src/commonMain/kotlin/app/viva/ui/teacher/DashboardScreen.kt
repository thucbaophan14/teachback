package app.viva.ui.teacher

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.viva.model.KeyPoint
import app.viva.model.StudentRow
import app.viva.model.Verdict
import app.viva.teacher.AgreementStrength
import app.viva.ui.common.Callout
import app.viva.ui.common.EmptyMessage
import app.viva.ui.common.ErrorCard
import app.viva.ui.common.Eyebrow
import app.viva.ui.common.LoadingBox
import app.viva.ui.common.PageHeader
import app.viva.ui.common.ScreenColumn
import app.viva.ui.common.VivaCard
import app.viva.ui.common.VivaColors
import app.viva.ui.common.VivaScaffold
import app.viva.ui.common.VivaShapes
import app.viva.ui.common.WideContentMaxWidth
import app.viva.ui.common.label

@Composable
fun DashboardScreen(
    viewModel: DashboardViewModel,
    onBack: () -> Unit,
    onEdit: () -> Unit,
    onAttempt: (StudentRow) -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { viewModel.load() }

    VivaScaffold(title = "Class results", onBack = onBack, action = "Edit topic" to onEdit) { padding ->
        if (state.isLoading && state.rows.isEmpty() && state.title.isEmpty()) {
            LoadingBox()
            return@VivaScaffold
        }
        ScreenColumn(padding, maxWidth = WideContentMaxWidth) {
            PageHeader(
                eyebrow = "CLASS RESULTS",
                title = state.title,
                lead = buildString {
                    append("${state.rows.size} students · ${state.attemptCount} attempts")
                    state.averageScore?.let { append(" · average $it%") }
                },
            )
            state.error?.let { ErrorCard(it, actionLabel = "Try again", onAction = viewModel::load) }
            if (state.rows.isEmpty() && state.error == null) {
                EmptyMessage("No student has finished this topic yet.")
                return@ScreenColumn
            }
            if (state.mostMissed.isNotEmpty()) {
                Eyebrow("MOST MISSED")
                state.mostMissed.forEach { MissedCard(it) }
            }
            if (state.misconceptions.isNotEmpty()) {
                Callout {
                    Eyebrow("MISCONCEPTIONS")
                    state.misconceptions.forEach { stat ->
                        Text("${stat.count} × ${stat.text}", style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
            Eyebrow("STUDENTS × KEY POINTS")
            Matrix(state.keyPoints, state.rows, onAttempt)
            Legend()
            Eyebrow("THE AI AND YOU")
            state.agreement?.let { AgreementCard(it) } ?: Text(
                "Open an attempt and pick your verdict for a few points, also where you agree with the AI. " +
                    "This page then shows how often the AI agrees with you.",
                style = MaterialTheme.typography.bodyMedium,
                color = VivaColors.Muted,
            )
        }
    }
}

@Composable
private fun MissedCard(point: MissedPoint) {
    VivaCard {
        Row(horizontalArrangement = Arrangement.spacedBy(18.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "${point.missed}/${point.counted}",
                style = MaterialTheme.typography.headlineMedium,
                color = VivaColors.Blue,
            )
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    "missed point ${point.number}",
                    style = MaterialTheme.typography.labelMedium,
                    color = VivaColors.Muted,
                )
                Text(point.statement, style = MaterialTheme.typography.bodyLarge)
            }
        }
    }
}

/** Agreement between the AI and the teacher on the points the teacher checked. */
@Composable
private fun AgreementCard(agreement: AgreementView) {
    VivaCard {
        Row(horizontalArrangement = Arrangement.spacedBy(18.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("${agreement.percent}%", style = MaterialTheme.typography.headlineMedium, color = VivaColors.Blue)
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    "The AI agrees with you on ${agreement.agreed} of the ${agreement.checked} points you checked.",
                    style = MaterialTheme.typography.bodyLarge,
                )
                val kappa = agreement.kappa?.let { "Cohen's κ $it" }
                val strength = agreement.strength?.let { "${it.label()} agreement beyond chance" }
                listOfNotNull(kappa, strength).takeIf { it.isNotEmpty() }?.let {
                    Text(it.joinToString(" · "), style = MaterialTheme.typography.bodyMedium, color = VivaColors.Muted)
                }
            }
        }
        agreement.disagreements.forEach { pair ->
            val ai = pair.ai.label().lowercase()
            val teacher = pair.teacher.label().lowercase()
            Text(
                "${pair.count} × the AI said $ai, you said $teacher",
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

private fun AgreementStrength.label(): String = when (this) {
    AgreementStrength.POOR -> "No"
    AgreementStrength.SLIGHT -> "Slight"
    AgreementStrength.FAIR -> "Fair"
    AgreementStrength.MODERATE -> "Moderate"
    AgreementStrength.SUBSTANTIAL -> "Substantial"
    AgreementStrength.ALMOST_PERFECT -> "Almost perfect"
}

/** One row per student; each cell is that student's verdict for a key point. Click a row to open it. */
@Composable
private fun Matrix(keyPoints: List<KeyPoint>, rows: List<StudentRow>, onAttempt: (StudentRow) -> Unit) {
    Column(
        Modifier.horizontalScroll(
            rememberScrollState(),
        ).border(2.dp, VivaColors.Line, VivaShapes.Medium).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Student",
                style = MaterialTheme.typography.labelMedium,
                color = VivaColors.Muted,
                modifier = Modifier.width(NAME_WIDTH.dp),
            )
            keyPoints.indices.forEach { index ->
                Box(Modifier.size(CELL_SIZE.dp), contentAlignment = Alignment.Center) {
                    Text("${index + 1}", style = MaterialTheme.typography.labelMedium, color = VivaColors.Muted)
                }
            }
        }
        rows.forEach { row ->
            Row(
                Modifier.clickable { onAttempt(row) },
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    row.displayName,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    modifier = Modifier.width(NAME_WIDTH.dp),
                )
                keyPoints.forEach { point -> VerdictCell(row.verdicts[point.id]) }
            }
        }
    }
}

@Composable
private fun VerdictCell(verdict: Verdict?) {
    val (fill, border) = verdict.cellColors()
    Box(Modifier.size(CELL_SIZE.dp).background(fill, VivaShapes.Small).border(2.dp, border, VivaShapes.Small))
}

@Composable
private fun Legend() {
    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Verdict.entries.forEach { verdict ->
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                val (fill, border) = verdict.cellColors()
                Box(Modifier.size(14.dp).background(fill, VivaShapes.Small).border(2.dp, border, VivaShapes.Small))
                Text(verdict.label(), style = MaterialTheme.typography.bodySmall, color = VivaColors.Muted)
            }
        }
    }
}

/** Cell fill and border: blue covered, yellow partly, black wrong, empty missing. */
private fun Verdict?.cellColors() = when (this) {
    Verdict.COVERED -> VivaColors.Blue to VivaColors.Blue
    Verdict.PARTIAL -> VivaColors.Yellow to VivaColors.Yellow
    Verdict.INCORRECT -> VivaColors.Ink to VivaColors.Ink
    Verdict.NEEDS_REVIEW -> VivaColors.Mist to VivaColors.Blue
    Verdict.MISSING, null -> VivaColors.Paper to VivaColors.Line
}

private const val CELL_SIZE = 32
private const val NAME_WIDTH = 160
