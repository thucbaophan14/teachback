package app.viva.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.viva.model.AnalogyCheck
import app.viva.model.Evidence
import app.viva.model.FollowUp
import app.viva.model.Mapping
import app.viva.model.Segment
import app.viva.model.Verdict
import app.viva.playback.formatMs
import app.viva.student.NumberedPoint
import app.viva.ui.common.Callout
import app.viva.ui.common.ContentMaxWidth
import app.viva.ui.common.ErrorCard
import app.viva.ui.common.Eyebrow
import app.viva.ui.common.LoadingBox
import app.viva.ui.common.PillTabs
import app.viva.ui.common.PlayIcon
import app.viva.ui.common.ProgressRing
import app.viva.ui.common.Tag
import app.viva.ui.common.TagStyle
import app.viva.ui.common.VivaCard
import app.viva.ui.common.VivaColors
import app.viva.ui.common.VivaScaffold
import app.viva.ui.common.VivaShapes
import app.viva.ui.common.label
import app.viva.ui.common.tagStyle

/** An analogy with its mapping table and where it breaks down (SPEC 6.2). */
@Composable
fun AnalogyCard(analogy: AnalogyCheck, isPlaying: Boolean, onPlay: () -> Unit, modifier: Modifier) {
    Callout(modifier) {
        Eyebrow("YOUR COMPARISON")
        QuoteRow(analogy.quote, analogy.startMs, isPlaying, onPlay)
        analogy.mappings.forEach { MappingRow(it) }
        analogy.breaksDownAt?.let {
            Text("Where it breaks down", style = MaterialTheme.typography.titleSmall)
            Text(it, style = MaterialTheme.typography.bodyMedium, color = VivaColors.Muted)
        }
        analogy.revealedMisconception?.takeIf { analogy.breakMatters }?.let { Tag("Watch out: $it", TagStyle.Strong) }
    }
}

@Composable
fun MappingRow(mapping: Mapping) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(vertical = 2.dp)) {
        Box(
            Modifier
                .size(22.dp)
                .background(if (mapping.correct) VivaColors.Paper else VivaColors.Yellow, VivaShapes.Small)
                .border(2.dp, VivaColors.Ink, VivaShapes.Small),
            contentAlignment = Alignment.Center,
        ) {
            Text(if (mapping.correct) "✓" else "✗", style = MaterialTheme.typography.labelMedium)
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text("${mapping.analogyElement} → ${mapping.conceptElement}", style = MaterialTheme.typography.bodyLarge)
            mapping.note?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = VivaColors.Muted) }
        }
    }
}

/** The follow-up question in a blue panel. */
@Composable
fun FollowUpCard(
    question: String,
    modifier: Modifier,
    answer: FollowUp? = null,
    onAnswer: (() -> Unit)? = null,
    isSpeaking: Boolean = false,
    /** Reads the question aloud; `null` hides the speaker button. */
    onSpeak: (() -> Unit)? = null,
) {
    Column(
        modifier.background(VivaColors.Blue, VivaShapes.Large).padding(22.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Eyebrow("THINK ABOUT THIS NEXT", color = VivaColors.Yellow)
        Text(question, style = MaterialTheme.typography.titleMedium, color = VivaColors.Paper)
        val verdict = answer?.answerVerdict
        if (verdict != null) {
            Tag(verdict.label(), verdict.tagStyle())
            answer.answerFeedback?.let {
                Text(it, style = MaterialTheme.typography.bodyMedium, color = VivaColors.Paper)
            }
        }
        if (onAnswer != null || onSpeak != null) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                if (onAnswer != null) {
                    YellowButton(if (verdict == null) "Answer out loud" else "Answer again", onClick = onAnswer)
                }
                if (onSpeak != null) SpeakButton(isSpeaking, onSpeak)
            }
        }
    }
}

/** Round yellow button with a speaker icon; shows a stop square while reading. */
@Composable
private fun SpeakButton(isSpeaking: Boolean, onClick: () -> Unit) {
    val description = if (isSpeaking) "Stop reading" else "Read the question aloud"
    Box(
        Modifier
            .size(46.dp)
            .background(VivaColors.Yellow, CircleShape)
            .clickable(onClick = onClick, role = Role.Button)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        SpeakerIcon(speaking = isSpeaking, color = VivaColors.Ink)
    }
}

/** The student's own words with a button that plays them from the recording. */
@Composable
fun QuoteRow(quote: String, startMs: Long, isPlaying: Boolean, onPlay: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .background(VivaColors.Mist, VivaShapes.Medium)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            "“$quote”",
            style = MaterialTheme.typography.bodyMedium,
            fontStyle = FontStyle.Italic,
            modifier = Modifier.weight(1f),
        )
        val foreground = if (isPlaying) VivaColors.Paper else VivaColors.Blue
        Row(
            modifier = Modifier
                .background(if (isPlaying) VivaColors.Blue else VivaColors.Paper, VivaShapes.Pill)
                .border(2.dp, VivaColors.Blue, VivaShapes.Pill)
                .clickable(onClick = onPlay)
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            PlayIcon(playing = isPlaying, color = foreground)
            Text(
                if (isPlaying) "Stop" else formatMs(startMs),
                style = MaterialTheme.typography.labelMedium,
                color = foreground,
            )
        }
    }
}
