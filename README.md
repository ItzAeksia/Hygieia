# Hygieia

Medication reminders you can rely on, for Android. No ads, no account, no internet access, and nothing leaves your phone.

Hygieia was the Greek goddess of health. Said "hy-JEE-uh". The icon is the letter upsilon, the first in her Greek name, built from capsules.

| Home | Ringing | Log |
| --- | --- | --- |
| ![Home screen](docs/home.png) | ![An alarm ringing](docs/ringing.png) | ![The log](docs/log.png) |

> [!WARNING]
> **This is only an alarm test so far.** It has no medicines in it yet. Don't rely on it for real ones.
>
> Test versions are on the [Releases](https://github.com/ItzAeksia/Hygieia/releases) page.

The alarms come first because everything else depends on them. They have to prove themselves on real phones before the rest is built.

## What it does now

**Alarms**

- Every day or once, loud or gentle
- **Loud** ones ring over the lock screen at your alarm volume. They start quietly and reach full volume after 40 seconds.
- **Gentle** ones are a notification with one sound
- Everything due at the same time is one alarm
- Three answers: **Taken**, **Remind me in 10 minutes** and **Skip**

**Stopping the sound never counts as an answer**

- Swipe the notification away or press a volume button and the sound stops, but the alarm stays **not confirmed**
- An ignored alarm rings for 5 minutes, then again every 10 minutes, up to 3 times. After that a quiet notification stays until you answer, or until the same alarm's next day.
- If the phone was off, it rings when it's back on if it's no more than 30 minutes late. After that it shows as missed, with the time it was due.

**Restarts and clocks**

- Rings after a restart, **even before you unlock the phone**
- When the clocks go forward, an alarm in the missing hour rings as they change. When they go back, it rings once.
- Follows the local time when you travel, without ringing twice for the same day

**Reliability check**

- Looks at notifications, exact alarms, full-screen alarms, battery limits, alarm volume and Do Not Disturb, with a button to each setting that needs fixing
- Steps for Samsung, Xiaomi/Redmi/Poco, OnePlus/Oppo/Realme, Vivo and Huawei/Honor, and general ones for other phones
- A one-minute test, and a silent overnight one that shows how late the phone woke

**Log**

- When each alarm was due, when it really rang and what you answered. You can share it as a text file.

## Phones it's been tested on

None yet. Emulators running Android 8, 12, 14 and 16 are checked before each release, but they don't have the battery settings that phone makers add.

Testing it for a few days on your phone would help. Run the reliability check, set a few alarms, and share the log.

## Good to know

- **It can't be guaranteed on every phone.** Some makers stop background apps in ways no app can fully prevent.
- **Force stop** removes every alarm until you open Hygieia again
- Do Not Disturb lets alarms through on most phones, unless you've set it to block them too
- Alarms stay quiet during a phone call, since the phone is by your ear
- Needs Android 8 or newer

## Privacy

- Hygieia doesn't have Android's internet permission, so it can't send your data anywhere. You can check this in [`AndroidManifest.xml`](app/src/main/AndroidManifest.xml). The "More help" button opens your browser.
- Ringing before the phone is unlocked needs a small file that Android can read early. It holds alarm times, whether they're loud, a random number for each, and log lines waiting to be moved. It will never hold medicine names.
- A shared log includes your phone's model, software version and time zone. It only goes where you send it.
- Nothing goes to cloud backup, and nothing is copied when you switch phones

## Coming next

1. Medicines, schedules and a history of what you took, with sixteen themes
2. Stock, refill reminders, a PDF for your GP or pharmacist, and encrypted backup
3. UK medicine search and barcode scanning
4. Family profiles, app lock, travel, a widget and a simple mode

It won't check interactions, work out doses or advise on missed ones. For that, use the leaflet or ask a pharmacist.

## Build it yourself

You need JDK 17 and the Android SDK (platform 36).

```
./gradlew assembleDebug        # the app
./gradlew testDebugUnitTest    # tests, with screenshots in app/build/screens
```

`.github/emulator.sh` tries the real app on an emulator, including a restart that's left locked.

On GitHub, the **Build** workflow only runs when it's started by hand. Publishing a release needs four secrets: `KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS` and `KEY_PASSWORD`.

## Credits and licence

Made by [ItzAeksia](https://github.com/ItzAeksia). Free software under the [GNU GPL, version 3 or later](LICENSE).
