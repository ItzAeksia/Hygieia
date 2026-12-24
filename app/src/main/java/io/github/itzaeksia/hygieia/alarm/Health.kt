package io.github.itzaeksia.hygieia.alarm

import android.app.ActivityManager
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings

enum class Mark { GOOD, BAD, UNSURE }

/** One line of the reliability check. [fix] opens the setting. */
data class Check(val name: String, val mark: Mark, val about: String, val button: String? = null, val fix: Intent? = null)

/** What stands between an alarm and the person, as far as the phone will say. */
fun health(context: Context): List<Check> {
    val centre = context.centre
    val self = Uri.fromParts("package", context.packageName, null)
    val notifications = context.getSystemService(NotificationManager::class.java)
    val power = context.getSystemService(PowerManager::class.java)
    val audio = context.getSystemService(AudioManager::class.java)
    fun good(yes: Boolean) = if (yes) Mark.GOOD else Mark.BAD

    return buildList {
        val allowed = centre.notices.allowed()
        val whole = allowed && !centre.notices.turnedOff()
        add(Check(
            "Notifications", good(whole),
            if (whole) "Allowed" else if (allowed) "Some kinds are turned off, so an alarm could be missed" else "Turned off, so you'd hear an alarm but not see it",
            "Notification settings", Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName),
        ))
        val exact = centre.canBeExact()
        add(Check(
            "Exact alarms", good(exact), if (exact) "Allowed" else "Not allowed, so alarms could be very late",
            "Alarm settings", if (Build.VERSION.SDK_INT >= 31) Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, self) else null,
        ))
        if (Build.VERSION.SDK_INT >= 34) {
            val full = notifications.canUseFullScreenIntent()
            add(Check(
                "Full-screen alarms", good(full), if (full) "Allowed" else "Turned off. Alarms still ring, but don't open over the lock screen",
                "Full-screen settings", Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, self),
            ))
        }
        val free = power.isIgnoringBatteryOptimizations(context.packageName)
        val blocked = Build.VERSION.SDK_INT >= 28 && context.getSystemService(ActivityManager::class.java).isBackgroundRestricted
        add(Check(
            "Battery limits", good(free && !blocked),
            if (blocked) "The phone is restricting Hygieia in the background" else if (free) "Hygieia is unrestricted" else "The phone may limit Hygieia. Find it in the list and choose \"Don't optimise\" or \"Unrestricted\"",
            "Battery settings",
            if (blocked) Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, self) else Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS),
        ))
        val volume = audio.getStreamVolume(AudioManager.STREAM_ALARM)
        val most = audio.getStreamMaxVolume(AudioManager.STREAM_ALARM)
        val lowest = if (Build.VERSION.SDK_INT >= 28) audio.getStreamMinVolume(AudioManager.STREAM_ALARM) else 0
        add(Check(
            "Alarm volume", good(volume > lowest || lowest >= most), if (volume > lowest) "$volume out of $most" else "At its lowest, so you might only feel a vibration",
            "Sound settings", Intent(Settings.ACTION_SOUND_SETTINGS),
        ))
        val (mark, about) = when (notifications.currentInterruptionFilter) {
            NotificationManager.INTERRUPTION_FILTER_ALL -> Mark.GOOD to "Off"
            NotificationManager.INTERRUPTION_FILTER_ALARMS -> Mark.GOOD to "On, but alarms are let through"
            NotificationManager.INTERRUPTION_FILTER_NONE -> Mark.BAD to "On and blocking everything, alarms included"
            else -> Mark.UNSURE to "On. Hygieia can't see its rules, so check that alarms are allowed"
        }
        add(Check("Do Not Disturb", mark, about, "Do Not Disturb settings", Intent("android.settings.ZEN_MODE_SETTINGS")))
    }
}

/** What a maker adds on top of Android. Apps can't read these settings, so all we can do is say where they are. */
data class Brand(val name: String, val steps: List<String>, val more: String)

fun brand(maker: String = Build.MANUFACTURER, label: String = Build.BRAND): Brand {
    val names = "$maker $label".lowercase()
    fun any(vararg words: String) = words.any { it in names }
    return when {
        any("samsung") -> Brand("Samsung", listOf(
            "Settings > Battery > Background usage limits > Never auto sleeping apps, then add Hygieia",
            "Check Hygieia isn't listed under Sleeping apps or Deep sleeping apps",
        ), "samsung")
        any("xiaomi", "redmi", "poco") -> Brand("Xiaomi, Redmi and Poco", listOf(
            "Settings > Apps > Manage apps > Hygieia, then turn on Autostart",
            "In the same place, set Battery saver to No restrictions",
            "Under Other permissions, allow Show on Lock screen and Open new windows while running in the background",
        ), "xiaomi")
        any("oneplus", "oppo", "realme") -> Brand("OnePlus, Oppo and Realme", listOf(
            "Settings > Apps > App management > Hygieia > Battery usage, then allow background activity and auto launch",
            "Look again now and then, as some of these phones turn it back by themselves",
        ), if (any("oneplus")) "oneplus" else if (any("realme")) "realme" else "oppo")
        any("vivo", "iqoo") -> Brand("Vivo", listOf(
            "Settings > Apps > Permission management > Autostart, then turn on Hygieia",
            "Settings > Battery > Background power consumption management > Hygieia, then allow it",
        ), "vivo")
        any("huawei", "honor") -> Brand("Huawei and Honor", listOf(
            "Settings > Battery > App launch, then turn off Manage automatically for Hygieia",
            "Turn on all three: Auto-launch, Secondary launch and Run in background",
        ), "huawei")
        else -> Brand(maker.replaceFirstChar(Char::uppercase), listOf(
            "Open Hygieia's app settings and set its battery use to Unrestricted",
            "If your phone has settings for auto-start or sleeping apps, let Hygieia start and never sleep",
        ), "")
    }
}
