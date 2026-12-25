package io.github.itzaeksia.hygieia

import io.github.itzaeksia.hygieia.engine.Answer
import io.github.itzaeksia.hygieia.engine.Engine
import io.github.itzaeksia.hygieia.engine.State
import io.github.itzaeksia.hygieia.medicine.Course
import io.github.itzaeksia.hygieia.medicine.DoseTime
import io.github.itzaeksia.hygieia.medicine.Draft
import io.github.itzaeksia.hygieia.medicine.Kind
import io.github.itzaeksia.hygieia.medicine.Medicine
import io.github.itzaeksia.hygieia.medicine.Part
import io.github.itzaeksia.hygieia.medicine.Planner
import io.github.itzaeksia.hygieia.medicine.Quiet
import io.github.itzaeksia.hygieia.medicine.Record
import io.github.itzaeksia.hygieia.medicine.Said
import io.github.itzaeksia.hygieia.medicine.Standing
import io.github.itzaeksia.hygieia.medicine.Status
import io.github.itzaeksia.hygieia.medicine.Step
import io.github.itzaeksia.hygieia.medicine.StepDraft
import io.github.itzaeksia.hygieia.medicine.TimeDraft
import io.github.itzaeksia.hygieia.medicine.leftBehind
import io.github.itzaeksia.hygieia.medicine.lines
import io.github.itzaeksia.hygieia.medicine.sensible
import io.github.itzaeksia.hygieia.medicine.takenMoment
import io.github.itzaeksia.hygieia.medicine.words
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

private val LONDON = ZoneId.of("Europe/London")
private fun day(text: String) = LocalDate.parse(text)
private fun at(text: String, zone: ZoneId = LONDON) = LocalDateTime.parse(text).atZone(zone).toInstant().toEpochMilli()

private fun course(id: Long, vararg minutes: Int, change: Medicine.() -> Medicine = { this }) = Course(
    Medicine(id, 1, "M$id", start = day("2026-12-01")).change(), minutes.mapIndexed { n, minute -> DoseTime(id * 100 + n, id, minute = minute) }, emptyList(),
)

private fun follows(id: Long, first: Long, gap: Int) = Course(Medicine(id, 1, "M$id", kind = Kind.AFTER, start = day("2026-12-01")), listOf(DoseTime(id * 100, id, after = first, gap = gap)), emptyList())

/** The app as a whole, minus the phone: a clock, the alarm engine, the planner, and a pretend database. */
private class World(start: String, var courses: List<Course>, var zone: ZoneId = LONDON) {
    var now = at(start, zone)
    var state = State()
    var parts = emptyList<Part>()
    var quiet: Quiet? = null
    val records = mutableMapOf<Pair<Long, LocalDate>, Record>()
    val rang = mutableListOf<String>()
    /** When false, as before unlocking, the database can't be told anything. */
    var open = true

    init { sync() }

    fun planner() = Planner(courses, parts, quiet, zone)

    private fun check() {
        val out = Engine.check(state, now, zone)
        out.events.filter { it.what.name == "RANG" }.forEach { rang += LocalDateTime.ofInstant(java.time.Instant.ofEpochMilli(it.at), zone).toString().substring(5) }
        state = out.state
    }

    /** What Keeper does. */
    fun sync() {
        if (!open) return
        for (fact in state.facts) {
            val key = fact.time to fact.day
            val old = records[key]
            val said = when (fact.answer) { null -> Said.UNCONFIRMED; Answer.TAKEN -> Said.TAKEN; Answer.SKIPPED -> Said.SKIPPED }
            if (fact.answer == null && old != null && old.said != Said.WAITING) continue
            records[key] = Record(0, fact.time / 100, fact.time, fact.day, fact.at, 1_000, said, fact.at.takeIf { said == Said.TAKEN }, fact.noted)
        }
        state = state.copy(facts = emptyList())
        records.values.removeAll { it.said == Said.UNCONFIRMED && it.noted > now + 3_600_000 }
        val known = records.values.toList().sensible(now)
        state = Engine.plan(state, planner().alarms(known, now), courses.filter { it.medicine.status == Status.ACTIVE }.flatMap { it.times }.map { it.id }.toSet(), now, zone)
        check()
        val asking = state.dues.filter { it.next != null || it.until != null }.map { it.alarm to it.day!! }.toSet()
        for (stuck in planner().stuck(known, asking, now)) records.putIfAbsent(stuck.slot.key, Record(0, stuck.slot.medicine.id, stuck.slot.time.id, stuck.slot.day, null, 1_000, Said.WAITING, null, now))
    }

    fun until(text: String) {
        val end = at(text, zone)
        while (true) {
            val next = (Engine.wakes(state, now, zone, 12) + state.dues.mapNotNull { it.until }.filter { it > now }).minOrNull()
            if (next == null || next > end) break
            now = next
            check()
            sync()
        }
        now = end
    }

