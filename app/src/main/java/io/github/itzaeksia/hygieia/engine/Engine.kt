package io.github.itzaeksia.hygieia.engine

import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

const val MINUTE = 60_000L
const val RING_FOR = 5 * MINUTE
const val RING_EVERY = 10 * MINUTE

/** The first ring and three more. */
const val MOST_RINGS = 4

/** An alarm found later than this, because the phone was off, is shown as missed and doesn't ring. */
const val TOO_LATE = 30 * MINUTE

/** A clock put back by less than this is only a correction, so nothing rings twice. */
private const val CORRECTION = 60 * MINUTE

/** Years of missed days, from a clock set wrongly, would swamp the log. */
private const val MOST_MISSED = 7L

/** [alert] holds the due moments that should make a noise now. */
data class Outcome(val state: State, val events: List<Event> = emptyList(), val alert: Set<Long> = emptySet())

/**
 * The rules, with no Android in them, so they can be tested to the millisecond.
 *
 * [check] can be called at any time and as often as anyone likes. It looks at what should have happened
 * by [now] and catches up, so a lost or late wake-up never loses an alarm.
 */
object Engine {
    /**
     * When an alarm falls on a day. In spring, a time that the clocks skip becomes the moment they
     * change. In autumn, a time that happens twice means the first.
     */
    fun moment(date: LocalDate, time: LocalTime, zone: ZoneId): Long {
        val local = date.atTime(time)
        val skipped = zone.rules.getTransition(local)?.takeIf { it.isGap }
        return (skipped?.instant ?: local.atZone(zone).withEarlierOffsetAtOverlap().toInstant()).toEpochMilli()
    }

    private fun day(now: Long, zone: ZoneId): LocalDate = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()

    /** Counts today as done if its time has already gone, so a new alarm starts with its next one. */
    fun fresh(alarm: Alarm, now: Long, zone: ZoneId): Alarm {
        val today = day(now, zone)
        val gone = moment(today, alarm.time, zone) <= now
        return alarm.copy(doneThrough = if (gone) today else today.minusDays(1), doneAt = 0)
    }

    fun check(before: State, now: Long, zone: ZoneId): Outcome {
        val events = mutableListOf<Event>()
        val alert = mutableSetOf<Long>()

        fun ring(due: Due, planned: Long, again: Boolean): Due {
            val rings = due.rings + 1
            events += Event(now, if (again) What.RANG_AGAIN else What.RANG, due.at, planned)
            alert += due.at
            val next = if (rings < MOST_RINGS) now + RING_EVERY else null
            // A gentle one makes its sound once, so there's no five minutes to wait for.
            val until = if (due.loudness == Loudness.LOUD) now + RING_FOR else null
            if (until == null && next == null) events += Event(now, What.UNCONFIRMED, due.at)
            return due.copy(rings = rings, until = until, next = next, snoozed = false)
        }

        val dues = before.dues.map { old ->
            // If the clock went back, a wait would otherwise last hours or years.
            var due = old.copy(until = old.until?.coerceAtMost(now + RING_FOR), next = old.next?.coerceAtMost(now + RING_EVERY))
            if (due.until != null && due.until!! <= now) {
                due = due.copy(until = null)
                events += Event(now, if (due.next == null) What.UNCONFIRMED else What.STOPPED, due.at)
            }
            val next = due.next
            when {
                next == null || next > now -> due
                now - next <= TOO_LATE -> ring(due, next, again = true)
                else -> {
                    events += Event(now, What.MISSED, due.at, next)
                    alert += due.at
                    due.copy(until = null, next = null, snoozed = false)
                }
            }
        }.toMutableList()

        val today = day(now, zone)
        val alarms = before.alarms.mapNotNull { old ->
            var alarm = if (old.date == null && old.doneAt > now + CORRECTION) fresh(old, now, zone) else old
            val days = if (alarm.date != null) listOf(alarm.date!!) else {
                val first = maxOf(alarm.doneThrough.plusDays(1), today.minusDays(MOST_MISSED))
                generateSequence(first) { it.plusDays(1) }.takeWhile { it <= today }.toList()
            }
            for (date in days) {
                val at = moment(date, alarm.time, zone)
                if (at > now) break
                alarm = alarm.copy(doneThrough = date, doneAt = at)
                if (alarm.loudness == Loudness.SILENT) {
                    events += Event(now, What.NIGHT, at, at)
                    continue
                }
                dues.filter { it.alarm == alarm.id }.forEach { events += Event(now, What.REPLACED, it.at) }
                dues.removeAll { it.alarm == alarm.id }
                val due = Due(alarm.id, at, alarm.loudness)
                dues += if (now - at <= TOO_LATE) ring(due, at, again = false) else {
                    events += Event(now, What.MISSED, at, at)
                    alert += at
                    due
                }
            }
            // A one-off has done its job once it's due. Its card carries on without it.
            alarm.takeIf { it.date == null || it.doneAt == 0L }
        }
        return Outcome(before.copy(alarms = alarms, dues = dues), events, alert.filterTo(mutableSetOf()) { at -> dues.any { it.at == at } })
    }

    /** The next moments the phone has to wake. Several are set at once, so losing one can't lose the rest. */
    fun wakes(state: State, now: Long, zone: ZoneId, most: Int): List<Long> {
        val today = day(now, zone)
        val coming = state.alarms.flatMap { alarm ->
            if (alarm.date != null) listOf(moment(alarm.date, alarm.time, zone))
            else (0L..3L).map { today.plusDays(it) }.filter { it > alarm.doneThrough }.map { moment(it, alarm.time, zone) }
        }
        return (coming + state.dues.mapNotNull { it.next }).filter { it > now }.distinct().sorted().take(most)
    }

    fun answer(state: State, at: Long, answer: Answer, now: Long): Outcome {
        if (state.dues.none { it.at == at }) return Outcome(state)
        val what = if (answer == Answer.TAKEN) What.TAKEN else What.SKIPPED
        return Outcome(state.copy(dues = state.dues.filter { it.at != at }), listOf(Event(now, what, at)))
    }

    fun snooze(state: State, at: Long, now: Long): Outcome {
        if (state.dues.none { it.at == at }) return Outcome(state)
        val dues = state.dues.map { if (it.at == at) it.copy(rings = 0, until = null, next = now + RING_EVERY, snoozed = true) else it }
        return Outcome(state.copy(dues = dues), listOf(Event(now, What.SNOOZED, at)))
    }

    /** Stops the noise and nothing else. The dose is still unanswered, and it will still ring again. */
    fun silence(state: State, at: Long, now: Long, how: String): Outcome {
        val quiet = state.dues.filter { it.at == at && it.until != null }
        if (quiet.isEmpty()) return Outcome(state)
        val events = mutableListOf(Event(now, What.SILENCED, at, note = how))
        if (quiet.all { it.next == null }) events += Event(now, What.UNCONFIRMED, at)
        return Outcome(state.copy(dues = state.dues.map { if (it.at == at) it.copy(until = null) else it }), events)
    }
}

/** Alarms due at the same moment, treated as one. */
data class Group(val at: Long, val dues: List<Due>) {
    val ringing get() = dues.any { it.until != null }
    val until get() = dues.mapNotNull { it.until }.maxOrNull()
    val next get() = dues.mapNotNull { it.next }.minOrNull()
    val snoozed get() = dues.any { it.snoozed }
}

/** Newest first. */
fun State.groups(): List<Group> = dues.groupBy { it.at }.map { Group(it.key, it.value) }.sortedByDescending { it.at }
