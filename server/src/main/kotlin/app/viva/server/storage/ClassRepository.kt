package app.viva.server.storage

import app.viva.model.Classroom
import app.viva.model.Student
import java.sql.ResultSet

class ClassRepository(private val db: Database) {
    fun insert(classroom: Classroom, teacherToken: String) = db.update(
        "INSERT INTO classes (id, name, join_code, teacher_token) VALUES (?, ?, ?, ?)",
        classroom.id,
        classroom.name,
        classroom.joinCode,
        teacherToken,
    )

    fun byId(id: String): Classroom? = db.querySingle("SELECT * FROM classes WHERE id = ?", id) { it.toClassroom() }

    fun byJoinCode(joinCode: String): Classroom? =
        db.querySingle("SELECT * FROM classes WHERE join_code = ?", joinCode) { it.toClassroom() }

    fun teacherToken(classId: String): String? =
        db.querySingle("SELECT teacher_token FROM classes WHERE id = ?", classId) { it.getString("teacher_token") }

    /** The class a teacher token belongs to, or `null` for an unknown token. */
    fun classIdForToken(token: String): String? =
        db.querySingle("SELECT id FROM classes WHERE teacher_token = ?", token) { it.getString("id") }

    fun studentsInClass(classId: String): List<Student> =
        db.query("SELECT * FROM students WHERE class_id = ?", classId) { it.toStudent() }

    fun insertStudent(student: Student) = db.update(
        "INSERT INTO students (id, class_id, display_name) VALUES (?, ?, ?)",
        student.id,
        student.classId,
        student.displayName,
    )

    fun studentById(id: String): Student? = db.querySingle("SELECT * FROM students WHERE id = ?", id) { it.toStudent() }

    private fun ResultSet.toStudent() =
        Student(id = getString("id"), classId = getString("class_id"), displayName = getString("display_name"))

    private fun ResultSet.toClassroom() =
        Classroom(id = getString("id"), name = getString("name"), joinCode = getString("join_code"))
}
