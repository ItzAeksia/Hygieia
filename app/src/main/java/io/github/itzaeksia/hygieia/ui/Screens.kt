package io.github.itzaeksia.hygieia.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimeInput
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.itzaeksia.hygieia.alarm.Brand
import io.github.itzaeksia.hygieia.alarm.Check
import io.github.itzaeksia.hygieia.alarm.Mark
import io.github.itzaeksia.hygieia.alarm.words
import io.github.itzaeksia.hygieia.engine.Alarm
import io.github.itzaeksia.hygieia.engine.Answer
import io.github.itzaeksia.hygieia.engine.Event
import io.github.itzaeksia.hygieia.engine.Group
import io.github.itzaeksia.hygieia.engine.Loudness
import io.github.itzaeksia.hygieia.engine.What
import io.github.itzaeksia.hygieia.engine.exact
import io.github.itzaeksia.hygieia.engine.nearClock
import io.github.itzaeksia.hygieia.engine.status
import io.github.itzaeksia.hygieia.engine.words
import java.time.LocalTime
import java.time.ZoneId

/** Everything a screen can ask for. The defaults let tests leave out what they don't need. */
class Doing(
    val answer: (Long, Answer) -> Unit = { _, _ -> },
    val snooze: (Long) -> Unit = {},
    val add: (LocalTime, Loudness, Boolean) -> Unit = { _, _, _ -> },
    val delete: (Alarm) -> Unit = {},
    val testInAMinute: () -> Unit = {},
    val testOvernight: () -> Unit = {},
    val openCheck: () -> Unit = {},
    val openLog: () -> Unit = {},
    val back: () -> Unit = {},
    val fix: (Check) -> Unit = {},
    val appSettings: () -> Unit = {},
    val moreHelp: (Brand) -> Unit = {},
    val share: () -> Unit = {},
    val foundAgain: () -> Unit = {},
)

/** A scrolling page that keeps clear of the camera and the navigation bar. */
@Composable
private fun Page(content: LazyListScope.() -> Unit) = Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
    val edges = WindowInsets.safeDrawing.asPaddingValues()
    LazyColumn(
        contentPadding = PaddingValues(20.dp, edges.calculateTopPadding() + 16.dp, 20.dp, edges.calculateBottomPadding() + 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        content = content,
    )
}

@Composable
private fun Title(text: String) = Text(text, Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)

@Composable
private fun Section(text: String) =
    Text(text, Modifier.padding(top = 12.dp).semantics { heading() }, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)

@Composable
private fun Small(text: String) = Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)

@Composable
private fun Panel(color: Color = MaterialTheme.colorScheme.surfaceVariant, on: Color = MaterialTheme.colorScheme.onSurface, content: @Composable () -> Unit) =
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(color, on)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { content() }
    }

