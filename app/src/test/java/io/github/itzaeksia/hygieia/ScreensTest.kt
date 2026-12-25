package io.github.itzaeksia.hygieia

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.itzaeksia.hygieia.alarm.Check
import io.github.itzaeksia.hygieia.alarm.Mark
import io.github.itzaeksia.hygieia.alarm.Named
import io.github.itzaeksia.hygieia.alarm.brand
import io.github.itzaeksia.hygieia.data.ReadingFont
import io.github.itzaeksia.hygieia.data.Settings
import io.github.itzaeksia.hygieia.engine.Answer
import io.github.itzaeksia.hygieia.engine.Due
import io.github.itzaeksia.hygieia.engine.Event
import io.github.itzaeksia.hygieia.engine.Loudness
import io.github.itzaeksia.hygieia.engine.State
import io.github.itzaeksia.hygieia.engine.What
import io.github.itzaeksia.hygieia.engine.groups
import io.github.itzaeksia.hygieia.medicine.Course
import io.github.itzaeksia.hygieia.medicine.DoseTime
import io.github.itzaeksia.hygieia.medicine.Draft
import io.github.itzaeksia.hygieia.medicine.Form
import io.github.itzaeksia.hygieia.medicine.Kind
import io.github.itzaeksia.hygieia.medicine.Measure
import io.github.itzaeksia.hygieia.medicine.Medicine
import io.github.itzaeksia.hygieia.medicine.Part
import io.github.itzaeksia.hygieia.medicine.PillColour
import io.github.itzaeksia.hygieia.medicine.PillShape
import io.github.itzaeksia.hygieia.medicine.Planner
import io.github.itzaeksia.hygieia.medicine.Record
import io.github.itzaeksia.hygieia.medicine.Said
import io.github.itzaeksia.hygieia.medicine.Standing
import io.github.itzaeksia.hygieia.medicine.lines
import io.github.itzaeksia.hygieia.theme.HygieiaTheme
import io.github.itzaeksia.hygieia.theme.LocalShades
import io.github.itzaeksia.hygieia.theme.Palette
import io.github.itzaeksia.hygieia.ui.CheckScreen
import io.github.itzaeksia.hygieia.ui.DetailScreen
import io.github.itzaeksia.hygieia.ui.Doing
import io.github.itzaeksia.hygieia.ui.DoseDialog
import io.github.itzaeksia.hygieia.ui.EditScreen
import io.github.itzaeksia.hygieia.ui.HistoryScreen
import io.github.itzaeksia.hygieia.ui.LogDialog
import io.github.itzaeksia.hygieia.ui.LogScreen
import io.github.itzaeksia.hygieia.ui.LookScreen
import io.github.itzaeksia.hygieia.ui.MedicinesScreen
import io.github.itzaeksia.hygieia.ui.OptionsScreen
import io.github.itzaeksia.hygieia.ui.RingScreen
import io.github.itzaeksia.hygieia.ui.Tabs
import io.github.itzaeksia.hygieia.ui.TestsScreen
import io.github.itzaeksia.hygieia.ui.TimesScreen
import io.github.itzaeksia.hygieia.ui.Today
import io.github.itzaeksia.hygieia.ui.TodayScreen
import io.github.itzaeksia.hygieia.ui.UnreadableScreen
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.LocalDate
import java.time.ZoneId
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w412dp-h892dp-xhdpi", application = android.app.Application::class)
class ScreensTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private val zone = ZoneId.of("Europe/London")
    private val eight = 1_798_099_200_000L // 24 December 2026, 08:00
    private val hour = 3_600_000L
    private val day = LocalDate.of(2026, 12, 24)
    private val parts = listOf(Part(1, 1, "Morning", 480), Part(2, 1, "Lunchtime", 780), Part(3, 1, "Evening", 1080), Part(4, 1, "Bedtime", 1320))

    // Made-up names, so no picture looks like advice about a real medicine.
    private fun course(id: Long, name: String, vararg times: DoseTime, change: Medicine.() -> Medicine = { this }) =
        Course(Medicine(id, 1, name, start = day.minusDays(20)).change(), times.toList(), emptyList())
    private val courses = listOf(
        course(1, "Examplin", DoseTime(10, 1, partId = 1), DoseTime(11, 1, partId = 3)) { copy(strength = "500 mg", colour = PillColour.WHITE, shape = PillShape.OVAL) },
        course(2, "Placebex", DoseTime(20, 2, partId = 1, amount = 1_500)) { copy(form = Form.CAPSULE, unit = Measure.CAPSULE, colour = PillColour.PINK, second = PillColour.BLUE, strength = "20 mg") },
        course(3, "Samplol", DoseTime(30, 3, after = 10, gap = 30)) { copy(kind = Kind.AFTER, colour = PillColour.YELLOW) },
        course(4, "Demolyn", DoseTime(40, 4, partId = 4, amount = 5_000)) { copy(form = Form.LIQUID, unit = Measure.ML, colour = PillColour.ORANGE, loudness = Loudness.GENTLE) },
        course(5, "Testalin") { copy(kind = Kind.NEEDED, form = Form.INHALER, unit = Measure.PUFF, colour = PillColour.BLUE) },
    )
    private val ringing = State(dues = listOf(10L, 20L).map { Due(it, eight, Loudness.LOUD, 1, eight + 300_000, eight + 600_000, dose = true, day = day) })
    private val planner = Planner(courses, parts, null, zone)
    private val names = mapOf(10L to Named("Examplin", "1 tablet", 1), 20L to Named("Placebex", "1.5 capsules", 2))
    private val earlier = listOf(
        Record(1, 1, 10, day, eight, 1_000, Said.TAKEN, eight + 240_000, eight + 240_000), Record(2, 2, 20, day, eight, 1_500, Said.UNCONFIRMED, null, eight),
        Record(3, 1, 11, day.minusDays(1), eight - 14 * hour, 1_000, Said.SKIPPED, null, eight), Record(4, 5, null, day.minusDays(1), null, 2_000, Said.TAKEN, eight - 20 * hour, eight, "Felt shaky"),
    )

    private fun show(name: String, settings: Settings = Settings(followPhone = false), content: @Composable () -> Unit) {
        rule.setContent { HygieiaTheme(settings, settings.palette(true)) { Box(Modifier.fillMaxSize().background(LocalShades.current.bg)) { content() } } }
        save(name)
    }

    private fun save(name: String) {
        rule.waitForIdle()
        val view = rule.activity.window.decorView
        val picture = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        rule.runOnUiThread { view.draw(Canvas(picture)) }
        File("build/screens").apply { mkdirs() }.resolve("$name.png").outputStream().use { picture.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun big(palette: Palette = Palette.NIGHT) = Settings(followPhone = false, single = palette, textScale = 1.6f)
    private fun theme(palette: Palette) = Settings(followPhone = false, single = palette)

    @Composable
    private fun TodayPage(state: State, now: Long, records: List<Record> = emptyList(), of: List<Course> = courses, trouble: String? = null, onAnswer: (Long, Answer, Set<Long>?) -> Unit = { _, _, _ -> }) {
        val lines = lines(day, of, planner, records, state, now)
        Tabs(Screen.Today, {}, {}) { space ->
            TodayScreen(
                Today(lines, state.groups(), of, parts, of.filter { it.medicine.kind == Kind.NEEDED }.map { it.medicine to eight - 20 * hour }, lines.firstOrNull { it.standing == Standing.COMING }, trouble, now, zone),
                space, {}, onAnswer, {}, {}, {}, {}, {}, {},
            )
        }
    }

    @Test fun todayRinging() = show("today-ringing") { TodayPage(ringing, eight) }
    @Test fun todayLater() = show("today-later") { TodayPage(State(), eight + 2 * hour, earlier, trouble = "Alarms might not reach you. Look at: battery limits.") }
    @Test fun todayLight() = show("today-light", theme(Palette.LIGHT)) { TodayPage(State(), eight + 2 * hour, earlier) }
    @Test fun todayIris() = show("today-iris", theme(Palette.IRIS)) { TodayPage(ringing, eight) }
    @Test fun todayLarge() = show("today-large", big()) { TodayPage(ringing, eight) }
    @Test fun todayEmpty() = show("today-empty") { TodayPage(State(), eight, of = emptyList()) }

    @Test
    fun answeringOnlySome() {
        var got: Triple<Long, Answer, Set<Long>?>? = null
        show("today-some") { TodayPage(ringing, eight) { at, answer, only -> got = Triple(at, answer, only) } }
        rule.onAllNodesWithText("Placebex").onFirst().performClick()
        rule.onNodeWithText("Took 1 of 2").performClick()
        assertEquals(Triple(eight, Answer.TAKEN, setOf(10L)), got)
    }

    @Test
    fun ringingPage() {
        val answers = mutableListOf<Answer>()
        show("ringing") { RingScreen(ringing.groups(), names, true, eight, zone, { _, answer -> answers += answer }, {}) }
        rule.onNodeWithText("Examplin, 1 tablet").assertIsDisplayed()
        rule.onNodeWithText("Taken").performClick()
        rule.onNodeWithText("Skip").performScrollTo().performClick()
        assertEquals(listOf(Answer.TAKEN, Answer.SKIPPED), answers)
    }

    @Test
    fun ringingBeforeUnlocking() {
        show("ringing-locked", big(Palette.PHOENIX)) { RingScreen(ringing.groups(), emptyMap(), false, eight, zone, { _, _ -> }, {}) }
        rule.onNodeWithText("2 medicines").assertExists()
        rule.onNodeWithText("Skip").performScrollTo().assertIsDisplayed()
    }

    @Test fun medicines() = show("medicines") { Tabs(Screen.Medicines, {}, {}) { MedicinesScreen(courses, parts, day, it, {}, {}) } }
    @Test fun medicinesLarge() = show("medicines-large", big(Palette.LIGHT)) { Tabs(Screen.Medicines, {}, {}) { MedicinesScreen(courses, parts, day, it, {}, {}) } }

    @Test
    fun detail() = show("detail") {
        val all = lines(day, courses, planner, earlier, State(), eight + 2 * hour)
        DetailScreen(courses[0], courses, parts, all.filter { it.medicine.id == 1L && it.standing != Standing.COMING }, all.first { it.medicine.id == 1L && it.standing == Standing.COMING }, day, eight + 2 * hour, zone, {}, {}, {}, {}, {}, {})
    }

    @Composable
    private fun Edit(start: Draft, onSave: (Draft) -> Unit = {}) {
        var draft by remember { mutableStateOf(start) }
        EditScreen(draft, true, courses, parts, day, true, { draft = it }, {}, { onSave(draft) }, {})
    }

    @Test
    fun addingAMedicine() {
        var saved: Draft? = null
        show("add") { Edit(Draft(start = day)) { saved = it } }
        rule.onNodeWithText("Save").performClick()
        rule.onAllNodesWithText("Type its name").onFirst().assertExists()
        rule.onNodeWithText("Name").performTextInput("Examplin")
        rule.onNodeWithText("Evening 18:00").performScrollTo().performClick()
        rule.onNodeWithText("Add another time").performScrollTo().performClick()
        save("add-times")
        rule.onNodeWithText("Vibrate").performScrollTo().performClick()
        rule.onNodeWithText("Save").performClick()
        val course = assertNotNull(saved).toCourse(1, 1)
        assertEquals(listOf<Long?>(3, 1), course.times.map { it.partId })
        assertEquals(Loudness.VIBRATE, course.medicine.loudness)
    }

    @Test
    fun addingAChangingDose() {
        show("add-changing", big()) { Edit(Draft(name = "Examplin", start = day)) }
        rule.onNodeWithText("The dose changes over time").performScrollTo().performClick()
        rule.onNodeWithText("Then").performScrollTo()
        save("add-changing")
        rule.onNodeWithText("After another").performScrollTo().performClick()
        rule.onNodeWithText("Examplin, 08:00").performScrollTo().performClick()
        save("add-after")
    }

    @Test
    fun history() = show("history", theme(Palette.POSEIDON)) {
        HistoryScreen(listOf(day, day.minusDays(1)).map { it to lines(it, courses, planner, earlier, State(), eight + 2 * hour).filter { line -> line.standing != Standing.COMING } }, courses, day, eight + 2 * hour, zone, {}, {})
    }

    @Test
    fun notSureNeverSaysToTakeAnother() {
        val line = lines(day, courses, planner, earlier, State(), eight + 2 * hour).first { it.standing == Standing.UNCONFIRMED }
        show("dose") { DoseDialog(line, courses, eight + 2 * hour, zone, { null }, { _, _ -> }, {}, {}, {}) }
        rule.onNodeWithText("I'm not sure").performScrollTo().performClick()
        rule.onNodeWithText("ask a pharmacist", substring = true).assertExists()
    }

    @Test
    fun loggingTwiceSaysSo() {
        var logged = 0L
        show("log-again") { LogDialog(courses[4].medicine, listOf(eight), eight, eight + 2 * hour, zone, { null }, { amount, _, _ -> logged = amount }, {}) }
        rule.onNodeWithText("Already logged today, at 08:00.").assertExists()
        rule.onNodeWithText("Log another").performClick()
        assertEquals(1_000, logged)
    }

    @Test fun look() = show("look") { LookScreen(Settings(font = ReadingFont.ATKINSON), {}, {}) }
    @Test fun options() = show("options") { OptionsScreen(Settings(), parts, null, {}, {}, {}, {}, {}, {}) }
    @Test fun times() = show("times") { TimesScreen(Settings(quietOn = true), parts, {}, {}, {}) }
    @Test fun tests() = show("tests") { TestsScreen(emptyList(), Doing()) }

    @Test
    fun unreadable() {
        show("unreadable", big()) { UnreadableScreen({}, {}, {}) }
        rule.onNodeWithText("Delete everything and start again").performScrollTo().performClick()
        rule.onNodeWithText("Keep it").assertExists()
    }

    @Test
    fun check() = show("check") {
        CheckScreen(
            listOf(
                Check("Notifications", Mark.GOOD, "Allowed"),
                Check("Battery limits", Mark.BAD, "The phone may limit Hygieia. Find it in the list and choose \"Unrestricted\"", "Battery settings", android.content.Intent()),
                Check("Do Not Disturb", Mark.UNSURE, "On. Hygieia can't see its rules, so check that alarms are allowed", "Do Not Disturb settings", android.content.Intent()),
            ),
            brand("samsung", "samsung"), Event(eight, What.NIGHT, eight, eight - 4_000), zone, Doing(),
        )
    }

    @Test
    fun checkLeadsToTheTests() {
        var opened = false
        show("check-end") { CheckScreen(emptyList(), brand("samsung", "samsung"), null, zone, Doing(openTests = { opened = true })) }
        rule.onNode(hasScrollAction()).performScrollToNode(hasText("Test alarms"))
        rule.onNodeWithText("Test alarms").performClick()
        assertTrue(opened)
    }

    @Test
    fun log() = show("log") {
        LogScreen(
            listOf(
                Event(eight, What.RANG, eight, eight, number = 1), Event(eight + 60_000, What.SILENCED, eight, note = "volume button", number = 2),
                Event(eight + 600_400, What.RANG_AGAIN, eight, eight + 600_000, number = 3), Event(eight + 640_000, What.TAKEN, eight, number = 4),
            ),
            zone, Doing(),
        )
    }

    /** Every pill shape and colour, on a dark theme and a light one. */
    @Test
    fun everyPill() = show("pills", theme(Palette.APOLLO)) {
        MedicinesScreen(
            PillColour.entries.mapIndexed { n, colour ->
                course(100L + n, colour.label) { copy(colour = colour, shape = PillShape.entries[n % 5], form = Form.entries[if (n < 5) 0 else n - 4], kind = Kind.NEEDED) }
            },
            parts, day, PaddingValues(0.dp), {}, {},
        )
    }

    @Test
    fun brands() {
        assertEquals(listOf("samsung", "xiaomi", "xiaomi", "oneplus", "oppo", "vivo", "huawei", ""), listOf("samsung", "Xiaomi", "POCO", "OnePlus", "OPPO", "vivo", "HONOR", "Google").map { brand(it, it).more })
    }
}
