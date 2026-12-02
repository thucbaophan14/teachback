package app.viva.ui.processing

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Button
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
import app.viva.ui.common.ErrorCard
import app.viva.ui.common.SmallSpinner
import app.viva.ui.common.VivaScaffold

@Composable
fun ProcessingScreen(viewModel: ProcessingViewModel, onDone: () -> Unit, onRecordAgain: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.done) { if (state.done) onDone() }

    VivaScaffold(title = "Checking your explanation") { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Column(Modifier.widthIn(max = 420.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
                state.steps.forEach { (step, stepState) -> StepRow(step, stepState) }
                state.connectionError?.let { ErrorCard(it, actionLabel = "Try again", onAction = viewModel::onRetry) }
                state.failure?.let { failure ->
                    ErrorCard(failure)
                    Button(onClick = onRecordAgain) { Text("Record again") }
                }
            }
        }
    }
}

@Composable
private fun StepRow(step: ProcessingStep, state: StepState) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) {
            when (state) {
                StepState.DONE -> Text("✓", color = MaterialTheme.colorScheme.primary)
                StepState.ACTIVE -> SmallSpinner()
                StepState.PENDING -> Text("○", color = MaterialTheme.colorScheme.outline)
            }
        }
        Text(
            when (step) {
                ProcessingStep.UPLOAD -> "Recording received"
                ProcessingStep.TRANSCRIBE -> "Writing down what you said"
                ProcessingStep.GRADE -> "Checking the key points"
            },
            style = MaterialTheme.typography.titleMedium,
            color = if (state == StepState.PENDING) {
                MaterialTheme.colorScheme.outline
            } else {
                MaterialTheme.colorScheme.onSurface
            },
        )
    }
}
