package io.github.itzaeksia.hygieia.engine

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val CLOCK = DateTimeFormatter.ofPattern("HH:mm", Locale.UK)
private val DAY_CLOCK = DateTimeFormatter.ofPattern("EEE d MMM, HH:mm", Locale.UK)
private val EXACT = DateTimeFormatter.ofPattern("EEE d MMM yyyy, HH:mm:ss", Locale.UK)

fun clock(at: Long, zone: ZoneId): String = CLOCK.format(Instant.ofEpochMilli(at).atZone(zone))

fun exact(at: Long, zone: ZoneId): String = EXACT.format(Instant.ofEpochMilli(at).atZone(zone))

/** Just the time if it's today, with the day if it isn't. */
fun nearClock(at: Long, now: Long, zone: ZoneId): String {
    val then = Instant.ofEpochMilli(at).atZone(zone)
    return (if (then.toLocalDate() == Instant.ofEpochMilli(now).atZone(zone).toLocalDate()) CLOCK else DAY_CLOCK).format(then)
}

/** Where a due alarm stands, in one line. */
fun Group.status(zone: ZoneId): String = when {
    ringing -> "Ringing now"
    snoozed -> "Put off. Rings again at ${clock(next!!, zone)}"
    next != null -> "Not confirmed. Rings again at ${clock(next!!, zone)}"
    else -> "Not confirmed"
}

fun late(millis: Long): String = when {
    millis < 1_000 -> "on time"
    millis < MINUTE -> "${millis / 1_000} s late"
    millis < 60 * MINUTE -> "${millis / MINUTE} min ${millis / 1_000 % 60} s late"
    else -> "${millis / (60 * MINUTE)} h ${millis / MINUTE % 60} min late"
}

fun Event.words(zone: ZoneId): String {
    val which = due?.let { "The ${nearClock(it, at, zone)} alarm" } ?: "A dose"
    val timing = planned?.let { late(at - it) }.orEmpty()
    return when (what) {
        What.ADDED -> "Alarm added: $note"
        What.DELETED -> "Alarm deleted: $note"
        What.RANG -> "$which rang, $timing"
        What.RANG_AGAIN -> "$which rang again, $timing"
        What.MISSED -> "$which was missed and found $timing"
        What.SILENCED -> "$which was silenced ($note). Not an answer"
        What.STOPPED -> "$which stopped after 5 minutes"
        What.UNCONFIRMED -> "$which won't ring again. Not confirmed"
        What.REPLACED -> "$which was never answered. Its next day has come"
        What.TAKEN -> "$which: Taken"
        What.SKIPPED -> "$which: Skipped"
        What.SNOOZED -> "$which: Remind me in 10 minutes"
        What.NIGHT -> "Overnight test: the phone woke $timing"
        What.RESTARTED -> "The phone restarted and is still locked"
        What.UNLOCKED -> "The phone finished starting"
        What.CLOCK -> "The clock was changed"
        What.ZONE -> "The time zone changed to $note"
        What.UPDATED -> "Hygieia was updated"
        What.PERMISSION -> "The exact alarm setting changed"
        What.PROBLEM -> "Problem: $note"
    }
}
