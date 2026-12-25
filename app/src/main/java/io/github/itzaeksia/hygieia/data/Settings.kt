package io.github.itzaeksia.hygieia.data

import android.content.Context
import io.github.itzaeksia.hygieia.medicine.Quiet
import io.github.itzaeksia.hygieia.theme.Palette
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

enum class ReadingFont(val label: String) { PHONE("Phone font"), LITERATA("Literata"), ATKINSON("Atkinson Hyperlegible"), JETBRAINS("JetBrains Mono") }

data class Settings(
    /** On: [day], always a light theme, and [night], always a dark one, follow the phone. Off: [single] all the time. */
    val followPhone: Boolean = true,
    val day: Palette = Palette.LIGHT,
    val night: Palette = Palette.NIGHT,
    val single: Palette = Palette.NIGHT,
    val font: ReadingFont = ReadingFont.PHONE,
    val textScale: Float = 1f,
    /** Leaves medicine names out of notifications and the lock screen. */
    val hideNames: Boolean = false,
    val quietOn: Boolean = false,
    val quietFrom: Int = 22 * 60,
    val quietTo: Int = 7 * 60,
) {
    val quiet: Quiet? get() = if (quietOn && quietFrom != quietTo) Quiet(quietFrom, quietTo) else null

    fun palette(phoneIsDark: Boolean): Palette = if (!followPhone) single else if (phoneIsDark) night else day
}

/**
 * Looks and defaults only. Nothing about anyone's medicines is kept here, so it isn't encrypted, and it's
 * kept where Android can read it before unlocking, so a ringing alarm has the right colours.
 */
class SettingsStore(context: Context) {
    private val prefs = context.createDeviceProtectedStorageContext().getSharedPreferences("settings", Context.MODE_PRIVATE)
    private val state = MutableStateFlow(load())
    val settings: StateFlow<Settings> = state

    fun change(edit: (Settings) -> Settings) {
        val new = edit(state.value)
        state.value = new
        prefs.edit()
            .putBoolean("followPhone", new.followPhone)
            .putString("day", new.day.name)
            .putString("night", new.night.name)
            .putString("single", new.single.name)
            .putString("font", new.font.name)
            .putFloat("textScale", new.textScale)
            .putBoolean("hideNames", new.hideNames)
            .putBoolean("quietOn", new.quietOn)
            .putInt("quietFrom", new.quietFrom)
            .putInt("quietTo", new.quietTo)
            .apply()
    }

    private fun load(): Settings {
        val base = Settings()
        return Settings(
            followPhone = prefs.getBoolean("followPhone", base.followPhone),
            day = Palette.named(prefs.getString("day", null), base.day).takeIf { !it.dark } ?: base.day,
            night = Palette.named(prefs.getString("night", null), base.night).takeIf { it.dark } ?: base.night,
            single = Palette.named(prefs.getString("single", null), base.single),
            font = ReadingFont.entries.firstOrNull { it.name == prefs.getString("font", null) } ?: base.font,
            textScale = prefs.getFloat("textScale", base.textScale).coerceIn(0.8f, 1.6f),
            hideNames = prefs.getBoolean("hideNames", base.hideNames),
            quietOn = prefs.getBoolean("quietOn", base.quietOn),
            quietFrom = prefs.getInt("quietFrom", base.quietFrom).coerceIn(0, 24 * 60 - 1),
            quietTo = prefs.getInt("quietTo", base.quietTo).coerceIn(0, 24 * 60 - 1),
        )
    }
}
