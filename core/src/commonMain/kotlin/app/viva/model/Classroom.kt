package app.viva.model

import kotlinx.serialization.Serializable

@Serializable
data class Classroom(val id: String, val name: String, val joinCode: String)

@Serializable
data class Student(val id: String, val classId: String, val displayName: String)
