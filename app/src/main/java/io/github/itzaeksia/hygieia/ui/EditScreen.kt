package io.github.itzaeksia.hygieia.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.github.itzaeksia.hygieia.alarm.Sound
import io.github.itzaeksia.hygieia.engine.Loudness
import io.github.itzaeksia.hygieia.medicine.Course
import io.github.itzaeksia.hygieia.medicine.Draft
import io.github.itzaeksia.hygieia.medicine.Form
import io.github.itzaeksia.hygieia.medicine.Kind
import io.github.itzaeksia.hygieia.medicine.Part
import io.github.itzaeksia.hygieia.medicine.PillColour
import io.github.itzaeksia.hygieia.medicine.PillShape
import io.github.itzaeksia.hygieia.medicine.StepDraft
import io.github.itzaeksia.hygieia.medicine.TimeDraft
import io.github.itzaeksia.hygieia.medicine.minuteWords
import io.github.itzaeksia.hygieia.medicine.words
import io.github.itzaeksia.hygieia.theme.LocalShades
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Choices(content: @Composable () -> Unit) = FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { content() }

@Composable
private fun Part(title: String, content: @Composable () -> Unit) = Column(Modifier.fillMaxWidth().animateContentSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
    SectionTitle(title)
    content()
}

@Composable
fun EditScreen(
    draft: Draft, changed: Boolean, courses: List<Course>, parts: List<Part>, today: LocalDate, quietOn: Boolean,
    onChange: (Draft) -> Unit, onPlay: (Sound) -> Unit, onSave: () -> Unit, onClose: () -> Unit,
) {
    val shades = LocalShades.current
    var tried by rememberSaveable { mutableStateOf(false) }
    var leaving by rememberSaveable { mutableStateOf(false) }
    var picking by rememberSaveable { mutableStateOf<String?>(null) }
    val close = { if (changed) leaving = true else onClose() }
    BackHandler(onBack = close)
    val error = draft.firstError(parts)

    Column(Modifier.fillMaxSize().imePadding()) {
        TopBar(if (draft.id == 0L) "Add a medicine or vitamin" else "Edit ${draft.name}", close)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(22.dp)) {
            Column {
                Field("Name", draft.name, { onChange(draft.copy(name = it)) }, error = draft.nameError.takeIf { tried }, capitals = KeyboardCapitalization.Words)
                Field("Strength (optional)", draft.strength, { onChange(draft.copy(strength = it)) }, hint = "As it is on the box, such as 500 mg")
            }
            Part("What it is") {
                Choices { for (form in Form.entries) Pill(form.label, form == draft.form, glyph = form.glyph) { onChange(draft.copy(form = form, unit = form.units.first())) } }
                if (draft.form.units.size > 1) {
                    Label("Counted in")
                    Choices { for (unit in draft.form.units) Pill(unit.many, unit == draft.unit) { onChange(draft.copy(unit = unit)) } }
                }
                Looks(draft, onChange)
            }
            Schedule(draft, courses, parts, tried, onChange)
            Part("Dates") {
                Label("First day")
                DateRow(draft.start, today) { picking = "start" }
                if (draft.end != null) {
                    Label("Last day")
                    DateRow(draft.end, today, warn = draft.end < draft.start) { picking = "end" }
                    QuietButton("No last day", glyph = Glyph.CLOSE) { onChange(draft.copy(end = null)) }
                } else QuietButton("Add a last day", glyph = Glyph.PLUS) { picking = "end" }
            }
            if (draft.kind != Kind.NEEDED) Part("Reminder") {
                Switcher(listOf(Loudness.LOUD to "Loud", Loudness.VIBRATE to "Vibrate", Loudness.GENTLE to "Gentle"), draft.loudness, Modifier.fillMaxWidth()) { onChange(draft.copy(loudness = it)) }
                Text(
                    when (draft.loudness) {
                        Loudness.LOUD -> "Rings over the lock screen at your alarm volume until you answer. It starts quietly."
                        Loudness.VIBRATE -> "Opens over the lock screen and vibrates, without a sound."
                        else -> "A notification with one sound, repeated if you don't answer."
                    },
                    color = shades.muted, style = MaterialTheme.typography.bodyMedium,
                )
                if (draft.loudness == Loudness.LOUD) Choices {
                    for (sound in Sound.entries) Pill(sound.label, sound.ordinal == draft.sound, glyph = Glyph.SOUND) {
                        onChange(draft.copy(sound = sound.ordinal))
                        onPlay(sound)
                    }
                }
                SwitchRow("Its time can move", if (quietOn) "If it falls in quiet hours, it waits until they end" else "Lets quiet hours move it, once you turn them on in Settings", draft.movable) { onChange(draft.copy(movable = it)) }
            }
            Field("Notes (optional)", draft.notes, { onChange(draft.copy(notes = it)) }, hint = "Such as take with food", lines = 2, capitals = KeyboardCapitalization.Sentences)
            Box(Modifier.padding(bottom = 4.dp))
        }
        Column(Modifier.fillMaxWidth().background(shades.bg).navigationBarsPadding().padding(horizontal = 16.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            // Read back in full, so it can be checked against the label before saving.
            if (error == null) Text(remember(draft, parts, courses) { draft.toCourse(0, 0).words(parts, courses) }, color = shades.muted, style = MaterialTheme.typography.bodyMedium, maxLines = 4)
            else if (tried) Text(error, color = shades.bad, style = MaterialTheme.typography.labelLarge)
            BigButton("Save", Modifier.fillMaxWidth(), Glyph.CHECK) {
                tried = true
                if (error == null) onSave()
            }
        }
    }
    if (leaving) Ask("Leave without saving?", "What you've typed will be lost.", "Leave", "Keep editing", { leaving = false }) {
        leaving = false
        onClose()
    }
    when (picking) {
        "start" -> PickDate(draft.start, { picking = null }) { onChange(draft.copy(start = it)) }
        "end" -> PickDate(draft.end ?: maxOf(draft.start, today).plusDays(6), { picking = null }) { onChange(draft.copy(end = it)) }
    }
}

