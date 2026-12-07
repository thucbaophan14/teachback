package app.viva.ui

import app.viva.api.VivaApiException
import app.viva.api.VivaRepository
import app.viva.data.RecordingFiles
import app.viva.data.StudentSession
import app.viva.data.TeacherSession
import app.viva.model.AttemptStatus
import app.viva.model.Classroom
import app.viva.model.HealthResponse
import app.viva.model.Language
import app.viva.model.Review
import app.viva.model.Student
import app.viva.model.TopicForStudent
import app.viva.model.TopicMode
import app.viva.student.DEFAULT_SERVER_URL
import app.viva.ui.history.HistoryViewModel
import app.viva.ui.settings.SettingsViewModel
import com.russhwolf.settings.MapSettings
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
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class HistorySettingsViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val repository = FakeRepository()
    private val settings = MapSettings()
    private val session = StudentSession(settings).apply { saveStudent(Student("st1", "c1", "An"), "PHYS26") }
    private val teacherSession = TeacherSession(settings)
    private val files = RecordingFiles(TempAppDirs())

    @BeforeTest
    fun setUp() = Dispatchers.setMain(dispatcher)

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun historyGroupsTheStudentsAttempts() = runTest(dispatcher) {
        repository.topics =
            listOf(TopicForStudent("t1", "Resistance", Language.EN, 240, 180, TopicMode.STUDENT_CHOOSES))
        repository.attempts = listOf(
            attempt("a1", AttemptStatus.DONE).copy(review = Review(emptyList(), emptyList(), "", scorePercent = 40)),
            attempt("a2", AttemptStatus.FAILED).copy(createdAt = 5),
        )
        val viewModel = HistoryViewModel(repository, session)
        runCurrent()

        val topic = viewModel.state.value.topics.single()
        assertEquals("Resistance", topic.title)
        assertEquals(listOf("a2", "a1"), topic.entries.map { it.attemptId })
        assertEquals(40, topic.entries.last().scorePercent)
        assertFalse(viewModel.state.value.isLoading)
    }

    @Test
    fun settingsSavesTheAddressAndReportsTheServerMode() = runTest(dispatcher) {
        val viewModel = SettingsViewModel(repository, session, teacherSession, files)
        viewModel.onServerUrlChange("192.168.1.5:8080")
        viewModel.onSaveAndCheck()
        runCurrent()

        assertEquals("http://192.168.1.5:8080", session.serverUrl)
        assertEquals("Connected. The server runs in mock mode.", viewModel.state.value.status)
        assertFalse(viewModel.state.value.statusIsError)
        assertFalse(viewModel.state.value.isChecking)
    }

    @Test
    fun settingsShowsWhyTheServerCannotBeReached() = runTest(dispatcher) {
        val unreachable = object : VivaRepository by repository {
            override suspend fun health(): HealthResponse = throw VivaApiException("Cannot reach the server.")
        }
        val viewModel = SettingsViewModel(unreachable, session, teacherSession, files)
        viewModel.onSaveAndCheck()
        runCurrent()

        assertEquals("Cannot reach the server.", viewModel.state.value.status)
        assertTrue(viewModel.state.value.statusIsError)
    }

    @Test
    fun resetForgetsStudentTeacherServerAndRecordings() = runTest(dispatcher) {
        session.serverUrl = "http://server:8080"
        teacherSession.open(Classroom("c1", "Physics", "PHYS26"), "token")
        val recording = files.attemptAudioPath("a1")
        files.write(recording, byteArrayOf(1))

        val viewModel = SettingsViewModel(repository, session, teacherSession, files)
        viewModel.onReset()

        assertTrue(viewModel.state.value.resetDone)
        assertNull(session.student)
        assertNull(teacherSession.classroom)
        assertEquals(DEFAULT_SERVER_URL, session.serverUrl)
        assertFalse(files.exists(recording))
    }
}
