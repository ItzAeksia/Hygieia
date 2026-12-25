package io.github.itzaeksia.hygieia.medicine

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

private val dayMonth = DateTimeFormatter.ofPattern("EEE d MMM", Locale.UK)
private val dayMonthYear = DateTimeFormatter.ofPattern("EEE d MMM yyyy", Locale.UK)

/** "Fri 2 Jan", with the year added when it isn't this one. */
fun LocalDate.short(today: LocalDate): String = format(if (year == today.year) dayMonth else dayMonthYear)

fun LocalDate.near(today: LocalDate): String = when (this) {
    today -> "Today"
    today.minusDays(1) -> "Yesterday"
    today.plusDays(1) -> "Tomorrow"
    else -> short(today)
}

fun List<String>.together(): String = if (size < 2) joinToString() else dropLast(1).joinToString() + " and " + last()

fun gapWords(minutes: Int): String {
    val hours = minutes / 60
    val rest = minutes % 60
    return listOfNotNull(
        if (hours > 0) "$hours hour${if (hours == 1) "" else "s"}" else null,
        if (rest > 0 || hours == 0) "$rest minute${if (rest == 1) "" else "s"}" else null,
    ).joinToString(" ")
}

/** How long ago something was, as a plain fact. */
fun agoWords(millis: Long): String {
    val minutes = (millis / 60_000).coerceAtLeast(0)
    return when {
        minutes < 1 -> "just now"
        minutes < 60 -> "$minutes min ago"
        minutes < 48 * 60 -> "${minutes / 60} h ${minutes % 60} min ago"
        else -> "${minutes / (24 * 60)} days ago"
    }
}

fun Medicine.daysWords(): String = when (kind) {
    Kind.DAILY -> "every day"
    Kind.DAYS -> when (days) {
        127 -> "every day"
        31 -> "on weekdays"
        96 -> "at weekends"
        else -> "on " + DayOfWeek.entries.filter { days shr (it.value - 1) and 1 == 1 }.map { it.getDisplayName(TextStyle.SHORT, Locale.UK) }.together()
    }
    Kind.EVERY -> if (every == 1) "every day" else "every $every days"
    Kind.CYCLE -> "$daysOn days on, $daysOff off"
    Kind.AFTER -> ""
    Kind.NEEDED -> "when needed"
}

/** The whole schedule in a line or two, read back so it can be checked against the label. */
fun Course.words(parts: List<Part>, all: List<Course>): String {
    if (medicine.kind == Kind.NEEDED) return "${Amount.words(medicine.usual, medicine.unit)}, when needed"
    if (medicine.kind == Kind.AFTER) return times.joinToString("\n") { time ->
        val first = all.firstOrNull { course -> course.times.any { it.id == time.after } }
        "${Amount.words(time.amount, medicine.unit)}, ${gapWords(time.gap)} after ${first?.medicine?.name ?: "another medicine"}"
    }
    fun doses(place: Int): String {
        val minutes = times.filter { it.step == place }.map { time -> (time.partId?.let { id -> parts.firstOrNull { it.id == id }?.minute } ?: time.minute) to time.amount }.sortedBy { it.first }
        val same = minutes.map { it.second }.distinct().size == 1
        return if (same) "${Amount.words(minutes[0].second, medicine.unit)} at ${minutes.map { minuteWords(it.first) }.together()}"
        else minutes.joinToString { "${Amount.words(it.second, medicine.unit)} at ${minuteWords(it.first)}" }
    }
    if (times.isEmpty()) return medicine.daysWords()
    if (steps.isEmpty()) return "${doses(0)}, ${medicine.daysWords()}"
    return steps.sortedBy { it.place }.joinToString("\n") { step -> doses(step.place) + if (step.days == 0) ", from then on" else ", for ${step.days} day${if (step.days == 1) "" else "s"}" }
}
