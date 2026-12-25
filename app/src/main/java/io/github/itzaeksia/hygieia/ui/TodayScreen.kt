package io.github.itzaeksia.hygieia.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.itzaeksia.hygieia.engine.Answer
import io.github.itzaeksia.hygieia.engine.Group
import io.github.itzaeksia.hygieia.engine.clock
import io.github.itzaeksia.hygieia.engine.nearClock
import io.github.itzaeksia.hygieia.engine.status
import io.github.itzaeksia.hygieia.medicine.Amount
import io.github.itzaeksia.hygieia.medicine.Course
import io.github.itzaeksia.hygieia.medicine.Line
import io.github.itzaeksia.hygieia.medicine.Medicine
import io.github.itzaeksia.hygieia.medicine.Part
import io.github.itzaeksia.hygieia.medicine.Standing
import io.github.itzaeksia.hygieia.medicine.agoWords
import io.github.itzaeksia.hygieia.medicine.gapWords
import io.github.itzaeksia.hygieia.medicine.near
import io.github.itzaeksia.hygieia.theme.LocalShades
import java.time.LocalDate
import java.time.ZoneId

/** Everything the Today page shows. */
class Today(
    val lines: List<Line>,
    /** Unanswered doses, some of which may be from yesterday. */
    val groups: List<Group>,
    val courses: List<Course>,
    val parts: List<Part>,
    /** Taken when needed, with when each was last taken. */
    val needed: List<Pair<Medicine, Long?>>,
    val next: Line?,
    val trouble: String?,
    val now: Long,
    val zone: ZoneId,
)

/** "Morning" if everything due then comes from that part of the day, or else the time. */
fun partName(group: Group, courses: List<Course>, parts: List<Part>): String? {
    val times = courses.flatMap { it.times }.associateBy { it.id }
    val used = group.dues.map { times[it.alarm]?.partId }.distinct()
    return used.singleOrNull()?.let { id -> parts.firstOrNull { it.id == id }?.name }
}

@Composable
fun TodayScreen(
    today: Today,
    space: PaddingValues,
    onAdd: () -> Unit,
    onAnswer: (Long, Answer, Set<Long>?) -> Unit,
    onSnooze: (Long) -> Unit,
    onLine: (Line) -> Unit,
    onLog: (Medicine) -> Unit,
    onHistory: () -> Unit,
    onSettings: () -> Unit,
    onCheck: () -> Unit,
) {
    val shades = LocalShades.current
    LazyColumn(Modifier.fillMaxSize().statusBarsPadding(), contentPadding = space) {
        item {
            Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 8.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Hygieia", Modifier.weight(1f).semantics { heading() }, color = shades.text, style = MaterialTheme.typography.headlineLarge)
                RoundButton(Glyph.HISTORY, "History", onClick = onHistory)
                RoundButton(Glyph.SETTINGS, "Settings", onClick = onSettings)
            }
        }
        if (today.trouble != null) item(key = "trouble") { TroubleCard(today.trouble, onCheck) }
        // Test alarms can be waiting even with no medicines.
        items(today.groups, key = { "due ${it.at}" }) { DueCard(it, today, Modifier.animateItem(), onAnswer, onSnooze) }
        if (today.courses.isEmpty()) {
            item { EmptyScreen("Never wonder if you took it", "Add your medicines and vitamins. Hygieia reminds you, and keeps asking until you say what happened.", "Add the first one", onAdd) }
            return@LazyColumn
        }
        val counted = today.lines.filter { it.time != null }
        if (today.groups.none { it.ringing }) item(key = "day") { DayCard(counted, today) }
        if (today.lines.isNotEmpty()) {
            item { SectionTitle("Today", Modifier.padding(start = 20.dp, end = 20.dp, top = 22.dp, bottom = 6.dp)) }
            items(today.lines, key = { it.key }) { LineRow(it, today.courses, today.now, today.zone, Modifier.animateItem().padding(horizontal = 16.dp, vertical = 4.dp)) { onLine(it) } }
        }
        if (today.needed.isNotEmpty()) {
            item { SectionTitle("When needed", Modifier.padding(start = 20.dp, end = 20.dp, top = 22.dp, bottom = 6.dp)) }
            items(today.needed, key = { "needed ${it.first.id}" }) { (medicine, last) -> NeededRow(medicine, last, today.now) { onLog(medicine) } }
        }
    }
}

@Composable
private fun TroubleCard(text: String, onCheck: () -> Unit) {
    val shades = LocalShades.current
    Row(
        Modifier.padding(horizontal = 16.dp, vertical = 6.dp).fillMaxWidth().clip(CardShape).background(shades.warn.copy(alpha = 0.16f))
            .clickable(role = Role.Button, onClickLabel = "Open the reliability check", onClick = onCheck).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        GlyphIcon(Glyph.SHIELD, shades.warn)
        Text(text, Modifier.weight(1f), color = shades.text, style = MaterialTheme.typography.bodyMedium)
        GlyphIcon(Glyph.CHEVRON, shades.muted, size = 20.dp)
    }
}

