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
adb shell input swipe 540 1700 540 700 400
sleep 2
adb exec-out screencap -p > shots/00b-app-scrolled.png
adb shell input swipe 900 800 200 800 300
sleep 1
adb shell input swipe 540 700 540 1700 400
sleep 3
adb exec-out screencap -p > shots/00c-app-swiped.png

shot 01-castle-night      --ei scene 0 --ei time 4 --ei sky 0 --ei wind 1
shot 02-castle-sunset     --ei scene 0 --ei time 3 --ei sky 0 --ei wind 1
shot 03-castle-cloudy     --ei scene 0 --ei time 1 --ei sky 2 --ei wind 2
shot 04-castle-storm      --ei scene 0 --ei time 3 --ei sky 7 --ei wind 2
# temp: 1 freezing, 2 chilly, 3 mild, 4 hot, 5 scorching.  season: 1 spring, 2 summer, 3 autumn, 4 winter
shot 20-porch-sunset-calm  --ei scene 1 --ei time 3 --ei sky 0 --ei wind 1
for i in 1 2 3 4; do sleep 0.6; adb exec-out screencap -p > "shots/22-porch-horse-$i.png"; done
shot 20-porch-night       --ei scene 1 --ei time 4 --ei sky 0 --ei wind 1 --ei temp 3 --ei season 2
shot 21-porch-cloudy      --ei scene 1 --ei time 3 --ei sky 2 --ei wind 1
shot 30-nile-night   --ei scene 3 --ei time 4 --ei sky 0 --ei wind 1 --ei temp 3 --ei season 2
sleep 3; adb exec-out screencap -p > "shots/35-nile-koi.png"
shot 31-nile-midday  --ei scene 3 --ei time 1 --ei sky 1 --ei wind 2 --ei temp 3 --ei season 1
shot 32-nile-sunset  --ei scene 3 --ei time 3 --ei sky 0 --ei wind 1
for i in 1 2 3; do sleep 0.8; adb exec-out screencap -p > "shots/34-nile-motion-$i.png"; done
shot 33-nile-rain    --ei scene 3 --ei time 2 --ei sky 5 --ei wind 2
shot 40-greek-night   --ei scene 4 --ei time 4 --ei sky 0 --ei wind 1 --ei temp 3 --ei season 2
sleep 6; adb exec-out screencap -p > "shots/45-greek-owl.png"
shot 41-greek-midday  --ei scene 4 --ei time 1 --ei sky 1 --ei wind 2 --ei temp 3 --ei season 1
shot 42-greek-sunset  --ei scene 4 --ei time 3 --ei sky 0 --ei wind 1
for i in 1 2 3; do sleep 0.8; adb exec-out screencap -p > "shots/44-greek-motion-$i.png"; done
shot 43-greek-rain    --ei scene 4 --ei time 2 --ei sky 5 --ei wind 2
shot 50-neon-night   --ei scene 5 --ei time 4 --ei sky 0 --ei wind 1 --ei temp 3 --ei season 2
for i in 1 2 3 4 5 6; do sleep 0.5; adb exec-out screencap -p > "shots/54-neon-tail-$i.png"; done
shot 51-neon-midday  --ei scene 5 --ei time 1 --ei sky 1 --ei wind 2 --ei temp 3 --ei season 1
shot 52-neon-sunset  --ei scene 5 --ei time 3 --ei sky 0 --ei wind 1
shot 53-neon-rain    --ei scene 5 --ei time 2 --ei sky 5 --ei wind 2
shot 60-pirate-night   --ei scene 6 --ei time 4 --ei sky 0 --ei wind 1 --ei temp 3 --ei season 2
sleep 4; adb exec-out screencap -p > "shots/65-pirate-lanterns.png"
shot 61-pirate-midday  --ei scene 6 --ei time 1 --ei sky 1 --ei wind 2 --ei temp 3 --ei season 1
shot 62-pirate-sunset  --ei scene 6 --ei time 3 --ei sky 0 --ei wind 1
for i in 1 2 3; do sleep 0.8; adb exec-out screencap -p > "shots/64-pirate-motion-$i.png"; done
shot 63-pirate-rain    --ei scene 6 --ei time 2 --ei sky 5 --ei wind 2
shot 70-wasteland-night   --ei scene 7 --ei time 4 --ei sky 0 --ei wind 1 --ei temp 3 --ei season 2
sleep 2; adb exec-out screencap -p > "shots/75-wasteland-wisp.png"
shot 71-wasteland-midday  --ei scene 7 --ei time 1 --ei sky 1 --ei wind 2 --ei temp 3 --ei season 1
shot 72-wasteland-sunset  --ei scene 7 --ei time 3 --ei sky 0 --ei wind 1
for i in 1 2 3; do sleep 0.8; adb exec-out screencap -p > "shots/74-wasteland-motion-$i.png"; done
shot 73-wasteland-rain    --ei scene 7 --ei time 2 --ei sky 5 --ei wind 2

# A whole fast day (2 minutes), one picture every 10 seconds.
adb shell am start -S -W -n $APP/.PreviewActivity --ei scene 1 --ei time 5 --ei sky 0 --ei wind 1 --ei temp 0 --ei season 0
for i in $(seq -w 1 12); do sleep 10; adb exec-out screencap -p > "shots/day-$i.png"; done

# A 20 second recording of the fast day, to see the fades and the dragon move.
adb shell am start -S -W -n $APP/.PreviewActivity --ei scene 1 --ei time 5 --ei sky 1 --ei wind 2
sleep 3
adb shell screenrecord --time-limit 20 --size 540x1200 /sdcard/fastday.mp4 || true
adb pull /sdcard/fastday.mp4 shots/fastday.mp4 || true

adb logcat -d -s AndroidRuntime:E > shots/crashes.txt || true
ls -la shots
