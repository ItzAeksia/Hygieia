package io.github.itzaeksia.hygieia.medicine

import io.github.itzaeksia.hygieia.engine.Alarm
import io.github.itzaeksia.hygieia.engine.Engine
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/** From one minute after midnight to another, which can be past midnight. */
data class Quiet(val from: Int, val to: Int) {
    fun has(minute: Int) = if (from <= to) minute in from until to else minute >= from || minute < to
}

/** One dose on one day. [day] is the day it counts for. [at] is null until the dose it follows is taken. */
data class Slot(val course: Course, val time: DoseTime, val day: LocalDate, val at: LocalDateTime?) {
    val key get() = time.id to day
    val medicine get() = course.medicine
}

/** A dose that can't be timed, because the one it follows was skipped or never confirmed. */
data class Stuck(val slot: Slot, val on: Medicine)

/** Works out when doses are due. It only ever repeats what was typed in, and never suggests a dose or a time. */
class Planner(private val courses: List<Course>, private val parts: List<Part>, private val quiet: Quiet?, private val zone: ZoneId) {
    private val partMinutes = parts.associate { it.id to it.minute }
    private val byTime: Map<Long, Pair<Course, DoseTime>> = courses.flatMap { course -> course.times.map { it.id to (course to it) } }.toMap()

    fun minute(time: DoseTime): Int = time.partId?.let(partMinutes::get) ?: time.minute

    /** Which step a day falls in, or null once they've all run out. */
    private fun step(course: Course, day: LocalDate): Int? {
        if (course.steps.isEmpty()) return 0
        var left = ChronoUnit.DAYS.between(course.medicine.start, day)
        for (step in course.steps.sortedBy { it.place }) {
            if (step.days == 0 || left < step.days) return step.place
            left -= step.days
        }
        return null
    }

    private fun runsOn(course: Course, day: LocalDate): Boolean {
        val medicine = course.medicine
        if (medicine.status != Status.ACTIVE || day < medicine.start || medicine.end?.let { day > it } == true) return false
        val since = ChronoUnit.DAYS.between(medicine.start, day)
        return when (medicine.kind) {
            Kind.DAILY, Kind.AFTER -> true
            Kind.DAYS -> medicine.days shr (day.dayOfWeek.value - 1) and 1 == 1
            Kind.EVERY -> since % medicine.every.coerceAtLeast(1) == 0L
            Kind.CYCLE -> since % (medicine.daysOn + medicine.daysOff).coerceAtLeast(1) < medicine.daysOn
            Kind.NEEDED -> false
        }
    }

    private fun shift(at: LocalDateTime, medicine: Medicine): LocalDateTime {
        val minute = at.hour * 60 + at.minute
        if (!medicine.movable || quiet == null || !quiet.has(minute)) return at
        val end = at.toLocalDate().atTime(quiet.to / 60, quiet.to % 60)
        return if (end > at) end else end.plusDays(1)
    }

    /** Every dose on [day], in order. Those that follow a dose nobody has taken yet come last, without a time. */
    fun on(day: LocalDate, records: Map<Pair<Long, LocalDate>, Record>): List<Slot> = courses.filter { runsOn(it, day) }.flatMap { course ->
        val step = step(course, day)
        course.times.filter { it.step == step }.mapNotNull { time ->
            if (time.after == null) {
                val minute = minute(time)
                return@mapNotNull Slot(course, time, day, shift(day.atTime(minute / 60, minute % 60), course.medicine))
            }
            val (first, firstTime) = byTime[time.after] ?: return@mapNotNull null
            if (!runsOn(first, day) || step(first, day) != firstTime.step) return@mapNotNull null
            val taken = records[time.after to day]?.takeIf { it.said == Said.TAKEN }?.taken
            Slot(course, time, day, taken?.let { shift(LocalDateTime.ofInstant(Instant.ofEpochMilli(it + time.gap * 60_000L), zone), course.medicine) })
        }
    }.sortedWith(compareBy(nullsLast()) { it.at })

    fun moment(at: LocalDateTime): Long = Engine.moment(at.toLocalDate(), at.toLocalTime(), zone)

    /** What to hand the alarm engine: every dose for a month, and at least the next one of each however far away. */
    fun alarms(records: Map<Pair<Long, LocalDate>, Record>, now: Long): List<Alarm> {
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        val alarms = mutableListOf<Alarm>()
        val waiting = courses.filter { it.medicine.status == Status.ACTIVE && it.medicine.kind != Kind.NEEDED && it.medicine.kind != Kind.AFTER }.map { it.id }.toMutableSet()
        // Yesterday counts too: a dose can follow one that was taken just before midnight.
        for (ahead in -1L..FURTHEST) {
            if (ahead > MONTH && waiting.isEmpty()) break
            val day = today.plusDays(ahead)
            for (slot in on(day, records)) {
                val at = slot.at ?: continue
                if (ahead > MONTH && slot.course.id !in waiting) continue
                if (records[slot.key]?.let { it.said != Said.WAITING } == true) continue
                val moment = moment(at)
                // One that follows another can already be due, if the first was only now marked as taken.
                val late = slot.time.after != null && moment > now - DAY
                if (moment <= now && !late) continue
                waiting -= slot.course.id
                alarms += Alarm(
                    slot.time.id, at.toLocalTime().withNano(0), slot.medicine.loudness, at.toLocalDate(),
                    dose = true, day = day, sound = slot.medicine.sound,
                )
            }
        }
        return alarms
    }

    /**
     * Doses left hanging, from today and yesterday. [open] are doses still being asked about, whose first
     * answer might yet come.
     */
    fun stuck(records: Map<Pair<Long, LocalDate>, Record>, open: Set<Pair<Long, LocalDate>>, now: Long): List<Stuck> {
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        return listOf(today.minusDays(1), today).flatMap { on(it, records) }.filter { it.at == null }.mapNotNull { slot ->
            val first = slot.time.after!! to slot.day
            val said = records[first]?.said
            val hanging = said == Said.SKIPPED || said == Said.UNCONFIRMED && first !in open
            if (hanging && slot.key !in records) Stuck(slot, byTime.getValue(slot.time.after).first.medicine) else null
        }
    }

    private companion object {
        const val MONTH = 30L
        const val FURTHEST = 400L
        const val DAY = 24 * 60 * 60_000L
    }
}

/**
 * Leaves out anything written down in the future, which only happens if the phone's clock was wrong and
 * has been put right. Otherwise those days would look finished and their alarms would never ring.
 */
fun List<Record>.sensible(now: Long): Map<Pair<Long, LocalDate>, Record> =
    filter { it.timeId != null && it.noted <= now + 60 * 60_000 }.associateBy { it.timeId!! to it.day }

fun minuteWords(minute: Int): String = "%02d:%02d".format(minute / 60, minute % 60)

fun minuteOf(time: LocalTime): Int = time.hour * 60 + time.minute
