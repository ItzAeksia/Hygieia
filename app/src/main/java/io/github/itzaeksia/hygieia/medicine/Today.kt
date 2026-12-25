package io.github.itzaeksia.hygieia.medicine

import io.github.itzaeksia.hygieia.engine.Answer
import io.github.itzaeksia.hygieia.engine.State
import java.time.LocalDate

/** How a dose looks to the person: the answer to "did I take it?" */
enum class Standing {
    /** Asking now, or about to ask again. */
    DUE,
    TAKEN,
    SKIPPED,
    UNCONFIRMED,
    /** Still to come. */
    COMING,
    /** Timed from another dose that hasn't been taken yet. */
    FOLLOWS,
    /** Timed from another dose that was skipped or never confirmed. */
    STUCK,
}

data class Line(
    val medicine: Medicine,
    val day: LocalDate,
    val amount: Long,
    val standing: Standing,
    /** Null for a dose that wasn't on the schedule. */
    val time: DoseTime? = null,
    val due: Long? = null,
    val taken: Long? = null,
    val record: Record? = null,
) {
    val key get() = "${time?.id ?: "extra"} $day ${record?.id.takeIf { time == null }}"
}

/** Everything about one day, in order: what the schedule says, what the alarms know and what was written down. */
fun lines(day: LocalDate, courses: List<Course>, planner: Planner, records: List<Record>, state: State, now: Long): List<Line> {
    val sensible = records.sensible(now)
    // Answers show straight away, before they've reached the database.
    val told = state.facts.filter { it.answer != null }.associateBy { it.time to it.day }
    val asking = state.dues.filter { it.dose }.associateBy { it.alarm to it.day }
    val planned = planner.on(day, sensible).mapNotNull { slot ->
        val record = sensible[slot.key]
        val due = asking[slot.key]
        val moment = due?.at ?: record?.due ?: slot.at?.let(planner::moment)
        val fact = told[slot.key]
        val standing = when {
            fact != null -> if (fact.answer == Answer.TAKEN) Standing.TAKEN else Standing.SKIPPED
            record?.said == Said.TAKEN -> Standing.TAKEN
            record?.said == Said.SKIPPED -> Standing.SKIPPED
            due != null && (due.until != null || due.next != null) -> Standing.DUE
            due != null || record?.said == Said.UNCONFIRMED -> Standing.UNCONFIRMED
            moment == null -> if (record?.said == Said.WAITING) Standing.STUCK else Standing.FOLLOWS
            moment > now -> Standing.COMING
            // Its time had already gone when it was added, so nobody missed it.
            slot.time.since > moment -> return@mapNotNull null
            else -> Standing.UNCONFIRMED
        }
        Line(slot.medicine, day, record?.amount ?: slot.time.amount, standing, slot.time, moment, if (standing == Standing.TAKEN) fact?.at ?: record?.taken else null, record)
    }
    // Extra doses, and any from a schedule that has since changed.
    val shown = planned.mapNotNull { it.record?.id }.toSet()
    val byId = courses.associateBy { it.id }
    val others = records.filter { it.day == day && it.id !in shown && it.said != Said.WAITING && planned.none { line -> line.time != null && line.time.id == it.timeId } }.mapNotNull { record ->
        val course = byId[record.medicineId] ?: return@mapNotNull null
        val standing = when (record.said) {
            Said.TAKEN -> Standing.TAKEN
            Said.SKIPPED -> Standing.SKIPPED
            else -> Standing.UNCONFIRMED
        }
        Line(course.medicine, day, record.amount, standing, course.times.firstOrNull { it.id == record.timeId }, record.due, record.taken, record)
    }
    return (planned + others).sortedWith(compareBy(nullsLast()) { it.due ?: it.taken })
}

/** Turns a clock time into the moment it was taken: the one nearest to when it was due that isn't in the future. */
fun takenMoment(minute: Int, day: LocalDate, due: Long?, now: Long, planner: Planner): Long? =
    listOf(day.minusDays(1), day, day.plusDays(1)).map { planner.moment(it.atTime(minute / 60, minute % 60)) }.filter { it <= now }.minByOrNull {
        kotlin.math.abs(it - (due ?: planner.moment(day.atTime(12, 0))))
    }