    fun settle(time: Long, day: String, answer: Answer = Answer.TAKEN, taken: Long = now) {
        state = Engine.settle(state, time, day(day), answer, taken, now).state
        sync()
    }

    fun answerAll(answer: Answer = Answer.TAKEN) {
        for (at in state.dues.map { it.at }.distinct()) state = Engine.answer(state, at, answer, now).state
        sync()
    }

    fun lines(on: String) = lines(day(on), courses, planner(), records.values.toList(), state, now)
    fun standing(on: String) = lines(on).map { it.standing }
}

class PlannerTest {
    private fun days(course: Course, from: String, count: Long): List<String> {
        val planner = Planner(listOf(course), emptyList(), null, LONDON)
        return (0 until count).map { day(from).plusDays(it) }.filter { planner.on(it, emptyMap()).isNotEmpty() }.map { it.toString().substring(5) }
    }

    @Test
    fun `chosen days, every few days, on and off, first and last days`() {
        // 1 December 2026 is a Tuesday.
        assertEquals(listOf("12-02", "12-07", "12-09"), days(course(1, 480) { copy(kind = Kind.DAYS, days = 1 or 4) }, "2026-12-01", 10))
        assertEquals(listOf("12-01", "12-04", "12-07"), days(course(1, 480) { copy(kind = Kind.EVERY, every = 3) }, "2026-12-01", 9))
        assertEquals(listOf("12-01", "12-02", "12-06", "12-07"), days(course(1, 480) { copy(kind = Kind.CYCLE, daysOn = 2, daysOff = 3) }, "2026-12-01", 10))
        assertEquals(listOf("12-03", "12-04", "12-05"), days(course(1, 480) { copy(start = day("2026-12-03"), end = day("2026-12-05")) }, "2026-12-01", 10))
        assertEquals(emptyList(), days(course(1, 480) { copy(kind = Kind.NEEDED) }, "2026-12-01", 10))
        assertEquals(emptyList(), days(course(1, 480) { copy(status = Status.PAUSED) }, "2026-12-01", 10))
    }

    @Test
    fun `a changing dose follows its steps exactly and then ends`() {
        val times = listOf(DoseTime(1, 9, 0, 480, amount = 2_000), DoseTime(2, 9, 0, 1200, amount = 2_000), DoseTime(3, 9, 1, 480, amount = 1_000), DoseTime(4, 9, 2, 480, amount = 500))
        val course = Course(Medicine(9, 1, "Taper", start = day("2026-12-01")), times, listOf(Step(9, 0, 2), Step(9, 1, 3), Step(9, 2, 1)))
        val planner = Planner(listOf(course), emptyList(), null, LONDON)
        val got = (0L..7L).map { ahead -> planner.on(day("2026-12-01").plusDays(ahead), emptyMap()).map { it.time.amount } }
        assertEquals(listOf(listOf(2_000L, 2_000L), listOf(2_000L, 2_000L), listOf(1_000L), listOf(1_000L), listOf(1_000L), listOf(500L), emptyList(), emptyList()), got)
        val open = course.copy(steps = listOf(Step(9, 0, 2), Step(9, 1, 0)))
        assertEquals(1, Planner(listOf(open), emptyList(), null, LONDON).on(day("2027-06-01"), emptyMap()).size)
    }

    @Test
    fun `rings every day, and answering stops it`() {
        val world = World("2026-12-24T07:00", listOf(course(1, 480)))
        assertEquals(listOf(Standing.COMING), world.standing("2026-12-24"))
        world.until("2026-12-24T08:01")
        assertEquals(listOf(Standing.DUE), world.standing("2026-12-24"))
        world.answerAll()
        assertEquals(listOf(Standing.TAKEN), world.standing("2026-12-24"))
        world.until("2026-12-26T07:00")
        assertEquals(listOf("12-24T08:00", "12-25T08:00"), world.rang)
        assertEquals(listOf(Standing.UNCONFIRMED), world.standing("2026-12-25"))
    }

    @Test
    fun `taking it early means it never rings that day`() {
        val world = World("2026-12-24T07:00", listOf(course(1, 480)))
        world.settle(100, "2026-12-24")
        world.until("2026-12-25T09:00")
        assertEquals(listOf("12-25T08:00"), world.rang)
        assertEquals(listOf(Standing.TAKEN), world.standing("2026-12-24"))
    }

    /** The one that could cause a double dose. */
    @Test
    fun `moving a dose that's been taken doesn't make it due again`() {
        val world = World("2026-12-24T07:00", listOf(course(1, 480)))
        world.until("2026-12-24T08:01")
        world.answerAll()
        world.courses = listOf(world.courses[0].copy(times = listOf(world.courses[0].times[0].copy(minute = 540))))
        world.sync()
        world.until("2026-12-25T10:00")
        assertEquals(listOf("12-24T08:00", "12-25T09:00"), world.rang)
    }

