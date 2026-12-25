package io.github.itzaeksia.hygieia

import android.app.Application
import android.os.Build
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.itzaeksia.hygieia.alarm.Check
import io.github.itzaeksia.hygieia.alarm.Mark
import io.github.itzaeksia.hygieia.alarm.health
import io.github.itzaeksia.hygieia.data.HygieiaDatabase
import io.github.itzaeksia.hygieia.data.Settings
import io.github.itzaeksia.hygieia.engine.Answer
import io.github.itzaeksia.hygieia.medicine.Course
import io.github.itzaeksia.hygieia.medicine.Draft
import io.github.itzaeksia.hygieia.medicine.Line
import io.github.itzaeksia.hygieia.medicine.Medicine
import io.github.itzaeksia.hygieia.medicine.Part
import io.github.itzaeksia.hygieia.medicine.Planner
import io.github.itzaeksia.hygieia.medicine.Record
import io.github.itzaeksia.hygieia.medicine.Said
import io.github.itzaeksia.hygieia.medicine.Status
import io.github.itzaeksia.hygieia.medicine.StepDraft
import io.github.itzaeksia.hygieia.medicine.TimeDraft
import io.github.itzaeksia.hygieia.medicine.leftBehind
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

sealed interface Screen {
    data object Today : Screen
    data object Medicines : Screen
    data class Detail(val id: Long) : Screen
    data object Edit : Screen
    data object History : Screen
    data object Options : Screen
    data object Look : Screen
    data object Times : Screen
    data object Reliability : Screen
    data object Tests : Screen
    data object LogPage : Screen
}

