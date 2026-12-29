#!/bin/bash
# Speed on phone vs tablet screens (Dec 30: "almost unplayable on an Android tablet", Honor/Huawei MatePad).
# The same emulator is set to each screen size; Level 3 plays by itself for 50 s; the app logs its drawing times (FFPERF)
# and Android's frame stats (gfxinfo) are saved per size.
set -x
OUT=/tmp/e2e; mkdir -p $OUT
PKG=com.alxmobileapps.flowerfever.nativedev
adb install -r -g /tmp/apk.apk
run() { name=$1; size=$2; dens=$3
  adb shell wm size $size; adb shell wm density $dens; sleep 3
  adb shell am force-stop $PKG; adb logcat -c; adb shell dumpsys gfxinfo $PKG reset > /dev/null
  adb shell am start -n $PKG/com.alxmobileapps.flowerfever.game.MainActivity --ei bench 2
  sleep 25; adb exec-out screencap -p > $OUT/${name}.png; adb shell dumpsys gfxinfo $PKG reset > /dev/null; sleep 40
  adb logcat -d -s FFPERF:I > $OUT/${name}_perf.txt
  adb shell dumpsys gfxinfo $PKG > $OUT/${name}_gfx_full.txt
  grep -E "Total frames|Janky|percentile|Number|GPU" $OUT/${name}_gfx_full.txt | head -20 > $OUT/${name}_gfx.txt
}
run phone 1080x2340 420
run matepad 1200x2000 240
run tablet 1600x2560 320
adb shell wm size reset; adb shell wm density reset
true
