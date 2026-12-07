package app.viva.ui

import app.viva.data.StudentSession
import app.viva.data.TeacherSession
import app.viva.model.Classroom
import app.viva.model.Student
import app.viva.ui.welcome.SavedClass
import app.viva.ui.welcome.WelcomeDestination
import app.viva.ui.welcome.WelcomeViewModel
import com.russhwolf.settings.MapSettings
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class WelcomeViewModelTest {
    private val settings = MapSettings()
    private val session = StudentSession(settings)
    private val teacherSession = TeacherSession(settings)
    private val student = Student("st1", "c1", "An")
    private val classroom = Classroom("c2", "Logic", "DGNL26")

    private fun savedViewModel(): WelcomeViewModel {
        session.saveStudent(student, "PHYS26")
        session.leaveClass()
        teacherSession.open(classroom, "key")
        teacherSession.close()
        return WelcomeViewModel(session, teacherSession)
    }

    @Test
    fun listsTeacherClassesThenJoinedClasses() {
        val classes = savedViewModel().state.value.classes
        assertEquals(listOf("Logic", "PHYS26"), classes.map { it.title })
        assertEquals(listOf("Teacher", "An"), classes.map { it.subtitle })
    }

    @Test
    fun openingAJoinedClassGoesToItsTopics() {
        val viewModel = savedViewModel()
        viewModel.onOpen(viewModel.state.value.classes.filterIsInstance<SavedClass.AsStudent>().single())
        assertEquals(WelcomeDestination.STUDENT_TOPICS, viewModel.state.value.destination)
        assertEquals(student, session.student)
        assertNull(teacherSession.classroom)
    }

    @Test
    fun openingATeacherClassRestoresItsKey() {
        val viewModel = savedViewModel()
        viewModel.onOpen(viewModel.state.value.classes.filterIsInstance<SavedClass.AsTeacher>().single())
        assertEquals(WelcomeDestination.TEACHER_TOPICS, viewModel.state.value.destination)
        assertEquals("key", teacherSession.token)
        assertNull(session.student)
    }

    @Test
    fun removingAClassTakesItOffTheList() {
        val viewModel = savedViewModel()
        viewModel.state.value.classes.forEach(viewModel::onRemove)
        assertTrue(viewModel.state.value.classes.isEmpty())
        assertTrue(session.joinedClasses.isEmpty())
        assertTrue(teacherSession.openedClasses.isEmpty())
    }

    @Test
    fun theDemoGoesToTheStudentTopics() {
        val viewModel = WelcomeViewModel(session, teacherSession)
        viewModel.onTryDemo()
        assertEquals(WelcomeDestination.STUDENT_TOPICS, viewModel.state.value.destination)
        assertTrue(session.isDemo)
    }
}
