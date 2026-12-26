#!/bin/bash
# Phone test on an emulator: a brand-new player (fresh install) opens Profile — the "Who invited you?" box must show.
set -x
OUT=/tmp/e2e; mkdir -p $OUT
PKG=com.alxmobileapps.flowerfever.nativedev
adb install -r -g /tmp/apk.apk
adb logcat -c
adb shell am start -n $PKG/com.alxmobileapps.flowerfever.game.MainActivity --es go profile
shot() { sleep "$2"; adb exec-out screencap -p > $OUT/$1.png; }
shot 01_profile 45
read W H < <(adb shell wm size | sed -n 's/.*: \([0-9]*\)x\([0-9]*\).*/\1 \2/p' | tail -1)
adb shell input swipe $((W/2)) $((H*75/100)) $((W/2)) $((H*30/100)) 600
shot 02_profile_scrolled 3
adb shell input swipe $((W/2)) $((H*75/100)) $((W/2)) $((H*30/100)) 600
shot 03_profile_scrolled_more 3
adb logcat -d -s AndroidRuntime:E System.err:W FlowerFever:* > $OUT/logcat_errors.txt
true
