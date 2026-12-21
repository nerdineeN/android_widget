#!/usr/bin/env bash
# Runs inside the emulator job: renders smooth 15 second looping videos sized for the
# Galaxy Z Flip cover screen (FlexWindow), one for each time of day.
set -x
APP=com.nerdineen.moonlitdragon
OUT=cover; mkdir -p $OUT frames
LOG=$OUT/log.txt
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb shell svc power stayon true
adb shell input keyevent KEYCODE_WAKEUP
FRAMES=480   # 16 s at 30 fps; the last second is blended into the first so it loops
# time: 1 day, 2 sunrise, 3 sunset, 4 night
for look in "night 4" "sunrise 2" "day 1" "sunset 3"; do
  set -- $look; name=$1; time=$2
  echo "$(date +%T) start $name" >> $LOG
  adb shell am start -S -W -n $APP/.PreviewActivity --ei time $time --ei sky 0 --ei wind 1 \
    --ei frames $FRAMES --es name $name --ei fw 948 --ei fh 1048 --ef align 0.1
  for i in $(seq 1 120); do
    n=$(adb shell run-as $APP ls files/frames/$name 2>/dev/null | wc -l)
    echo "$(date +%T) $name files=$n" >> $LOG
    adb shell run-as $APP ls files/frames/$name/done >/dev/null 2>&1 && break
    sleep 5
  done
  mkdir -p frames/$name
  adb exec-out run-as $APP tar -cf - -C files/frames $name | tar -xf - -C frames
  echo "$(date +%T) pulled $(ls frames/$name | wc -l)" >> $LOG
  python3 .github/scripts/make-loop.py frames/$name $OUT/cover-$name.mp4 >> $LOG 2>&1 || echo "encode failed" >> $LOG
  rm -rf frames/$name
  adb shell run-as $APP rm -rf files/frames/$name
done
adb logcat -d -s AndroidRuntime:E > $OUT/crashes.txt || true
ls -la $OUT
