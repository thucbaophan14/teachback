package app.viva.tutor

import app.viva.model.TutorMessage
import app.viva.model.TutorRole
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class TutorConversationTest {
    private fun student(text: String) = TutorMessage(TutorRole.STUDENT, text)

    private fun tutor(text: String) = TutorMessage(TutorRole.TUTOR, text)

    @Test
    fun blankAndOverlongQuestionsAreRefused() {
        assertNotNull(questionProblem("   "))
        assertNotNull(questionProblem("a".repeat(MAX_QUESTION_CHARS + 1)))
        assertNull(questionProblem("Why is point 2 partial?"))
        assertNull(questionProblem("a".repeat(MAX_QUESTION_CHARS)))
    }

    @Test
    fun shortHistoryIsKept() {
        val history = listOf(student("q1"), tutor("a1"))
        assertEquals(history, recentHistory(history))
    }

    @Test
    fun onlyTheLastMessagesAreKeptStartingWithAStudentMessage() {
        val history = listOf(student("q1"), tutor("a1"), student("q2"), tutor("a2"), student("q3"), tutor("a3"))
        assertEquals(listOf(student("q2"), tutor("a2"), student("q3"), tutor("a3")), recentHistory(history, max = 4))
        assertEquals(listOf(student("q3"), tutor("a3")), recentHistory(history, max = 3))
    }

    @Test
    fun blankMessagesAreDropped() {
        assertEquals(
            listOf(student("q1"), tutor("a1")),
            recentHistory(listOf(student(" "), student("q1"), tutor("a1"))),
        )
    }
}
