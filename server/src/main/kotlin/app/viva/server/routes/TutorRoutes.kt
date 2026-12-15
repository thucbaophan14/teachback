package app.viva.server.routes

import app.viva.model.AskTutorRequest
import app.viva.model.AttemptStatus
import app.viva.model.TutorReply
import app.viva.server.ai.AiBudgetSpentException
import app.viva.server.ai.AiProviderException
import app.viva.server.ai.TUTOR_MAX_OUTPUT_TOKENS
import app.viva.server.ai.tutorPrompt
import app.viva.server.storage.Repositories
import app.viva.tutor.questionProblem
import app.viva.tutor.recentHistory
import app.viva.tutor.worstCaseCostMicroUsd
import io.ktor.server.application.log
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.post

/**
 * `POST /attempts/{id}/ask`: answers a student's written question about their graded attempt. The worst
 * case cost is reserved before the call and replaced by the real cost after it, so a student never
 * spends more than the daily limit.
 */
fun Route.tutorRoutes(repos: Repositories, settings: TutorSettings) {
    post("/attempts/{id}/ask") {
        val attempt = repos.attempts.byId(call.parameters["id"].orEmpty()) ?: notFound("Attempt not found.")
        val request = call.receive<AskTutorRequest>()
        // Only the student who recorded the attempt can ask about it.
        if (request.studentId != attempt.studentId) notFound("Attempt not found.")
        if (attempt.status != AttemptStatus.DONE || attempt.review == null) {
            badRequest("This attempt has no result yet.")
        }
        questionProblem(request.question)?.let(::badRequest)
        val topic = repos.topics.byId(attempt.topicId) ?: notFound("Topic not found.")

        val prompt = tutorPrompt(topic, attempt, request.keyPointId, recentHistory(request.history), request.question)
        val worstCase = worstCaseCostMicroUsd(prompt.chars, TUTOR_MAX_OUTPUT_TOKENS, settings.price)
        val reservation = repos.tutorSpend.reserve(attempt.studentId, settings.today(), worstCase, settings.allowance)
            ?: tooManyRequests("You have used today's AI help. You can ask again tomorrow.")

        var cost = 0L
        try {
            val answer = settings.tutor.answer(prompt)
            cost = settings.price.costMicroUsd(answer.inputTokens, answer.outputTokens)
            if (answer.text.isBlank()) {
                badGateway("The AI could not answer that. Try asking another way.")
            }
            repos.tutorLog.add(attempt.id, settings.clock(), request.question, answer.text)
            call.respond(TutorReply(answer.text))
        } catch (e: AiProviderException) {
            call.application.log.error("Tutor for attempt ${attempt.id} failed", e)
            badGateway("The AI could not answer. Please try again in a minute.")
        } catch (_: AiBudgetSpentException) {
            serviceUnavailable("The AI is resting until tomorrow. Try again then.")
        } finally {
            repos.tutorSpend.settle(attempt.studentId, reservation, cost, settings.allowance)
        }
    }
}
