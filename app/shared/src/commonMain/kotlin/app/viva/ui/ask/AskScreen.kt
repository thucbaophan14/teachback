package app.viva.ui.ask

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.viva.model.TutorMessage
import app.viva.model.TutorRole
import app.viva.ui.common.BottomActions
import app.viva.ui.common.ContentMaxWidth
import app.viva.ui.common.ErrorCard
import app.viva.ui.common.PrimaryButton
import app.viva.ui.common.SmallSpinner
import app.viva.ui.common.VivaColors
import app.viva.ui.common.VivaScaffold
import app.viva.ui.common.VivaShapes
import app.viva.ui.common.VivaTextField

@Composable
fun AskScreen(viewModel: AskViewModel, onBack: () -> Unit, onFeedback: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()
    val itemCount = state.messages.size + if (state.isSending) 1 else 0

    // Keep the newest message in view.
    LaunchedEffect(itemCount) { if (itemCount > 0) listState.animateScrollToItem(itemCount) }

    VivaScaffold(
        title = state.pointNumber?.let { "Ask about point $it" } ?: "Ask AI",
        onBack = onBack,
        // Only once the tutor has answered is there something to rate.
        action = ("Feedback" to onFeedback).takeIf { state.messages.any { it.role == TutorRole.TUTOR } },
        bottomBar = {
            BottomActions {
                state.error?.let { ErrorCard(it) }
                if (!state.limitReached) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        VivaTextField(
                            value = state.draft,
                            onValueChange = viewModel::onDraftChange,
                            label = "Your question",
                            minLines = 2,
                            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                            modifier = Modifier.weight(1f),
                        )
                        PrimaryButton(
                            "Send",
                            onClick = viewModel::onSend,
                            enabled = state.canSend,
                            loading = state.isSending,
                        )
                    }
                }
            }
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            state = listState,
            contentPadding = PaddingValues(horizontal = 24.dp, vertical = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val width = Modifier.widthIn(max = ContentMaxWidth).fillMaxWidth()
            item {
                Text("What do you want to know?", style = MaterialTheme.typography.headlineSmall, modifier = width)
            }
            items(state.messages) { message -> MessageBubble(message, width) }
            if (state.isSending) {
                item {
                    Box(width) {
                        Box(Modifier.background(VivaColors.Mist, VivaShapes.Large).padding(16.dp)) { SmallSpinner() }
                    }
                }
            }
        }
    }
}

/** The student's messages on the right in blue, the tutor's on the left in light blue. */
@Composable
private fun MessageBubble(message: TutorMessage, modifier: Modifier) {
    val fromStudent = message.role == TutorRole.STUDENT
    // A bubble is as wide as its text, up to most of the row; the free space sits on the other side.
    Row(modifier, horizontalArrangement = if (fromStudent) Arrangement.End else Arrangement.Start) {
        if (fromStudent) Spacer(Modifier.weight(1f - BUBBLE_WIDTH_FRACTION))
        Text(
            message.text,
            style = MaterialTheme.typography.bodyLarge,
            color = if (fromStudent) VivaColors.Paper else VivaColors.Ink,
            modifier = Modifier
                .weight(BUBBLE_WIDTH_FRACTION, fill = false)
                .background(if (fromStudent) VivaColors.Blue else VivaColors.Mist, VivaShapes.Large)
                .padding(horizontal = 16.dp, vertical = 12.dp),
        )
        if (!fromStudent) Spacer(Modifier.weight(1f - BUBBLE_WIDTH_FRACTION))
    }
}

private const val BUBBLE_WIDTH_FRACTION = 0.85f
