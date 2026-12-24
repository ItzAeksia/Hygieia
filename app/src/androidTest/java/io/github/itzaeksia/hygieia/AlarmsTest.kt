package io.github.itzaeksia.hygieia

import android.app.NotificationManager
import android.media.AudioAttributes
import android.media.AudioManager
import android.os.ParcelFileDescriptor
import android.service.notification.StatusBarNotification
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.itzaeksia.hygieia.alarm.AlarmCentre
import io.github.itzaeksia.hygieia.alarm.Notices
import io.github.itzaeksia.hygieia.engine.Alarm
import io.github.itzaeksia.hygieia.engine.Engine
import io.github.itzaeksia.hygieia.engine.Loudness
import io.github.itzaeksia.hygieia.engine.Outcome
import io.github.itzaeksia.hygieia.engine.State
import io.github.itzaeksia.hygieia.engine.What
import io.github.itzaeksia.hygieia.engine.groups
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDateTime
import java.time.ZoneId

/** Real alarms, real sound and real notifications, on a real copy of Android. */
@RunWith(AndroidJUnit4::class)
class AlarmsTest {
    private val device = InstrumentationRegistry.getInstrumentation()
    private val app = device.targetContext.applicationContext as HygieiaApp
    private val shown = app.getSystemService(NotificationManager::class.java)
    private lateinit var centre: AlarmCentre

    private fun <T> main(block: () -> T): T {
        var result: Result<T>? = null
        device.runOnMainSync { result = runCatching(block) }
        return result!!.getOrThrow()
    }

    private fun shell(command: String): String =
        ParcelFileDescriptor.AutoCloseInputStream(device.uiAutomation.executeShellCommand(command)).use { it.readBytes().decodeToString() }

    private fun <T : Any> waitFor(what: String, seconds: Int = 40, look: () -> T?): T {
        repeat(seconds * 5) {
            look()?.let { return it }
            Thread.sleep(200)
        }
        throw AssertionError("Gave up waiting for $what. ${shell("dumpsys notification --noredact").lines().filter { "hygieia" in it }.take(8)}")
    }

    private fun inSeconds(seconds: Long, loudness: Loudness) = main {
        centre.update { state, now ->
            val then = LocalDateTime.now().plusSeconds(seconds).withNano(0)
            val alarm = Alarm(System.nanoTime(), then.toLocalTime(), loudness, then.toLocalDate())
            Outcome(state.copy(alarms = state.alarms + Engine.fresh(alarm, now, ZoneId.systemDefault())))
        }
    }

    private fun note(id: Int): StatusBarNotification? = shown.activeNotifications.firstOrNull { it.id == id }
    private fun due(): StatusBarNotification? = shown.activeNotifications.firstOrNull { it.id >= 1_000 }
    private fun press(note: StatusBarNotification, label: String) = note.notification.actions.first { it.title == label }.actionIntent.send()

    /** Whether an alarm sound is really playing, as Android sees it. */
    private fun sounding() = app.getSystemService(AudioManager::class.java).activePlaybackConfigurations.any { it.audioAttributes.usage == AudioAttributes.USAGE_ALARM }

    private fun whats() = main { centre.history() }.map { it.what }

    @Before
    fun clean() {
        centre = main { app.centre }
        shell("input keyevent KEYCODE_WAKEUP")
        shell("wm dismiss-keyguard")
        main { centre.update { _, _ -> Outcome(State(lastNumber = centre.state.value.lastNumber)) } }
        waitFor("quiet") { if (note(Notices.RINGING) == null && !sounding()) true else null }
    }

    @After
    fun tidy() {
        shell("dumpsys deviceidle unforce")
        shell("dumpsys battery reset")
        main { centre.update { _, _ -> Outcome(State(lastNumber = centre.state.value.lastNumber)) } }
    }

