package io.github.itzaeksia.hygieia.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.itzaeksia.hygieia.alarm.Brand
import io.github.itzaeksia.hygieia.alarm.Check
import io.github.itzaeksia.hygieia.alarm.Mark
import io.github.itzaeksia.hygieia.alarm.Named
import io.github.itzaeksia.hygieia.alarm.words
import io.github.itzaeksia.hygieia.engine.Alarm
import io.github.itzaeksia.hygieia.engine.Answer
import io.github.itzaeksia.hygieia.engine.Event
import io.github.itzaeksia.hygieia.engine.Group
import io.github.itzaeksia.hygieia.engine.Loudness
import io.github.itzaeksia.hygieia.engine.What
import io.github.itzaeksia.hygieia.engine.exact
import io.github.itzaeksia.hygieia.engine.nearClock
import io.github.itzaeksia.hygieia.engine.words
import io.github.itzaeksia.hygieia.medicine.minuteOf
import io.github.itzaeksia.hygieia.theme.LocalShades
import java.time.LocalTime
import java.time.ZoneId

/** Everything these pages can ask for. The defaults let tests leave out what they don't need. */
class Doing(
    val add: (LocalTime, Loudness, Boolean) -> Unit = { _, _, _ -> },
    val delete: (Alarm) -> Unit = {},
    val testInAMinute: () -> Unit = {},
    val testOvernight: () -> Unit = {},
    val openTests: () -> Unit = {},
    val openLog: () -> Unit = {},
    val back: () -> Unit = {},
    val fix: (Check) -> Unit = {},
    val appSettings: () -> Unit = {},
    val moreHelp: (Brand) -> Unit = {},
    val share: () -> Unit = {},
)

