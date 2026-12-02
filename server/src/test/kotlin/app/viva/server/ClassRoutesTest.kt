package app.viva.server

import app.viva.model.ApiPaths
import app.viva.model.CreateClassRequest
import app.viva.model.CreatedClassroom
import app.viva.model.ErrorResponse
import app.viva.model.HealthResponse
import app.viva.model.JoinClassRequest
import app.viva.model.Student
import app.viva.model.Topic
import app.viva.model.TopicForStudent
import app.viva.server.routes.newJoinCode
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ClassRoutesTest {
    @Test
    fun healthReportsMockMode() = vivaTest { client ->
        val health = client.get("${ApiPaths.PREFIX}/health").body<HealthResponse>()
        assertEquals(HealthResponse("ok", "mock"), health)
    }

    @Test
    fun createClassReturnsJoinCodeAndToken() = vivaTest { client ->
        val response = client.post("${ApiPaths.PREFIX}/classes") {
            contentType(ContentType.Application.Json)
            setBody(CreateClassRequest("Physics 10B"))
        }
        val created = response.body<CreatedClassroom>()
        assertEquals("Physics 10B", created.classroom.name)
        assertEquals(6, created.classroom.joinCode.length)
        assertTrue(created.teacherToken.isNotBlank())
    }

    @Test
    fun joinSeededClassIgnoringCaseAndSpaces() = vivaTest { client ->
        val student = client.post("${ApiPaths.PREFIX}/classes/join") {
            contentType(ContentType.Application.Json)
            setBody(JoinClassRequest(" phys26 ", " Lan "))
        }.body<Student>()
        assertEquals(DEMO_CLASS_ID, student.classId)
        assertEquals("Lan", student.displayName)
    }

    @Test
    fun joinWithUnknownCodeIsNotFound() = vivaTest { client ->
        val response = client.post("${ApiPaths.PREFIX}/classes/join") {
            contentType(ContentType.Application.Json)
            setBody(JoinClassRequest("ZZZZZZ", "Lan"))
        }
        assertEquals(HttpStatusCode.NotFound, response.status)
        assertTrue("ZZZZZZ" in response.body<ErrorResponse>().message)
    }

    @Test
    fun joinWithoutNameIsRejected() = vivaTest { client ->
        val response = client.post("${ApiPaths.PREFIX}/classes/join") {
            contentType(ContentType.Application.Json)
            setBody(JoinClassRequest(DEMO_JOIN_CODE, "   "))
        }
        assertEquals(HttpStatusCode.BadRequest, response.status)
    }

    @Test
    fun studentsSeeTopicsWithoutKeyPoints() = vivaTest { client ->
        val response = client.get("${ApiPaths.PREFIX}/classes/$DEMO_CLASS_ID/topics")
        assertFalse("keyPoints" in response.bodyAsText())
        assertFalse("sourceText" in response.bodyAsText())
        val topics = response.body<List<TopicForStudent>>()
        assertEquals(listOf("Electric resistance"), topics.map { it.title })
        assertEquals(240, topics.single().timeLimitSec)
    }

    @Test
    fun teacherSeesKeyPoints() = vivaTest { client ->
        val topics = client.get("${ApiPaths.PREFIX}/classes/$DEMO_CLASS_ID/topics") {
            header(ApiPaths.TEACHER_TOKEN_HEADER, DEMO_TEACHER_TOKEN)
        }.body<List<Topic>>()
        assertEquals(6, topics.single().keyPoints.size)
    }

    @Test
    fun joinCodesUseUnambiguousCharacters() {
        val random = Random(42)
        repeat(100) {
            val code = newJoinCode(random)
            assertEquals(6, code.length)
            assertTrue(code.none { it in "01OI" }, code)
        }
    }
}
