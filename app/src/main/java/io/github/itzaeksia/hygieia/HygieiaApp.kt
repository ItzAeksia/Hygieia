package io.github.itzaeksia.hygieia

import android.app.Application
import io.github.itzaeksia.hygieia.alarm.AlarmCentre
import io.github.itzaeksia.hygieia.data.DatabaseHolder
import io.github.itzaeksia.hygieia.data.Keeper
import io.github.itzaeksia.hygieia.data.SettingsStore
import io.github.itzaeksia.hygieia.security.AndroidKeystoreKeyWrapper
import io.github.itzaeksia.hygieia.security.DatabaseKeyStore
import java.io.File

/**
 * Everything that outlives a screen. It can be started before the phone is unlocked, so [holder] mustn't
 * be used until then. [Keeper] checks.
 */
class HygieiaApp : Application() {
    val settings by lazy { SettingsStore(this) }
    val centre: AlarmCentre by lazy {
        AlarmCentre(this).also {
            it.onFacts = { keeper.soon() }
            it.notices.hide = { settings.settings.value.hideNames }
        }
    }
    val holder by lazy { DatabaseHolder(this, DatabaseKeyStore(File(noBackupFilesDir, "keys"), AndroidKeystoreKeyWrapper("hygieia.master.v1"))) }
    val keeper: Keeper by lazy { Keeper(centre, holder, settings) }
}
