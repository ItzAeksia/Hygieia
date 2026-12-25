package io.github.itzaeksia.hygieia

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.itzaeksia.hygieia.data.HygieiaDatabase
import io.github.itzaeksia.hygieia.engine.Answer
import io.github.itzaeksia.hygieia.engine.Fact
import io.github.itzaeksia.hygieia.medicine.Course
import io.github.itzaeksia.hygieia.medicine.DoseTime
import io.github.itzaeksia.hygieia.medicine.Medicine
import io.github.itzaeksia.hygieia.medicine.Record
import io.github.itzaeksia.hygieia.medicine.Said
import io.github.itzaeksia.hygieia.medicine.Step
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.time.LocalDate
import kotlin.test.assertEquals
import kotlin.test.assertNull

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], application = android.app.Application::class)
class DatabaseTest {
    private lateinit var database: HygieiaDatabase
    private val day = LocalDate.of(2026, 12, 24)
    private val course = Course(Medicine(9, 1, "Test", start = day), listOf(DoseTime(90, 9, amount = 1_500), DoseTime(91, 9, minute = 1200)), listOf(Step(9, 0, 5), Step(9, 1, 0)))

    @Before
    fun open() {
        database = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), HygieiaDatabase::class.java).allowMainThreadQueries().build()
        runBlocking { database.courses().begin() }
    }

    @After fun close() = database.close()

    @Test
    fun `starts with one person and four parts of the day, once`() = runBlocking {
        database.courses().begin()
        assertEquals(listOf("Me"), database.courses().profiles().map { it.name })
        assertEquals(listOf("Morning", "Lunchtime", "Evening", "Bedtime"), database.courses().parts().map { it.name })
    }

    @Test
    fun `editing a medicine keeps its history`() = runBlocking {
        database.courses().save(course)
        database.records().learn(listOf(Fact(90, day, Answer.TAKEN, 5, 5)))
        val edited = course.copy(medicine = course.medicine.copy(name = "New name"), times = listOf(course.times[1].copy(minute = 1260), DoseTime(92, 9)), steps = emptyList())
        database.courses().save(edited)
        assertEquals(edited, database.courses().all().single())
        assertEquals(Said.TAKEN, database.records().find(90, day)?.said)
        database.courses().delete(9)
        assertNull(database.records().find(90, day))
    }

    @Test
    fun `what the alarms found out is written once, however often it's sent`() = runBlocking {
        database.courses().save(course)
        val records = database.records()
        val due = Fact(90, day, null, 100, 100, 1)
        val taken = Fact(90, day, Answer.TAKEN, 200, 200, 2)
        repeat(3) { records.learn(listOf(due, taken)) }
        val one = records.since(day).single()
        assertEquals(Record(one.id, 9, 90, day, 100, 1_500, Said.TAKEN, 200, 200), one)
        records.note(one.id, "Felt fine")
        records.learn(listOf(Fact(90, day, Answer.SKIPPED, 300, 300, 3)))
        assertEquals(one.copy(said = Said.SKIPPED, taken = null, noted = 300, note = "Felt fine"), records.since(day).single())
        // A time that's gone, with nothing written about it, has nowhere to go and does no harm.
        records.learn(listOf(Fact(12345, day, Answer.TAKEN, 1, 1, 4)))
        assertEquals(1, records.since(day).size)
    }

    @Test
    fun `one that was waiting becomes due, and impossible ones are dropped`() = runBlocking {
        database.courses().save(course)
        val records = database.records()
        records.insert(Record(medicineId = 9, timeId = 90, day = day, amount = 1_000, said = Said.WAITING, noted = 1))
        records.learn(listOf(Fact(90, day, null, 50, 60)))
        assertEquals(Said.UNCONFIRMED, records.find(90, day)?.said)
        records.dropImpossible(59)
        assertNull(records.find(90, day))
    }

    @Test
    fun `extra doses on one day don't clash`() = runBlocking {
        database.courses().save(course)
        repeat(3) { database.records().insert(Record(medicineId = 9, day = day, amount = 1_000, said = Said.TAKEN, taken = 1, noted = 1)) }
        assertEquals(3, database.records().since(day).size)
    }
}
