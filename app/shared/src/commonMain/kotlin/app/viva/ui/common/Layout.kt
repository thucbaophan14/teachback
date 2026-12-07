package app.viva.ui.common

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** White top bar with a hairline underneath, an optional back button and an optional action. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VivaScaffold(
    title: String,
    onBack: (() -> Unit)? = null,
    action: Pair<String, () -> Unit>? = null,
    /** Stays at the bottom of the screen while the content scrolls or changes height. */
    bottomBar: @Composable () -> Unit = {},
    content: @Composable (PaddingValues) -> Unit,
) {
    Scaffold(
        containerColor = VivaColors.Paper,
        bottomBar = bottomBar,
        topBar = {
            Column {
                TopAppBar(
                    title = { Text(title, maxLines = 1, style = MaterialTheme.typography.titleMedium) },
                    navigationIcon = {
                        if (onBack !=
                            null
                        ) {
                            TextButton(onClick = onBack) {
                                Text("‹ Back", style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    },
                    actions = {
                        if (action != null) {
                            TextButton(onClick = action.second) {
                                Text(action.first, style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = VivaColors.Paper),
                )
                HorizontalDivider(color = VivaColors.Line, thickness = 1.dp)
            }
        },
        content = content,
    )
}

/** Actions pinned under the content with a hairline above, so they never move under a finger. */
@Composable
fun BottomActions(content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().background(VivaColors.Paper).navigationBarsPadding()) {
        HorizontalDivider(color = VivaColors.Line, thickness = 1.dp)
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(
                Modifier.widthIn(max = ContentMaxWidth).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                content = content,
            )
        }
    }
}

@Composable
fun LoadingBox(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(color = VivaColors.Blue, trackColor = VivaColors.Mist)
    }
}

/** A centered message for empty lists. */
@Composable
fun EmptyMessage(text: String, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
        Text(text, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center, color = VivaColors.Muted)
    }
}

@Composable
fun Gap(height: Dp) = Spacer(Modifier.height(height))
