package io.github.itzaeksia.hygieia

import android.os.Build
import android.os.Bundle
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import io.github.itzaeksia.hygieia.alarm.centre
import io.github.itzaeksia.hygieia.engine.groups
import io.github.itzaeksia.hygieia.ui.Doing
import io.github.itzaeksia.hygieia.ui.HygieiaTheme
import io.github.itzaeksia.hygieia.ui.RingScreen
import java.time.ZoneId

/** The ringing alarm, over the lock screen. Goes away once nothing is ringing. */
class RingActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON)
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContent {
            val state by centre.state.collectAsState()
            val ringing = state.groups().filter { it.ringing }
            LaunchedEffect(ringing.isEmpty()) { if (ringing.isEmpty()) finish() }
            HygieiaTheme {
                RingScreen(ringing, System.currentTimeMillis(), ZoneId.systemDefault(), Doing(answer = centre::answer, snooze = centre::snooze))
            }
        }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (keyCode != KeyEvent.KEYCODE_VOLUME_UP && keyCode != KeyEvent.KEYCODE_VOLUME_DOWN) return super.onKeyDown(keyCode, event)
        centre.state.value.groups().filter { it.ringing }.forEach { centre.silence(it.at, "volume button") }
        return true
    }
}
