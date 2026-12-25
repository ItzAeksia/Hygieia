package io.github.itzaeksia.hygieia.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.itzaeksia.hygieia.Data
import io.github.itzaeksia.hygieia.MainViewModel
import io.github.itzaeksia.hygieia.Screen
import io.github.itzaeksia.hygieia.alarm.Sound
import io.github.itzaeksia.hygieia.alarm.brand
import io.github.itzaeksia.hygieia.data.Settings
import io.github.itzaeksia.hygieia.engine.Event
import io.github.itzaeksia.hygieia.engine.State
import io.github.itzaeksia.hygieia.engine.What
import io.github.itzaeksia.hygieia.engine.groups
import io.github.itzaeksia.hygieia.medicine.Kind
import io.github.itzaeksia.hygieia.medicine.Line
import io.github.itzaeksia.hygieia.medicine.Medicine
import io.github.itzaeksia.hygieia.medicine.Said
import io.github.itzaeksia.hygieia.medicine.Standing
import io.github.itzaeksia.hygieia.medicine.Status
import io.github.itzaeksia.hygieia.medicine.lines
import io.github.itzaeksia.hygieia.medicine.takenMoment
import io.github.itzaeksia.hygieia.theme.LocalShades

@Composable
fun HygieiaRoot(model: MainViewModel, settings: Settings, doing: Doing, history: () -> List<Event>, onPlay: (Sound) -> Unit, onLink: (String) -> Unit) {
    val shades = LocalShades.current
    val state by model.alarms.collectAsState()
    val lost by model.lost.collectAsState()
    var line by remember { mutableStateOf<Line?>(null) }
    var logging by remember { mutableStateOf<Medicine?>(null) }
    Box(Modifier.fillMaxSize().background(shades.bg).displayCutoutPadding()) {
        BackHandler(enabled = model.canGoBack, onBack = model::back)
        AnimatedContent(
            targetState = model.screen,
            transitionSpec = { (fadeIn(tween(220)) + slideInVertically(tween(260)) { it / 24 }) togetherWith fadeOut(tween(120)) },
            label = "screen",
        ) { screen ->
            when (screen) {
                // These work even if the medicines can't be opened, since they're how to find out what's wrong.
                Screen.Reliability -> CheckScreen(model.checks, brand(), remember(state.lastNumber) { history().lastOrNull { it.what == What.NIGHT } }, model.zone, doing)
                Screen.Tests -> TestsScreen(state.alarms.filter { !it.dose }, doing)
                Screen.LogPage -> LogScreen(remember(state.lastNumber) { history() }, model.zone, doing)
                else -> when (model.data) {
                    Data.LOADING -> Unit
                    Data.UNREADABLE -> UnreadableScreen(model::openData, model::startAgain) { model.open(Screen.Reliability) }
                    Data.READY -> Page(screen, model, settings, state, onPlay, onLink, { line = it }) { logging = it }
                }
            }
        }
    }
    val planner = remember(model.courses, model.parts, settings.quiet, model.zone) { model.planner() }
    line?.let { shown ->
        DoseDialog(
            shown, model.courses, model.now, model.zone, { takenMoment(it, shown.day, shown.due, System.currentTimeMillis(), planner) },
            onSettle = { answer, taken -> model.settle(shown, answer, taken) },
            onUndo = { model.undo(shown) },
            onNote = { model.note(shown, it) },
        ) { line = null }
    }
    logging?.let { medicine ->
        val taken = model.records.filter { it.medicineId == medicine.id && it.said == Said.TAKEN }
        LogDialog(
            medicine, taken.filter { it.day == model.today }.mapNotNull { it.taken }, taken.mapNotNull { it.taken }.maxOrNull(), model.now, model.zone,
            { takenMoment(it, model.today, System.currentTimeMillis(), System.currentTimeMillis(), planner) }, { amount, at, note -> model.logExtra(medicine, amount, at, note) },
        ) { logging = null }
    }
    if (lost) Tell("Your alarms couldn't be read", "The file that lets alarms ring before you unlock the phone was damaged. Your medicines are safe and their alarms have been set again. Any test alarms are gone.", model::foundAgain)
    model.news?.let { Tell("Not saved", it) { model.news = null } }
}

