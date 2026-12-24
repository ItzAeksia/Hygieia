package io.github.itzaeksia.hygieia

import io.github.itzaeksia.hygieia.engine.Alarm
import io.github.itzaeksia.hygieia.engine.Answer
import io.github.itzaeksia.hygieia.engine.Engine
import io.github.itzaeksia.hygieia.engine.Event
import io.github.itzaeksia.hygieia.engine.Loudness
import io.github.itzaeksia.hygieia.engine.MINUTE
import io.github.itzaeksia.hygieia.engine.Outcome
import io.github.itzaeksia.hygieia.engine.State
import io.github.itzaeksia.hygieia.engine.What
import io.github.itzaeksia.hygieia.engine.groups
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

private val LONDON = ZoneId.of("Europe/London")

/** A pretend phone: it has a clock, and wakes only when the engine asked it to. */
private class Phone(start: String, var zone: ZoneId = LONDON) {
    var now = at(start)
    var state = State()
    val log = mutableListOf<Event>()
    var alerts = 0

    fun at(text: String) = LocalDateTime.parse(text).atZone(zone).toInstant().toEpochMilli()

    fun add(time: String, loudness: Loudness = Loudness.LOUD, date: String? = null): Long {
        val alarm = Engine.fresh(Alarm(state.alarms.size + 1L, LocalTime.parse(time), loudness, date?.let(LocalDate::parse)), now, zone)
        state = state.copy(alarms = state.alarms + alarm)
        return alarm.id
    }

    private fun take(outcome: Outcome) {
        state = outcome.state
        log += outcome.events
        if (outcome.alert.isNotEmpty()) alerts++
    }

    fun check() = take(Engine.check(state, now, zone))

    /** Lets time pass. While it's on, the phone wakes for each alarm, and when a ring's five minutes are up. */
    fun until(text: String) {
        val end = at(text)
        while (true) {
            val next = (Engine.wakes(state, now, zone, 12) + state.dues.mapNotNull { it.until }.filter { it > now }).minOrNull()
            if (next == null || next > end) break
            now = next
            check()
        }
        now = end
    }

    /** Nothing happens until it's switched back on. */
    fun offUntil(text: String) {
        now = at(text)
        check()
    }

    fun group() = state.groups().single()
    fun answer(answer: Answer) = take(Engine.answer(state, group().at, answer, now))
    fun snooze() = take(Engine.snooze(state, group().at, now))
    fun silence() = take(Engine.silence(state, group().at, now, "test"))
    fun times(vararg what: What) = log.filter { it.what in what }.map { LocalDateTime.ofInstant(java.time.Instant.ofEpochMilli(it.at), zone).toString().substring(5) }
}

class EngineTest {
    @Test
    fun `an ignored alarm rings four times, ten minutes apart, then waits as not confirmed`() {
        val phone = Phone("2026-12-24T07:00")
        phone.add("08:00")
        phone.until("2026-12-24T12:00")
        assertEquals(listOf("12-24T08:00", "12-24T08:10", "12-24T08:20", "12-24T08:30"), phone.times(What.RANG, What.RANG_AGAIN))
        assertEquals(listOf("12-24T08:05", "12-24T08:15", "12-24T08:25"), phone.times(What.STOPPED))
        assertEquals(listOf("12-24T08:35"), phone.times(What.UNCONFIRMED))
        assertFalse(phone.group().ringing)
        assertNull(phone.group().next)
    }

    @Test
    fun `answering ends it, and it comes back the next day`() {
        for (answer in Answer.entries) {
            val phone = Phone("2026-12-24T07:00")
            phone.add("08:00")
            phone.until("2026-12-24T08:01")
            phone.answer(answer)
            assertTrue(phone.state.dues.isEmpty())
            phone.until("2026-12-25T07:59")
            assertEquals(1, phone.times(What.RANG, What.RANG_AGAIN).size)
            phone.until("2026-12-25T08:00")
            assertTrue(phone.group().ringing)
        }
    }

    @Test
    fun `silencing isn't an answer`() {
        val phone = Phone("2026-12-24T07:00")
        phone.add("08:00")
        phone.until("2026-12-24T08:01")
        phone.silence()
        assertFalse(phone.group().ringing)
        phone.until("2026-12-24T08:10")
        assertTrue(phone.group().ringing)
        phone.until("2026-12-24T08:31")
        phone.silence()
        // That was the last ring, so it's now not confirmed, once.
        phone.until("2026-12-24T10:00")
        assertEquals(listOf("12-24T08:31"), phone.times(What.UNCONFIRMED))
        assertEquals(1, phone.state.dues.size)
    }

