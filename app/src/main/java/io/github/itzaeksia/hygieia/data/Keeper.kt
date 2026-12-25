package io.github.itzaeksia.hygieia.data

import io.github.itzaeksia.hygieia.alarm.AlarmCentre
import io.github.itzaeksia.hygieia.alarm.Named
import io.github.itzaeksia.hygieia.medicine.Amount
import io.github.itzaeksia.hygieia.medicine.Planner
import io.github.itzaeksia.hygieia.medicine.Record
import io.github.itzaeksia.hygieia.medicine.Said
import io.github.itzaeksia.hygieia.medicine.Status
import io.github.itzaeksia.hygieia.medicine.gapWords
import io.github.itzaeksia.hygieia.medicine.sensible
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.LocalDate
import java.time.ZoneId

/**
 * Keeps the encrypted database and the alarms in step. What the alarms found out goes into the database,
 * then the database's schedules go back out as a month of alarms. Nothing here has to work for an alarm
 * that's already set to ring.
 */
class Keeper(private val centre: AlarmCentre, private val holder: DatabaseHolder, private val settings: SettingsStore) {
    /** Lasts as long as the app, not a screen, so closing the app straight after saving loses nothing. */
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val turn = Mutex()

    /** [then] runs whatever happens, so a wake-up can be let go. */
    fun soon(then: () -> Unit = {}): Job = scope.launch {
        try {
            sync()
        } finally {
            then()
        }
    }

    /** Called on the main thread. The slow parts move themselves off it. */
    suspend fun sync() = turn.withLock {
        if (!centre.unlocked) return@withLock
        val now = System.currentTimeMillis()
        try {
            val database = holder.open() ?: return@withLock centre.notices.problem(
                "Your medicines couldn't be unlocked. Alarms that are already set will still ring, without names. Open Hygieia.",
            )
            val records = database.records()
            val facts = centre.state.value.facts
            if (facts.isNotEmpty()) {
                records.learn(facts)
                centre.forget(facts.last().number)
            }
            records.dropImpossible(now + 60 * 60_000)
            val zone = ZoneId.systemDefault()
            val courses = database.courses().all()
            val planner = Planner(courses, database.courses().parts(), settings.settings.value.quiet, zone)
            val known = records.since(LocalDate.now(zone).minusDays(2)).sensible(now)
            // Answers given while this was running are written next time round, which they've already asked for.
            val names = courses.filter { it.medicine.status == Status.ACTIVE }.flatMap { course ->
                course.times.map { it.id to Named(course.medicine.name, Amount.words(it.amount, course.medicine.unit), course.id) }
            }.toMap()
            centre.plan(planner.alarms(known, now), names)

            val open = centre.state.value.dues.filter { it.dose && (it.next != null || it.until != null) }.map { it.alarm to it.day!! }.toSet()
            for (stuck in planner.stuck(known, open, now)) {
                val slot = stuck.slot
                val new = records.insertIfNew(Record(medicineId = slot.medicine.id, timeId = slot.time.id, day = slot.day, amount = slot.time.amount, said = Said.WAITING, noted = now))
                if (new > 0) centre.notices.waiting(slot.time.id, slot.medicine.name, stuck.on.name, gapWords(slot.time.gap))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            centre.notices.problem("Hygieia couldn't save or read your medicines. The phone may be full. Alarms that are already set will still ring.")
        }
    }
}
