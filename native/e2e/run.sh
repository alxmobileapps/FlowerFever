#!/bin/bash
# Phone test on an emulator: open the app, tap Play on Home, tap Play on the start card, take pictures + the log.
set -x
OUT=/tmp/e2e; mkdir -p $OUT
PKG=com.alxmobileapps.flowerfever.nativedev
adb install -r -g /tmp/apk.apk
adb logcat -c
adb shell am start -n $PKG/com.alxmobileapps.flowerfever.game.MainActivity
shot() { sleep "$2"; adb exec-out screencap -p > $OUT/$1.png; }
shot 01_start 30
read W H < <(adb shell wm size | sed -n 's/.*: \([0-9]*\)x\([0-9]*\).*/\1 \2/p' | tail -1)
echo "screen $W x $H"
adb shell input tap $((W/2)) $((H*575/1000))      # Home: Play Level
shot 02_after_home_play 5
adb shell input tap $((W/2)) $((H*594/1000))      # start card: Play
shot 03_after_card_play 6
shot 04_later 6
adb logcat -d > $OUT/logcat_all.txt
adb logcat -d -s AndroidRuntime:E System.err:W FlowerFever:* > $OUT/logcat_errors.txt
grep -n "FATAL\|Exception" $OUT/logcat_all.txt | head -60 > $OUT/exceptions.txt
true
