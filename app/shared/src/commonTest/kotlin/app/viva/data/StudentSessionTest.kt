package app.viva.data

import app.viva.demo.DemoStudent
import app.viva.model.Student
import app.viva.student.DEFAULT_SERVER_URL
import app.viva.student.SelfEstimate
import com.russhwolf.settings.MapSettings
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class StudentSessionTest {
    private val session = StudentSession(MapSettings())

    @Test
    fun startsWithTheDefaultServerAndNoStudent() {
        assertEquals(DEFAULT_SERVER_URL, session.serverUrl)
        assertNull(session.student)
    }

    @Test
    fun serverUrlIsNormalized() {
        session.serverUrl = "192.168.1.20:8080/"
        assertEquals("http://192.168.1.20:8080", session.serverUrl)
    }

    @Test
    fun savedStudentIsRestored() {
        val student = Student(id = "st1", classId = "c1", displayName = "An")
        session.saveStudent(student, "PHYS26")
        assertEquals(student, session.student)
    }

    @Test
    fun leavingForgetsTheStudentButKeepsTheServer() {
        session.serverUrl = "http://server:8080"
        session.saveStudent(Student("st1", "c1", "An"), "PHYS26")
        session.leaveClass()
        assertNull(session.student)
        assertEquals("http://server:8080", session.serverUrl)
    }

    @Test
    fun demoUsesTheDemoStudentUntilLeaving() {
        assertFalse(session.isDemo)
        session.startDemo()
        assertTrue(session.isDemo)
        assertEquals(DemoStudent, session.student)

        session.leaveClass()
        assertFalse(session.isDemo)
        assertNull(session.student)
    }

    @Test
    fun resetForgetsTheServerToo() {
        session.serverUrl = "http://server:8080"
        session.startDemo()
        session.reset()
        assertNull(session.student)
        assertFalse(session.isDemo)
        assertEquals(DEFAULT_SERVER_URL, session.serverUrl)
    }

    @Test
    fun joinedClassesAreRememberedAfterLeaving() {
        val physics = Student("st1", "c1", "An")
        val logic = Student("st2", "c2", "An")
        session.saveStudent(physics, "PHYS26")
        session.saveStudent(logic, "DGNL26")
        session.leaveClass()

        assertEquals(listOf(JoinedClass(logic, "DGNL26"), JoinedClass(physics, "PHYS26")), session.joinedClasses)
        session.open(session.joinedClasses.last())
        assertEquals(physics, session.student)
    }

    @Test
    fun joiningTheSameClassAgainReplacesIt() {
        session.saveStudent(Student("st1", "c1", "An"), "PHYS26")
        session.saveStudent(Student("st3", "c1", "Binh"), "PHYS26")
        assertEquals(listOf(JoinedClass(Student("st3", "c1", "Binh"), "PHYS26")), session.joinedClasses)
    }

    @Test
    fun forgettingTheOpenClassClosesIt() {
        val student = Student("st1", "c1", "An")
        session.saveStudent(student, "PHYS26")
        session.forget(JoinedClass(student, "PHYS26"))
        assertNull(session.student)
        assertTrue(session.joinedClasses.isEmpty())
    }

    @Test
    fun theDemoIsNotAJoinedClass() {
        session.startDemo()
        assertTrue(session.joinedClasses.isEmpty())
    }

    @Test
    fun resetForgetsJoinedClassesAndGuesses() {
        session.saveStudent(Student("st1", "c1", "An"), "PHYS26")
        session.saveEstimate("a1", SelfEstimate.SOME)
        session.reset()
        assertTrue(session.joinedClasses.isEmpty())
        assertNull(session.estimate("a1"))
    }

    @Test
    fun eachPlatformHasItsOwnDefaultServer() {
        val android = StudentSession(MapSettings(), defaultServerUrl = "http://10.0.2.2:8080")
        assertEquals("http://10.0.2.2:8080", android.serverUrl)
        android.serverUrl = "  "
        assertEquals("http://10.0.2.2:8080", android.serverUrl)
    }
}
