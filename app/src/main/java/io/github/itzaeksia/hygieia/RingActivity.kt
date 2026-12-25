package io.github.itzaeksia.hygieia

import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import io.github.itzaeksia.hygieia.alarm.centre
import io.github.itzaeksia.hygieia.engine.groups
import io.github.itzaeksia.hygieia.theme.HygieiaTheme
import io.github.itzaeksia.hygieia.ui.RingScreen
import java.time.ZoneId

/** The ringing alarm, over the lock screen. Goes away once nothing is ringing. */
class RingActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // White on a dark gradient in every theme.
        enableEdgeToEdge(SystemBarStyle.dark(Color.TRANSPARENT), SystemBarStyle.dark(Color.TRANSPARENT))
        if (Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON)
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val app = application as HygieiaApp
        setContent {
            val state by centre.state.collectAsState()
            val names by centre.names.collectAsState()
            val settings by app.settings.settings.collectAsState()
            val ringing = state.groups().filter { it.ringing }
            LaunchedEffect(ringing.isEmpty()) { if (ringing.isEmpty()) finish() }
            HygieiaTheme(settings, settings.palette(isSystemInDarkTheme())) {
                RingScreen(ringing, if (settings.hideNames) emptyMap() else names, centre.unlocked, System.currentTimeMillis(), ZoneId.systemDefault(), centre::answer, centre::snooze)
            }
        }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (keyCode != KeyEvent.KEYCODE_VOLUME_UP && keyCode != KeyEvent.KEYCODE_VOLUME_DOWN) return super.onKeyDown(keyCode, event)
        centre.state.value.groups().filter { it.ringing }.forEach { centre.silence(it.at, "volume button") }
        return true
    }
}