enum class Data { LOADING, UNREADABLE, READY }

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as HygieiaApp
    private val centre = app.centre
    private var database: HygieiaDatabase? = null
    private var watching: Job? = null

    val settings = app.settings.settings
    val alarms = centre.state
    val lost = centre.lost

    var data by mutableStateOf(Data.LOADING); private set
    var courses by mutableStateOf(emptyList<Course>()); private set
    var parts by mutableStateOf(emptyList<Part>()); private set
    var records by mutableStateOf(emptyList<Record>()); private set
    var checks by mutableStateOf(emptyList<Check>()); private set
    var now by mutableStateOf(System.currentTimeMillis()); private set
    val zone: ZoneId get() = ZoneId.systemDefault()
    val today: LocalDate get() = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()

    private val stack = mutableStateListOf<Screen>(Screen.Today)
    val screen: Screen get() = stack.last()
    val canGoBack: Boolean get() = stack.size > 1 || screen != Screen.Today

    var draft by mutableStateOf<Draft?>(null)
    private var original: Draft? = null
    val draftChanged: Boolean get() = draft != original

    /** Something to tell the person, such as why a medicine can't be stopped. */
    var news by mutableStateOf<String?>(null)

    init {
        openData()
        viewModelScope.launch {
            while (isActive) {
                delay(20_000)
                now = System.currentTimeMillis()
            }
        }
    }

    fun openData() {
        watching?.cancel()
        data = Data.LOADING
        watching = viewModelScope.launch {
            val opened = app.holder.open()
            database = opened
            if (opened == null) {
                data = Data.UNREADABLE
                return@launch
            }
            combine(opened.courses().watchAll(), opened.courses().watchParts(), opened.records().watch(today.minusDays(KEPT))) { a, b, c -> Triple(a, b, c) }.collect { (all, day, written) ->
                courses = all
                parts = day
                records = written
                data = Data.READY
            }
        }
        app.keeper.soon()
    }

    fun startAgain() {
        watching?.cancel()
        app.keeper.scope.launch {
            centre.dropDoses()
            app.holder.wipe()
            openData()
        }
    }

    /** On coming back to the app. Catches up on anything missed, and sets the alarms again if the phone dropped them. */
    fun refresh() {
        now = System.currentTimeMillis()
        centre.update()
        app.keeper.soon()
        checks = health(app)
    }

    fun foundAgain() = centre.foundAgain()

    fun lookAgain() {
        checks = health(app)
    }

    /** What stands in the way of alarms, or null. */
    fun trouble(checkedOn: String): String? {
        val bad = checks.filter { it.mark == Mark.BAD }
        return when {
            bad.isNotEmpty() -> "Alarms might not reach you. Look at: ${bad.joinToString { it.name.lowercase() }}."
            checkedOn.isEmpty() -> "Run the reliability check once, so you know alarms will reach you."
            checkedOn != Build.FINGERPRINT -> "Your phone's software was updated, which can change its settings. Run the reliability check again."
            else -> null
        }
    }

    fun planner() = Planner(courses, parts, settings.value.quiet, zone)

    fun open(next: Screen) {
        if (screen != next) stack += next
        if (next == Screen.Reliability) centre.checked()
    }

    fun showTab(tab: Screen) {
        stack.clear()
        stack += tab
    }

    fun back() {
        if (stack.size > 1) stack.removeAt(stack.lastIndex) else if (screen != Screen.Today) showTab(Screen.Today)
    }

    fun change(edit: (Settings) -> Settings) {
        val before = settings.value
        app.settings.change(edit)
        val after = settings.value
        if (before.quiet != after.quiet) app.keeper.soon()
        if (before.hideNames != after.hideNames) centre.update(again = true)
    }

    fun add() = edit(Draft(start = today, steps = listOf(StepDraft(times = listOf(parts.firstOrNull()?.let { TimeDraft(minute = it.minute, partId = it.id) } ?: TimeDraft())))))

    fun edit(course: Course) = edit(Draft.of(course))

    private fun edit(new: Draft) {
        draft = new
        original = new
        open(Screen.Edit)
    }

    fun save() {
        val draft = draft ?: return
        val profile = parts.firstOrNull()?.profileId ?: return
        val course = draft.toCourse(profile, System.currentTimeMillis())
        val old = courses.firstOrNull { it.id == course.id }
        val follower = old?.let { leftBehind(it, course, courses) }
        if (follower != null) {
            news = "${follower.name} is timed from a dose this would remove or change. Change ${follower.name} first."
            return
        }
        write { it.courses().save(course) }
        back()
        this.draft = null
    }

    fun setStatus(course: Course, status: Status) {
        val changed = course.copy(medicine = course.medicine.copy(status = status))
        val follower = leftBehind(course, changed, courses)
        if (follower != null) {
            news = "${follower.name} is timed from this one. Change ${follower.name} first, or it would never be due."
            return
        }
        // Doses from while it was paused were never missed.
        val since = System.currentTimeMillis()
        val times = if (status == Status.ACTIVE) course.times.map { it.copy(since = since) } else course.times
        write { it.courses().save(changed.copy(times = times)) }
    }

    fun delete(course: Course) {
        val follower = leftBehind(course, null, courses)
        if (follower != null) {
            news = "${follower.name} is timed from this one. Change ${follower.name} first, or it would never be due."
            return
        }
        back()
        write { it.courses().delete(course.id) }
    }

    fun save(part: Part) = write { it.courses().update(part) }

    /** Saves, then sets the alarms to match. */
    private fun write(change: suspend (HygieiaDatabase) -> Unit) {
        val database = database ?: return
        app.keeper.scope.launch {
            try {
                change(database)
            } catch (_: android.database.SQLException) {
                news = "That couldn't be saved. The phone may be full."
            }
            app.keeper.sync()
        }
    }

    fun answer(at: Long, answer: Answer, only: Set<Long>? = null) {
        now = System.currentTimeMillis()
        centre.answer(at, answer, only)
    }

    fun snooze(at: Long) = centre.snooze(at)

    /** Says what happened to one dose, early, late or long after. */
    fun settle(line: Line, answer: Answer, taken: Long) {
        now = System.currentTimeMillis()
        val time = line.time
        if (time != null) centre.settle(time.id, line.day, answer, taken)
        else line.record?.let { record ->
            write { it.records().update(record.copy(said = if (answer == Answer.TAKEN) Said.TAKEN else Said.SKIPPED, taken = taken.takeIf { answer == Answer.TAKEN }, noted = now)) }
        }
    }

    /** Takes back an answer. If its time is still to come, its alarm comes back too. */
    fun undo(line: Line) {
        val record = line.record ?: return
        val due = line.due
        write { if (line.time == null || due == null || due > System.currentTimeMillis()) it.records().delete(record.id) else it.records().update(record.copy(said = Said.UNCONFIRMED, taken = null, due = due)) }
    }

    fun note(line: Line, text: String) {
        val record = line.record ?: return
        if (record.note != text.trim()) write { it.records().note(record.id, text.trim()) }
    }

    /** A dose that isn't on the schedule, or one of a medicine that's only taken when needed. */
    fun logExtra(medicine: Medicine, amount: Long, taken: Long, note: String) {
        now = System.currentTimeMillis()
        val day = Instant.ofEpochMilli(taken).atZone(zone).toLocalDate()
        write { it.records().insert(Record(medicineId = medicine.id, day = day, amount = amount, said = Said.TAKEN, taken = taken, noted = now, note = note.trim())) }
    }

    private companion object {
        /** Days of history kept on hand. All of it stays in the database. */
        const val KEPT = 90L
    }
}
