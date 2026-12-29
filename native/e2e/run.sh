#!/bin/bash
# Speed on phone vs tablet screens (Dec 30: "almost unplayable on an Android tablet", Honor/Huawei MatePad).
set -x
OUT=/tmp/e2e; mkdir -p $OUT
PKG=com.alxmobileapps.flowerfever.nativedev
T="timeout 60"
$T adb install -r -g /tmp/apk.apk
$T adb shell settings put secure immersive_mode_confirmations confirmed
run() { name=$1; size=$2; dens=$3
  $T adb shell wm size $size; $T adb shell wm density $dens; sleep 3
  $T adb shell am force-stop $PKG; $T adb logcat -c
  $T adb shell am start -n $PKG/com.alxmobileapps.flowerfever.game.MainActivity --ei bench 2
  for s in 05 10 15 20; do sleep 5; $T adb exec-out screencap -p > $OUT/${name}_$s.png; done
  $T adb shell dumpsys gfxinfo $PKG reset > /dev/null; sleep 30
  $T adb logcat -d -v brief FFPERF:I '*:S' > $OUT/${name}_perf.txt
  $T adb shell dumpsys gfxinfo $PKG > $OUT/${name}_gfx_full.txt
  grep -E "Total frames|Janky|percentile|Number" $OUT/${name}_gfx_full.txt | head -20 > $OUT/${name}_gfx.txt
}
run phone 1080x2340 420
run matepad 1200x2000 240
run tablet 1600x2560 320
$T adb shell wm size reset; $T adb shell wm density reset
true
