package io.github.itzaeksia.hygieia

import android.Manifest
import android.content.ClipData
import android.content.Intent
import android.graphics.Color
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.core.content.FileProvider
import io.github.itzaeksia.hygieia.alarm.Sound
import io.github.itzaeksia.hygieia.alarm.centre
import io.github.itzaeksia.hygieia.alarm.health
import io.github.itzaeksia.hygieia.engine.exact
import io.github.itzaeksia.hygieia.engine.words
import io.github.itzaeksia.hygieia.theme.HygieiaTheme
import io.github.itzaeksia.hygieia.ui.Doing
import io.github.itzaeksia.hygieia.ui.HygieiaRoot
import java.io.File
import java.time.ZoneId

class MainActivity : ComponentActivity() {
    private val model: MainViewModel by viewModels()
    private val ask = registerForActivityResult(ActivityResultContracts.RequestPermission()) { model.lookAgain() }
    private var sample: MediaPlayer? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null && Build.VERSION.SDK_INT >= 33) ask.launch(Manifest.permission.POST_NOTIFICATIONS)
        val doing = Doing(
            add = centre::add, delete = centre::delete,
            testInAMinute = {
                centre.testInAMinute()
                say("It will ring in 1 minute. Lock the phone to try it properly.")
            },
            testOvernight = {
                centre.testOvernight()
                say("Set for 04:00")
            },
            openTests = { model.open(Screen.Tests) }, openLog = { model.open(Screen.LogPage) }, back = model::back,
            fix = { it.fix?.let(::open) }, appSettings = { open(details()) },
            moreHelp = { open(Intent(Intent.ACTION_VIEW, Uri.parse("https://dontkillmyapp.com/${it.more}"))) },
            share = ::share,
        )
        setContent {
            val settings by model.settings.collectAsState()
            val palette = settings.palette(isSystemInDarkTheme())
            LaunchedEffect(palette.dark) {
                val bars = if (palette.dark) SystemBarStyle.dark(Color.TRANSPARENT) else SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                enableEdgeToEdge(bars, bars)
            }
            HygieiaTheme(settings, palette) {
                HygieiaRoot(model, settings, doing, centre::history, ::play) { open(Intent(Intent.ACTION_VIEW, Uri.parse(it))) }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        model.refresh()
    }

    override fun onPause() {
        super.onPause()
        sample?.release()
        sample = null
    }

    /** Once through, at the alarm volume, so it sounds as it will. */
    private fun play(sound: Sound) {
        sample?.release()
        val alarm = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
        sample = MediaPlayer.create(this, sound.file, alarm, 0)?.apply { start() }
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
