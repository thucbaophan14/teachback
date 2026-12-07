package app.viva.data

import app.viva.model.Classroom
import com.russhwolf.settings.MapSettings
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TeacherSessionTest {
    private val session = TeacherSession(MapSettings())
    private val physics = Classroom("c1", "Physics 9A", "PHYS26")
    private val logic = Classroom("c2", "Logic", "DGNL26")

    @Test
    fun openedClassesAreRememberedAfterClosing() {
        session.open(physics, "k1")
        session.open(logic, "k2")
        session.close()

        assertNull(session.classroom)
        assertNull(session.token)
        assertEquals(listOf(OpenedClass(logic, "k2"), OpenedClass(physics, "k1")), session.openedClasses)
    }

    @Test
    fun reopeningRestoresTheKey() {
        session.open(physics, "k1")
        session.close()
        session.open(session.openedClasses.single())
        assertEquals(physics, session.classroom)
        assertEquals("k1", session.token)
    }

    @Test
    fun forgettingTheOpenClassClosesIt() {
        session.open(physics, "k1")
        session.forget(OpenedClass(physics, "k1"))
        assertNull(session.classroom)
        assertTrue(session.openedClasses.isEmpty())
    }

    @Test
    fun resetForgetsEveryClass() {
        session.open(physics, "k1")
        session.reset()
        assertNull(session.token)
        assertTrue(session.openedClasses.isEmpty())
    }
}
