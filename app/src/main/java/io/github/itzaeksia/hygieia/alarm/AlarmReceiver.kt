package io.github.itzaeksia.hygieia.alarm

import android.app.AlarmManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import io.github.itzaeksia.hygieia.engine.Answer
import io.github.itzaeksia.hygieia.engine.What
import java.time.ZoneId

/** Wakes up for alarms, notification buttons, restarts, updates and clock changes. Other apps can't call it. */
class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val centre = context.centre
        val at = intent.getLongExtra(AT, 0)
        when (intent.action) {
            RING -> centre.update()
            TAKEN -> centre.answer(at, Answer.TAKEN)
            SKIP -> centre.answer(at, Answer.SKIPPED)
            SNOOZE -> centre.snooze(at)
            SWIPED -> centre.silence(at, "notification swiped away", again = true)
            Intent.ACTION_LOCKED_BOOT_COMPLETED -> centre.update(What.RESTARTED)
            Intent.ACTION_BOOT_COMPLETED -> centre.update(What.UNLOCKED)
            Intent.ACTION_MY_PACKAGE_REPLACED -> centre.update(What.UPDATED)
            Intent.ACTION_TIME_CHANGED -> centre.update(What.CLOCK)
            Intent.ACTION_TIMEZONE_CHANGED -> centre.update(What.ZONE, note = ZoneId.systemDefault().id)
            AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED -> centre.update(What.PERMISSION)
        }
    }

    companion object {
        const val AT = "at"
        const val RING = "io.github.itzaeksia.hygieia.RING"
        const val TAKEN = "io.github.itzaeksia.hygieia.TAKEN"
        const val SKIP = "io.github.itzaeksia.hygieia.SKIP"
        const val SNOOZE = "io.github.itzaeksia.hygieia.SNOOZE"
        const val SWIPED = "io.github.itzaeksia.hygieia.SWIPED"
    }
}
