package io.github.itzaeksia.hygieia.alarm

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.net.Uri
import android.os.Build
import io.github.itzaeksia.hygieia.MainActivity
import io.github.itzaeksia.hygieia.R
import io.github.itzaeksia.hygieia.RingActivity
import io.github.itzaeksia.hygieia.engine.Group
import io.github.itzaeksia.hygieia.engine.nearClock
import io.github.itzaeksia.hygieia.engine.status
import java.time.ZoneId

/** Every notification. Each due moment has one, which stays until it's answered. */
class Notices(private val app: Context) {
    private val manager = app.getSystemService(NotificationManager::class.java)

    /** What each dose is called, once known. */
    var names: Map<Long, Named> = emptyMap()

    /** Whether names are left out of notifications. */
    var hide: () -> Boolean = { false }

    /** What each one last said, so nothing is sent twice. Empty in a new process, so all are put back then. */
    private val shown = mutableMapOf<Int, String>()

    /**
     * Gentle ones that have made their sound, with when they'll sound again. Until then they stay as they
     * are: moving one to the silent kind straight away would cut its sound off.
     */
    private val sounded = mutableMapOf<Int, Long?>()

    fun allowed() = manager.areNotificationsEnabled() &&
        (Build.VERSION.SDK_INT < 33 || app.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED)

    /** Kinds of notification that someone has turned off in the phone's settings. */
    fun turnedOff(): Boolean {
        makeChannels()
        return listOf(LOUD, GENTLE, QUIET).any { manager.getNotificationChannel(it)?.importance == NotificationManager.IMPORTANCE_NONE }
    }

    fun show(groups: List<Group>, alert: Set<Long>, again: Long?) {
        makeChannels()
        val loudest = groups.firstOrNull { it.ringing }
        val wanted = groups.filter { it != loudest }.associateBy { id(it.at) }
        manager.activeNotifications.filter { it.tag == null }.map { it.id }.filter { it >= FIRST && it !in wanted }.forEach(manager::cancel)
        shown.keys.retainAll(wanted.keys)
        sounded.keys.retainAll(wanted.keys)
        if (again != null) sounded.remove(id(again))
        for ((id, group) in wanted) {
            val noisy = group.at in alert && !group.ringing
            if (noisy) sounded[id] = group.next
            val fresh = id in sounded && sounded[id] == group.next && !group.snoozed
            val channel = if (group.ringing) LOUD else if (fresh) GENTLE else QUIET
            val words = "$channel ${group.status(ZoneId.systemDefault())} ${what(group)}"
            if (shown[id] == words && !noisy && again != group.at) continue
            shown[id] = words
            manager.notify(id, build(group, channel, noisy))
        }
    }

    /** The one the ringing service holds. Opens over the lock screen. */
    fun ringing(group: Group): Notification = build(group, LOUD, noisy = true)

    /** For the moment between the last answer and the service stopping. */
    fun finishing(): Notification {
        makeChannels()
        return Notification.Builder(app, QUIET).setSmallIcon(R.drawable.ic_notification).setContentTitle("Hygieia").build()
    }

    private fun build(group: Group, channel: String, noisy: Boolean): Notification {
        makeChannels()
        val zone = ZoneId.systemDefault()
        val now = System.currentTimeMillis()
        val open = Intent(app, if (group.ringing) RingActivity::class.java else MainActivity::class.java).setFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val opening = PendingIntent.getActivity(app, if (group.ringing) 1 else 0, open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val what = what(group)
        val question = if (noisy) "Did you take it?" else group.status(zone)
        val text = if (what == null) question else "$what\n$question"
        val builder = Notification.Builder(app, channel)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(0xFF7F4FF0.toInt())
            .setContentTitle("Due at ${nearClock(group.at, now, zone)}")
            .setContentText(text.replace("\n", ". "))
            .setStyle(Notification.BigTextStyle().bigText(text))
            .setCategory(Notification.CATEGORY_ALARM)
            // On the lock screen the phone's own setting decides. If it hides things, this is all it shows.
            .setVisibility(if (what == null) Notification.VISIBILITY_PUBLIC else Notification.VISIBILITY_PRIVATE)
            .setPublicVersion(Notification.Builder(app, channel).setSmallIcon(R.drawable.ic_notification).setContentTitle("Due at ${nearClock(group.at, now, zone)}").setContentText(question).build())
            .setShowWhen(false)
            .setOngoing(true)
            .setOnlyAlertOnce(!noisy)
            .setContentIntent(opening)
            // Newer phones let any notification be swiped away. This is how it finds its way back.
            .setDeleteIntent(button(AlarmReceiver.SWIPED, group.at))
            .addAction(action("Taken", AlarmReceiver.TAKEN, group.at))
            .addAction(action("In 10 min", AlarmReceiver.SNOOZE, group.at))
            .addAction(action("Skip", AlarmReceiver.SKIP, group.at))
        if (group.ringing) builder.setFullScreenIntent(opening, true)
        if (Build.VERSION.SDK_INT >= 31) builder.setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE)
        return builder.build()
    }

