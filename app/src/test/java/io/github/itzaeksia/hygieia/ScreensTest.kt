package io.github.itzaeksia.hygieia

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.itzaeksia.hygieia.alarm.Check
import io.github.itzaeksia.hygieia.alarm.Mark
import io.github.itzaeksia.hygieia.alarm.brand
import io.github.itzaeksia.hygieia.engine.Alarm
import io.github.itzaeksia.hygieia.engine.Answer
import io.github.itzaeksia.hygieia.engine.Due
import io.github.itzaeksia.hygieia.engine.Event
import io.github.itzaeksia.hygieia.engine.Group
import io.github.itzaeksia.hygieia.engine.Loudness
import io.github.itzaeksia.hygieia.engine.State
import io.github.itzaeksia.hygieia.engine.What
import io.github.itzaeksia.hygieia.engine.groups
import io.github.itzaeksia.hygieia.ui.CheckScreen
import io.github.itzaeksia.hygieia.ui.Doing
import io.github.itzaeksia.hygieia.ui.HomeScreen
import io.github.itzaeksia.hygieia.ui.HygieiaTheme
import io.github.itzaeksia.hygieia.ui.LogScreen
import io.github.itzaeksia.hygieia.ui.RingScreen
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.LocalTime
import java.time.ZoneId

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w412dp-h892dp-xhdpi", application = android.app.Application::class)
class ScreensTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private val zone = ZoneId.of("Europe/London")
    private val eight = 1_798_099_200_000L // 24 December 2026, 08:00
    private val dues = listOf(
        Due(1, eight, Loudness.LOUD, 1, eight + 300_000, eight + 600_000), Due(2, eight, Loudness.LOUD, 1, eight + 300_000, eight + 600_000),
        Due(3, eight - 86_400_000, Loudness.GENTLE, 4),
    )
    private val groups = State(dues = dues).groups()

    private fun show(name: String, text: Float = 1f, dark: Boolean = true, content: @Composable () -> Unit) {
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, text)) { HygieiaTheme(dark, content) }
        }
        rule.waitForIdle()
        val view = rule.activity.window.decorView
        val picture = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        rule.runOnUiThread { view.draw(Canvas(picture)) }
        File("build/screens").apply { mkdirs() }.resolve("$name.png").outputStream().use { picture.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Composable
    private fun Home(doing: Doing = Doing(), waiting: List<Group> = groups) = HomeScreen(
        listOf(Alarm(1, LocalTime.of(8, 0), Loudness.LOUD), Alarm(3, LocalTime.of(21, 30), Loudness.GENTLE)),
        waiting, "Alarms might not reach you. Look at: battery limits.", false, eight, zone, doing,
    )

    @Test fun home() = show("home") { Home() }
    @Test fun homeInLight() = show("home-light", dark = false) { Home() }
    @Test fun homeWithLargeText() = show("home-large", 2f) { Home() }

    @Test
    fun ringing() {
        val answers = mutableListOf<Pair<Long, Answer>>()
        show("ringing") { RingScreen(groups.filter { it.ringing }, eight, zone, Doing(answer = { at, answer -> answers += at to answer })) }
        rule.onNodeWithText("2 alarms").assertIsDisplayed()
        rule.onNodeWithText("Taken").performClick()
        rule.onNodeWithText("Skip").performClick()
        assertEquals(listOf(eight to Answer.TAKEN, eight to Answer.SKIPPED), answers)
    }

    @Test
    fun ringingWithLargeText() {
        show("ringing-large", 2f) { RingScreen(groups.filter { it.ringing }, eight, zone, Doing()) }
        rule.onNodeWithText("Skip").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun adding() {
        var added: Pair<Loudness, Boolean>? = null
        show("adding-behind") { Home(Doing(add = { _, loudness, daily -> added = loudness to daily }), emptyList()) }
        rule.onNodeWithText("Add alarm").performScrollTo().performClick()
        rule.onNodeWithText("Gentle").performClick()
        rule.onNodeWithText("Once").performClick()
        rule.onNodeWithText("Add").performClick()
        assertEquals(Loudness.GENTLE to false, added)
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
    fun log() = show("log") {
        LogScreen(
            listOf(
                Event(eight, What.RANG, eight, eight, number = 1), Event(eight + 60_000, What.SILENCED, eight, note = "volume button", number = 2),
                Event(eight + 600_400, What.RANG_AGAIN, eight, eight + 600_000, number = 3), Event(eight + 640_000, What.TAKEN, eight, number = 4),
                Event(eight + 7_200_000, What.MISSED, eight + 3_600_000, eight + 3_600_000, number = 5),
            ),
            zone, Doing(),
        )
    }

    @Test
    fun brands() {
        assertEquals(listOf("samsung", "xiaomi", "xiaomi", "oneplus", "oppo", "vivo", "huawei", ""), listOf("samsung", "Xiaomi", "POCO", "OnePlus", "OPPO", "vivo", "HONOR", "Google").map { brand(it, it).more })
    }
}
