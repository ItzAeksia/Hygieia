package io.github.itzaeksia.hygieia

import android.app.Application
import io.github.itzaeksia.hygieia.alarm.AlarmCentre

/** Can be started before the phone is unlocked, so nothing here may touch the normal storage. */
class HygieiaApp : Application() {
    val centre by lazy { AlarmCentre(this) }
}
