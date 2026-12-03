package app.viva.server

import app.viva.model.ApiPaths
import app.viva.model.Attempt
import app.viva.model.AttemptStatus
import app.viva.model.CreateClassRequest
import app.viva.model.CreatedClassroom
import app.viva.model.ExtractKeyPointsRequest
import app.viva.model.JoinClassRequest
import app.viva.model.KeyPoint
import app.viva.model.Language
import app.viva.model.OverrideRequest
import app.viva.model.Student
import app.viva.model.Topic
import app.viva.model.TopicForStudent
import app.viva.model.TopicStatus
import app.viva.model.TopicSummary
import app.viva.model.Verdict
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.patch
import io.ktor.client.request.post
import io.ktor.client.request.put
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import kotlinx.coroutines.delay
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TopicRoutesTest {
    private val prefix = ApiPaths.PREFIX

    private fun draft(classId: String = DEMO_CLASS_ID) = Topic(
        id = "ignored",
        classId = classId,
        title = "  Ohm's law ",
        language = Language.EN,
        sourceText = "notes",
        keyPoints = listOf(KeyPoint("", "Current is proportional to voltage."), KeyPoint("", "R = V / I")),
        status = TopicStatus.PUBLISHED,
    )

    private suspend fun HttpClient.send(
        method: suspend HttpClient.(String, io.ktor.client.request.HttpRequestBuilder.() -> Unit) -> HttpResponse,
        path: String,
        body: Any? = null,
        token: String? = DEMO_TEACHER_TOKEN,
    ): HttpResponse = method("$prefix$path") {
        token?.let { header(ApiPaths.TEACHER_TOKEN_HEADER, it) }
        if (body != null) {
            contentType(ContentType.Application.Json)
            setBody(body)
        }
    }

    private suspend fun HttpClient.createTopic(token: String? = DEMO_TEACHER_TOKEN) =
        send({ url, block -> post(url, block) }, "/topics", draft(), token)

    @Test
    fun createdTopicIsADraftWithIdsAndHiddenFromStudents() = vivaTest { client ->
        val response = client.createTopic()
        assertEquals(HttpStatusCode.OK, response.status)
        val topic = response.body<Topic>()
        assertEquals(TopicStatus.DRAFT, topic.status)
        assertEquals("Ohm's law", topic.title)
        assertEquals(listOf("k1", "k2"), topic.keyPoints.map { it.id })
        assertTrue(topic.id != "ignored")

        val studentView = client.get("$prefix/classes/$DEMO_CLASS_ID/topics").body<List<TopicForStudent>>()
        assertTrue(studentView.none { it.id == topic.id })
    }

    @Test
    fun publishMakesTheTopicVisibleToStudents() = vivaTest { client ->
        val topic = client.createTopic().body<Topic>()
        val published = client.send({ url, block -> post(url, block) }, "/topics/${topic.id}/publish")
        assertEquals(TopicStatus.PUBLISHED, published.body<Topic>().status)

        val studentView = client.get("$prefix/classes/$DEMO_CLASS_ID/topics").body<List<TopicForStudent>>()
        assertTrue(studentView.any { it.id == topic.id })
    }

    @Test
    fun updateKeepsIdClassAndStatus() = vivaTest { client ->
        val topic = client.createTopic().body<Topic>()
        val edited = topic.copy(
            classId = "other",
            status = TopicStatus.PUBLISHED,
            title = "Ohm",
            timeLimitSec = 120,
            warnAtSec = 90,
        )
        val saved = client.send({ url, block -> put(url, block) }, "/topics/${topic.id}", edited).body<Topic>()
        assertEquals(topic.id, saved.id)
        assertEquals(DEMO_CLASS_ID, saved.classId)
        assertEquals(TopicStatus.DRAFT, saved.status)
        assertEquals(120, saved.timeLimitSec)
    }

    @Test
    fun teacherRoutesNeedTheRightToken() = vivaTest { client ->
        assertEquals(HttpStatusCode.Unauthorized, client.createTopic(token = null).status)
        assertEquals(HttpStatusCode.Forbidden, client.createTopic(token = "wrong").status)

        val other = client.post("$prefix/classes") {
            contentType(ContentType.Application.Json)
            setBody(CreateClassRequest("Other class"))
        }.body<CreatedClassroom>()
        val response = client.send({ url, block ->
            get(url, block)
        }, "/topics/$DEMO_TOPIC_ID/summary", token = other.teacherToken)
        assertEquals(HttpStatusCode.Forbidden, response.status)
    }

    @Test
    fun invalidTopicsAreRejected() = vivaTest { client ->
        val noTitle = client.send({ url, block -> post(url, block) }, "/topics", draft().copy(title = " "))
        assertEquals(HttpStatusCode.BadRequest, noTitle.status)
        val badWarning = client.send({ url, block -> post(url, block) }, "/topics", draft().copy(warnAtSec = 300))
        assertEquals(HttpStatusCode.BadRequest, badWarning.status)

        val empty = client.send({ url, block -> post(url, block) }, "/topics", draft().copy(keyPoints = emptyList()))
            .body<Topic>()
        val publish = client.send({ url, block -> post(url, block) }, "/topics/${empty.id}/publish")
        assertEquals(HttpStatusCode.BadRequest, publish.status)
    }

    @Test
    fun extractionReturnsKeyPointsWithIds() = vivaTest { client ->
        val points = client.send(
            { url, block -> post(url, block) },
            "/topics/extract-key-points",
            ExtractKeyPointsRequest("Lesson notes about resistance.", Language.EN),
        ).body<List<KeyPoint>>()
        assertTrue(points.size >= 5)
        assertEquals(points.indices.map { "k${it + 1}" }, points.map { it.id })

        val blank = client.send(
            { url, block -> post(url, block) },
            "/topics/extract-key-points",
            ExtractKeyPointsRequest("  ", Language.EN),
        )
        assertEquals(HttpStatusCode.BadRequest, blank.status)
        val noToken = client.send(
            { url, block -> post(url, block) },
            "/topics/extract-key-points",
            ExtractKeyPointsRequest("notes", Language.EN),
            token = null,
        )
        assertEquals(HttpStatusCode.Unauthorized, noToken.status)
    }

    @Test
    fun summaryAndOverrideAfterAGradedAttempt() = vivaTest { client ->
        val student = client.post("$prefix/classes/join") {
            contentType(ContentType.Application.Json)
            setBody(JoinClassRequest(DEMO_JOIN_CODE, "Lan"))
        }.body<Student>()
        val attemptId = client.uploadAttempt(student.id, silentWav(25)).body<Attempt>().id
        var attempt: Attempt
        do {
            delay(20)
            attempt = client.get("$prefix/attempts/$attemptId").body()
        } while (!attempt.status.isFinished)
        assertEquals(AttemptStatus.DONE, attempt.status)

        val summary = client.send({ url, block ->
            get(url, block)
        }, "/topics/$DEMO_TOPIC_ID/summary").body<TopicSummary>()
        val row = summary.matrix.single()
        assertEquals("Lan", row.displayName)
        assertEquals(Verdict.MISSING, row.verdicts["k5"])
        assertEquals(58, summary.averageScore)
        assertTrue(summary.misconceptions.any { it.text == "Current is used up by a resistor." })
        assertNull(summary.agreement)

        val overridden = client.send(
            { url, block -> patch(url, block) },
            "/attempts/$attemptId/points/k5",
            OverrideRequest(Verdict.COVERED, "Said it after class."),
        ).body<Attempt>()
        val review = assertNotNull(overridden.review)
        assertEquals(Verdict.COVERED, review.pointResults.single { it.keyPointId == "k5" }.effectiveVerdict)
        assertEquals(75, review.scorePercent)

        val checked = client.send({ url, block ->
            get(url, block)
        }, "/topics/$DEMO_TOPIC_ID/summary").body<TopicSummary>()
        val agreement = assertNotNull(checked.agreement)
        assertEquals(1, agreement.checked)
        assertEquals(0, agreement.agreed)
        assertEquals(Verdict.MISSING, agreement.disagreements.single().ai)

        val unknownPoint = client.send(
            { url, block -> patch(url, block) },
            "/attempts/$attemptId/points/k99",
            OverrideRequest(Verdict.COVERED),
        )
        assertEquals(HttpStatusCode.NotFound, unknownPoint.status)
        val stranger = client.send(
            { url, block -> patch(url, block) },
            "/attempts/$attemptId/points/k5",
            OverrideRequest(null),
            token = "wrong",
        )
        assertEquals(HttpStatusCode.Forbidden, stranger.status)
    }

    @Test
    fun teacherKeyOpensItsClass() = vivaTest { client ->
        val classroom = client.send({ url, block ->
            get(url, block)
        }, "/teacher/class").body<app.viva.model.Classroom>()
        assertEquals(DEMO_CLASS_ID, classroom.id)
        assertEquals(DEMO_JOIN_CODE, classroom.joinCode)
        assertEquals(
            HttpStatusCode.NotFound,
            client.send({ url, block ->
                get(url, block)
            }, "/teacher/class", token = "nope").status,
        )
        assertEquals(
            HttpStatusCode.Unauthorized,
            client.send({ url, block ->
                get(url, block)
            }, "/teacher/class", token = null).status,
        )
    }
}