/** Shape and colour, so the right pill is easy to spot. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Looks(draft: Draft, onChange: (Draft) -> Unit) {
    val pill = draft.form == Form.TABLET || draft.form == Form.CAPSULE
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        MedicineTile(draft.form, draft.shape, draft.colour, draft.second, 72.dp)
        Text(if (pill) "Match it to the real one" else "Pick a colour to tell it apart", color = LocalShades.current.muted, style = MaterialTheme.typography.bodyMedium)
    }
    if (draft.form == Form.TABLET) Choices { for (shape in PillShape.entries) Pill(shape.label, shape == draft.shape) { onChange(draft.copy(shape = shape)) } }
    Dots(if (pill) "Colour" else "Colour", draft.colour) { onChange(draft.copy(colour = it)) }
    if (pill) {
        SwitchRow("Two colours", "One for each half", draft.second != null) { on -> onChange(draft.copy(second = if (on) PillColour.entries.first { it != draft.colour } else null)) }
        if (draft.second != null) Dots("Other half", draft.second) { onChange(draft.copy(second = it)) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Dots(label: String, chosen: PillColour, onPick: (PillColour) -> Unit) {
    val shades = LocalShades.current
    Label(label)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        for (colour in PillColour.entries) {
            val on = colour == chosen
            Box(
                Modifier.size(48.dp).clip(CircleShape).border(if (on) 3.dp else 0.dp, if (on) shades.main else Color.Transparent, CircleShape)
                    .selectable(on, role = Role.RadioButton) { onPick(colour) }.semantics { contentDescription = "$label, ${colour.label}" }.padding(7.dp)
                    .clip(CircleShape).background(Color(colour.colour)).border(1.dp, shades.line, CircleShape),
            )
        }
    }
}

@Composable
private fun Schedule(draft: Draft, courses: List<Course>, parts: List<Part>, tried: Boolean, onChange: (Draft) -> Unit) = Part("When to take it") {
    val shades = LocalShades.current
    // A dose can follow any other that has a time of its own and doesn't change over time.
    val firsts = courses.filter { it.id != draft.id && it.medicine.kind != Kind.AFTER && it.medicine.kind != Kind.NEEDED && it.steps.isEmpty() && it.medicine.status == io.github.itzaeksia.hygieia.medicine.Status.ACTIVE }
    Choices { for (kind in Kind.entries) if (kind != Kind.AFTER || firsts.isNotEmpty() || draft.kind == Kind.AFTER) Pill(kind.label, kind == draft.kind) { onChange(draft.copy(kind = kind)) } }
    when (draft.kind) {
        Kind.DAYS -> Choices {
            for (day in DayOfWeek.entries) {
                val bit = 1 shl (day.value - 1)
                Pill(day.getDisplayName(TextStyle.SHORT, Locale.UK), draft.days and bit != 0, tick = true) { onChange(draft.copy(days = draft.days xor bit)) }
            }
        }
        Kind.EVERY -> Field("Every how many days", draft.every, { onChange(draft.copy(every = it)) }, error = draft.everyError.takeIf { tried }, hint = "2 means every other day, counted from the first day", keyboard = KeyboardType.Number)
        Kind.CYCLE -> Column {
            Field("Days on", draft.daysOn, { onChange(draft.copy(daysOn = it)) }, error = draft.cycleError.takeIf { tried }, keyboard = KeyboardType.Number)
            Field("Days off", draft.daysOff, { onChange(draft.copy(daysOff = it)) }, hint = "Counted from the first day, which can be in the past", keyboard = KeyboardType.Number)
        }
        else -> Unit
    }
    when (draft.kind) {
        Kind.NEEDED -> Field("Usual amount (${draft.unit.many})", draft.usual, { onChange(draft.copy(usual = it)) }, error = draft.amountError(draft.usual).takeIf { tried }, hint = "You can change it each time you log one")
        Kind.AFTER -> {
            Label("After which dose")
            for (first in firsts) for (time in first.times) {
                val minute = time.partId?.let { id -> parts.firstOrNull { it.id == id }?.minute } ?: time.minute
                Pill("${first.medicine.name}, ${minuteWords(minute)}", time.id == draft.after) { onChange(draft.copy(after = time.id)) }
            }
            Field("Minutes after it's taken", draft.gap, { onChange(draft.copy(gap = it)) }, error = draft.gapError.takeIf { tried }, keyboard = KeyboardType.Number)
            Field("Amount (${draft.unit.many})", draft.followAmount, { onChange(draft.copy(followAmount = it)) }, error = draft.amountError(draft.followAmount).takeIf { tried })
            Text("If the first one is skipped or not confirmed, Hygieia tells you this one is waiting. It never guesses a time.", color = shades.muted, style = MaterialTheme.typography.bodyMedium)
        }
        else -> {
            SwitchRow("The dose changes over time", "Such as 2 a day for a week, then 1. Copy it exactly from the label.", draft.changing) { on ->
                val steps = if (on && draft.steps.size == 1) draft.steps + StepDraft(times = draft.steps[0].times.map { it.copy(id = io.github.itzaeksia.hygieia.medicine.newId(), since = 0) }) else draft.steps
                onChange(draft.copy(changing = on, steps = steps))
            }
            val shown = if (draft.changing) draft.steps else draft.steps.take(1)
            for ((place, step) in shown.withIndex()) {
                // A value, not a function: Compose can hold on to an old copy of a local function, and the draft in it.
                val put: (StepDraft) -> kotlin.Unit = { new -> onChange(draft.copy(steps = draft.steps.mapIndexed { at, old -> if (at == place) new else old })) }
                if (draft.changing) Card {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(if (place == 0) "First" else "Then", color = shades.main, style = MaterialTheme.typography.titleMedium)
                        Field(
                            "For how many days", step.days, { put(step.copy(days = it)) }, error = draft.stepError(place).takeIf { tried },
                            hint = if (place == draft.steps.lastIndex) "Leave empty to carry on" else null, keyboard = KeyboardType.Number,
                        )
                        Times(step, draft, parts, tried, put)
                        if (draft.steps.size > 1) QuietButton("Remove this part", glyph = Glyph.DELETE, colour = shades.bad) { onChange(draft.copy(steps = draft.steps.filterIndexed { at, _ -> at != place })) }
                    }
                } else Times(step, draft, parts, tried, put)
            }
            if (draft.changing) QuietButton("Add what comes next", glyph = Glyph.PLUS) {
                onChange(draft.copy(steps = draft.steps + StepDraft(times = draft.steps.last().times.map { it.copy(id = io.github.itzaeksia.hygieia.medicine.newId(), since = 0) })))
            }
        }
    }
}

@Composable
private fun Times(step: StepDraft, draft: Draft, parts: List<Part>, tried: Boolean, onStep: (StepDraft) -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
    val shades = LocalShades.current
    var picking by remember { mutableStateOf<Long?>(null) }
    for (time in step.times) {
        val put: (TimeDraft) -> kotlin.Unit = { new -> onStep(step.copy(times = step.times.map { if (it.id == time.id) new else it })) }
        Column(Modifier.fillMaxWidth().clip(CardShape).border(1.dp, shades.line, CardShape).padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Choices {
                for (part in parts) Pill("${part.name} ${minuteWords(part.minute)}", part.id == time.partId) { put(time.copy(partId = part.id, minute = part.minute)) }
                Pill(if (time.partId == null) minuteWords(time.minute) else "Other time", time.partId == null, glyph = Glyph.CLOCK) { picking = time.id }
            }
            Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Field("Amount (${draft.unit.many})", time.amount, { put(time.copy(amount = it)) }, Modifier.weight(1f), error = draft.amountError(time.amount).takeIf { tried || time.amount.isNotBlank() })
                if (step.times.size > 1) RoundButton(Glyph.DELETE, "Remove this time", Modifier.padding(top = 12.dp)) { onStep(step.copy(times = step.times.filter { it.id != time.id })) }
            }
        }
        if (picking == time.id) PickTime("What time?", time.minute, { picking = null }) {
            put(time.copy(minute = it, partId = null))
            picking = null
        }
    }
    QuietButton("Add another time", glyph = Glyph.PLUS) {
        val free = parts.firstOrNull { part -> step.times.none { it.partId == part.id || it.partId == null && it.minute == part.minute } }
        val last = step.times.lastOrNull()
        onStep(step.copy(times = step.times + TimeDraft(minute = free?.minute ?: ((last?.minute ?: 480) + 60) % 1440, partId = free?.id, amount = last?.amount ?: "1")))
    }
}