@Composable
private fun Page(screen: Screen, model: MainViewModel, settings: Settings, state: State, onPlay: (Sound) -> Unit, onLink: (String) -> Unit, onLine: (Line) -> Unit, onLog: (Medicine) -> Unit) {
    val planner = remember(model.courses, model.parts, settings.quiet, model.zone) { model.planner() }
    val today = remember(planner, model.records, state, model.now) { lines(model.today, model.courses, planner, model.records, state, model.now) }
    val tomorrow = remember(planner, model.records, state, model.now) { lines(model.today.plusDays(1), model.courses, planner, model.records, state, model.now) }
    val last = remember(model.records) { model.records.filter { it.said == Said.TAKEN && it.taken != null }.groupBy { it.medicineId }.mapValues { (_, all) -> all.maxOf { it.taken!! } } }
    when (screen) {
        Screen.Today, Screen.Medicines -> Tabs(screen, model::showTab, model::add) { space ->
            if (screen == Screen.Today) TodayScreen(
                Today(
                    today, state.groups(), model.courses, model.parts,
                    model.courses.filter { it.medicine.kind == Kind.NEEDED && it.medicine.status == Status.ACTIVE }.map { it.medicine to last[it.id] },
                    (today + tomorrow).filter { it.standing == Standing.COMING }.minByOrNull { it.due!! },
                    model.trouble(state.checkedOn), model.now, model.zone,
                ),
                space, model::add, model::answer, model::snooze, onLine, onLog, { model.open(Screen.History) }, { model.open(Screen.Options) }, { model.open(Screen.Reliability) },
            ) else MedicinesScreen(model.courses, model.parts, model.today, space, { model.open(Screen.Detail(it)) }, model::add)
        }
        is Screen.Detail -> {
            // Kept while the page slides away after being deleted.
            val found = model.courses.firstOrNull { it.id == screen.id }
            var kept by remember { mutableStateOf(found) }
            if (found != null && found != kept) kept = found
            kept?.let { course ->
                val recent = remember(model.records, today, course) {
                    (0L..13L).flatMap { back -> (if (back == 0L) today else lines(model.today.minusDays(back), model.courses, planner, model.records, state, model.now)).asReversed() }
                        .filter { it.medicine.id == course.id && it.standing != Standing.COMING && it.standing != Standing.FOLLOWS }
                }
                DetailScreen(
                    course, model.courses, model.parts, recent, (today + tomorrow).firstOrNull { it.medicine.id == course.id && it.standing == Standing.COMING }, model.today, model.now, model.zone,
                    model::back, { model.edit(course) }, { onLog(course.medicine) }, onLine, { model.setStatus(course, it) }, { model.delete(course) },
                )
            }
        }
        Screen.Edit -> model.draft?.let { draft ->
            EditScreen(draft, model.draftChanged, model.courses, model.parts, model.today, settings.quietOn, { model.draft = it }, onPlay, model::save, model::back)
        }
        Screen.History -> HistoryScreen(
            remember(model.records, today) {
                (0L..60L).map { model.today.minusDays(it) }.map { day ->
                    day to (if (day == model.today) today else lines(day, model.courses, planner, model.records, state, model.now)).filter { it.standing != Standing.COMING && it.standing != Standing.FOLLOWS }
                }.filter { it.second.isNotEmpty() }
            },
            model.courses, model.today, model.now, model.zone, onLine, model::back,
        )
        Screen.Options -> OptionsScreen(settings, model.parts, model.trouble(state.checkedOn), model::change, { model.open(Screen.Look) }, { model.open(Screen.Times) }, { model.open(Screen.Reliability) }, onLink, model::back)
        Screen.Look -> LookScreen(settings, model::change, model::back)
        Screen.Times -> TimesScreen(settings, model.parts, model::change, model::save, model::back)
        Screen.Reliability, Screen.Tests, Screen.LogPage -> Unit
    }
}

/** The two main pages, with a floating bar that holds the add button. */
@Composable
fun Tabs(tab: Screen, onTab: (Screen) -> Unit, onAdd: () -> Unit, content: @Composable (PaddingValues) -> Unit) {
    val shades = LocalShades.current
    val gestures = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    Box(Modifier.fillMaxSize()) {
        content(PaddingValues(bottom = gestures + 108.dp))
        Row(
            Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 12.dp)
                .shadow(14.dp, CircleShape).clip(CircleShape).background(shades.raised).border(1.dp, shades.line, CircleShape).padding(7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Tab(Glyph.HOME, "Today", tab == Screen.Today) { onTab(Screen.Today) }
            Box(
                Modifier.size(58.dp).clip(CircleShape).background(shades.shadedGradient).clickable(role = Role.Button, onClick = onAdd),
                contentAlignment = Alignment.Center,
            ) { GlyphIcon(Glyph.PLUS, Color.White, size = 28.dp, says = "Add a medicine or vitamin") }
            Tab(Glyph.PILL, "Medicines", tab == Screen.Medicines) { onTab(Screen.Medicines) }
        }
    }
}

@Composable
private fun Tab(glyph: Glyph, label: String, on: Boolean, onClick: () -> Unit) {
    val shades = LocalShades.current
    val colour by animateColorAsState(if (on) shades.main else shades.muted, label = "tab")
    Column(
        Modifier.widthIn(min = 96.dp).clip(CircleShape).selectable(on, role = Role.Tab, onClick = onClick).padding(horizontal = 8.dp, vertical = 7.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        GlyphIcon(glyph, colour)
        Text(label, color = colour, style = MaterialTheme.typography.labelSmall, maxLines = 1)
    }
}

@Composable
private fun Tell(title: String, about: String, onClose: () -> Unit) {
    val shades = LocalShades.current
    AlertDialog(
        onDismissRequest = onClose,
        confirmButton = { TextButton(onClick = onClose) { Text("OK", style = MaterialTheme.typography.labelLarge) } },
        title = { Text(title, style = MaterialTheme.typography.headlineSmall) },
        text = { Text(about, style = MaterialTheme.typography.bodyLarge) },
        containerColor = shades.surface, titleContentColor = shades.text, textContentColor = shades.muted,
    )
}

@Composable
fun UnreadableScreen(onRetry: () -> Unit, onStartAgain: () -> Unit, onCheck: () -> Unit) {
    val shades = LocalShades.current
    var asking by remember { mutableStateOf(false) }
    Column(
        Modifier.fillMaxSize().systemBarsPadding().verticalScroll(rememberScrollState()).padding(28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterVertically),
    ) {
        Text("Hygieia can't unlock your medicines", color = shades.text, style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
        Text(
            "They're still on this phone, but the key that unlocks them couldn't be read. Restarting your phone sometimes fixes this.",
            color = shades.muted, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center,
        )
        Text(
            "Alarms that were already set will keep ringing for up to a month, but without names. Use the labels on your medicines until this is fixed.",
            color = shades.warn, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center,
        )
        BigButton("Try again", onClick = onRetry)
        QuietButton("Reliability check", onClick = onCheck)
        QuietButton("Delete everything and start again", colour = shades.bad) { asking = true }
    }
    if (asking) Ask("Delete everything?", "Every medicine, its alarms and its history will be gone for good.", "Delete everything", "Keep it", { asking = false }) {
        asking = false
        onStartAgain()
    }
}
