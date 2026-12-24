package io.github.itzaeksia.hygieia

import android.Manifest
import android.content.ClipData
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.content.FileProvider
import io.github.itzaeksia.hygieia.alarm.Check
import io.github.itzaeksia.hygieia.alarm.Mark
import io.github.itzaeksia.hygieia.alarm.brand
import io.github.itzaeksia.hygieia.alarm.centre
import io.github.itzaeksia.hygieia.alarm.health
import io.github.itzaeksia.hygieia.engine.What
import io.github.itzaeksia.hygieia.engine.exact
import io.github.itzaeksia.hygieia.engine.groups
import io.github.itzaeksia.hygieia.engine.words
import io.github.itzaeksia.hygieia.ui.CheckScreen
import io.github.itzaeksia.hygieia.ui.Doing
import io.github.itzaeksia.hygieia.ui.HomeScreen
import io.github.itzaeksia.hygieia.ui.HygieiaTheme
import io.github.itzaeksia.hygieia.ui.LogScreen
import java.io.File
import java.time.ZoneId

private enum class Screen { HOME, CHECK, LOG }

class MainActivity : ComponentActivity() {
    private var checks by mutableStateOf(emptyList<Check>())
    private var screen by mutableStateOf(Screen.HOME)
    private val ask = registerForActivityResult(ActivityResultContracts.RequestPermission()) { checks = health(this) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null && Build.VERSION.SDK_INT >= 33) ask.launch(Manifest.permission.POST_NOTIFICATIONS)
        val doing = Doing(
            answer = centre::answer, snooze = centre::snooze, add = centre::add, delete = centre::delete,
            testInAMinute = {
                centre.testInAMinute()
                say("It will ring in 1 minute. Lock the phone to try it properly.")
            },
            testOvernight = {
                centre.testOvernight()
                say("Set for 04:00")
            },
            openCheck = {
                screen = Screen.CHECK
                centre.checked()
            },
            openLog = { screen = Screen.LOG }, back = { screen = Screen.HOME },
            fix = { it.fix?.let(::open) }, appSettings = { open(details()) },
            moreHelp = { open(Intent(Intent.ACTION_VIEW, Uri.parse("https://dontkillmyapp.com/${it.more}"))) },
            share = ::share, foundAgain = centre::foundAgain,
        )
        setContent {
            val state by centre.state.collectAsState()
            val lost by centre.lost.collectAsState()
            val zone = ZoneId.systemDefault()
            HygieiaTheme {
                BackHandler(screen != Screen.HOME) { screen = Screen.HOME }
                // Read again whenever something new has been logged.
                val events = remember(state.lastNumber, screen) { if (screen == Screen.HOME) emptyList() else centre.history() }
                when (screen) {
                    Screen.HOME -> HomeScreen(state.alarms, state.groups(), trouble(state.checkedOn), lost, System.currentTimeMillis(), zone, doing)
                    Screen.CHECK -> CheckScreen(checks, brand(), events.lastOrNull { it.what == What.NIGHT }, zone, doing)
                    Screen.LOG -> LogScreen(events, zone, doing)
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // Catches up on anything missed, and sets the alarms again if the phone dropped them.
        centre.update()
        checks = health(this)
    }

    private fun trouble(checkedOn: String): String? {
        val bad = checks.filter { it.mark == Mark.BAD }
        return when {
            bad.isNotEmpty() -> "Alarms might not reach you. Look at: ${bad.joinToString { it.name.lowercase() }}."
            checkedOn.isEmpty() -> "Run the reliability check once before you start."
            checkedOn != Build.FINGERPRINT -> "Your phone's software was updated, which can change its settings. Run the reliability check again."
            else -> null
        }
    }

    private fun details() = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null))

    private fun say(text: String) = Toast.makeText(this, text, Toast.LENGTH_LONG).show()

    /** Some makers leave settings pages out, so the app's own page is the next best place. */
    private fun open(intent: Intent) {
        try {
            startActivity(intent)
        } catch (_: Exception) {
            runCatching { startActivity(if (intent.action == Intent.ACTION_VIEW) return say("No browser found") else details()) }
        }
    }

    private fun share() {
        val zone = ZoneId.systemDefault()
        val text = buildString {
            appendLine("Hygieia ${BuildConfig.VERSION_NAME} alarm log")
            appendLine("${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE}, ${Build.DISPLAY}")
            appendLine("Time zone: ${zone.id}")
            health(this@MainActivity).forEach { appendLine("${it.name}: ${it.mark.name.lowercase()}. ${it.about}") }
            appendLine()
            centre.history().forEach { appendLine("${exact(it.at, zone)}  ${it.words(zone)}") }
        }
        val file = File(cacheDir, "shared/hygieia-log.txt").apply { parentFile!!.mkdirs(); writeText(text) }
        val link = FileProvider.getUriForFile(this, "$packageName.share", file)
        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_STREAM, link).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        send.clipData = ClipData.newRawUri(null, link)
        startActivity(Intent.createChooser(send, "Share the log"))
    }
}