/** Something waiting for an answer. Tapping a medicine leaves it out of the answer. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DueCard(group: Group, today: Today, modifier: Modifier, onAnswer: (Long, Answer, Set<Long>?) -> Unit, onSnooze: (Long) -> Unit) {
    val soft = Color.White.copy(alpha = 0.94f)
    val shades = LocalShades.current
    var left by remember(group.at) { mutableStateOf(emptySet<Long>()) }
    val byTime = remember(today.courses) { today.courses.flatMap { course -> course.times.map { it.id to (course.medicine to it.amount) } }.toMap() }
    Column(
        modifier.padding(horizontal = 16.dp, vertical = 6.dp).fillMaxWidth().clip(CardShape).background(shades.shadedGradient).animateContentSize().padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Column {
            val time = nearClock(group.at, today.now, today.zone)
            Text(partName(group, today.courses, today.parts)?.let { "$it, $time" } ?: "Due at $time", color = Color.White, style = MaterialTheme.typography.headlineSmall)
            Text(group.status(today.zone), color = soft, style = MaterialTheme.typography.bodyLarge)
        }
        for (due in group.dues) {
            val (medicine, amount) = byTime[due.alarm] ?: continue
            val on = due.alarm !in left
            TickRow(medicine, Amount.words(amount, medicine.unit), on, single = group.dues.size == 1) { left = if (on) left + due.alarm else left - due.alarm }
        }
        if (group.dues.any { !it.dose }) Text("Test alarm", color = Color.White, style = MaterialTheme.typography.titleMedium)
        val chosen = group.dues.map { it.alarm }.toSet() - left
        val only = chosen.takeIf { left.isNotEmpty() }
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            CardButton(if (only == null || group.dues.size == 1) "Taken" else "Took ${only.size} of ${group.dues.size}", strong = true, enabled = chosen.isNotEmpty()) { onAnswer(group.at, Answer.TAKEN, only) }
            CardButton("Remind me in 10 minutes", strong = false) { onSnooze(group.at) }
            CardButton("Skip", strong = false, enabled = chosen.isNotEmpty()) { onAnswer(group.at, Answer.SKIPPED, only) }
        }
    }
}

@Composable
fun TickRow(medicine: Medicine, amount: String, on: Boolean, single: Boolean, onToggle: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(TileShape).background(Color.White.copy(alpha = if (on) 0.16f else 0.05f))
            .then(if (single) Modifier else Modifier.toggleable(on, role = Role.Checkbox) { onToggle() }).padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        MedicineTile(medicine, 44.dp)
        Column(Modifier.weight(1f)) {
            Text(medicine.name, color = Color.White, style = MaterialTheme.typography.titleMedium)
            Text(listOf(amount, medicine.strength).filter { it.isNotEmpty() }.joinToString(", "), color = Color.White.copy(alpha = 0.94f), style = MaterialTheme.typography.bodyMedium)
        }
        if (!single) Box(Modifier.size(28.dp).clip(CircleShape).background(if (on) Color.White else Color.White.copy(alpha = 0.2f)), contentAlignment = Alignment.Center) {
            if (on) GlyphIcon(Glyph.CHECK, Color(0xFF1C1826), size = 18.dp)
        }
    }
}

/** A button on a gradient. Its colours don't change with the theme, so it's readable on all sixteen. */
@Composable
fun CardButton(text: String, strong: Boolean, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    val back = if (strong) Color.White else Color.Black.copy(alpha = 0.24f)
    Box(
        modifier.heightIn(min = 50.dp).clip(CircleShape).background(if (enabled) back else back.copy(alpha = 0.3f)).clickable(enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 13.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, color = if (strong) Color(0xFF1C1826) else Color.White, style = MaterialTheme.typography.labelLarge) }
}

