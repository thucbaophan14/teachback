package app.viva.ui

import app.viva.api.VivaApiException
import app.viva.model.TutorMessage
import app.viva.model.TutorReply
import app.viva.model.TutorRole
import app.viva.ui.ask.AskTarget
import app.viva.ui.ask.AskViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class AskViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val repository = FakeRepository()
    private val target = AskTarget(attemptId = "a1", studentId = "st1", keyPointId = "k2", pointNumber = 2)

    @BeforeTest
    fun setUp() = Dispatchers.setMain(dispatcher)

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun answerIsAddedAfterTheQuestion() = runTest(dispatcher) {
        repository.tutorResult = Result.success(TutorReply("Because…"))
        val viewModel = AskViewModel(target, repository)
        viewModel.onDraftChange("  Why partial?  ")
        viewModel.onSend()

        assertTrue(viewModel.state.value.isSending)
        assertEquals("", viewModel.state.value.draft)
        runCurrent()

        val state = viewModel.state.value
        assertFalse(state.isSending)
        assertEquals(
            listOf(TutorMessage(TutorRole.STUDENT, "Why partial?"), TutorMessage(TutorRole.TUTOR, "Because…")),
            state.messages,
        )
        val request = repository.tutorRequests.single()
        assertEquals("st1", request.studentId)
        assertEquals("k2", request.keyPointId)
        assertEquals(emptyList(), request.history)
    }

    @Test
    fun laterQuestionsCarryTheConversation() = runTest(dispatcher) {
        val viewModel = AskViewModel(target, repository)
        viewModel.onDraftChange("First?")
        viewModel.onSend()
        runCurrent()
        viewModel.onDraftChange("Second?")
        viewModel.onSend()
        runCurrent()

        assertEquals(2, repository.tutorRequests.last().history.size)
        assertEquals(4, viewModel.state.value.messages.size)
    }

    @Test
    fun aFailedQuestionGoesBackIntoTheField() = runTest(dispatcher) {
        repository.tutorResult = Result.failure(VivaApiException("The AI could not answer.", statusCode = 502))
        val viewModel = AskViewModel(target, repository)
        viewModel.onDraftChange("Why?")
        viewModel.onSend()
        runCurrent()

        val state = viewModel.state.value
        assertEquals("Why?", state.draft)
        assertEquals(emptyList(), state.messages)
        assertEquals("The AI could not answer.", state.error)
        assertFalse(state.limitReached)
    }

    @Test
    fun theDailyLimitStopsSending() = runTest(dispatcher) {
        repository.tutorResult = Result.failure(VivaApiException("Come back tomorrow.", statusCode = 429))
        val viewModel = AskViewModel(target, repository)
        viewModel.onDraftChange("Why?")
        viewModel.onSend()
        runCurrent()

        assertTrue(viewModel.state.value.limitReached)
        assertFalse(viewModel.state.value.canSend)
    }

    @Test
    fun blankAndOverlongQuestionsAreNotSent() = runTest(dispatcher) {
        val viewModel = AskViewModel(target, repository)
        viewModel.onDraftChange("   ")
        assertFalse(viewModel.state.value.canSend)
        viewModel.onDraftChange("a".repeat(2_000))
        viewModel.onSend()
        runCurrent()

        assertNotNull(viewModel.state.value.error)
        assertTrue(repository.tutorRequests.isEmpty())
    }
}
