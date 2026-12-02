package app.viva.ui.processing

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import app.viva.student.ProcessingStep
import app.viva.student.StepState
import app.viva.ui.common.BorderWidth
import app.viva.ui.common.ErrorCard
import app.viva.ui.common.PageHeader
import app.viva.ui.common.PrimaryButton
import app.viva.ui.common.ScreenColumn
import app.viva.ui.common.SmallSpinner
import app.viva.ui.common.VivaCard
import app.viva.ui.common.VivaColors
import app.viva.ui.common.VivaScaffold

@Composable
fun ProcessingScreen(viewModel: ProcessingViewModel, onDone: () -> Unit, onRecordAgain: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.done) { if (state.done) onDone() }

    VivaScaffold(title = "Checking") { padding ->
        ScreenColumn(padding) {
            PageHeader(
                eyebrow = "ALMOST THERE",
                title = "Checking your explanation",
                lead = "This takes a few seconds.",
            )
            VivaCard {
                state.steps.forEach { (step, stepState) -> StepRow(step, stepState) }
            }
            state.connectionError?.let { ErrorCard(it, actionLabel = "Try again", onAction = viewModel::onRetry) }
            state.failure?.let { failure ->
                ErrorCard(failure)
                PrimaryButton("Record again", onClick = onRecordAgain, modifier = Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun StepRow(step: ProcessingStep, state: StepState) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Box(Modifier.size(28.dp), contentAlignment = Alignment.Center) {
            when (state) {
                StepState.DONE -> Box(
                    Modifier.size(24.dp).background(VivaColors.Blue, CircleShape),
                    contentAlignment = Alignment.Center,
                ) { Text("✓", color = VivaColors.Paper, style = MaterialTheme.typography.labelMedium) }

                StepState.ACTIVE -> SmallSpinner()

                StepState.PENDING -> Box(Modifier.size(22.dp).border(BorderWidth, VivaColors.Line, CircleShape))
            }
        }
        Text(
            when (step) {
                ProcessingStep.UPLOAD -> "Recording received"
                ProcessingStep.TRANSCRIBE -> "Writing down what you said"
                ProcessingStep.GRADE -> "Checking the key points"
            },
            style = MaterialTheme.typography.titleMedium,
            color = if (state == StepState.PENDING) VivaColors.Muted else VivaColors.Ink,
        )
    }
}