/** How the day is going, and what's next. */
@Composable
private fun DayCard(lines: List<Line>, today: Today) {
    val shades = LocalShades.current
    val done = lines.count { it.standing == Standing.TAKEN || it.standing == Standing.SKIPPED }
    val quiet = today.groups.isNotEmpty()
    val strong = if (quiet) shades.text else Color.White
    val soft = if (quiet) shades.muted else Color.White.copy(alpha = 0.94f)
    val back = Modifier.padding(horizontal = 16.dp, vertical = 6.dp).fillMaxWidth().clip(CardShape)
    val next = today.next
    val unsure = lines.count { it.standing == Standing.UNCONFIRMED || it.standing == Standing.STUCK }
    Column((if (quiet) back.background(shades.surface) else back.background(shades.shadedGradient)).padding(22.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        when {
            next != null -> {
                Text("Next", color = soft, style = MaterialTheme.typography.bodyLarge)
                Text(nearClock(next.due!!, today.now, today.zone), color = strong, style = if (quiet) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.displayMedium)
                val same = (today.lines.filter { it.due == next.due && it.standing == Standing.COMING }.ifEmpty { listOf(next) }).joinToString { it.medicine.name }
                Text(same, color = strong, style = MaterialTheme.typography.titleMedium, maxLines = 3, overflow = TextOverflow.Ellipsis)
            }
            lines.isEmpty() -> Text("Nothing scheduled", color = strong, style = MaterialTheme.typography.headlineSmall)
            else -> Text(if (unsure == 0) "All done for today" else "Nothing else today", color = strong, style = MaterialTheme.typography.headlineSmall)
        }
        if (lines.isNotEmpty()) {
            val part by grown(done.toFloat() / lines.size)
            Box(Modifier.padding(top = 8.dp).fillMaxWidth().height(10.dp).clip(CircleShape).background(if (quiet) shades.raised else Color.White.copy(alpha = 0.28f))) {
                val filled = Modifier.fillMaxWidth(part).fillMaxHeight().clip(CircleShape)
                Box(if (quiet) filled.background(shades.bars) else filled.background(Color.White))
            }
            Text("$done of ${lines.size} answered today" + if (unsure > 0) ", $unsure not confirmed" else "", color = soft, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

/** Grows from nothing the first time, then glides between values. */
@Composable
private fun grown(target: Float): androidx.compose.runtime.State<Float> {
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { shown = true }
    return animateFloatAsState(if (shown) target.coerceIn(0f, 1f) else 0f, tween(800), label = "day")
}

/** The answer to "did I take it?" in a few words. */
fun Line.words(courses: List<Course>, now: Long, zone: ZoneId): String = when (standing) {
    Standing.DUE -> "Due at ${clock(due!!, zone)}"
    Standing.TAKEN -> taken?.let { "Taken at ${nearClock(it, now, zone)}" } ?: "Taken"
    Standing.SKIPPED -> "Skipped"
    Standing.UNCONFIRMED -> "Not confirmed"
    Standing.COMING -> clock(due!!, zone)
    Standing.FOLLOWS, Standing.STUCK -> {
        val first = courses.firstOrNull { course -> course.times.any { it.id == time?.after } }?.medicine?.name ?: "another"
        if (standing == Standing.STUCK) "Waiting for $first, which isn't confirmed" else "${gapWords(time?.gap ?: 0)} after $first".replaceFirstChar(Char::uppercase)
    }
}

@Composable
fun LineRow(line: Line, courses: List<Course>, now: Long, zone: ZoneId, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val shades = LocalShades.current
    val colour = when (line.standing) {
        Standing.TAKEN -> shades.main
        Standing.UNCONFIRMED, Standing.STUCK, Standing.DUE -> shades.warn
        else -> shades.muted
    }
    Row(
        modifier.fillMaxWidth().clip(CardShape).background(shades.surface).clickable(onClickLabel = "Change", onClick = onClick).padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        MedicineTile(line.medicine)
        Column(Modifier.weight(1f)) {
            Text(line.medicine.name, color = shades.text, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(Amount.words(line.amount, line.medicine.unit), color = shades.muted, style = MaterialTheme.typography.bodyMedium)
            Text(line.words(courses, now, zone), color = colour, style = MaterialTheme.typography.labelLarge)
        }
        val glyph = when (line.standing) {
            Standing.TAKEN -> Glyph.CHECK
            Standing.SKIPPED -> Glyph.CLOSE
            Standing.UNCONFIRMED, Standing.STUCK -> Glyph.QUESTION
            Standing.DUE -> Glyph.BELL
            else -> Glyph.CLOCK
        }
        GlyphIcon(glyph, colour)
    }
}

@Composable
private fun NeededRow(medicine: Medicine, last: Long?, now: Long, onLog: () -> Unit) {
    val shades = LocalShades.current
    Row(
        Modifier.padding(horizontal = 16.dp, vertical = 4.dp).fillMaxWidth().clip(CardShape).background(shades.surface).padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        MedicineTile(medicine)
        Column(Modifier.weight(1f)) {
            Text(medicine.name, color = shades.text, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(if (last == null) "Not logged lately" else "Last taken ${agoWords(now - last)}", color = shades.muted, style = MaterialTheme.typography.bodyMedium)
        }
        QuietButton("Log", glyph = Glyph.PLUS, onClick = onLog)
    }
}

@Composable
fun HistoryScreen(days: List<Pair<LocalDate, List<Line>>>, courses: List<Course>, today: LocalDate, now: Long, zone: ZoneId, onLine: (Line) -> Unit, onBack: () -> Unit) {
    val shades = LocalShades.current
    Column(Modifier.fillMaxSize()) {
        TopBar("History", onBack)
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(bottom = 60.dp)) {
            if (days.isEmpty()) item { EmptyScreen("Nothing yet", "Each dose shows here once it's due, with what you said happened.") }
            for ((day, lines) in days) {
                item(key = "day $day") {
                    Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        SectionTitle(day.near(today), Modifier.weight(1f))
                        Text("${lines.count { it.standing == Standing.TAKEN }} taken", color = shades.muted, style = MaterialTheme.typography.bodyMedium)
                    }
                }
                items(lines, key = { it.key }) { LineRow(it, courses, now, zone, Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) { onLine(it) } }
            }
        }
    }
}
