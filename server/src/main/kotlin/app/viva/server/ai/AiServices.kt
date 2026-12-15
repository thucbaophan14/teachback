package app.viva.server.ai

import app.viva.model.FollowUp
import app.viva.model.FollowUpGrade
import app.viva.model.KeyPoint
import app.viva.model.Language
import app.viva.model.Review
import app.viva.model.Topic
import app.viva.model.Transcript
import java.io.File

/** Speech to text (Groq Whisper in live mode, SPEC 3.4). */
fun interface Transcriber {
    suspend fun transcribe(audio: File, language: Language): Transcript
}

/**
 * Transcribes a short chunk of a recording in progress, so the app can move the outline cursor
 * while the student speaks. Only the text matters; nothing is stored.
 */
fun interface LiveTranscriber {
    suspend fun transcribeLive(topic: Topic, audio: File, startMs: Long): String
}

/** Live mode: the same speech-to-text as full recordings, with the segments joined. */
class WhisperLiveTranscriber(private val transcriber: Transcriber) : LiveTranscriber {
    override suspend fun transcribeLive(topic: Topic, audio: File, startMs: Long): String =
        transcriber.transcribe(audio, topic.language).segments.joinToString(" ") { it.text }
}

/** Grading and follow-up questions (Claude in live mode, SPEC 3.4). */
interface Grader {
    /** Returns the raw review from the model. It is validated and scored by shared code afterwards. */
    suspend fun grade(topic: Topic, transcript: Transcript): Review

    suspend fun followUpQuestion(topic: Topic, review: Review): FollowUp

    /** Judges a spoken follow-up answer against what the question targets (SPEC 8.4). */
    suspend fun gradeFollowUp(topic: Topic, question: String, target: String, answer: Transcript): FollowUpGrade

    /** Suggested key points for a source text, without ids (SPEC 8.1). The teacher edits them. */
    suspend fun extractKeyPoints(sourceText: String, language: Language): List<KeyPoint>
}

class AiServices(
    val transcriber: Transcriber,
    val grader: Grader,
    val liveTranscriber: LiveTranscriber,
    val tutor: Tutor,
    /**
     * Transcribes students' voice feedback. `null` in mock mode, where the fixture transcript would not
     * match what the student said; the voice note is then kept without text.
     */
    val voiceNoteTranscriber: Transcriber? = null,
)