    @Test
    fun `moving a part of the day moves its doses`() {
        val timed = course(1, 0)
        val world = World("2026-12-24T07:00", emptyList())
        world.parts = listOf(Part(7, 1, "Morning", 480))
        world.courses = listOf(timed.copy(times = listOf(timed.times[0].copy(partId = 7))))
        world.sync()
        world.parts = listOf(Part(7, 1, "Morning", 510))
        world.sync()
        world.until("2026-12-24T12:00")
        assertEquals(listOf("12-24T08:30"), world.rang)
    }

    @Test
    fun `weeks without the database still ring, and it all catches up afterwards`() {
        val world = World("2026-12-24T07:00", listOf(course(1, 480)))
        world.open = false
        world.until("2027-01-10T12:00")
        assertEquals(18, world.rang.size)
        assertTrue(world.records.isEmpty())
        world.open = true
        world.sync()
        assertEquals(18, world.records.size)
    }

    @Test
    fun `a dose months away is still set`() {
        val world = World("2026-12-24T07:00", listOf(course(1, 480) { copy(kind = Kind.EVERY, every = 90) }))
        assertEquals(listOf("2027-03-01"), world.state.alarms.map { "${it.date}" })
    }

    @Test
    fun `one timed from another waits for it to be taken`() {
        val world = World("2026-12-24T07:00", listOf(course(1, 480), follows(2, 100, 30)))
        assertEquals(listOf(Standing.COMING, Standing.FOLLOWS), world.standing("2026-12-24"))
        world.until("2026-12-24T08:10")
        world.answerAll()
        assertEquals(listOf(Standing.TAKEN, Standing.COMING), world.standing("2026-12-24"))
        world.until("2026-12-24T08:41")
        assertEquals(listOf("12-24T08:00", "12-24T08:40"), world.rang)
        world.answerAll()
        world.until("2026-12-24T23:00")
        assertEquals(listOf(Standing.TAKEN, Standing.TAKEN), world.standing("2026-12-24"))
        assertEquals(2, world.rang.size)
    }

    @Test
    fun `if the first is skipped or never answered, the second says it's waiting and nothing guesses a time`() {
        val skipped = World("2026-12-24T07:00", listOf(course(1, 480), follows(2, 100, 30)))
        skipped.until("2026-12-24T08:10")
        skipped.answerAll(Answer.SKIPPED)
        assertEquals(listOf(Standing.SKIPPED, Standing.STUCK), skipped.standing("2026-12-24"))
        val ignored = World("2026-12-24T07:00", listOf(course(1, 480), follows(2, 100, 30)))
        ignored.until("2026-12-24T08:29")
        assertEquals(listOf(Standing.DUE, Standing.FOLLOWS), ignored.standing("2026-12-24"))
        ignored.until("2026-12-24T09:00")
        assertEquals(listOf(Standing.UNCONFIRMED, Standing.STUCK), ignored.standing("2026-12-24"))
        ignored.until("2026-12-24T23:00")
        assertEquals(1, ignored.rang.size)
        // Then they remember: it was taken at 8. The second was due at 8:30, so it now asks.
        ignored.settle(100, "2026-12-24", taken = at("2026-12-24T08:00"))
        assertEquals(listOf(Standing.TAKEN, Standing.UNCONFIRMED), ignored.standing("2026-12-24"))
        assertEquals(1, ignored.state.dues.count { it.alarm == 200L })
    }

    @Test
    fun `following a dose taken late at night still belongs to the right day`() {
        val world = World("2026-12-24T22:00", listOf(course(1, 1430), follows(2, 100, 30)))
        world.until("2026-12-25T00:10")
        world.answerAll()
        world.until("2026-12-25T01:00")
        world.answerAll()
        assertEquals(listOf(Standing.TAKEN, Standing.TAKEN), world.standing("2026-12-24"))
        world.until("2026-12-25T23:51")
        world.answerAll()
        world.until("2026-12-26T00:30")
        assertEquals(listOf("12-24T23:50", "12-25T00:40", "12-25T23:50", "12-26T00:21"), world.rang)
    }

    @Test
    fun `quiet hours move only what's allowed to move`() {
        val world = World("2026-12-24T12:00", emptyList())
        world.quiet = Quiet(22 * 60, 7 * 60)
        world.courses = listOf(course(1, 23 * 60) { copy(movable = true) }, course(2, 23 * 60), course(3, 6 * 60) { copy(movable = true) })
        world.sync()
        world.until("2026-12-25T12:00")
        // 1 and 3 both land on seven o'clock, so they ring together.
        assertEquals(listOf("12-24T23:00", "12-25T07:00", "12-25T07:00"), world.rang)
    }