    @Test
    fun `putting it off gives ten quiet minutes and a full set of rings`() {
        val phone = Phone("2026-12-24T07:00")
        phone.add("08:00")
        phone.until("2026-12-24T08:32")
        phone.snooze()
        assertFalse(phone.group().ringing)
        phone.until("2026-12-24T10:00")
        assertEquals(listOf("12-24T08:42", "12-24T08:52", "12-24T09:02", "12-24T09:12"), phone.times(What.RANG_AGAIN).drop(3))
    }

    @Test
    fun `a gentle one makes four sounds and never rings`() {
        val phone = Phone("2026-12-24T07:00")
        phone.add("08:00", Loudness.GENTLE)
        phone.until("2026-12-24T08:00")
        assertFalse(phone.group().ringing)
        phone.until("2026-12-24T12:00")
        assertEquals(4, phone.alerts)
        assertEquals(listOf("12-24T08:30"), phone.times(What.UNCONFIRMED))
        assertTrue(phone.times(What.STOPPED).isEmpty())
    }

    @Test
    fun `alarms at the same time are one`() {
        val phone = Phone("2026-12-24T07:00")
        repeat(3) { phone.add("08:00") }
        phone.until("2026-12-24T08:00")
        assertEquals(3, phone.group().dues.size)
        assertEquals(1, phone.alerts)
        phone.answer(Answer.TAKEN)
        assertTrue(phone.state.dues.isEmpty())
    }

    @Test
    fun `alarms a minute apart are answered separately`() {
        val phone = Phone("2026-12-24T07:00")
        phone.add("08:00")
        phone.add("08:01")
        phone.until("2026-12-24T08:01")
        assertEquals(2, phone.state.groups().count { it.ringing })
        phone.state = Engine.answer(phone.state, phone.at("2026-12-24T08:00"), Answer.TAKEN, phone.now).state
        assertEquals(phone.at("2026-12-24T08:01"), phone.group().at)
    }

    @Test
    fun `switched on soon after, it rings late, and later than that it says it was missed`() {
        val soon = Phone("2026-12-24T07:00").apply { add("08:00"); offUntil("2026-12-24T08:29") }
        assertTrue(soon.group().ringing)
        val later = Phone("2026-12-24T07:00").apply { add("08:00"); offUntil("2026-12-24T11:00") }
        assertFalse(later.group().ringing)
        assertEquals(later.at("2026-12-24T08:00"), later.group().at)
        assertEquals(1, later.times(What.MISSED).size)
        assertEquals(1, later.alerts)
        // Checking again and again changes nothing.
        repeat(5) { later.check() }
        assertEquals(1, later.log.size)
    }

    @Test
    fun `off for days, every missed day is in the log and only the last one waits`() {
        val phone = Phone("2026-12-24T07:00")
        phone.add("08:00")
        phone.offUntil("2026-12-27T12:00")
        assertEquals(4, phone.times(What.MISSED).size)
        assertEquals(phone.at("2026-12-27T08:00"), phone.group().at)
        phone.until("2026-12-28T08:00")
        assertTrue(phone.group().ringing)
    }

    @Test
    fun `restarting in the middle of ringing carries on`() {
        val phone = Phone("2026-12-24T07:00")
        phone.add("08:00")
        phone.until("2026-12-24T08:01")
        phone.offUntil("2026-12-24T08:03")
        assertTrue(phone.group().ringing)
        phone.offUntil("2026-12-24T08:12")
        assertEquals(2, phone.times(What.RANG, What.RANG_AGAIN).size)
    }

    @Test
    fun `a new alarm starts with its next time, never one that's gone`() {
        val phone = Phone("2026-12-24T09:00")
        phone.add("08:00")
        phone.check()
        assertTrue(phone.state.dues.isEmpty())
        phone.until("2026-12-25T08:00")
        assertTrue(phone.group().ringing)
    }

    @Test
    fun `midnight works on both sides`() {
        val phone = Phone("2026-12-24T23:00")
        phone.add("23:59")
        phone.add("00:00")
        phone.until("2026-12-25T00:00")
        assertEquals(listOf("12-24T23:59", "12-25T00:00"), phone.times(What.RANG))
    }

    @Test
    fun `a one-off rings on its day only`() {
        val phone = Phone("2026-12-24T07:00")
        phone.add("08:00", date = "2026-12-26")
        phone.until("2026-12-30T00:00")
        assertEquals(listOf("12-26T08:00"), phone.times(What.RANG))
        assertTrue(phone.state.alarms.isEmpty())
    }

