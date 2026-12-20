#!/usr/bin/env bash
# Runs inside the emulator job: renders smooth 15 second looping videos sized for the
# Galaxy Z Flip cover screen (FlexWindow), one for each time of day.
set -x
APP=com.nerdineen.moonlitdragon
OUT=cover; mkdir -p $OUT
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb shell svc power stayon true
adb shell input keyevent KEYCODE_WAKEUP
FRAMES=480   # 16 s at 30 fps; the last second is blended into the first so it loops
DEV=/sdcard/Android/data/$APP/files/frames
# time: 1 day, 2 sunrise, 3 sunset, 4 night
for look in "night 4" "sunrise 2" "day 1" "sunset 3"; do
  set -- $look; name=$1; time=$2
  adb shell am start -S -W -n $APP/.PreviewActivity --ei time $time --ei sky 0 --ei wind 1 \
    --ei frames $FRAMES --es name $name --ei fw 948 --ei fh 1048 --ef align 0.1
  for i in $(seq 1 180); do
    adb shell ls $DEV/$name/done >/dev/null 2>&1 && break
    sleep 5
  done
  adb shell ls $DEV/$name | wc -l
  mkdir -p frames/$name
  adb pull $DEV/$name/. frames/$name/ >/dev/null
  python3 .github/scripts/make-loop.py frames/$name $OUT/cover-$name.mp4 || true
  rm -rf frames/$name
  adb shell rm -rf $DEV/$name
done
adb logcat -d -s AndroidRuntime:E > $OUT/crashes.txt || true
ls -la $OUT
