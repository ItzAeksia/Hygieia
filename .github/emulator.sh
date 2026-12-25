#!/usr/bin/env bash
# Tries the real app on an emulator. With "restart", also restarts it, leaves it locked, and checks it still rings.
set -uo pipefail
app=io.github.itzaeksia.hygieia
out=report-phone; mkdir -p $out
result=0

adb install -r -g app-debug.apk
adb install -r -g app-debug-androidTest.apk
adb shell appops set $app SCHEDULE_EXACT_ALARM allow 2>/dev/null
adb logcat -c

adb shell am instrument -w -e class $app.DialogsTest,$app.AlarmsTest,$app.MedicinesTest $app.test/androidx.test.runner.AndroidJUnitRunner | tee $out/alarms.txt
grep -q '^OK (' $out/alarms.txt || result=1
# If Android itself fell over, this says why. A restart would wipe it.
if grep -q 'System has crashed' $out/alarms.txt; then
  adb wait-for-device; sleep 20
  { adb logcat -d -b crash; adb shell dumpsys dropbox --print system_server_crash; adb shell dumpsys dropbox --print system_server_watchdog; } 2>&1 | tail -c 60000 > $out/android-crash.txt
fi
for picture in ringing dialog-dose dialog-log dialog-time; do adb pull /data/local/tmp/$picture.png $out/$picture.png; done

if [ "${1:-}" = restart ]; then
  {
    adb shell am instrument -w -e class $app.Restart#addAMedicine $app.test/androidx.test.runner.AndroidJUnitRunner
    # The test runner force stops the app when it ends, so open it once, as a person would.
    adb shell am start -W -n $app/.MainActivity
    sleep 5
    adb exec-out screencap -p > $out/home.png
    adb shell dumpsys alarm | grep -c "$app.RING" | sed 's/^/Alarm lines before restarting: /'
    adb shell locksettings set-pin 1234
    adb shell sync
    adb reboot
    sleep 10
    adb wait-for-device
    until [ "$(adb shell getprop sys.boot_completed | tr -d '\r')" = 1 ]; do sleep 2; done
    echo "Back on at $(adb shell date)"
    rang=no
    for _ in $(seq 100); do
      if adb shell dumpsys activity services $app | grep -q 'isForeground=true'; then rang=yes; break; fi
      sleep 5
    done
    echo "Rang: $rang at $(adb shell date)"
    adb shell dumpsys user | grep -m1 -i 'State: RUNNING' || true
    locked=no; adb shell dumpsys user | grep -q 'RUNNING_LOCKED' && locked=yes
    echo "Still locked: $locked"
    sleep 5
    adb exec-out screencap -p > $out/ringing-before-unlock.png
    adb shell dumpsys activity activities | grep -m3 RingActivity
    adb shell input keyevent KEYCODE_VOLUME_DOWN
    unlocked=no
    for _ in $(seq 6); do
      adb shell input keyevent KEYCODE_WAKEUP
      adb shell input swipe 500 1500 500 300 200
      sleep 2
      adb shell input text 1234
      adb shell input keyevent KEYCODE_ENTER
      sleep 3
      # Checking the PIN this way also opens the storage, as typing it does.
      adb shell locksettings verify --old 1234
      sleep 5
      if adb shell dumpsys user | grep -q 'RUNNING_UNLOCKED'; then unlocked=yes; break; fi
    done
    echo "Unlocked: $unlocked"
    # Time for Android to tell the app, and for the app to write down what happened.
    sleep 15
    written=no
    adb shell am instrument -w -e class $app.Restart#theDoseWasWrittenDown $app.test/androidx.test.runner.AndroidJUnitRunner | tee $out/after.txt
    grep -q '^OK (' $out/after.txt && written=yes
    adb shell am start -W -n $app/.MainActivity
    sleep 4
    adb exec-out screencap -p > $out/after-unlock.png
    echo "RESULT rang=$rang locked=$locked written=$written"
  } 2>&1 | tee $out/restart.txt
  grep -q 'RESULT rang=yes locked=yes written=yes' $out/restart.txt || result=1
fi

adb logcat -d -b crash > $out/crashes.txt
adb logcat -d | grep -i 'hygieia\|AndroidRuntime' | tail -400 > $out/logcat.txt
exit $result
