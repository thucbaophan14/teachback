package app.viva.ui

import app.viva.api.VivaApiException
import app.viva.data.StudentSession
import app.viva.model.AttemptStatus
import app.viva.student.StepState
import app.viva.ui.join.JoinViewModel
import app.viva.ui.processing.ProcessingViewModel
import com.russhwolf.settings.MapSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class ViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val repository = FakeRepository()
    private val session = StudentSession(MapSettings())

    @BeforeTest
    fun setUp() = Dispatchers.setMain(dispatcher)

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun joinSavesTheStudent() = runTest(dispatcher) {
        val viewModel = JoinViewModel(repository, session)
        viewModel.onJoinCodeChange("phys26")
        viewModel.onDisplayNameChange("An")
        viewModel.onJoin()
        runCurrent()

        assertTrue(viewModel.state.value.joined)
        assertEquals("st1", session.student?.id)
    }

    @Test
    fun joinShowsTheServerMessage() = runTest(dispatcher) {
        repository.joinResult = Result.failure(VivaApiException("No class has the code ABC."))
        val viewModel = JoinViewModel(repository, session)
        viewModel.onJoinCodeChange("abc")
        viewModel.onDisplayNameChange("An")
        viewModel.onJoin()
        runCurrent()

        assertFalse(viewModel.state.value.joined)
        assertEquals("No class has the code ABC.", viewModel.state.value.error)
        assertNull(session.student)
    }

    @Test
    fun joinNeedsCodeAndName() {
        val viewModel = JoinViewModel(repository, session)
        viewModel.onJoinCodeChange("PHYS26")
        assertFalse(viewModel.state.value.canJoin)
    }

    @Test
    fun processingPollsUntilDone() = runTest(dispatcher) {
        repository.attemptStatuses += listOf(
            attempt("a1", AttemptStatus.TRANSCRIBING),
            attempt("a1", AttemptStatus.GRADING),
            attempt("a1", AttemptStatus.DONE),
        )
        val viewModel = ProcessingViewModel("a1", repository)
        runCurrent()
        assertEquals(StepState.ACTIVE, viewModel.state.value.steps[1].second)

        advanceTimeBy(2_001)
        assertEquals(StepState.ACTIVE, viewModel.state.value.steps[2].second)

        advanceTimeBy(2_001)
        assertTrue(viewModel.state.value.done)
        assertTrue(repository.attemptStatuses.isEmpty())
    }

    @Test
    fun processingShowsTheServerFailure() = runTest(dispatcher) {
        repository.attemptStatuses += attempt("a1", AttemptStatus.FAILED, errorMessage = "The server restarted.")
        val viewModel = ProcessingViewModel("a1", repository)
        runCurrent()

        assertEquals("The server restarted.", viewModel.state.value.failure)
        assertFalse(viewModel.state.value.done)
    }
}
