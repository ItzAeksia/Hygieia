package io.github.itzaeksia.hygieia.engine

import java.time.LocalDate
import java.time.LocalTime

/** Silent ones make no noise. They only record when the phone woke, for the overnight test. */
enum class Loudness { LOUD, GENTLE, SILENT }

/**
 * One alarm someone set. A [date] means once, no date means every day.
 * Days up to [doneThrough] have been dealt with, and [doneAt] is the moment the last of them was due.
 */
data class Alarm(
    val id: Long,
    val time: LocalTime,
    val loudness: Loudness,
    val date: LocalDate? = null,
    val doneThrough: LocalDate = LocalDate.MIN,
    val doneAt: Long = 0,
)

/**
 * An alarm that has come due and hasn't been answered. It stays until someone answers it, or until the
 * same alarm's next day. Moments are in milliseconds, as from System.currentTimeMillis.
 */
data class Due(
    val alarm: Long,
    /** When it was due. Alarms due at the same moment are shown and answered together. */
    val at: Long,
    val loudness: Loudness,
    /** Rings since it came due, or since it was last put off. */
    val rings: Int = 0,
    /** When the ringing will stop by itself. Null means it isn't ringing. Only loud ones ever do. */
    val until: Long? = null,
    /** When it will ring again. Null with no [until] means it has given up and waits as "not confirmed". */
    val next: Long? = null,
    val snoozed: Boolean = false,
)

enum class Answer { TAKEN, SKIPPED }

enum class What {
    ADDED, DELETED, RANG, RANG_AGAIN, MISSED, SILENCED, STOPPED, UNCONFIRMED, REPLACED, TAKEN, SKIPPED, SNOOZED,
    NIGHT, RESTARTED, UNLOCKED, CLOCK, ZONE, UPDATED, PERMISSION, PROBLEM,
}

/** One line of the log. [planned] is the moment it should have happened, when there is one. */
data class Event(val at: Long, val what: What, val due: Long? = null, val planned: Long? = null, val note: String = "", val number: Long = 0)

/** Everything needed to ring, kept where Android can read it before the phone is unlocked. Never names. */
data class State(
    val alarms: List<Alarm> = emptyList(),
    val dues: List<Due> = emptyList(),
    /** Waiting to be moved to the log, which can only be opened after unlocking. */
    val events: List<Event> = emptyList(),
    val lastNumber: Long = 0,
    /** The phone's software version when the reliability check was last looked at. */
    val checkedOn: String = "",
)