    /** The medicines in a group, or how many there are if names are hidden or not known yet. */
    private fun what(group: Group): String? {
        val doses = group.dues.filter { it.dose }
        val known = doses.mapNotNull { names[it.alarm] }
        return when {
            doses.isEmpty() -> "Test alarm"
            !hide() && known.size == doses.size -> known.joinToString("\n") { "${it.name}, ${it.amount}" }
            doses.size > 1 -> "${doses.size} medicines"
            else -> null
        }
    }

    /** A dose that's timed from another one that was skipped or never confirmed. */
    fun waiting(time: Long, name: String, first: String, gap: String) {
        makeChannels()
        val open = PendingIntent.getActivity(app, 0, Intent(app, MainActivity::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val text = if (hide()) "It's timed from another one that you haven't confirmed." else "It's $gap after $first, which you haven't confirmed taking."
        manager.notify(
            "waiting", (time % Int.MAX_VALUE).toInt(),
            Notification.Builder(app, GENTLE).setSmallIcon(R.drawable.ic_notification).setColor(0xFF7F4FF0.toInt())
                .setContentTitle(if (hide()) "A medicine is waiting" else "$name is waiting").setContentText(text).setStyle(Notification.BigTextStyle().bigText(text))
                .setVisibility(Notification.VISIBILITY_PRIVATE).setContentIntent(open).setAutoCancel(true).build(),
        )
    }

    private fun action(label: String, what: String, at: Long) = Notification.Action.Builder(null, label, button(what, at)).build()

    private fun button(what: String, at: Long): PendingIntent {
        // Extras alone don't tell two pending intents apart, so the moment goes in the address too.
        val intent = Intent(app, AlarmReceiver::class.java).setAction(what).setData(Uri.fromParts("hygieia", "$at", null)).putExtra(AlarmReceiver.AT, at)
        return PendingIntent.getBroadcast(app, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    /** Rings by itself, if Android won't let the service start. */
    fun fallback(group: Group) {
        makeChannels()
        val sound = Uri.parse("android.resource://${app.packageName}/${R.raw.chime}")
        manager.createNotificationChannel(NotificationChannel(BACKUP, "Backup alarm sound", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "Only used if the phone blocks the normal alarm"
            setSound(sound, AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build())
            enableVibration(true)
        })
        val notification = build(group, BACKUP, noisy = true).apply { flags = flags or Notification.FLAG_INSISTENT }
        manager.notify(id(group.at), notification)
        shown.remove(id(group.at))
    }

    fun problem(text: String) {
        makeChannels()
        val open = PendingIntent.getActivity(app, 0, Intent(app, MainActivity::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        manager.notify(
            PROBLEM,
            Notification.Builder(app, GENTLE).setSmallIcon(R.drawable.ic_notification).setContentTitle("Hygieia needs you")
                .setContentText(text).setStyle(Notification.BigTextStyle().bigText(text)).setContentIntent(open).setAutoCancel(true).build(),
        )
    }

    private fun makeChannels() {
        fun make(id: String, name: String, about: String, importance: Int, change: NotificationChannel.() -> Unit = {}) =
            manager.createNotificationChannel(NotificationChannel(id, name, importance).apply { description = about; change() })
        make(LOUD, "Loud alarms", "Shown while a loud alarm rings. The sound comes from Hygieia itself, at your alarm volume.", NotificationManager.IMPORTANCE_HIGH) {
            setSound(null, null)
            enableVibration(false)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }
        make(GENTLE, "Gentle alarms", "An ordinary notification with a sound", NotificationManager.IMPORTANCE_HIGH)
        make(QUIET, "Waiting for an answer", "Stays, without a sound, until you say what happened", NotificationManager.IMPORTANCE_LOW)
    }

    companion object {
        const val RINGING = 1
        private const val PROBLEM = 2
        private const val FIRST = 1_000
        private const val LOUD = "loud"
        private const val GENTLE = "gentle"
        private const val QUIET = "waiting"
        private const val BACKUP = "backup"

        /** Seconds since 1970 would nearly fill the space, so this counts from 2020. */
        fun id(at: Long): Int = FIRST + ((at - 1_577_836_800_000) / 1_000).mod(Int.MAX_VALUE - FIRST)
    }
}
