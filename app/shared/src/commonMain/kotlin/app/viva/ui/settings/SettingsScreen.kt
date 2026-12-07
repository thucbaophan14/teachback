package app.viva.ui.settings

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.viva.ui.common.ErrorCard
import app.viva.ui.common.Gap
import app.viva.ui.common.PageHeader
import app.viva.ui.common.PrimaryButton
import app.viva.ui.common.ScreenColumn
import app.viva.ui.common.SecondaryButton
import app.viva.ui.common.Tag
import app.viva.ui.common.TagStyle
import app.viva.ui.common.VivaColors
import app.viva.ui.common.VivaScaffold
import app.viva.ui.common.VivaTextField

@Composable
fun SettingsScreen(viewModel: SettingsViewModel, onBack: () -> Unit, onReset: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.resetDone) { if (state.resetDone) onReset() }

    VivaScaffold(title = "Settings", onBack = onBack) { padding ->
        ScreenColumn(padding) {
            PageHeader("Server", lead = "The TeachBack server your class uses. Demo mode works without one.")
            VivaTextField(
                value = state.serverUrl,
                onValueChange = viewModel::onServerUrlChange,
                label = "Server address",
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
            )
            state.status?.let { status ->
                if (state.statusIsError) ErrorCard(status) else Tag(status, TagStyle.Ok)
            }
            PrimaryButton(
                "Save and test",
                onClick = viewModel::onSaveAndCheck,
                loading = state.isChecking,
                modifier = Modifier.fillMaxWidth(),
            )
            Gap(16.dp)
            PageHeader("Local data")
            Text(
                "Leaves your class, closes the teacher class on this device, forgets the server address " +
                    "and deletes recordings kept here. Nothing on the server is deleted.",
                style = MaterialTheme.typography.bodyMedium,
                color = VivaColors.Muted,
            )
            SecondaryButton("Reset local data", onClick = viewModel::onReset, modifier = Modifier.fillMaxWidth())
        }
    }
}
