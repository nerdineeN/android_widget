#!/usr/bin/env bash
# Runs inside the Android emulator job: installs the app, opens each look
# full screen, and saves screenshots plus a short recording to shots/.
set -x
APP=com.nerdineen.moonlitdragon
mkdir -p shots
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb shell settings put system screen_off_timeout 600000
adb shell svc power stayon true
adb shell input keyevent KEYCODE_WAKEUP
adb shell wm dismiss-keyguard || true

# sky: 0 clear, 1 partly cloudy, 2 cloudy, 3 fog, 4 drizzle, 5 rain, 6 snow, 7 storm
# time: 1 day, 2 sunrise, 3 sunset, 4 night, 5 fast day.  wind: 1 calm, 2 breezy, 3 very windy
shot() {
  local name=$1; shift
  adb shell am start -S -W -n $APP/.PreviewActivity "$@"
  sleep 7
  adb exec-out screencap -p > "shots/$name.png"
}
adb shell am start -W -n $APP/.SettingsActivity
sleep 5
adb exec-out screencap -p > shots/00-app-screen.png

shot 01-night-clear      --ei time 4 --ei sky 0 --ei wind 1
shot 02-morning-clear    --ei time 2 --ei sky 0 --ei wind 1
shot 03-midday-clear     --ei time 1 --ei sky 0 --ei wind 1
shot 04-sunset-clear     --ei time 3 --ei sky 0 --ei wind 1
shot 05-night-rain       --ei time 4 --ei sky 5 --ei wind 2
shot 06-midday-snow-wind --ei time 1 --ei sky 6 --ei wind 3
shot 07-night-storm      --ei time 4 --ei sky 7 --ei wind 2
shot 08-sunset-cloudy    --ei time 3 --ei sky 2 --ei wind 1
shot 09-morning-fog      --ei time 2 --ei sky 3 --ei wind 1
shot 10-midday-windy     --ei time 1 --ei sky 1 --ei wind 3
# temp: 1 freezing, 2 chilly, 3 mild, 4 hot, 5 scorching.  season: 1 spring, 2 summer, 3 autumn, 4 winter
shot 11-autumn-day          --ei time 1 --ei sky 0 --ei wind 1 --ei temp 3 --ei season 3
shot 12-spring-day          --ei time 1 --ei sky 0 --ei wind 1 --ei temp 3 --ei season 1
shot 13-winter-freezing     --ei time 4 --ei sky 0 --ei wind 1 --ei temp 1 --ei season 4
shot 14-summer-scorching    --ei time 1 --ei sky 0 --ei wind 1 --ei temp 5 --ei season 2
shot 15-summer-dusk         --ei time 3 --ei sky 0 --ei wind 1 --ei temp 4 --ei season 2

# A whole fast day (2 minutes), one picture every 10 seconds.
adb shell am start -S -W -n $APP/.PreviewActivity --ei time 5 --ei sky 0 --ei wind 1
for i in $(seq -w 1 12); do sleep 10; adb exec-out screencap -p > "shots/day-$i.png"; done

# A 20 second recording of the fast day, to see the fades and the dragon move.
adb shell am start -S -W -n $APP/.PreviewActivity --ei time 5 --ei sky 1 --ei wind 2
sleep 3
adb shell screenrecord --time-limit 20 --size 540x1200 /sdcard/fastday.mp4 || true
adb pull /sdcard/fastday.mp4 shots/fastday.mp4 || true

adb logcat -d -s AndroidRuntime:E > shots/crashes.txt || true
ls -la shots
