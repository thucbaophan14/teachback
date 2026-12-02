package app.viva.grading

/** Thresholds that mark a transcription segment as low-confidence (SPEC 3.4). */
object LowConfidence {
    const val MIN_AVG_LOGPROB = -1.0
    const val MAX_NO_SPEECH_PROB = 0.5

    fun isLowConfidence(avgLogprob: Double, noSpeechProb: Double): Boolean =
        avgLogprob < MIN_AVG_LOGPROB || noSpeechProb > MAX_NO_SPEECH_PROB
}
