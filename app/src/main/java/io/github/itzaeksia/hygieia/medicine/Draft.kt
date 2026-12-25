package io.github.itzaeksia.hygieia.medicine

import io.github.itzaeksia.hygieia.engine.Loudness
import java.time.LocalDate
import kotlin.random.Random

fun newId(): Long = Random.nextLong(1, Long.MAX_VALUE)

data class TimeDraft(val id: Long = newId(), val minute: Int = 8 * 60, val partId: Long? = null, val amount: String = "1", val since: Long = 0)

data class StepDraft(val days: String = "", val times: List<TimeDraft> = listOf(TimeDraft()))

/** A medicine as it's being typed, with whatever is still wrong with it. */
data class Draft(
    val id: Long = 0,
    val name: String = "",
    val strength: String = "",
    val form: Form = Form.TABLET,
    val unit: Measure = Measure.TABLET,
    val shape: PillShape = PillShape.ROUND,
    val colour: PillColour = PillColour.WHITE,
    val second: PillColour? = null,
    val notes: String = "",
    val loudness: Loudness = Loudness.LOUD,
    val sound: Int = 0,
    val movable: Boolean = false,
    val kind: Kind = Kind.DAILY,
    val days: Int = 127,
    val every: String = "2",
    val daysOn: String = "21",
    val daysOff: String = "7",
    val start: LocalDate,
    val end: LocalDate? = null,
    val usual: String = "1",
    /** Whether the dose changes over time. If not, only the first step counts. */
    val changing: Boolean = false,
    val steps: List<StepDraft> = listOf(StepDraft()),
    val after: Long? = null,
    val gap: String = "30",
    val followId: Long = newId(),
    val followAmount: String = "1",
    val followSince: Long = 0,
    val status: Status = Status.ACTIVE,
) {
    private val used get() = if (changing) steps else steps.take(1)

    private fun count(text: String, most: Int = 365): Int? = text.trim().toIntOrNull()?.takeIf { it in 1..most }

    val nameError get() = if (name.isBlank()) "Type its name" else null
    val everyError get() = if (kind == Kind.EVERY && count(every) == null) "Type how many days" else null
    val cycleError get() = if (kind == Kind.CYCLE && (count(daysOn) == null || count(daysOff) == null)) "Type both numbers of days" else null
    val gapError get() = if (kind == Kind.AFTER && count(gap, 12 * 60) == null) "Type the minutes, up to 720" else null
    fun stepError(place: Int): String? = if (changing && place < steps.lastIndex && count(steps[place].days) == null) "Type how many days" else if (changing && steps[place].days.isNotBlank() && count(steps[place].days) == null) "Type a number of days" else null
    fun amountError(text: String): String? = if (Amount.read(text) == null) "Such as 1, 0.5 or 1/2" else null

    /** The first thing in the way of saving. [parts] are needed to spot two doses at one time. */
    fun firstError(parts: List<Part>): String? {
        nameError?.let { return it }
        when (kind) {
            Kind.NEEDED -> return amountError(usual)?.let { "Check the amount" }
            Kind.AFTER -> return if (after == null) "Choose the dose it comes after" else gapError ?: amountError(followAmount)?.let { "Check the amount" }
            Kind.DAYS -> if (days and 127 == 0) return "Choose at least one day"
            else -> (everyError ?: cycleError)?.let { return it }
        }
        for ((place, step) in used.withIndex()) {
            if (stepError(place) != null) return "Check the number of days"
            if (step.times.isEmpty()) return "Add a time"
            if (step.times.any { amountError(it.amount) != null }) return "Check the amounts"
            val minutes = step.times.map { time -> time.partId?.let { id -> parts.firstOrNull { it.id == id }?.minute } ?: time.minute }
            if (minutes.distinct().size < minutes.size) return "Two doses are at the same time"
        }
        if (end != null && end < start) return "The last day is before the first"
        return null
    }

    /** Only when [firstError] is null. Times that are new count from [now], so none of them look missed. */
    fun toCourse(profile: Long, now: Long): Course {
        val id = if (id == 0L) newId() else id
        val times = when (kind) {
            Kind.NEEDED -> emptyList()
            Kind.AFTER -> listOf(DoseTime(followId, id, after = after, gap = gap.trim().toInt(), amount = Amount.read(followAmount)!!, since = followSince.takeIf { it > 0 } ?: now))
            else -> used.flatMapIndexed { place, step ->
                step.times.map { DoseTime(it.id, id, place, it.minute, it.partId, amount = Amount.read(it.amount)!!, since = it.since.takeIf { since -> since > 0 } ?: now) }
            }
        }
        val steps = if (changing && kind != Kind.NEEDED && kind != Kind.AFTER) used.mapIndexed { place, step -> Step(id, place, count(step.days) ?: 0) } else emptyList()
        val medicine = Medicine(
            id, profile, name.trim(), strength.trim(), form, unit, shape, colour, second, notes.trim(), loudness, sound, movable, kind, days,
            count(every) ?: 2, count(daysOn) ?: 21, count(daysOff) ?: 7, start, end, Amount.read(usual) ?: Amount.ONE, status,
        )
        return Course(medicine, times, steps)
    }

    companion object {
        fun of(course: Course): Draft {
            val m = course.medicine
            val follow = course.times.firstOrNull { it.after != null }
            val timed = course.times.filter { it.after == null }
            val places = course.steps.sortedBy { it.place }.ifEmpty { listOf(Step(m.id, 0, 0)) }
            val steps = places.map { step ->
                StepDraft(
                    if (step.days == 0) "" else "${step.days}",
                    timed.filter { it.step == step.place }.map { TimeDraft(it.id, it.minute, it.partId, Amount.plain(it.amount), it.since) }.ifEmpty { listOf(TimeDraft()) },
                )
            }
            return Draft(
                m.id, m.name, m.strength, m.form, m.unit, m.shape, m.colour, m.second, m.notes, m.loudness, m.sound, m.movable, m.kind, m.days,
                "${m.every}", "${m.daysOn}", "${m.daysOff}", m.start, m.end, Amount.plain(m.usual), course.steps.isNotEmpty(), steps,
                follow?.after, "${follow?.gap ?: 30}", follow?.id ?: newId(), follow?.let { Amount.plain(it.amount) } ?: "1", follow?.since ?: 0, m.status,
            )
        }
    }
}

/**
 * The medicine timed from one of [old]'s doses that [new] no longer has, or null if none is. Without this
 * check, that medicine would quietly stop being due. [new] is null when it's being deleted.
 */
fun leftBehind(old: Course, new: Course?, all: List<Course>): Medicine? {
    val stays = new != null && new.medicine.status == Status.ACTIVE && new.medicine.kind != Kind.NEEDED && new.medicine.kind != Kind.AFTER && new.steps.isEmpty()
    val kept = if (stays) new!!.times.map { it.id }.toSet() else emptySet()
    val gone = old.times.map { it.id }.toSet() - kept
    return all.firstOrNull { it.id != old.id && it.medicine.status == Status.ACTIVE && it.times.any { time -> time.after in gone } }?.medicine
}
