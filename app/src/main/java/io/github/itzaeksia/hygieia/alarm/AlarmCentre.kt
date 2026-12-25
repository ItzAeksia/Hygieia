package io.github.itzaeksia.hygieia.alarm

import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.PowerManager
import android.os.UserManager
import io.github.itzaeksia.hygieia.HygieiaApp
import io.github.itzaeksia.hygieia.MainActivity
import io.github.itzaeksia.hygieia.engine.Alarm
import io.github.itzaeksia.hygieia.engine.Answer
import io.github.itzaeksia.hygieia.engine.Engine
import io.github.itzaeksia.hygieia.engine.Event
import io.github.itzaeksia.hygieia.engine.Group
import io.github.itzaeksia.hygieia.engine.Loudness
import io.github.itzaeksia.hygieia.engine.Outcome
import io.github.itzaeksia.hygieia.engine.State
import io.github.itzaeksia.hygieia.engine.What
import io.github.itzaeksia.hygieia.engine.groups
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.util.Locale
import kotlin.random.Random

/**
 * Joins the rules to the phone. Every change goes through [update], which checks what's due, makes the
 * noise, saves, and sets the next alarms, in that order, so a full disk can't stop something ringing.
 * Only ever used from the main thread.
 */
class AlarmCentre(private val app: HygieiaApp) {
    /** Android's name for storage that opens before the first unlock. */
    private val early = app.createDeviceProtectedStorageContext()
    private val store = Store(File(early.filesDir, "alarms.json"))
    private val alarms = app.getSystemService(AlarmManager::class.java)
    private val awake = app.getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "hygieia:ringing").apply { setReferenceCounted(false) }
    val notices = Notices(app)

    /** Told when there's something for the encrypted database, on the main thread. */
    var onFacts: () -> Unit = {}

    /** What each dose is called. Only known once the phone is unlocked and the database is open. */
    val names = MutableStateFlow<Map<Long, Named>>(emptyMap())

    private val current: MutableStateFlow<State>
    val state: StateFlow<State> get() = current

    /** True if the saved alarms couldn't be read. The home screen says so until someone adds them again. */
    val lost = MutableStateFlow(File(early.filesDir, "alarms.json.unreadable").exists())

    init {
        val saved = store.read()
        if (saved == null) {
            lost.value = true
            notices.problem("Your alarms couldn't be read, so none will ring. Open Hygieia and add them again.")
        }
        current = MutableStateFlow(saved ?: State())
    }

    val unlocked: Boolean get() = app.getSystemService(UserManager::class.java).isUserUnlocked

    fun canBeExact() = Build.VERSION.SDK_INT < 31 || alarms.canScheduleExactAlarms()

    /**
     * [notes] are things that just happened, for the log. [again] puts back a notification that was swiped away.
     */
    fun update(vararg notes: What, note: String = "", again: Boolean = false, change: (State, Long) -> Outcome = { state, _ -> Outcome(state) }) {
        val now = System.currentTimeMillis()
        val zone = ZoneId.systemDefault()
        val changed = change(current.value, now)
        val checked = Engine.check(changed.state, now, zone)
        val events = notes.map { Event(now, it, note = note) } + changed.events + checked.events
        var number = checked.state.lastNumber
        val state = checked.state.copy(events = checked.state.events + events.map { it.copy(number = ++number) }, lastNumber = number)
        current.value = state

        val refused = ring(state.groups())
        notices.show(state.groups(), checked.alert, again)
        if (refused != null) notices.fallback(refused)
        setAlarms(state, now, zone)
        save(state)
        if (state.facts.isNotEmpty()) onFacts()
    }

    private fun save(state: State) {
        try {
            store.write(state)
            // Saved before moving, and the log ignores repeats, so a crash in between loses nothing.
            if (state.events.isNotEmpty() && unlocked) {
                log.add(state.events)
                current.value = state.copy(events = emptyList())
                store.write(current.value)
            }
        } catch (_: Exception) {
            notices.problem("Hygieia couldn't save. The phone may be full. Alarms may be lost if it restarts.")
        }
    }

    private val log by lazy { Log(File(app.filesDir, "log.txt")) }

    fun history(): List<Event> = if (unlocked) log.read() else current.value.events

    /** Starts, changes or stops the sound to match what's due. Gives back an alarm that Android won't let it ring. */
    private fun ring(groups: List<Group>): Group? {
        var refused: Group? = null
        val loud = groups.firstOrNull { it.ringing }
        val running = RingService.running
        when {
            running != null -> running.follow(loud)
            loud != null -> {
                // Keeps the phone awake until the service takes over, and in case it can't.
                awake.acquire(6 * 60_000)
                try {
                    app.startForegroundService(Intent(app, RingService::class.java))
                } catch (_: Exception) {
                    // Android won't let the sound start by itself, so a notification plays it instead.
                    refused = loud
                }
            }
        }
        if (loud == null && awake.isHeld) awake.release()
        return refused
    }

    @SuppressLint("MissingPermission")
    private fun setAlarms(state: State, now: Long, zone: ZoneId) {
        val wakes = Engine.wakes(state, now, zone, SLOTS)
        val open = PendingIntent.getActivity(app, 0, Intent(app, MainActivity::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        for (slot in 0 until SLOTS) {
            val intent = PendingIntent.getBroadcast(
                app, slot, Intent(app, AlarmReceiver::class.java).setAction(AlarmReceiver.RING), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            val at = wakes.getOrNull(slot)
            when {
                at == null -> alarms.cancel(intent)
                // The kind made for alarm clocks. Android doesn't delay it to save battery.
                canBeExact() -> alarms.setAlarmClock(AlarmManager.AlarmClockInfo(at, open), intent)
                else -> alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, intent)
            }
        }
    }

    fun add(time: LocalTime, loudness: Loudness, daily: Boolean) = update { state, now ->
        val zone = ZoneId.systemDefault()
        val today = LocalDateTime.now(zone).toLocalDate()
        val date = if (daily) null else if (Engine.moment(today, time, zone) > now) today else today.plusDays(1)
        put(state, now, time, loudness, date)
    }

    /** Goes through exactly the same steps as a real one. */
    fun testInAMinute() = update { state, now ->
        val then = LocalDateTime.now().plusMinutes(1).withNano(0)
        put(state, now, then.toLocalTime(), Loudness.LOUD, then.toLocalDate())
    }

    /** Wakes the phone at 4am without a sound, when phones sleep deepest, and logs how late it was. */
    fun testOvernight() = update { state, now ->
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        val time = LocalTime.of(4, 0)
        val date = if (Engine.moment(today, time, zone) > now) today else today.plusDays(1)
        put(state.copy(alarms = state.alarms.filter { it.loudness != Loudness.SILENT }), now, time, Loudness.SILENT, date)
    }

    private fun put(state: State, now: Long, time: LocalTime, loudness: Loudness, date: LocalDate?): Outcome {
        val alarm = Engine.fresh(Alarm(Random.nextLong(1, Long.MAX_VALUE), time, loudness, date), now, ZoneId.systemDefault())
        return Outcome(state.copy(alarms = state.alarms + alarm), listOf(Event(now, What.ADDED, note = alarm.words())))
    }

    fun delete(alarm: Alarm) = update { state, now ->
        Outcome(state.copy(alarms = state.alarms.filter { it.id != alarm.id }), listOf(Event(now, What.DELETED, note = alarm.words())))
    }

    fun answer(at: Long, answer: Answer, only: Set<Long>? = null) = update { state, now -> Engine.answer(state, at, answer, now, only) }

    fun settle(time: Long, day: LocalDate, answer: Answer, taken: Long) = update { state, now -> Engine.settle(state, time, day, answer, taken, now) }

    /** The database has these now. */
    fun forget(upTo: Long) = update { state, _ -> Outcome(state.copy(facts = state.facts.filter { it.number > upTo })) }

    /** Swaps in a new month of doses, with what to call them. */
    fun plan(plan: List<Alarm>, named: Map<Long, Named>) {
        val fresh = names.value != named
        names.value = named
        notices.names = named
        update(again = fresh) { state, now -> Outcome(Engine.plan(state, plan, named.keys, now, ZoneId.systemDefault())) }
    }

    /** When everything has been deleted to start again. */
    fun dropDoses() = update { state, _ -> Outcome(state.copy(alarms = state.alarms.filter { !it.dose }, dues = state.dues.filter { !it.dose }, facts = emptyList())) }

    fun snooze(at: Long) = update { state, now -> Engine.snooze(state, at, now) }

    fun silence(at: Long, how: String, again: Boolean = false) = update(again = again) { state, now -> Engine.silence(state, at, now, how) }

    fun checked() = update { state, _ -> Outcome(state.copy(checkedOn = Build.FINGERPRINT)) }

    fun foundAgain() {
        File(early.filesDir, "alarms.json.unreadable").delete()
        lost.value = false
    }

    private companion object {
        const val SLOTS = 12
    }
}

/** A dose as it's shown to people. */
data class Named(val name: String, val amount: String, val medicine: Long)

fun Alarm.words(): String {
    val clock = if (time.second == 0) "$time" else "%02d:%02d".format(Locale.UK, time.hour, time.minute)
    val kind = when (loudness) {
        Loudness.LOUD -> "loud"
        Loudness.VIBRATE -> "vibration only"
        Loudness.GENTLE -> "gentle"
        Loudness.SILENT -> "overnight test"
    }
    return "$clock, ${if (date == null) "every day" else "once"}, $kind"
}

val Context.centre: AlarmCentre get() = (applicationContext as HygieiaApp).centre