    @Test
    fun `an unanswered day gives way to the next`() {
        val phone = Phone("2026-12-24T07:00")
        phone.add("08:00")
        phone.until("2026-12-25T08:00")
        assertEquals(1, phone.times(What.REPLACED).size)
        assertEquals(phone.at("2026-12-25T08:00"), phone.group().at)
    }

    @Test
    fun `in spring a time that's skipped rings as the clocks change`() {
        val phone = Phone("2027-03-27T12:00")
        phone.add("01:30")
        phone.until("2027-03-28T12:00")
        assertEquals(listOf("03-28T02:00"), phone.times(What.RANG))
    }

    @Test
    fun `in autumn a time that comes twice rings once`() {
        val phone = Phone("2026-10-24T12:00")
        phone.add("01:30")
        phone.until("2026-10-25T12:00")
        assertEquals(1, phone.times(What.RANG).size)
        phone.until("2026-10-26T12:00")
        assertEquals(2, phone.times(What.RANG).size)
    }

    @Test
    fun `flying west doesn't ring the same day twice`() {
        val phone = Phone("2026-12-24T07:00")
        phone.add("08:00")
        phone.until("2026-12-24T09:00")
        phone.answer(Answer.TAKEN)
        phone.zone = ZoneId.of("America/New_York")
        phone.check()
        phone.until("2026-12-24T23:00")
        assertEquals(1, phone.times(What.RANG).size)
        phone.until("2026-12-25T08:00")
        assertTrue(phone.group().ringing)
    }

    @Test
    fun `flying east past a time shows it as missed`() {
        val phone = Phone("2026-12-24T10:00")
        phone.add("15:00")
        phone.zone = ZoneId.of("Asia/Tokyo")
        phone.check()
        assertEquals(1, phone.times(What.MISSED).size)
        assertEquals(1, phone.state.dues.size)
    }

    @Test
    fun `a clock set years ahead and put right doesn't silence anything`() {
        val phone = Phone("2026-12-24T07:00")
        phone.add("08:00")
        phone.offUntil("2036-12-24T09:00")
        assertTrue(phone.log.size < 20)
        phone.now = phone.at("2026-12-24T07:30")
        phone.check()
        phone.until("2026-12-24T08:00")
        assertTrue(phone.state.groups().any { it.ringing && it.at == phone.at("2026-12-24T08:00") })
    }

    @Test
    fun `a clock put back while waiting doesn't stretch the wait`() {
        val phone = Phone("2026-12-24T07:00")
        phone.add("08:00")
        phone.until("2026-12-24T08:06")
        phone.now -= 5 * 60 * MINUTE
        phone.check()
        assertTrue(phone.group().next!! <= phone.now + 10 * MINUTE)
    }

    @Test
    fun `a clock corrected by seconds doesn't ring twice`() {
        val phone = Phone("2026-12-24T07:00")
        phone.add("08:00")
        phone.until("2026-12-24T08:00")
        phone.answer(Answer.TAKEN)
        phone.now -= 3_000
        phone.check()
        phone.now += 10_000
        phone.check()
        assertEquals(1, phone.times(What.RANG).size)
    }

    @Test
    fun `the overnight test only makes a note`() {
        val phone = Phone("2026-12-24T22:00")
        phone.add("04:00", Loudness.SILENT, "2026-12-25")
        phone.until("2026-12-25T07:00")
        assertEquals(0, phone.alerts)
        assertEquals(listOf("12-25T04:00"), phone.times(What.NIGHT))
        assertTrue(phone.state.alarms.isEmpty() && phone.state.dues.isEmpty())
    }

    @Test
    fun `several wake-ups are set ahead, in order`() {
        val phone = Phone("2026-12-24T07:00")
        listOf("08:00", "14:00", "22:00", "08:00").forEach { phone.add(it) }
        val wakes = Engine.wakes(phone.state, phone.now, LONDON, 12)
        assertEquals(12, wakes.size)
        assertEquals(wakes.sorted().distinct(), wakes)
        assertEquals(phone.at("2026-12-24T08:00"), wakes.first())
    }

    /** Losing any one wake-up only delays things until the next. */
    @Test
    fun `losing a wake-up is caught at the next one`() {
        val phone = Phone("2026-12-24T07:00")
        phone.add("08:00")
        phone.add("08:20")
        phone.offUntil("2026-12-24T08:20")
        assertEquals(2, phone.state.groups().count { it.ringing })
    }
}
