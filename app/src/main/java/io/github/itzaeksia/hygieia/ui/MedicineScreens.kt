package io.github.itzaeksia.hygieia.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.itzaeksia.hygieia.alarm.Sound
import io.github.itzaeksia.hygieia.engine.Loudness
import io.github.itzaeksia.hygieia.engine.nearClock
import io.github.itzaeksia.hygieia.medicine.Course
import io.github.itzaeksia.hygieia.medicine.Kind
import io.github.itzaeksia.hygieia.medicine.Line
import io.github.itzaeksia.hygieia.medicine.Medicine
import io.github.itzaeksia.hygieia.medicine.Part
import io.github.itzaeksia.hygieia.medicine.Status
import io.github.itzaeksia.hygieia.medicine.near
import io.github.itzaeksia.hygieia.medicine.short
import io.github.itzaeksia.hygieia.medicine.words
import io.github.itzaeksia.hygieia.theme.LocalShades
import java.time.LocalDate
import java.time.ZoneId

val Status.label get() = when (this) {
    Status.ACTIVE -> "Taking"
    Status.PAUSED -> "Paused"
    Status.STOPPED -> "Stopped"
}

fun Medicine.reminderWords(): String = when {
    kind == Kind.NEEDED -> "No reminders"
    loudness == Loudness.LOUD -> "Loud alarm, ${Sound.of(sound).label.lowercase()}"
    loudness == Loudness.VIBRATE -> "Vibrates until answered"
    else -> "Gentle notification"
}

@Composable
fun MedicinesScreen(courses: List<Course>, parts: List<Part>, today: LocalDate, space: PaddingValues, onOpen: (Long) -> Unit, onAdd: () -> Unit) {
    val shades = LocalShades.current
    LazyColumn(Modifier.fillMaxSize().statusBarsPadding(), contentPadding = space) {
        item { Text("Medicines", Modifier.padding(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 12.dp).semantics { heading() }, color = shades.text, style = MaterialTheme.typography.headlineLarge) }
        if (courses.isEmpty()) item { EmptyScreen("No medicines yet", "Vitamins too. Tablets, gummies, liquids, powders, inhalers, injections and more all work.", "Add the first one", onAdd) }
        for (status in Status.entries) {
            val some = courses.filter { it.medicine.status == status }
            if (some.isEmpty()) continue
            if (courses.any { it.medicine.status != Status.ACTIVE }) item(key = status) { SectionTitle(status.label, Modifier.padding(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 6.dp)) }
            items(some, key = { it.id }) { course ->
                Row(
                    Modifier.padding(horizontal = 16.dp, vertical = 4.dp).fillMaxWidth().clip(CardShape).background(shades.surface)
                        .clickable(role = Role.Button, onClickLabel = "Open", onClick = { onOpen(course.id) }).padding(horizontal = 14.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    MedicineTile(course.medicine)
                    Column(Modifier.weight(1f)) {
                        Text(listOf(course.medicine.name, course.medicine.strength).filter { it.isNotEmpty() }.joinToString(" "), color = shades.text, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(course.words(parts, courses), color = shades.muted, style = MaterialTheme.typography.bodyMedium, maxLines = 3, overflow = TextOverflow.Ellipsis)
                        val end = course.medicine.end
                        if (status == Status.ACTIVE && end != null) Text(if (end < today) "Finished ${end.short(today)}" else "Until ${end.short(today)}", color = shades.warn, style = MaterialTheme.typography.bodySmall)
                    }
                    GlyphIcon(Glyph.CHEVRON, shades.muted, size = 20.dp)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DetailScreen(
    course: Course, courses: List<Course>, parts: List<Part>, recent: List<Line>, next: Line?, today: LocalDate, now: Long, zone: ZoneId,
    onBack: () -> Unit, onEdit: () -> Unit, onLog: () -> Unit, onLine: (Line) -> Unit, onStatus: (Status) -> Unit, onDelete: () -> Unit,
) {
    val shades = LocalShades.current
    val medicine = course.medicine
    var deleting by remember { mutableStateOf(false) }
    var stopping by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize()) {
        TopBar(medicine.name, onBack) { RoundButton(Glyph.EDIT, "Edit", onClick = onEdit) }
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).navigationBarsPadding().padding(start = 16.dp, end = 16.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(Modifier.padding(4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                MedicineTile(medicine, 84.dp)
                Column {
                    Text(medicine.name, color = shades.text, style = MaterialTheme.typography.headlineSmall)
                    Text(listOf(medicine.strength, medicine.form.label).filter { it.isNotEmpty() }.joinToString(", "), color = shades.muted, style = MaterialTheme.typography.bodyLarge)
                    if (medicine.status != Status.ACTIVE) Text(medicine.status.label, color = shades.warn, style = MaterialTheme.typography.labelLarge)
                }
            }
            Card {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Fact(Glyph.CALENDAR, "Schedule", course.words(parts, courses))
                    if (next != null) Fact(Glyph.CLOCK, "Next", nearClock(next.due!!, now, zone))
                    val dates = listOfNotNull(if (medicine.start > today) "Starts ${medicine.start.short(today)}" else null, medicine.end?.let { "Last day ${it.short(today)}" })
                    if (dates.isNotEmpty()) Fact(Glyph.REPEAT, "Dates", dates.joinToString(". "))
                    if (medicine.kind != Kind.NEEDED) Fact(if (medicine.loudness == Loudness.VIBRATE) Glyph.BUZZ else Glyph.BELL, "Reminder", medicine.reminderWords() + if (medicine.movable) ". Moves out of quiet hours" else "")
                    if (medicine.notes.isNotEmpty()) Fact(Glyph.NOTE, "Notes", medicine.notes)
                }
            }
            BigButton("Log a dose", Modifier.fillMaxWidth(), Glyph.PLUS, onLog)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (medicine.status == Status.ACTIVE) {
                    QuietButton("Pause", glyph = Glyph.PAUSE) { onStatus(Status.PAUSED) }
                    QuietButton("Stop", glyph = Glyph.STOP) { stopping = true }
                } else QuietButton(if (medicine.status == Status.PAUSED) "Resume" else "Start again", glyph = Glyph.PLAY) { onStatus(Status.ACTIVE) }
                QuietButton("Delete", glyph = Glyph.DELETE, colour = shades.bad) { deleting = true }
            }
            if (recent.isNotEmpty()) SectionTitle("Lately", Modifier.padding(top = 10.dp))
            for ((day, lines) in recent.groupBy { it.day }) {
                Text(day.near(today), color = shades.muted, style = MaterialTheme.typography.labelLarge)
                for (line in lines) LineRow(line, courses, now, zone) { onLine(line) }
            }
        }
    }
    if (deleting) Ask("Delete ${medicine.name}?", "Its history goes too, for good. To keep the history, choose Stop instead.", "Delete", "Keep it", { deleting = false }) {
        deleting = false
        onDelete()
    }
    if (stopping) Ask("Stop ${medicine.name}?", "Hygieia stops reminding you and keeps the history. This only changes the app. Ask your doctor or pharmacist before you stop taking a prescribed medicine.", "Stop reminders", "Cancel", { stopping = false }) {
        stopping = false
        onStatus(Status.STOPPED)
    }
}

@Composable
private fun Fact(glyph: Glyph, label: String, text: String) {
    val shades = LocalShades.current
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        GlyphIcon(glyph, shades.main, Modifier.padding(top = 2.dp), size = 20.dp)
        Column {
            Text(label, color = shades.muted, style = MaterialTheme.typography.bodySmall)
            Text(text, color = shades.text, style = MaterialTheme.typography.bodyLarge)
        }
    }
}