    @Test
    fun `a clock set wrong and put right leaves nothing silent`() {
        val world = World("2026-12-24T07:00", listOf(course(1, 480)))
        world.now = at("2027-01-05T09:00")
        world.state = Engine.check(world.state, world.now, LONDON).state
        world.sync()
        world.now = at("2026-12-24T07:30")
        world.state = Engine.check(world.state, world.now, LONDON).state
        world.sync()
        world.rang.clear()
        world.until("2026-12-26T12:00")
        assertEquals(listOf("12-24T08:00", "12-25T08:00", "12-26T08:00"), world.rang)
    }

    @Test
    fun `flying west doesn't ask for the same dose twice`() {
        val world = World("2026-12-24T07:00", listOf(course(1, 480)))
        world.until("2026-12-24T08:01")
        world.answerAll()
        world.zone = ZoneId.of("America/New_York")
        world.sync()
        world.until("2026-12-25T08:00")
        assertEquals(listOf("12-24T08:00", "12-25T08:00"), world.rang)
    }

    @Test
    fun `pausing stops it asking, and nothing from the pause looks missed`() {
        val world = World("2026-12-24T07:00", listOf(course(1, 480)))
        world.until("2026-12-24T08:01")
        world.courses = listOf(world.courses[0].copy(medicine = world.courses[0].medicine.copy(status = Status.PAUSED)))
        world.sync()
        assertTrue(world.state.dues.isEmpty() && world.state.alarms.isEmpty())
        world.until("2026-12-26T09:00")
        world.courses = listOf(world.courses[0].copy(medicine = world.courses[0].medicine.copy(status = Status.ACTIVE), times = world.courses[0].times.map { it.copy(since = world.now) }))
        world.sync()
        assertEquals(emptyList(), world.standing("2026-12-26"))
        world.until("2026-12-27T08:00")
        assertEquals("12-27T08:00", world.rang.last())
    }

    @Test
    fun `a new medicine doesn't start with a missed dose`() {
        val new = course(1, 480, 1200).let { it.copy(times = it.times.map { time -> time.copy(since = at("2026-12-24T15:00")) }) }
        assertEquals(listOf(Standing.COMING), World("2026-12-24T15:00", listOf(new)).standing("2026-12-24"))
    }

    @Test
    fun `took it at finds the right day`() {
        val planner = Planner(emptyList(), emptyList(), null, LONDON)
        val due = at("2026-12-24T23:30")
        assertEquals(at("2026-12-25T00:15"), takenMoment(15, day("2026-12-24"), due, at("2026-12-25T09:00"), planner))
        assertEquals(at("2026-12-24T23:00"), takenMoment(23 * 60, day("2026-12-24"), due, at("2026-12-25T09:00"), planner))
        assertEquals(at("2026-12-24T07:50"), takenMoment(470, day("2026-12-24"), at("2026-12-24T08:00"), at("2026-12-24T08:05"), planner))
    }

    @Test
    fun `the form checks itself and survives being saved and opened again`() {
        val new = Draft(start = day("2026-12-24"))
        assertNotNull(new.firstError(emptyList()))
        val twice = new.copy(name = "Test", steps = listOf(StepDraft(times = listOf(TimeDraft(minute = 480), TimeDraft(minute = 480)))))
        assertEquals("Two doses are at the same time", twice.firstError(emptyList()))
        val clash = new.copy(name = "Test", steps = listOf(StepDraft(times = listOf(TimeDraft(minute = 480), TimeDraft(partId = 3)))))
        assertNotNull(clash.firstError(listOf(Part(3, 1, "Morning", 480))))
        val taper = new.copy(name = "Test", changing = true, steps = listOf(StepDraft("5", listOf(TimeDraft(amount = "1½"))), StepDraft("", listOf(TimeDraft(amount = "1/2")))))
        assertNull(taper.firstError(emptyList()))
        val course = taper.toCourse(1, 1_000)
        assertEquals("1½ tablets at 08:00, for 5 days\n½ tablet at 08:00, from then on", course.words(emptyList(), emptyList()))
        assertEquals(course, Draft.of(course).toCourse(1, 9_999))
    }

    @Test
    fun `nothing can quietly lose the dose it's timed from`() {
        val first = course(1, 480, 1200)
        val second = follows(2, 101, 30)
        val all = listOf(first, second)
        assertEquals("M2", leftBehind(first, null, all)?.name)
        assertEquals("M2", leftBehind(first, first.copy(times = first.times.take(1)), all)?.name)
        assertEquals("M2", leftBehind(first, first.copy(medicine = first.medicine.copy(status = Status.PAUSED)), all)?.name)
        assertNull(leftBehind(first, first.copy(times = first.times.drop(1)), all))
        assertFalse(leftBehind(second, null, all) != null)
    }
}
