package app.viva.ui.teacher

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.viva.feedback.RatingCounts
import app.viva.model.FeedbackEntry
import app.viva.model.FeedbackRating
import app.viva.model.FeedbackSubject
import app.viva.model.StudentRow
import app.viva.model.TutorRole
import app.viva.ui.common.Eyebrow
import app.viva.ui.common.Tag
import app.viva.ui.common.TagStyle
import app.viva.ui.common.VivaCard
import app.viva.ui.common.VivaColors
import app.viva.ui.feedback.label

// What students said about the grading and the AI tutor, to judge how well the AI works.

@Composable
internal fun FeedbackSection(
    counts: Map<FeedbackSubject, RatingCounts>,
    entries: List<FeedbackEntry>,
    onAttempt: (StudentRow) -> Unit,
) {
    Eyebrow("STUDENT FEEDBACK")
    if (entries.isEmpty()) {
        Text("No feedback yet.", style = MaterialTheme.typography.bodyLarge)
        return
    }
    FeedbackSubject.entries.forEach { subject ->
        counts[subject]?.let { CountsLine(subject, it) }
    }
    entries.forEach { entry ->
        FeedbackCard(entry) {
            onAttempt(StudentRow(entry.feedback.studentId, entry.displayName, entry.feedback.attemptId, emptyMap()))
        }
    }
}

@Composable
private fun CountsLine(subject: FeedbackSubject, counts: RatingCounts) {
    val name = when (subject) {
        FeedbackSubject.GRADING -> "Grading fair"
        FeedbackSubject.TUTOR -> "AI tutor helpful"
    }
    Text(
        "$name: ${counts.satisfiedPercent}% · ${counts.yes} yes · ${counts.partly} partly · ${counts.no} no",
        style = MaterialTheme.typography.titleMedium,
    )
}

/** One student's feedback with its text, voice note and, for the tutor, the last question and answer. */
@Composable
private fun FeedbackCard(entry: FeedbackEntry, onOpen: () -> Unit) {
    val feedback = entry.feedback
    VivaCard(onClick = onOpen) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(entry.displayName, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            Tag(
                if (feedback.subject == FeedbackSubject.GRADING) "Grading" else "AI tutor",
                TagStyle.Quiet,
            )
            Tag(feedback.rating.label(), feedback.rating.tagStyle())
        }
        if (feedback.text.isNotEmpty()) Text(feedback.text, style = MaterialTheme.typography.bodyLarge)
        if (feedback.hasVoice) {
            Text(
                feedback.voiceTranscript?.let { "Voice note: “$it”" } ?: "Voice note, no transcript",
                style = MaterialTheme.typography.bodyLarge,
                fontStyle = FontStyle.Italic,
            )
        }
        val question = entry.tutorMessages.lastOrNull { it.role == TutorRole.STUDENT }
        val answer = entry.tutorMessages.lastOrNull { it.role == TutorRole.TUTOR }
        question?.let { ChatLine("Asked", it.text) }
        answer?.let { ChatLine("AI", it.text) }
    }
}

@Composable
private fun ChatLine(who: String, text: String) {
    Text(
        "$who: $text",
        style = MaterialTheme.typography.bodyMedium,
        color = VivaColors.Muted,
        maxLines = CHAT_LINE_MAX_LINES,
        overflow = TextOverflow.Ellipsis,
    )
}

private fun FeedbackRating.tagStyle(): TagStyle = when (this) {
    FeedbackRating.YES -> TagStyle.Ok
    FeedbackRating.PARTLY -> TagStyle.Attention
    FeedbackRating.NO -> TagStyle.Strong
}

private const val CHAT_LINE_MAX_LINES = 3
