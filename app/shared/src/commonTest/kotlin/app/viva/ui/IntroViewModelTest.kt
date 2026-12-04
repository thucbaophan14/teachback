package app.viva.ui

import app.viva.api.VivaApiException
import app.viva.model.OutlineSection
import app.viva.ui.intro.IntroViewModel
import app.viva.ui.record.OutlineSource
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
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class IntroViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val outline = listOf(
        OutlineSection("s1", "What resistance is", listOf("Say what it measures")),
        OutlineSection("s2", "What changes it", listOf("Length", "Thickness")),
    )

    @BeforeTest
    fun setUp() = Dispatchers.setMain(dispatcher)

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    private fun source(load: () -> List<OutlineSection>) = object : OutlineSource {
        override suspend fun outline() = load()

        override suspend fun transcribe(wav: ByteArray, startMs: Long) = ""
    }

    @Test
    fun outlineIsShownBeforeTheTimerStarts() = runTest(dispatcher) {
        val viewModel = IntroViewModel({ true }, source { outline })
        assertTrue(viewModel.state.value.isLoadingOutline)

        runCurrent()
        assertEquals(outline, viewModel.state.value.sections)
        assertFalse(viewModel.state.value.isLoadingOutline)
        assertFalse(viewModel.state.value.ready)
    }

    @Test
    fun failedOutlineShowsAMessageAndStartStillWorks() = runTest(dispatcher) {
        val viewModel = IntroViewModel({ true }, source { throw VivaApiException("Cannot reach the server.") })
        runCurrent()
        assertNotNull(viewModel.state.value.outlineError)
        assertTrue(viewModel.state.value.sections.isEmpty())

        viewModel.onStart()
        runCurrent()
        assertTrue(viewModel.state.value.ready)
    }

    @Test
    fun withoutAnOutlineSourceNothingLoads() = runTest(dispatcher) {
        val viewModel = IntroViewModel({ true })
        runCurrent()
        assertFalse(viewModel.state.value.isLoadingOutline)
        assertNull(viewModel.state.value.outlineError)
    }

    @Test
    fun deniedMicrophoneDoesNotStart() = runTest(dispatcher) {
        val viewModel = IntroViewModel({ false })
        viewModel.onStart()
        runCurrent()
        assertTrue(viewModel.state.value.permissionDenied)
        assertFalse(viewModel.state.value.ready)
    }
}
