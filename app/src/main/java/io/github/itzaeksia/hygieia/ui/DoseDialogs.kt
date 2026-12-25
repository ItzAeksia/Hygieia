package io.github.itzaeksia.hygieia.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.github.itzaeksia.hygieia.engine.Answer
import io.github.itzaeksia.hygieia.engine.clock
import io.github.itzaeksia.hygieia.engine.nearClock
import io.github.itzaeksia.hygieia.medicine.Amount
import io.github.itzaeksia.hygieia.medicine.Course
import io.github.itzaeksia.hygieia.medicine.Line
import io.github.itzaeksia.hygieia.medicine.Medicine
import io.github.itzaeksia.hygieia.medicine.Standing
import io.github.itzaeksia.hygieia.medicine.agoWords
import io.github.itzaeksia.hygieia.theme.LocalShades
import java.time.Instant
import java.time.ZoneId

/** Shown whenever nobody can be sure. It never says to take another. */
const val UNSURE = "If you can't tell whether you took it, don't guess. Check the leaflet that came with it, or ask a pharmacist."

/** One dose: say what happened, change it, or add a note. */
@Composable
fun DoseDialog(
    line: Line,
    courses: List<Course>,
    now: Long,
    zone: ZoneId,
    /** Turns a clock time into the moment it was taken, or null if that's in the future. */
    moment: (Int) -> Long?,
    onSettle: (Answer, Long) -> Unit,
    onUndo: () -> Unit,
    onNote: (String) -> Unit,
    onClose: () -> Unit,
) {
    val shades = LocalShades.current
    var picking by remember { mutableStateOf(false) }
    var unsure by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf(line.record?.note.orEmpty()) }
    val close = {
        onNote(note)
        onClose()
    }
    val answered = line.standing == Standing.TAKEN || line.standing == Standing.SKIPPED
    if (picking) {
        val start = (line.taken ?: line.due ?: now).coerceAtMost(now)
        val local = Instant.ofEpochMilli(start).atZone(zone)
        return PickTime("When did you take it?", local.hour * 60 + local.minute, { picking = false }, { if (moment(it) == null) "That time hasn't come yet" else null }) {
            onSettle(Answer.TAKEN, moment(it)!!)
            close()
        }
    }
    AlertDialog(
        onDismissRequest = close,
        confirmButton = { TextButton(onClick = close) { Text("Close", color = shades.text, style = MaterialTheme.typography.labelLarge) } },
        title = { Text(line.medicine.name, style = MaterialTheme.typography.headlineSmall) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    Amount.words(line.amount, line.medicine.unit) + (line.due?.let { ", due at ${nearClock(it, now, zone)}" } ?: ""),
                    color = shades.muted, style = MaterialTheme.typography.bodyLarge,
                )
                Text(line.words(courses, now, zone), color = if (line.standing == Standing.TAKEN) shades.main else shades.text, style = MaterialTheme.typography.titleLarge)
                if (unsure) Text(UNSURE, color = shades.warn, style = MaterialTheme.typography.bodyLarge)
                val wide = Modifier.fillMaxWidth()
                if (!answered) BigButton("I've taken it now", wide, Glyph.CHECK) {
                    onSettle(Answer.TAKEN, now)
                    close()
                }
                QuietButton(if (line.standing == Standing.TAKEN) "Change the time" else "I took it at...", wide, Glyph.CLOCK) { picking = true }
                if (line.standing != Standing.SKIPPED && line.time != null) QuietButton("I skipped it", wide, Glyph.CLOSE) {
                    onSettle(Answer.SKIPPED, now)
                    close()
                }
                if ((line.standing == Standing.UNCONFIRMED || line.standing == Standing.DUE || line.standing == Standing.STUCK) && !unsure) QuietButton("I'm not sure", wide, Glyph.QUESTION) { unsure = true }
                if (answered && line.record != null) QuietButton(if (line.time == null) "Delete this dose" else "Undo", wide, Glyph.DELETE, shades.bad) {
                    onUndo()
                    onClose()
                }
                if (line.record != null) Field("Note or side effect", note, { note = it }, lines = 2, capitals = KeyboardCapitalization.Sentences)
            }
        },
        containerColor = shades.surface,
        titleContentColor = shades.text,
    )
}

/** Logs a dose that isn't on the schedule. Always says what's already been logged, so one isn't taken twice by mistake. */
@Composable
fun LogDialog(medicine: Medicine, today: List<Long>, last: Long?, now: Long, zone: ZoneId, moment: (Int) -> Long?, onLog: (Long, Long, String) -> Unit, onClose: () -> Unit) {
    val shades = LocalShades.current
    var amount by remember { mutableStateOf(Amount.plain(medicine.usual)) }
    var at by remember { mutableStateOf<Long?>(null) }
    var note by remember { mutableStateOf("") }
    var picking by remember { mutableStateOf(false) }
    if (picking) {
        val local = Instant.ofEpochMilli(at ?: now).atZone(zone)
        return PickTime("When did you take it?", local.hour * 60 + local.minute, { picking = false }, { if (moment(it) == null) "That time hasn't come yet" else null }) {
            at = moment(it)
            picking = false
        }
    }
    val read = Amount.read(amount)
    AlertDialog(
        onDismissRequest = onClose,
        confirmButton = {
            TextButton(onClick = { onLog(read!!, at ?: System.currentTimeMillis(), note); onClose() }, enabled = read != null) {
                Text(if (today.isEmpty()) "Log it" else "Log another", style = MaterialTheme.typography.labelLarge)
            }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("Cancel", color = shades.text, style = MaterialTheme.typography.labelLarge) } },
        title = { Text("Log ${medicine.name}", style = MaterialTheme.typography.headlineSmall) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (today.isNotEmpty()) Text("Already logged today, at ${today.sorted().joinToString { clock(it, zone) }}.", color = shades.warn, style = MaterialTheme.typography.titleMedium)
                if (last != null) Text("Last taken ${agoWords(now - last)}.", color = shades.muted, style = MaterialTheme.typography.bodyLarge)
                Field("Amount (${medicine.unit.many})", amount, { amount = it }, error = if (read == null) "Such as 1, 0.5 or 1/2" else null, keyboard = KeyboardType.Text)
                QuietButton(at?.let { "Taken at ${nearClock(it, now, zone)}" } ?: "Taken now", Modifier.fillMaxWidth(), Glyph.CLOCK) { picking = true }
                Field("Note (optional)", note, { note = it }, lines = 2, capitals = KeyboardCapitalization.Sentences)
            }
        },
        containerColor = shades.surface,
        titleContentColor = shades.text,
    )
}