/** Buttons that move to a new line when the text is large, never squash. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Answers(at: Long, doing: Doing) = FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
    Button({ doing.answer(at, Answer.TAKEN) }) { Text("Taken") }
    OutlinedButton({ doing.snooze(at) }) { Text("Remind me in 10 minutes", color = MaterialTheme.colorScheme.onPrimaryContainer) }
    TextButton({ doing.answer(at, Answer.SKIPPED) }) { Text("Skip") }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HomeScreen(alarms: List<Alarm>, groups: List<Group>, trouble: String?, lost: Boolean, now: Long, zone: ZoneId, doing: Doing) {
    var adding by remember { mutableStateOf(false) }
    Page {
        item { Title("Hygieia") }
        item { Small("Alarm test. It has no medicines yet, so don't rely on it for real ones.") }
        if (lost) item {
            Panel(MaterialTheme.colorScheme.errorContainer, MaterialTheme.colorScheme.onErrorContainer) {
                Text("Your alarms couldn't be read", style = MaterialTheme.typography.titleMedium)
                Text("Add them again. Until you do, they won't ring.")
                Button(doing.foundAgain) { Text("OK") }
            }
        }
        if (trouble != null) item {
            Panel(MaterialTheme.colorScheme.errorContainer, MaterialTheme.colorScheme.onErrorContainer) {
                Text(trouble)
                Button(doing.openCheck) { Text("Reliability check") }
            }
        }
        if (groups.isNotEmpty()) item { Section("Waiting for an answer") }
        items(groups, { it.at }) { group ->
            Panel(MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.onPrimaryContainer) {
                Text("Due at ${nearClock(group.at, now, zone)}", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text((if (group.dues.size > 1) "${group.dues.size} alarms. " else "") + group.status(zone))
                Answers(group.at, doing)
            }
        }
        item { Section("Alarms") }
        if (alarms.isEmpty()) item { Small("None yet. Add one, or try a test.") }
        items(alarms, { it.id }) { alarm ->
            Panel {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(alarm.words(), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                    TextButton({ doing.delete(alarm) }) { Text("Delete") }
                }
            }
        }
        item {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button({ adding = true }) { Text("Add alarm") }
                OutlinedButton(doing.testInAMinute) { Text("Ring in 1 minute") }
            }
        }
        item { Section("More") }
        item {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(doing.openCheck) { Text("Reliability check") }
                OutlinedButton(doing.openLog) { Text("Log") }
            }
        }
    }
    if (adding) AddDialog({ adding = false }) { time, loudness, daily ->
        adding = false
        doing.add(time, loudness, daily)
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AddDialog(close: () -> Unit, add: (LocalTime, Loudness, Boolean) -> Unit) {
    val start = remember { LocalTime.now().plusMinutes(5) }
    val picked = rememberTimePickerState(start.hour, start.minute, is24Hour = true)
    var loud by remember { mutableStateOf(true) }
    var daily by remember { mutableStateOf(true) }
    AlertDialog(
        onDismissRequest = close,
        title = { Text("Add alarm") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                TimeInput(picked)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(daily, { daily = true }, { Text("Every day") })
                    FilterChip(!daily, { daily = false }, { Text("Once") })
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(loud, { loud = true }, { Text("Loud") })
                    FilterChip(!loud, { loud = false }, { Text("Gentle") })
                }
                Small(if (loud) "Rings over the lock screen at your alarm volume." else "A notification with one sound.")
            }
        },
        confirmButton = { TextButton({ add(LocalTime.of(picked.hour, picked.minute), if (loud) Loudness.LOUD else Loudness.GENTLE, daily) }) { Text("Add") } },
        dismissButton = { TextButton(close) { Text("Cancel") } },
    )
}

@Composable
fun CheckScreen(checks: List<Check>, brand: Brand, night: Event?, zone: ZoneId, doing: Doing) = Page {
    item { TextButton(doing.back) { Text("Back") } }
    item { Title("Reliability check") }
    items(checks, { it.name }) { check ->
        Panel {
            val (word, color) = when (check.mark) {
                Mark.GOOD -> "Good" to MaterialTheme.colorScheme.secondary
                Mark.BAD -> "Needs fixing" to MaterialTheme.colorScheme.error
                Mark.UNSURE -> "Can't tell" to MaterialTheme.colorScheme.tertiary
            }
            Text(check.name, style = MaterialTheme.typography.titleMedium)
            Text(word, color = color, fontWeight = FontWeight.Bold)
            Text(check.about)
            if (check.mark != Mark.GOOD && check.fix != null) Button({ doing.fix(check) }) { Text(check.button!!) }
        }
    }
    item { Section("Your phone: ${brand.name}") }
    item { Small("Apps can't read these settings, so check them yourself. Names can differ a little between phones, and a phone update can change them back.") }
    item {
        Panel {
            brand.steps.forEachIndexed { at, step -> Text("${at + 1}. $step") }
            Button(doing.appSettings) { Text("Hygieia's app settings") }
            TextButton({ doing.moreHelp(brand) }) { Text("More help (opens a website)") }
        }
    }
    item { Section("Try it") }
    item {
        Panel {
            Text("Ring in 1 minute", style = MaterialTheme.typography.titleMedium)
            Text("Tap, lock the phone and wait. It should ring over the lock screen.")
            Button(doing.testInAMinute) { Text("Start") }
        }
    }
    item {
        Panel {
            Text("Overnight", style = MaterialTheme.typography.titleMedium)
            Text("Wakes the phone at 04:00 without a sound and notes how late it was. Look here in the morning.")
            if (night != null) Text("${exact(night.at, zone)}: ${night.words(zone)}", fontWeight = FontWeight.Bold)
            Button(doing.testOvernight) { Text("Test tonight") }
        }
    }
    item { Section("What no app can fix") }
    item { Text("Force stop, in the phone's app settings, removes every alarm until you open Hygieia again. A phone that's switched off can't ring either. Hygieia shows what was missed when it's next running.") }
}

@Composable
fun LogScreen(events: List<Event>, zone: ZoneId, doing: Doing) = Page {
    item { TextButton(doing.back) { Text("Back") } }
    item { Title("Log") }
    item { Small("When each alarm was due, when it rang and what you answered. Sharing sends this list, your phone's model and its Android version.") }
    item { Button(doing.share, enabled = events.isNotEmpty()) { Text("Share") } }
    if (events.isEmpty()) item { Small("Nothing yet.") }
    items(events.asReversed(), { it.number }) { event ->
        Column {
            Small(exact(event.at, zone))
            Text(event.words(zone), color = if (event.what in BAD) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onBackground)
        }
    }
}

private val BAD = setOf(What.MISSED, What.UNCONFIRMED, What.REPLACED, What.PROBLEM)

/** What shows over the lock screen. */
@Composable
fun RingScreen(groups: List<Group>, now: Long, zone: ZoneId, doing: Doing) = Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
    val edges = WindowInsets.safeDrawing.asPaddingValues()
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(edges).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        for (group in groups) {
            Spacer(Modifier.height(48.dp))
            Text("Due at", style = MaterialTheme.typography.titleLarge)
            Text(nearClock(group.at, now, zone), style = MaterialTheme.typography.displayLarge, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            if (group.dues.size > 1) Text("${group.dues.size} alarms", style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(48.dp))
            val tall = Modifier.fillMaxWidth().heightIn(min = 72.dp)
            Button({ doing.answer(group.at, Answer.TAKEN) }, tall) { Text("Taken", style = MaterialTheme.typography.titleLarge) }
            Spacer(Modifier.height(16.dp))
            OutlinedButton({ doing.snooze(group.at) }, tall) { Text("Remind me in 10 minutes", style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center) }
            Spacer(Modifier.height(16.dp))
            TextButton({ doing.answer(group.at, Answer.SKIPPED) }, tall) { Text("Skip", style = MaterialTheme.typography.titleLarge) }
        }
        Spacer(Modifier.height(24.dp))
        Text(
            "A volume button stops the sound. It doesn't count as an answer, so this stays not confirmed until you choose.",
            textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
