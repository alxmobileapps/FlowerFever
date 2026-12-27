#!/bin/bash
# Emulator test: a swipe up from the bottom edge (to bring back Android's buttons) must not press a Home button;
# a normal tap on "Friends' Gardens" must still open it.
set -x
OUT=/tmp/e2e; mkdir -p $OUT
PKG=com.alxmobileapps.flowerfever.nativedev
adb install -r -g /tmp/apk.apk
adb shell am start -n $PKG/com.alxmobileapps.flowerfever.game.MainActivity
shot() { sleep "$2"; adb exec-out screencap -p > $OUT/$1.png; }
shot 01_home 40
read W H < <(adb shell wm size | sed -n 's/.*: \([0-9]*\)x\([0-9]*\).*/\1 \2/p' | tail -1)
adb shell input swipe $((W/2)) $((H-3)) $((W/2)) $((H*80/100)) 250
shot 02_after_edge_swipe 3
adb shell input keyevent KEYCODE_BACK; sleep 1
adb shell am start -n $PKG/com.alxmobileapps.flowerfever.game.MainActivity; sleep 3
adb shell input tap $((W/2)) $((H*94/100))
shot 03_after_tap 3
true
