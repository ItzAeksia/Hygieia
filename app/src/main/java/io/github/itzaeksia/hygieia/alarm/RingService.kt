package io.github.itzaeksia.hygieia.alarm

import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.provider.Settings
import io.github.itzaeksia.hygieia.R
import io.github.itzaeksia.hygieia.engine.Group
import io.github.itzaeksia.hygieia.engine.Loudness
import io.github.itzaeksia.hygieia.engine.groups

/** The sounds that come with the app. The number is what's saved, so the order can't change. */
enum class Sound(val label: String, val file: Int) {
    CHIME("Chime", R.raw.chime),
    HARP("Harp", R.raw.harp),
    BELL("Bell", R.raw.bell),
    MARIMBA("Marimba", R.raw.marimba);

    companion object {
        fun of(number: Int): Sound = entries.getOrElse(number) { CHIME }
    }
}

/** Makes the noise for loud alarms. Runs only while something rings. */
class RingService : Service() {
    private val hands = Handler(Looper.getMainLooper())
    private var player: MediaPlayer? = null
    private var started = 0L
    private var loudFrom = 0L

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        running = this
        // Android closes an app that starts one of these and doesn't show its notification, even if it was answered already.
        val loud = centre.state.value.groups().firstOrNull { it.ringing }
        if (loud == null) hold(centre.notices.finishing())
        follow(loud)
        return START_STICKY
    }

    private fun hold(notification: android.app.Notification) {
        if (Build.VERSION.SDK_INT >= 34) startForeground(Notices.RINGING, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SYSTEM_EXEMPTED)
        else startForeground(Notices.RINGING, notification)
    }

    /** Matches what's ringing now, or stops if nothing is. */
    fun follow(loud: Group?) {
        hands.removeCallbacksAndMessages(null)
        if (loud == null) {
            running = null
            quiet()
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return
        }
        try {
            hold(centre.notices.ringing(loud))
        } catch (_: Exception) {
            // The phone won't let it stay. Ringing for as long as it's allowed beats closing in silence.
            centre.notices.fallback(loud)
        }
        if (started == 0L) {
            started = SystemClock.elapsedRealtime()
            buzz()
        }
        // One that only vibrates can be joined by one with a sound.
        val heard = centre.state.value.dues.firstOrNull { it.until != null && it.loudness == Loudness.LOUD }
        if (heard != null && player == null) {
            loudFrom = SystemClock.elapsedRealtime()
            // The app's own sound, since a chosen ringtone may be locked away until the phone is unlocked.
            player = play(Uri.parse("android.resource://$packageName/${Sound.of(heard.sound).file}")) ?: play(Settings.System.DEFAULT_ALARM_ALERT_URI)
        } else if (heard == null) hush()
        louder()
        // Stops it after five minutes. The next ring is already set as an alarm of its own.
        hands.postDelayed({ centre.update() }, (loud.until!! - System.currentTimeMillis()).coerceAtLeast(0) + 50)
    }

    private fun buzz() {
        val pattern = longArrayOf(0, 500, 700, 500, 2_300)
        @Suppress("DEPRECATION")
        getSystemService(Vibrator::class.java)?.vibrate(VibrationEffect.createWaveform(pattern, 0), ALARM)
    }

    private fun play(sound: Uri): MediaPlayer? {
        val player = MediaPlayer()
        return try {
            player.apply {
                setAudioAttributes(ALARM)
                setWakeMode(this@RingService, PowerManager.PARTIAL_WAKE_LOCK)
                setDataSource(this@RingService, sound)
                isLooping = true
                setVolume(QUIETEST, QUIETEST)
                prepare()
                start()
            }
        } catch (_: Exception) {
            player.release()
            null
        }
    }

    /** Starts gently and reaches full volume after 40 seconds. Stays low during a call, since it's by your ear. */
    private fun louder() {
        val part = ((SystemClock.elapsedRealtime() - loudFrom) / 40_000f).coerceIn(QUIETEST, 1f)
        val calling = getSystemService(AudioManager::class.java).mode.let { it == AudioManager.MODE_IN_CALL || it == AudioManager.MODE_IN_COMMUNICATION }
        val volume = if (calling) QUIETEST else part
        player?.setVolume(volume, volume)
        hands.postDelayed(::louder, 1_000)
    }

    private fun hush() {
        player?.release()
        player = null
    }

    private fun quiet() {
        hush()
        started = 0L
        getSystemService(Vibrator::class.java)?.cancel()
    }

    override fun onDestroy() {
        hands.removeCallbacksAndMessages(null)
        quiet()
        if (running == this) running = null
    }

    companion object {
        /** Set only once its notification is showing. */
        var running: RingService? = null
            private set
        private const val QUIETEST = 0.08f
        private val ALARM: AudioAttributes = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
    }
}
