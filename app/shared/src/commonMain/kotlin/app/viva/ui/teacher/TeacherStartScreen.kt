package app.viva.ui.teacher

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.viva.ui.common.ErrorCard
import app.viva.ui.common.Eyebrow
import app.viva.ui.common.PageHeader
import app.viva.ui.common.PrimaryButton
import app.viva.ui.common.ScreenColumn
import app.viva.ui.common.SecondaryButton
import app.viva.ui.common.VivaCard
import app.viva.ui.common.VivaColors
import app.viva.ui.common.VivaScaffold
import app.viva.ui.common.VivaTextField

@Composable
fun TeacherStartScreen(viewModel: TeacherStartViewModel, onOpened: () -> Unit, onBack: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.opened) { if (state.opened) onOpened() }

    VivaScaffold(title = "Teacher", onBack = onBack) { padding ->
        ScreenColumn(padding) {
            PageHeader(
                eyebrow = "FOR TEACHERS",
                title = "Your class",
                lead = "Create a class for your students, or open one you made before with its teacher key.",
            )
            VivaCard {
                Eyebrow("NEW CLASS")
                VivaTextField(
                    value = state.className,
                    onValueChange = viewModel::onClassNameChange,
                    label = "Class name, for example Physics 9A",
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                )
                PrimaryButton(
                    "Create class",
                    onClick = viewModel::onCreate,
                    loading = state.isBusy,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            VivaCard {
                Eyebrow("EXISTING CLASS")
                VivaTextField(
                    value = state.teacherKey,
                    onValueChange = viewModel::onTeacherKeyChange,
                    label = "Teacher key",
                )
                Text(
                    "The teacher key is shown on your topic list. Keep it to yourself: it opens your class.",
                    style = MaterialTheme.typography.bodySmall,
                    color = VivaColors.Muted,
                )
                SecondaryButton("Open class", onClick = viewModel::onOpen, modifier = Modifier.fillMaxWidth())
            }
            VivaTextField(
                value = state.serverUrl,
                onValueChange = viewModel::onServerUrlChange,
                label = "Server address",
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
            )
            state.error?.let { ErrorCard(it) }
        }
    }
}