@Composable
private fun ListPage(title: String, onBack: () -> Unit, content: LazyListScope.() -> Unit) = Column(Modifier.fillMaxSize()) {
    TopBar(title, onBack)
    LazyColumn(
        Modifier.weight(1f),
        contentPadding = PaddingValues(16.dp, 4.dp, 16.dp, WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        content = content,
    )
}

@Composable
private fun Small(text: String) = Text(text, style = MaterialTheme.typography.bodyMedium, color = LocalShades.current.muted)

@Composable
private fun Said(text: String, color: Color = LocalShades.current.text) = Text(text, style = MaterialTheme.typography.bodyLarge, color = color)

@Composable
private fun Head(text: String) = Text(text, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium, color = LocalShades.current.text)

@Composable
private fun Panel(content: @Composable () -> Unit) = Card { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { content() } }

@Composable
fun CheckScreen(checks: List<Check>, brand: Brand, night: Event?, zone: ZoneId, doing: Doing) = ListPage("Reliability check", doing.back) {
    items(checks, { it.name }) { check ->
        Panel {
            val shades = LocalShades.current
            val (word, color) = when (check.mark) {
                Mark.GOOD -> "Good" to shades.main
                Mark.BAD -> "Needs fixing" to shades.bad
                Mark.UNSURE -> "Can't tell" to shades.warn
            }
            Head(check.name)
            Text(word, color = color, style = MaterialTheme.typography.labelLarge)
            Said(check.about)
            if (check.mark != Mark.GOOD && check.fix != null) BigButton(check.button!!) { doing.fix(check) }
        }
    }
    item { SectionTitle("Your phone: ${brand.name}", Modifier.padding(top = 12.dp)) }
    item { Small("Apps can't read these settings, so check them yourself. Names can differ a little between phones, and a phone update can change them back.") }
    item {
        Panel {
            brand.steps.forEachIndexed { at, step -> Said("${at + 1}. $step") }
            BigButton("Hygieia's app settings", onClick = doing.appSettings)
            QuietButton("More help (website)") { doing.moreHelp(brand) }
        }
    }
    item { SectionTitle("Try it", Modifier.padding(top = 12.dp)) }
    item {
        Panel {
            Head("Ring in 1 minute")
            Said("Tap, lock the phone and wait. It should ring over the lock screen.")
            BigButton("Start", onClick = doing.testInAMinute)
        }
    }
    item {
        Panel {
            Head("Overnight")
            Said("Wakes the phone at 04:00 without a sound and notes how late it was. Look here in the morning.")
            if (night != null) Text("${exact(night.at, zone)}: ${night.words(zone)}", color = LocalShades.current.main, style = MaterialTheme.typography.labelLarge)
            BigButton("Test tonight", onClick = doing.testOvernight)
        }
    }
    item { SettingRow("Test alarms", "Alarms with no medicine, to see how your phone behaves", onClick = doing.openTests) }
    item { SettingRow("Alarm log", "When each alarm was due and when it rang", onClick = doing.openLog) }
    item { SectionTitle("What no app can fix", Modifier.padding(top = 12.dp)) }
    item { Said("Force stop, in the phone's app settings, removes every alarm until you open Hygieia again. A phone that's switched off can't ring either. Hygieia shows what was missed when it's next running.") }
}

/** Alarms from the first version, still handy for finding out whether a phone can be trusted. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TestsScreen(alarms: List<Alarm>, doing: Doing) {
    var adding by remember { mutableStateOf(false) }
    ListPage("Test alarms", doing.back) {
        item { Small("These behave just like a medicine's alarm. Delete them when you're done.") }
        if (alarms.isEmpty()) item { Said("None set.") }
        items(alarms, { it.id }) { alarm ->
            Card {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(alarm.words(), Modifier.weight(1f), color = LocalShades.current.text, style = MaterialTheme.typography.titleMedium)
                    RoundButton(Glyph.DELETE, "Delete") { doing.delete(alarm) }
                }
            }
        }
        item {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                BigButton("Add a test alarm", glyph = Glyph.PLUS) { adding = true }
                QuietButton("Ring in 1 minute", onClick = doing.testInAMinute)
            }
        }
    }
    if (adding) {
        val start = LocalTime.now().plusMinutes(5)
        PickTime("Ring every day at", minuteOf(start), { adding = false }) {
            adding = false
            doing.add(LocalTime.of(it / 60, it % 60), Loudness.LOUD, true)
        }
    }
}

@Composable
fun LogScreen(events: List<Event>, zone: ZoneId, doing: Doing) = ListPage("Alarm log", doing.back) {
    item { Small("When each alarm was due, when it rang and what you answered. It has no medicine names. Sharing sends this list, your phone's model and its Android version.") }
    if (events.isNotEmpty()) item { BigButton("Share", onClick = doing.share) } else item { Said("Nothing yet.") }
    items(events.asReversed(), { it.number }) { event ->
        Column {
            Small(exact(event.at, zone))
            Said(event.words(zone), if (event.what in BAD) LocalShades.current.bad else LocalShades.current.text)
        }
    }
}

private val BAD = setOf(What.MISSED, What.UNCONFIRMED, What.REPLACED, What.PROBLEM)

/** What shows over the lock screen. [names] is empty until the phone is unlocked, or if they're hidden. */
@Composable
fun RingScreen(groups: List<Group>, names: Map<Long, Named>, unlocked: Boolean, now: Long, zone: ZoneId, onAnswer: (Long, Answer) -> Unit, onSnooze: (Long) -> Unit) {
    val shades = LocalShades.current
    val soft = Color.White.copy(alpha = 0.94f)
    val edges = WindowInsets.safeDrawing.asPaddingValues()
    Column(
        Modifier.fillMaxSize().background(shades.bg).background(shades.shadedGradient).verticalScroll(rememberScrollState()).padding(edges).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        for (group in groups) {
            Spacer(Modifier.height(28.dp))
            CapsuleUpsilon(Modifier.size(110.dp))
            Spacer(Modifier.height(12.dp))
            Text("Due at", color = soft, style = MaterialTheme.typography.titleLarge)
            Text(nearClock(group.at, now, zone), color = Color.White, style = MaterialTheme.typography.displayLarge, textAlign = TextAlign.Center)
            Spacer(Modifier.height(10.dp))
            val doses = group.dues.filter { it.dose }
            val known = doses.mapNotNull { names[it.alarm] }
            when {
                doses.isEmpty() -> Text("Test alarm", color = Color.White, style = MaterialTheme.typography.titleLarge)
                known.size == doses.size -> for (one in known) Text("${one.name}, ${one.amount}", color = Color.White, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
                else -> {
                    Text(if (doses.size == 1) "1 medicine" else "${doses.size} medicines", color = Color.White, style = MaterialTheme.typography.titleLarge)
                    if (!unlocked) Text("Unlock your phone to see which", color = soft, style = MaterialTheme.typography.bodyLarge)
                }
            }
            Spacer(Modifier.height(36.dp))
            val tall = Modifier.fillMaxWidth().heightIn(min = 72.dp)
            CardButton("Taken", strong = true, tall) { onAnswer(group.at, Answer.TAKEN) }
            Spacer(Modifier.height(14.dp))
            CardButton("Remind me in 10 minutes", strong = false, tall) { onSnooze(group.at) }
            Spacer(Modifier.height(14.dp))
            CardButton("Skip", strong = false, tall) { onAnswer(group.at, Answer.SKIPPED) }
        }
        Spacer(Modifier.height(24.dp))
        Text("A volume button stops the sound. It doesn't count as an answer, so this stays not confirmed until you choose.", color = soft, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
    }
}
