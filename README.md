# Hygieia

Medication reminders you can rely on, for Android. No ads, no account, no internet access, and nothing leaves your phone.

Hygieia was the Greek goddess of health. Said "hy-JEE-uh". The icon is the letter upsilon, the first in her Greek name, built from capsules.

| Today | Ringing | Medicines | Look |
| --- | --- | --- | --- |
| ![Today, with each dose taken, not confirmed or still to come](docs/today.png) | ![An alarm ringing](docs/ringing.png) | ![The list of medicines](docs/medicines.png) | ![Choosing a theme](docs/look.png) |

The medicines in these pictures are made up.

> [!WARNING]
> **This is an early test version.** Its alarms are still being proved on real phones, so keep your usual way of remembering as well.
>
> Test versions are on the [Releases](https://github.com/ItzAeksia/Hygieia/releases) page.

## What it does now

**Did I take it?**

- Today's page answers it at a glance: "Taken at 08:04", "Not confirmed" or still to come
- Stopping the sound never counts as an answer
- If you can't tell, it points you to the leaflet or a pharmacist. It never says to take another.
- Before you log an extra dose, it tells you what's already been logged today and how long ago the last one was

**Medicines**

- Medicines and vitamins: tablets, capsules, gummies, liquids, powders, inhalers, injections, sprays, patches, drops, creams, lozenges and suppositories
- Halves, quarters and decimals, such as 1½ or 2.5
- Colour and shape, so the right pill is easy to spot
- Pause, stop and start again without losing the history

**Schedules**

- Every day, chosen days, every few days, on and off, or when needed
- Doses that change over time, entered exactly as they're on the label
- Timed from another medicine, such as 30 minutes after. If the first is skipped or never confirmed, it tells you the second is waiting. It never guesses a time.
- Named parts of the day, such as Morning. Change the time once and everything in it moves.
- The schedule is read back to you before you save

**Reminders**

- Loud, vibrate only, or gentle, chosen for each medicine, with four sounds
- Loud ones ring over the lock screen at your alarm volume. They start quietly and reach full volume after 40 seconds.
- Everything due at the same time is one alarm, answered with one tap. You can also answer for only some of it.
- **Taken**, **Remind me in 10 minutes** and **Skip**. Tap the notification to say you took it earlier.
- Say you've taken it early, and that alarm won't ring
- An ignored alarm rings for 5 minutes, then again every 10 minutes, up to 3 times. After that a quiet notification stays until you answer, for up to a day.
- Swipe the notification away and it comes back quietly
- Quiet hours, only for medicines where you've said the time can move
- Medicine names can be hidden from notifications and the lock screen

**History**

- What happened with every dose, day by day. You can correct any of it and add a note or side effect.

**Restarts and clocks**

- Rings after a restart, **even before you unlock the phone**
- Keeps ringing for up to a month even if your medicines can't be unlocked, without their names
- If the phone was off, it rings when it's back on if it's no more than 30 minutes late. After that it shows as not confirmed, with the time it was due.
- When the clocks go forward, an alarm in the missing hour rings as they change. When they go back, it rings once.
- Follows the local time when you travel, without asking for the same dose twice

**Look**

- Sixteen themes, one for day and one for night, or the same one all the time
- Four fonts, including Atkinson Hyperlegible, and adjustable text size

**Reliability check**

- Looks at notifications, exact alarms, full-screen alarms, battery limits, alarm volume and Do Not Disturb, with a button to each setting that needs fixing
- Steps for Samsung, Xiaomi/Redmi/Poco, OnePlus/Oppo/Realme, Vivo and Huawei/Honor, and general ones for other phones
- A one-minute test, a silent overnight one, and test alarms with no medicine
- A log of when each alarm was due and when it rang, which you can share. It has no medicine names.

## Phones it's been tested on

- Samsung Galaxy S26 Ultra: a week-long test started on 24 December 2026

Emulators running Android 8, 12, 14 and 16 are checked before each release, but they don't have the battery settings that phone makers add. Testing it for a few days on your phone would help. Run the reliability check, set a few alarms, and share the log.

## Good to know

- **It can't be guaranteed on every phone.** Some makers stop background apps in ways no app can fully prevent.
- **Force stop** removes every alarm until you open Hygieia again
- Do Not Disturb lets alarms through on most phones, unless you've set it to block them too
- Alarms stay quiet during a phone call, since the phone is by your ear
- Needs Android 8 or newer

## Privacy

- Hygieia doesn't have Android's internet permission, so it can't send your data anywhere. You can check this in [`AndroidManifest.xml`](app/src/main/AndroidManifest.xml). The "More help" button opens your browser.
- Your medicines and history are in an encrypted database. Its key is kept by Android and can't leave the phone.
- Ringing before the phone is unlocked needs a small file that Android can read early. It holds alarm times, random numbers, how loud to be, which doses you've answered, and log lines waiting to be moved. It never holds medicine names or amounts. Your theme and quiet hours are kept the same way.
- A shared log includes your phone's model, software version and time zone. It only goes where you send it.
- Nothing goes to cloud backup, and nothing is copied when you switch phones

## Coming next

1. Stock, refill reminders, a PDF for your GP or pharmacist, and encrypted backup
2. UK medicine search, barcode scanning and photos
3. Family profiles, app lock, travel choices, a widget and a simple mode

**There's no backup yet.** If you delete the app or change phones, your medicines and history are gone.

It won't check interactions, work out doses or advise on missed ones. For that, use the leaflet or ask a pharmacist.

## Build it yourself

You need JDK 17 and the Android SDK (platform 36).

```
./gradlew assembleDebug        # the app
./gradlew testDebugUnitTest    # tests, with screenshots in app/build/screens
```

`.github/emulator.sh` tries the real app on an emulator, including a restart that's left locked and a check that the database is really encrypted.

On GitHub, the **Build** workflow only runs when it's started by hand. Publishing a release needs four secrets: `KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS` and `KEY_PASSWORD`.

## Credits and licence

Made by [ItzAeksia](https://github.com/ItzAeksia). Free software under the [GNU GPL, version 3 or later](LICENSE).

The fonts are [Literata](licences/literata.txt), [Atkinson Hyperlegible](licences/atkinson-hyperlegible.txt), [JetBrains Mono](licences/jetbrains-mono.txt) and [Bricolage Grotesque](licences/bricolage-grotesque.txt), each under its own open licence. The database is encrypted with [SQLCipher](https://github.com/sqlcipher/sqlcipher).
