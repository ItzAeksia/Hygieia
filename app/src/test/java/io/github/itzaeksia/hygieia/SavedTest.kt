package io.github.itzaeksia.hygieia

import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.itzaeksia.hygieia.alarm.Log
import io.github.itzaeksia.hygieia.alarm.Store
import io.github.itzaeksia.hygieia.engine.Alarm
import io.github.itzaeksia.hygieia.engine.Answer
import io.github.itzaeksia.hygieia.engine.Due
import io.github.itzaeksia.hygieia.engine.Fact
import io.github.itzaeksia.hygieia.engine.Event
import io.github.itzaeksia.hygieia.engine.Loudness
import io.github.itzaeksia.hygieia.engine.State
import io.github.itzaeksia.hygieia.engine.What
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.io.File
import java.time.LocalDate
import java.time.LocalTime

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], application = android.app.Application::class)
class SavedTest {
    @get:Rule val folder = TemporaryFolder()

    private val state = State(
        listOf(
            Alarm(5, LocalTime.of(8, 0), Loudness.LOUD, null, LocalDate.of(2026, 12, 24), 12),
            Alarm(77, LocalTime.of(0, 20), Loudness.VIBRATE, LocalDate.of(2026, 12, 25), dose = true, day = LocalDate.of(2026, 12, 24), sound = 2),
            Alarm(6, LocalTime.of(23, 59, 7), Loudness.GENTLE, LocalDate.of(2027, 1, 2), LocalDate.of(2026, 12, 23)),
        ),
        listOf(Due(5, 100, Loudness.LOUD, 2, 300, null, true), Due(9, 101, Loudness.GENTLE, dose = true, day = LocalDate.of(2026, 12, 24), sound = 1)),
        listOf(Event(1, What.RANG, 100, 99, "a \"note\"\n", 4), Event(2, What.CLOCK)), 4,
        listOf(Fact(77, LocalDate.of(2026, 12, 24), null, 5, 6, 1), Fact(77, LocalDate.of(2026, 12, 24), Answer.TAKEN, 7, 8, 2)), 2, "phone",
    )

    @Test
    fun `everything comes back as it was`() {
        val file = File(folder.root, "alarms.json")
        assertEquals(State(), Store(file).read())
        Store(file).write(state)
        assertEquals(state, Store(file).read())
    }

    /** A file exactly as version 0.1.0 wrote it. Alarms being tested mustn't be lost by updating. */
    @Test
    fun `alarms from the first version still open`() {
        val old = """{"version":1,"alarms":[{"id":5,"time":"08:00","loudness":"LOUD","doneThrough":20811,"doneAt":12}],"dues":[{"alarm":5,"at":100,"loudness":"LOUD","rings":2,"next":300,"snoozed":false}],"events":[],"lastNumber":4,"checkedOn":"phone"}"""
        val file = File(folder.root, "alarms.json").apply { writeText(old) }
        val read = Store(file).read()!!
        assertEquals(Alarm(5, LocalTime.of(8, 0), Loudness.LOUD, null, LocalDate.ofEpochDay(20811), 12), read.alarms.single())
        assertEquals(Due(5, 100, Loudness.LOUD, 2, null, 300), read.dues.single())
        assertTrue(read.facts.isEmpty())
    }

    @Test
    fun `a damaged file is noticed and kept`() {
        val file = File(folder.root, "alarms.json").apply { writeText("{\"alarms\":[{\"id\"") }
        assertNull(Store(file).read())
        assertTrue(File(file.path + ".unreadable").exists())
    }

    @Test
    fun `the log ignores repeats and lines cut short`() {
        val file = File(folder.root, "log.txt")
        val log = Log(file)
        log.add((1L..3L).map { Event(it, What.CLOCK, number = it) })
        file.appendText("{\"number\":4,\"at\"")
        log.add((2L..5L).map { Event(it, What.CLOCK, number = it) })
        assertEquals(listOf(1L, 2L, 3L, 4L, 5L), log.read().map { it.number })
    }

    @Test
    fun `the log stops growing`() {
        val log = Log(File(folder.root, "log.txt"))
        log.add((1L..4_999L).map { Event(it, What.CLOCK, number = it) })
        log.add((5_000L..5_100L).map { Event(it, What.CLOCK, number = it) })
        assertEquals(4_000, log.read().size)
        assertEquals(5_100L, log.read().last().number)
    }
}
