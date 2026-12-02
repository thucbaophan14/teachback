package app.viva.server.routes

import app.viva.model.ApiPaths
import app.viva.model.Classroom
import app.viva.model.CreateClassRequest
import app.viva.model.CreatedClassroom
import app.viva.model.JoinClassRequest
import app.viva.model.Student
import app.viva.model.TopicStatus
import app.viva.model.forStudent
import app.viva.server.storage.Repositories
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import java.util.UUID
import kotlin.random.Random

private const val JOIN_CODE_LENGTH = 6
private const val JOIN_CODE_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
private const val MAX_NAME_LENGTH = 40

fun newId(): String = UUID.randomUUID().toString()

/** A 6-character code without easily confused characters (no 0/O, 1/I). */
fun newJoinCode(random: Random = Random.Default): String =
    (1..JOIN_CODE_LENGTH).map { JOIN_CODE_ALPHABET[random.nextInt(JOIN_CODE_ALPHABET.length)] }.joinToString("")

fun Route.classRoutes(repos: Repositories) {
    post("/classes") {
        val request = call.receive<CreateClassRequest>()
        val name = request.name.trim().ifEmpty { badRequest("Enter a class name.") }
        var joinCode = newJoinCode()
        while (repos.classes.byJoinCode(joinCode) != null) joinCode = newJoinCode()
        val classroom = Classroom(id = newId(), name = name, joinCode = joinCode)
        val token = newId()
        repos.classes.insert(classroom, token)
        call.respond(CreatedClassroom(classroom, token))
    }

    post("/classes/join") {
        val request = call.receive<JoinClassRequest>()
        val displayName = request.displayName.trim().take(MAX_NAME_LENGTH)
        if (displayName.isEmpty()) badRequest("Enter your name.")
        val classroom = repos.classes.byJoinCode(request.joinCode.trim().uppercase())
            ?: notFound("No class has the code ${request.joinCode.trim().uppercase()}. Check it with your teacher.")
        val student = Student(id = newId(), classId = classroom.id, displayName = displayName)
        repos.classes.insertStudent(student)
        call.respond(student)
    }

    // The class a teacher key belongs to, so a teacher can open their class on another device.
    get("/teacher/class") {
        val token = call.request.headers[ApiPaths.TEACHER_TOKEN_HEADER] ?: unauthorized("Enter your teacher key.")
        val classId = repos.classes.classIdForToken(token) ?: notFound("No class has this teacher key.")
        call.respond(checkNotNull(repos.classes.byId(classId)))
    }

    get("/classes/{classId}/topics") {
        val classId = call.parameters["classId"].orEmpty()
        repos.classes.byId(classId) ?: notFound("Class not found.")
        val token = call.request.headers[ApiPaths.TEACHER_TOKEN_HEADER]
        val topics = repos.topics.byClass(classId)
        if (token != null && token == repos.classes.teacherToken(classId)) {
            val status = call.request.queryParameters["status"]?.let { TopicStatus.valueOf(it) }
            call.respond(topics.filter { status == null || it.status == status })
        } else {
            // Students never receive key points or source text (SPEC 9).
            call.respond(topics.filter { it.status == TopicStatus.PUBLISHED }.map { it.forStudent() })
        }
    }
}