    @Test
    fun aLoudAlarmRingsUntilItsAnswered() {
        inSeconds(4, Loudness.LOUD)
        val note = waitFor("the alarm") { note(Notices.RINGING) }
        waitFor("the sound") { if (sounding()) true else null }
        assertEquals(listOf("Taken", "In 10 min", "Skip"), note.notification.actions.map { it.title.toString() })
        press(note, "Taken")
        waitFor("silence") { if (!sounding() && note(Notices.RINGING) == null) true else null }
        assertTrue(main { centre.state.value.dues.isEmpty() })
        assertEquals(listOf(What.RANG, What.TAKEN), whats().takeLast(2))
        // The log has been moved to the ordinary storage.
        assertTrue(main { centre.state.value.events.isEmpty() })
    }

    @Test
    fun swipingItAwayStopsTheSoundButNotTheQuestion() {
        inSeconds(4, Loudness.LOUD)
        val note = waitFor("the alarm") { note(Notices.RINGING) }
        waitFor("the sound") { if (sounding()) true else null }
        note.notification.deleteIntent.send()
        val waiting = waitFor("the quiet one") { due() }
        waitFor("silence") { if (!sounding()) true else null }
        assertFalse(main { centre.state.value.groups().single().ringing })
        // Swiped again, for real this time where Android allows it, and it still comes back.
        shown.cancel(waiting.id)
        waitFor("it to go") { if (due() == null) true else null }
        waiting.notification.deleteIntent.send()
        press(waitFor("it to come back") { due() }, "Skip")
        waitFor("it to end") { if (due() == null) true else null }
        assertEquals(What.SKIPPED, whats().last())
    }

    @Test
    fun aGentleOneIsANotificationWithNoRinging() {
        inSeconds(4, Loudness.GENTLE)
        val note = waitFor("the notification") { due() }
        assertEquals("gentle", note.notification.channelId)
        assertEquals(null, note(Notices.RINGING))
        press(note, "In 10 min")
        waitFor("it to go quiet") { if (due()?.notification?.channelId == "waiting") true else null }
        assertTrue(main { centre.state.value.groups().single().snoozed })
    }

    @Test
    fun itOpensOverTheLockScreen() {
        shell("input keyevent KEYCODE_SLEEP")
        Thread.sleep(2_000)
        inSeconds(5, Loudness.LOUD)
        waitFor("the alarm") { note(Notices.RINGING) }
        waitFor("the full screen") { if (shell("dumpsys activity activities").lines().any { "RingActivity" in it && "esumed" in it }) true else null }
        Thread.sleep(2_500)
        shell("screencap -p /data/local/tmp/ringing.png")
        shell("input keyevent KEYCODE_VOLUME_DOWN")
        waitFor("silence") { if (!sounding()) true else null }
        assertEquals(1, main { centre.state.value.dues.size })
        assertTrue(What.SILENCED in whats().takeLast(2))
    }

    @Test
    fun itRingsOnTimeWhenThePhoneIsDeepAsleep() {
        shell("input keyevent KEYCODE_SLEEP")
        shell("dumpsys battery unplug")
        shell("dumpsys deviceidle enable")
        // Checked before setting the alarm, since Android starts waking up once it knows one is close.
        waitFor("deep sleep") {
            shell("dumpsys deviceidle force-idle deep")
            if (shell("dumpsys deviceidle get deep").trim() == "IDLE") true else null
        }
        inSeconds(20, Loudness.LOUD)
        waitFor("the alarm", 60) { note(Notices.RINGING) }
        val rang = main { centre.history() }.last { it.what == What.RANG }
        assertTrue("It was ${rang.at - rang.planned!!} ms late", rang.at - rang.planned!! < 10_000)
    }
}

/** Run by itself before a restart. See .github/emulator.sh. */
@RunWith(AndroidJUnit4::class)
class BeforeRestart {
    @Test
    fun addAnAlarm() = InstrumentationRegistry.getInstrumentation().let { device ->
        device.runOnMainSync {
            val centre = (device.targetContext.applicationContext as HygieiaApp).centre
            centre.add(LocalDateTime.now().plusMinutes(6).toLocalTime().withSecond(0).withNano(0), Loudness.LOUD, daily = true)
        }
    }
}
