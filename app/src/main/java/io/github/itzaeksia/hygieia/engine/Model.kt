package io.github.itzaeksia.hygieia.engine

import java.time.LocalDate
import java.time.LocalTime

/**
 * [LOUD] and [VIBRATE] ring over the lock screen until they're answered. [GENTLE] is a notification.
 * [SILENT] makes no noise and only records when the phone woke, for the overnight test.
 */
enum class Loudness {
    LOUD, VIBRATE, GENTLE, SILENT;

    val rings get() = this == LOUD || this == VIBRATE
}

/**
 * One alarm someone set. A [date] means once, no date means every day.
 * Days up to [doneThrough] have been dealt with, and [doneAt] is the moment the last of them was due.
 *
 * With [dose], it belongs to a medicine: [id] is a random number that only the encrypted database can
 * put a name to, and [day] is the day the dose counts for, which can differ from [date] around midnight.
 */
data class Alarm(
    val id: Long,
    val time: LocalTime,
    val loudness: Loudness,
    val date: LocalDate? = null,
    val doneThrough: LocalDate = LocalDate.MIN,
    val doneAt: Long = 0,
    val dose: Boolean = false,
    val day: LocalDate? = null,
    val sound: Int = 0,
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
    /** When the ringing will stop by itself. Null means it isn't ringing. Gentle ones never do. */
    val until: Long? = null,
    /** When it will ring again. Null with no [until] means it has given up and waits as "not confirmed". */
    val next: Long? = null,
    val snoozed: Boolean = false,
    val dose: Boolean = false,
    val day: LocalDate? = null,
    val sound: Int = 0,
)

enum class Answer { TAKEN, SKIPPED }

/** Something the encrypted database needs to know about a dose. Kept here until it can be told. */
data class Fact(
    val time: Long,
    val day: LocalDate,
    /** Null means it came due. */
    val answer: Answer?,
    /** When it was due, or when it was taken. */
    val at: Long,
    val noted: Long,
    val number: Long = 0,
)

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
    val facts: List<Fact> = emptyList(),
    val lastFact: Long = 0,
    /** The phone's software version when the reliability check was last looked at. */
    val checkedOn: String = "",
)

fun State.plus(fact: Fact): State = copy(facts = facts + fact.copy(number = lastFact + 1), lastFact = lastFact + 1)
