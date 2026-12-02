package app.viva.server.ai

import app.viva.model.FollowUp
import app.viva.model.Language
import app.viva.model.Review
import app.viva.model.Topic
import app.viva.model.Transcript
import java.io.File

/** Speech to text (Groq Whisper in live mode, SPEC 3.4). */
fun interface Transcriber {
    suspend fun transcribe(audio: File, language: Language): Transcript
}

/** Grading and follow-up questions (Gemini in live mode, SPEC 3.4). */
interface Grader {
    /** Returns the raw review from the model. It is validated and scored by shared code afterwards. */
    suspend fun grade(topic: Topic, transcript: Transcript): Review

    suspend fun followUpQuestion(topic: Topic, review: Review): FollowUp
}

class AiServices(val transcriber: Transcriber, val grader: Grader)
