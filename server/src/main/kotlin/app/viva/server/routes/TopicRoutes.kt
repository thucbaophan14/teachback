package app.viva.server.routes

import app.viva.model.ApiPaths
import app.viva.model.ExtractKeyPointsRequest
import app.viva.model.OverrideRequest
import app.viva.model.Topic
import app.viva.model.TopicStatus
import app.viva.server.ai.AiProviderException
import app.viva.server.ai.Grader
import app.viva.server.storage.Repositories
import app.viva.teacher.buildSummary
import app.viva.teacher.withOverride
import app.viva.teacher.withUniqueIds
import io.ktor.http.HttpStatusCode
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.RoutingCall
import io.ktor.server.routing.get
import io.ktor.server.routing.patch
import io.ktor.server.routing.post
import io.ktor.server.routing.put

private const val MAX_SOURCE_CHARS = 20_000
private const val MIN_TIME_LIMIT_SEC = 30
private const val MAX_TIME_LIMIT_SEC = 600
private const val MAX_TITLE_CHARS = 120

/**
 * Teacher routes for writing topics (SPEC 2.1, 7). Every teacher route checks the
 * `X-Teacher-Token` header against the class.
 */
fun Route.topicRoutes(repos: Repositories, grader: Grader) {
    post("/topics/extract-key-points") {
        call.requireAnyTeacher(repos)
        val request = call.receive<ExtractKeyPointsRequest>()
        val source = request.sourceText.trim()
        if (source.isEmpty()) badRequest("Paste your lesson notes first.")
        if (source.length > MAX_SOURCE_CHARS) badRequest("The notes are too long. Keep them under 20,000 characters.")
        val keyPoints = try {
            grader.extractKeyPoints(source, request.language)
        } catch (e: AiProviderException) {
            call.application.environment.log.error("Key point extraction failed", e)
            throw ApiException(
                HttpStatusCode.BadGateway,
                "The key points could not be extracted. Try again, or write them yourself.",
            )
        }
        call.respond(keyPoints.withUniqueIds())
    }

    post("/topics") {
        val draft = call.receive<Topic>().validated()
        call.requireTeacherOf(repos, draft.classId)
        val topic = draft.copy(id = newId(), status = TopicStatus.DRAFT)
        repos.topics.save(topic)
        call.respond(topic)
    }

    put("/topics/{id}") {
        val existing = repos.topics.byId(call.parameters["id"].orEmpty()) ?: notFound("Topic not found.")
        call.requireTeacherOf(repos, existing.classId)
        val topic = call.receive<Topic>().validated().copy(
            id = existing.id,
            classId = existing.classId,
            status = existing.status,
        )
        repos.topics.save(topic)
        call.respond(topic)
    }

    post("/topics/{id}/publish") {
        val topic = repos.topics.byId(call.parameters["id"].orEmpty()) ?: notFound("Topic not found.")
        call.requireTeacherOf(repos, topic.classId)
        if (topic.keyPoints.isEmpty()) badRequest("Add at least one key point before publishing.")
        val published = topic.copy(status = TopicStatus.PUBLISHED)
        repos.topics.save(published)
        call.respond(published)
    }
}

/** The class summary and teacher overrides (SPEC 2.3). */
fun Route.reviewRoutes(repos: Repositories) {
    get("/topics/{id}/summary") {
        val topic = repos.topics.byId(call.parameters["id"].orEmpty()) ?: notFound("Topic not found.")
        call.requireTeacherOf(repos, topic.classId)
        call.respond(
            buildSummary(topic, repos.attempts.byTopic(topic.id), repos.classes.studentsInClass(topic.classId)),
        )
    }

    patch("/attempts/{id}/points/{keyPointId}") {
        val attemptId = call.parameters["id"].orEmpty()
        val attempt = repos.attempts.byId(attemptId) ?: notFound("Attempt not found.")
        val topic = repos.topics.byId(attempt.topicId) ?: notFound("Topic not found.")
        call.requireTeacherOf(repos, topic.classId)
        val request = call.receive<OverrideRequest>()
        val keyPointId = call.parameters["keyPointId"].orEmpty()
        attempt.withOverride(keyPointId, request.verdict, request.note)
            ?: notFound("This attempt has no result for that key point.")
        val updated = repos.attempts.update(attemptId) {
            it.withOverride(keyPointId, request.verdict, request.note)
                ?: it
        }
        call.respond(checkNotNull(updated))
    }
}

/** Checks the fields a teacher can edit and cleans up the key points. */
private fun Topic.validated(): Topic {
    val cleanTitle = title.trim()
    if (cleanTitle.isEmpty()) badRequest("Give the topic a title.")
    if (cleanTitle.length > MAX_TITLE_CHARS) badRequest("The title is too long.")
    if (timeLimitSec !in MIN_TIME_LIMIT_SEC..MAX_TIME_LIMIT_SEC) {
        badRequest("The time limit must be between 30 seconds and 10 minutes.")
    }
    if (warnAtSec !in 1 until timeLimitSec) badRequest("The warning must come before the time limit.")
    return copy(title = cleanTitle, sourceText = sourceText.trim(), keyPoints = keyPoints.withUniqueIds())
}

private fun RoutingCall.teacherToken(): String =
    request.headers[ApiPaths.TEACHER_TOKEN_HEADER] ?: unauthorized("Open the class as its teacher first.")

/** The token must belong to some class (extraction is not tied to one class). */
private fun RoutingCall.requireAnyTeacher(repos: Repositories) {
    repos.classes.classIdForToken(teacherToken()) ?: unauthorized("This teacher key is not valid.")
}

internal fun RoutingCall.requireTeacherOf(repos: Repositories, classId: String) {
    val expected = repos.classes.teacherToken(classId) ?: notFound("Class not found.")
    if (teacherToken() != expected) forbidden("Only the class's teacher can do this.")
}
