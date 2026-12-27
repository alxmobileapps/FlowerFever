#!/bin/bash
# Emulator test on Android 16 (API 36, the level Google Play now requires):
# - a swipe up from the bottom edge must not press a Home button; a normal tap on "Friends' Gardens" still opens it
# - the Back button (now delivered through OnBackInvokedDispatcher) closes the open screen, and at Home sends the app to the background
# - no crash (billing 8, ads) in the log
set -x
OUT=/tmp/e2e; mkdir -p $OUT
PKG=com.alxmobileapps.flowerfever.nativedev
adb shell getprop ro.build.version.sdk > $OUT/sdk.txt
adb install -r -g /tmp/apk.apk
adb logcat -c
adb shell am start -n $PKG/com.alxmobileapps.flowerfever.game.MainActivity
shot() { sleep "$2"; adb exec-out screencap -p > $OUT/$1.png; }
shot 01_home 40
read W H < <(adb shell wm size | sed -n 's/.*: \([0-9]*\)x\([0-9]*\).*/\1 \2/p' | tail -1)
adb shell input swipe $((W/2)) $((H-3)) $((W/2)) $((H*80/100)) 250
shot 02_after_edge_swipe 3
adb shell input tap $((W/2)) $((H*94/100))
shot 03_after_tap 3
adb shell input keyevent KEYCODE_BACK
shot 04_after_back_from_gardens 3
adb shell input keyevent KEYCODE_BACK
sleep 3
adb shell dumpsys activity activities | grep -E "topResumedActivity|ResumedActivity" > $OUT/05_after_back_at_home.txt
adb shell am start -n $PKG/com.alxmobileapps.flowerfever.game.MainActivity
shot 06_reopened 4
adb logcat -d | grep -E "FATAL|AndroidRuntime|Billing|BillingClient" > $OUT/log.txt
true
