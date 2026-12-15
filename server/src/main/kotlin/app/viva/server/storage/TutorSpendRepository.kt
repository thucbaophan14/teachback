package app.viva.server.storage

import app.viva.tutor.DailySpend
import app.viva.tutor.Reservation
import app.viva.tutor.TutorAllowance

/** Each student's tutor spending today, kept in the database so a restart does not reset the limit. */
class TutorSpendRepository(private val db: Database) {
    fun byStudent(studentId: String): DailySpend? = db.querySingle(
        "SELECT day, spent_micro_usd FROM tutor_spend WHERE student_id = ?",
        studentId,
    ) { DailySpend(day = it.getString("day"), spentMicroUsd = it.getLong("spent_micro_usd")) }

    /** Sets aside [worstCaseMicroUsd] for a call; `null` when it does not fit in today's limit. */
    fun reserve(studentId: String, day: String, worstCaseMicroUsd: Long, allowance: TutorAllowance): Reservation? =
        db.transaction {
            allowance.reserve(byStudent(studentId), day, worstCaseMicroUsd)?.let { (record, reservation) ->
                save(studentId, record)
                reservation
            }
        }

    /** Replaces [reservation] with what the call really cost. */
    fun settle(studentId: String, reservation: Reservation, actualMicroUsd: Long, allowance: TutorAllowance) =
        db.transaction {
            byStudent(studentId)?.let { save(studentId, allowance.settle(it, reservation, actualMicroUsd)) }
        }

    private fun save(studentId: String, record: DailySpend) = db.update(
        "INSERT INTO tutor_spend (student_id, day, spent_micro_usd) VALUES (?, ?, ?) " +
            "ON CONFLICT(student_id) DO UPDATE SET day = excluded.day, spent_micro_usd = excluded.spent_micro_usd",
        studentId,
        record.day,
        record.spentMicroUsd,
    )
}
