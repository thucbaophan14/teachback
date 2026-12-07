package app.viva.ui.welcome

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.viva.ui.common.Eyebrow
import app.viva.ui.common.Gap
import app.viva.ui.common.PageHeader
import app.viva.ui.common.ScreenColumn
import app.viva.ui.common.VivaCard
import app.viva.ui.common.VivaColors

@Composable
fun WelcomeScreen(
    viewModel: WelcomeViewModel,
    onTeacher: () -> Unit,
    onStudent: () -> Unit,
    onOpened: (WelcomeDestination) -> Unit,
    onSettings: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.destination) { state.destination?.let(onOpened) }

    Scaffold(containerColor = VivaColors.Paper) { padding ->
        ScreenColumn(PaddingValues(top = padding.calculateTopPadding() + 32.dp)) {
            PageHeader(
                eyebrow = "TEACHBACK · SPOKEN CHECK-INS",
                title = "Explain it out loud.",
                lead = "Talk through a topic for a few minutes. TeachBack shows which key points you covered, " +
                    "with your own words as evidence.",
            )
            Gap(8.dp)
            if (state.classes.isNotEmpty()) {
                Eyebrow("YOUR CLASSES")
                state.classes.forEach { saved ->
                    SavedClassRow(saved, onOpen = { viewModel.onOpen(saved) }, onRemove = { viewModel.onRemove(saved) })
                }
                Gap(8.dp)
            }
            ChoiceTile(
                number = "1",
                title = "I'm a teacher",
                description = "Create a class, write topics and see where your class is weak.",
                onClick = onTeacher,
            )
            ChoiceTile(
                number = "2",
                title = "I'm a student",
                description = "Join your class with the code from your teacher.",
                onClick = onStudent,
            )
            ChoiceTile(
                number = "3",
                title = "Try the demo",
                description = "For demonstration only. Prepared results, no real grading.",
                onClick = viewModel::onTryDemo,
            )
            TextButton(onClick = onSettings) {
                Text("Settings", style = MaterialTheme.typography.labelLarge, color = VivaColors.Blue)
            }
        }
    }
}

/** A remembered class: tap to open it again, or remove it from this device. */
@Composable
private fun SavedClassRow(saved: SavedClass, onOpen: () -> Unit, onRemove: () -> Unit) {
    VivaCard(borderColor = VivaColors.Ink, onClick = onOpen) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(saved.title, style = MaterialTheme.typography.titleLarge)
                Text(saved.subtitle, style = MaterialTheme.typography.bodyLarge)
            }
            TextButton(onClick = onRemove) {
                Text("Remove", style = MaterialTheme.typography.labelLarge, color = VivaColors.Blue)
            }
        }
    }
}

/** A large numbered choice with a black border. */
@Composable
private fun ChoiceTile(number: String, title: String, description: String, onClick: () -> Unit) {
    VivaCard(borderColor = VivaColors.Ink, onClick = onClick) {
        Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
            Text(number, style = MaterialTheme.typography.displayMedium, color = VivaColors.Blue)
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(title, style = MaterialTheme.typography.titleLarge)
                Text(description, style = MaterialTheme.typography.bodyLarge)
            }
        }
    }
}
