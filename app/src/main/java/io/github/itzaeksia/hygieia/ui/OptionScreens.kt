package io.github.itzaeksia.hygieia.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import io.github.itzaeksia.hygieia.BuildConfig
import io.github.itzaeksia.hygieia.data.ReadingFont
import io.github.itzaeksia.hygieia.data.Settings
import io.github.itzaeksia.hygieia.medicine.Part
import io.github.itzaeksia.hygieia.medicine.minuteWords
import io.github.itzaeksia.hygieia.theme.LocalShades

const val SOURCE_CODE = "https://github.com/ItzAeksia/Hygieia"

@Composable
fun OptionsScreen(
    settings: Settings, parts: List<Part>, trouble: String?, onChange: ((Settings) -> Settings) -> Unit,
    onLook: () -> Unit, onTimes: () -> Unit, onCheck: () -> Unit, onLink: (String) -> Unit, onBack: () -> Unit,
) {
    val shades = LocalShades.current
    Column(Modifier.fillMaxSize()) {
        TopBar("Settings", onBack)
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).navigationBarsPadding().padding(start = 16.dp, end = 16.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val themes = if (settings.followPhone) "${settings.night.label} and ${settings.day.label}" else settings.single.label
            SettingRow("Look", "$themes, ${if (settings.font == ReadingFont.PHONE) "phone font" else settings.font.label}", onClick = onLook)
            SettingRow("Times", parts.joinToString { "${it.name} ${minuteWords(it.minute)}" } + if (settings.quietOn) ". Quiet hours on" else "", onClick = onTimes)
            SettingRow("Reliability check", trouble ?: "Alarms should reach you", onClick = onCheck)
            SwitchRow("Hide medicine names", "Notifications and the lock screen only say that something is due", settings.hideNames) { on -> onChange { it.copy(hideNames = on) } }

            SectionTitle("About", Modifier.padding(top = 14.dp))
            Card {
                Text("Hygieia ${BuildConfig.VERSION_NAME}", color = shades.text, style = MaterialTheme.typography.titleMedium)
                Text(
                    "Made by ItzAeksia. Free and open source under the GPL, version 3 or later. No ads, no accounts, and no permission to use the internet, so what you enter stays on this phone.",
                    Modifier.padding(top = 6.dp), color = shades.muted, style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                    "Hygieia reminds you of what you typed in. It doesn't check doses or how medicines mix. For that, ask a pharmacist or your doctor.",
                    Modifier.padding(top = 6.dp), color = shades.muted, style = MaterialTheme.typography.bodyMedium,
                )
                Box(Modifier.padding(top = 4.dp).clip(TileShape).clickable { onLink(SOURCE_CODE) }.heightIn(min = 48.dp), contentAlignment = Alignment.CenterStart) {
                    Text("Source code", color = shades.link, style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

@Composable
fun TimesScreen(settings: Settings, parts: List<Part>, onChange: ((Settings) -> Settings) -> Unit, onPart: (Part) -> Unit, onBack: () -> Unit) {
    val shades = LocalShades.current
    var part by remember { mutableStateOf<Part?>(null) }
    var quiet by remember { mutableStateOf<Boolean?>(null) }
    Column(Modifier.fillMaxSize()) {
        TopBar("Times", onBack)
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).navigationBarsPadding().padding(start = 16.dp, end = 16.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SectionTitle("Parts of the day")
            Text("Changing one moves every dose set to it. A dose you've already answered today won't be due again.", color = shades.muted, style = MaterialTheme.typography.bodyMedium)
            for (one in parts) SettingRow(one.name, "Tap to change", minuteWords(one.minute)) { part = one }

            SectionTitle("Quiet hours", Modifier.padding(top = 14.dp))
            SwitchRow("Use quiet hours", "Only for medicines where you've said the time can move. Those wait until quiet hours end.", settings.quietOn) { on -> onChange { it.copy(quietOn = on) } }
            if (settings.quietOn) {
                SettingRow("From", "", minuteWords(settings.quietFrom)) { quiet = true }
                SettingRow("Until", "", minuteWords(settings.quietTo)) { quiet = false }
            }
        }
    }
    part?.let { one ->
        PickTime(one.name, one.minute, { part = null }, { minute -> if (parts.any { it.id != one.id && it.minute == minute }) "Another part of the day has this time" else null }) {
            onPart(one.copy(minute = it))
            part = null
        }
    }
    quiet?.let { from ->
        PickTime(if (from) "Quiet from" else "Quiet until", if (from) settings.quietFrom else settings.quietTo, { quiet = null }) { minute ->
            onChange { if (from) it.copy(quietFrom = minute) else it.copy(quietTo = minute) }
            quiet = null
        }
    }
}
