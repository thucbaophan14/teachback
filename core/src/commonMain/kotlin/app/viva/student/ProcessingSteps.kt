package app.viva.student

import app.viva.model.AttemptStatus

/** The three steps shown on the processing screen (SPEC 6.2). */
enum class ProcessingStep { UPLOAD, TRANSCRIBE, GRADE }

enum class StepState { DONE, ACTIVE, PENDING }

/** State of each [ProcessingStep] for an attempt [status], in display order. */
fun processingSteps(status: AttemptStatus): List<Pair<ProcessingStep, StepState>> {
    val active = when (status) {
        AttemptStatus.UPLOADED, AttemptStatus.TRANSCRIBING -> ProcessingStep.TRANSCRIBE

        AttemptStatus.GRADING -> ProcessingStep.GRADE

        // A failed attempt shows no spinner; the screen shows the error instead.
        AttemptStatus.DONE, AttemptStatus.FAILED -> null
    }
    val doneBefore = when (status) {
        AttemptStatus.DONE -> ProcessingStep.entries.size
        AttemptStatus.FAILED -> 1
        else -> active?.ordinal ?: 0
    }
    return ProcessingStep.entries.map { step ->
        step to when {
            step.ordinal < doneBefore -> StepState.DONE
            step == active -> StepState.ACTIVE
            else -> StepState.PENDING
        }
    }
}
