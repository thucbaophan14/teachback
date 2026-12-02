package app.viva.ui.join

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.viva.ui.common.ErrorCard
import app.viva.ui.common.PageHeader
import app.viva.ui.common.PrimaryButton
import app.viva.ui.common.ScreenColumn
import app.viva.ui.common.VivaScaffold
import app.viva.ui.common.VivaTextField

@Composable
fun JoinScreen(viewModel: JoinViewModel, onJoined: () -> Unit, onBack: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.joined) { if (state.joined) onJoined() }

    VivaScaffold(title = "Join a class", onBack = onBack) { padding ->
        ScreenColumn(padding) {
            PageHeader(
                eyebrow = "JOIN A CLASS",
                title = "Your class code",
                lead = "Your teacher gives you a six-letter code.",
            )
            VivaTextField(
                value = state.joinCode,
                onValueChange = viewModel::onJoinCodeChange,
                label = "Join code",
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Characters,
                    imeAction = ImeAction.Next,
                ),
            )
            VivaTextField(
                value = state.displayName,
                onValueChange = viewModel::onDisplayNameChange,
                label = "Your name",
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Words,
                    imeAction = ImeAction.Done,
                ),
            )
            VivaTextField(
                value = state.serverUrl,
                onValueChange = viewModel::onServerUrlChange,
                label = "Server address",
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
            )
            state.error?.let { ErrorCard(it) }
            PrimaryButton(
                text = "Join class",
                onClick = viewModel::onJoin,
                enabled = state.canJoin,
                loading = state.isJoining,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
