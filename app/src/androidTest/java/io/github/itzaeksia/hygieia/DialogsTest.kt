package io.github.itzaeksia.hygieia

import android.os.ParcelFileDescriptor
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.itzaeksia.hygieia.data.Settings
import io.github.itzaeksia.hygieia.engine.Answer
import io.github.itzaeksia.hygieia.medicine.Course
import io.github.itzaeksia.hygieia.medicine.DoseTime
import io.github.itzaeksia.hygieia.medicine.Line
import io.github.itzaeksia.hygieia.medicine.Medicine
import io.github.itzaeksia.hygieia.medicine.Record
import io.github.itzaeksia.hygieia.medicine.Said
import io.github.itzaeksia.hygieia.medicine.Standing
import io.github.itzaeksia.hygieia.theme.HygieiaTheme
import io.github.itzaeksia.hygieia.theme.Palette
import io.github.itzaeksia.hygieia.ui.DoseDialog
import io.github.itzaeksia.hygieia.ui.LogDialog
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate
import java.time.ZoneId

/** Every step here waits for the screen to settle, so a pop-up that never stops redrawing fails. */
@RunWith(AndroidJUnit4::class)
class DialogsTest {
    @get:Rule val compose = createComposeRule()

    private val zone = ZoneId.of("Europe/London")
    private val eight = 1_798_099_200_000L // 24 December 2026, 08:00
    private val now = eight + 2 * 3_600_000
    private val day = LocalDate.of(2026, 12, 24)
    private val medicine = Medicine(1, 1, "Examplin", start = day)
    private val time = DoseTime(10, 1)
    private val unsure = Line(medicine, day, 1_000, Standing.UNCONFIRMED, time, eight, null, Record(5, 1, 10, day, eight, 1_000, Said.UNCONFIRMED, null, eight))

    private fun show(content: @Composable () -> Unit) = compose.setContent { HygieiaTheme(Settings(), Palette.NIGHT, content) }

    private fun shoot(name: String) {
        compose.waitForIdle()
        val out = InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand("screencap -p /data/local/tmp/$name.png")
        ParcelFileDescriptor.AutoCloseInputStream(out).use { it.readBytes() }
    }

    @Test
    fun notSureNeverSaysToTakeAnother() {
        val notes = mutableListOf<String>()
        var closed = 0
        show { DoseDialog(unsure, listOf(Course(medicine, listOf(time), emptyList())), now, zone, { null }, { _, _ -> }, {}, { notes += it }, { closed++ }) }
        compose.onNodeWithText("I'm not sure").performScrollTo().performClick()
        compose.onNodeWithText("ask a pharmacist", substring = true).assertExists()
        shoot("dialog-dose")
        compose.onNode(hasText("Note or side effect") and hasSetTextAction()).performScrollTo().performTextInput("Dizzy")
        compose.onNodeWithText("Close").performClick()
        compose.waitForIdle()
        assertEquals(listOf("Dizzy"), notes)
        assertEquals(1, closed)
    }

    @Test
    fun takenEarlierUsesTheTimePicked() {
        val said = mutableListOf<Pair<Answer, Long>>()
        show { DoseDialog(unsure, emptyList(), now, zone, { if (it <= 600) eight + (it - 480) * 60_000L else null }, { answer, at -> said += answer to at }, {}, {}, {}) }
        compose.onNodeWithText("I took it at...").performScrollTo().performClick()
        shoot("dialog-time")
        compose.onNodeWithText("Use this time").performClick()
        compose.waitForIdle()
        assertEquals(listOf(Answer.TAKEN to eight), said)
    }

    @Test
    fun loggingTwiceSaysSo() {
        val logged = mutableListOf<Long>()
        show { LogDialog(medicine, listOf(eight), eight, now, zone, { null }, { amount, _, _ -> logged += amount }, {}) }
        compose.onNodeWithText("Already logged today, at 08:00.").assertExists()
        shoot("dialog-log")
        val amount = compose.onNode(hasText("Amount (tablets)") and hasSetTextAction())
        amount.performTextReplacement("lots")
        compose.onNodeWithText("Log another").assertIsNotEnabled()
        amount.performTextReplacement("1/2")
        compose.onNodeWithText("Log another").performClick()
        compose.waitForIdle()
        assertEquals(listOf(500L), logged)
    }
}
