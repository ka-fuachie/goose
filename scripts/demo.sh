#!/usr/bin/env bash
# Records the app being used on an emulator, and takes pictures of its icon and app info page.
# Taps are for a Pixel 5 screen, 1080 by 2340. Clears the debug app's data.
set -u

CODE=dev.kwabena.focus
APP=$CODE.debug
OUT=${OUT:-build/phone}
mkdir -p "$OUT"

sh_() { adb shell "$@" 2>/dev/null | tr -d '\r'; }
ask() { sh_ am broadcast -n $APP/$CODE.Remote "$@" >/dev/null; }
shot() { adb exec-out screencap -p > "$OUT/$1.png"; }
tap() { sh_ input tap "$1" "$2"; sleep "${3:-1.5}"; }
type_() { sh_ input text "$1"; sleep 1; }
open_() { sh_ monkey -p "$1" -c android.intent.category.LAUNCHER 1 >/dev/null; }
record() { adb shell screenrecord --bit-rate 6000000 --time-limit "$2" "/sdcard/$1.mp4" & RECORDING=$!; sleep 1.5; }
save() { sh_ pkill -INT screenrecord; wait "$RECORDING"; sleep 1; adb pull -q "/sdcard/$1.mp4" "$OUT/$1.mp4" >/dev/null; }

VIDEO=com.google.android.youtube
sh_ pm list packages | grep -qx "package:$VIDEO" || VIDEO=com.android.settings
echo "using $VIDEO"

sh_ settings put global hide_error_dialogs 1
sh_ settings put secure show_ime_with_hard_keyboard 0
sleep 60
open_ $VIDEO; sleep 8; sh_ input keyevent KEYCODE_HOME

# The real app: icon, name and info.
sh_ input swipe 540 1900 540 500 300; sleep 3; shot drawer
sh_ am start -a android.settings.APPLICATION_DETAILS_SETTINGS -d package:$CODE >/dev/null; sleep 12; shot app-info
sh_ input keyevent KEYCODE_HOME

sh_ pm clear $APP >/dev/null
on() { sh_ am broadcast -n $APP/$CODE.Remote | grep -q "on=true"; }
# Android turns the service off shortly after its data is cleared, so try until it stays on.
for _ in 1 2 3 4 5 6; do
  sleep 4
  on && sh_ dumpsys accessibility | grep -q "Bound services:{Service" && break
  sh_ settings delete secure enabled_accessibility_services >/dev/null
  sh_ settings put secure enabled_accessibility_services $APP/$CODE.watch.WatchService
  sh_ settings put secure accessibility_enabled 1
done
sh_ pm grant $APP android.permission.POST_NOTIFICATIONS
ask --es do set --es apps "$VIDEO,com.google.android.contacts"
ask --es do task --es title "LeetCode,\\ one\\ easy\\ problem" --es next "Try\\ problem\\ 167\\ without\\ hints"
sh_ pm grant $VIDEO android.permission.POST_NOTIFICATIONS
open_ $APP; sleep 5

record focus 75
sleep 2
tap 921 877 8; shot demo-focus
tap 540 1884 4; shot demo-paused
tap 899 1955 4
tap 282 1884 4; shot demo-stopped
tap 540 2016 4; shot demo-today
tap 718 2172 3; shot demo-limits
tap 540 650 3
tap 594 1070 2; tap 954 1254 2; tap 954 1359 3; shot demo-editor
save focus

sh_ input keyevent KEYCODE_HOME; sleep 2
ask --es do set --es apps "$VIDEO,com.google.android.contacts" --ei visit 60
record blocking 110
sleep 1; open_ $VIDEO; sleep 8; shot demo-warning
sleep 58; shot demo-blocked
sh_ input keyevent KEYCODE_BACK; sleep 3
open_ $VIDEO; sleep 5; shot demo-again
save blocking
adb logcat -d -s AndroidRuntime:E | head -30
ls -la "$OUT"
