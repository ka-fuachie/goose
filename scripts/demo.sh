#!/usr/bin/env bash
# Records the app being used on an emulator. Clears the debug app's data.
# Each part runs twice: once to find where everything is, and once in front of the recorder.
set -u

CODE=dev.kwabena.focus
APP=$CODE.debug
OUT=${OUT:-build/phone}
WEB=com.android.chrome
SITE=news.ycombinator.com
PLACES=$(mktemp -d)
FINDING=
mkdir -p "$OUT"

sh_() { adb shell "$@" 2>/dev/null | tr -d '\r'; }
ask() { sh_ am broadcast -n $APP/$CODE.Remote "$@"; }
shot() { [ -n "$FINDING" ] || adb exec-out screencap -p > "$OUT/$1.png"; }
type_() { sh_ input text "$1"; sleep 1.5; }
key() { sh_ input keyevent "$1"; sleep "${2:-1}"; }
open_() { sh_ monkey -p "$1" -c android.intent.category.LAUNCHER 1 >/dev/null; }
go() { sh_ am start -a android.intent.action.VIEW -d "$1" -p $WEB >/dev/null; }
record() { adb shell screenrecord --bit-rate 6000000 --time-limit "$2" "/sdcard/$1.mp4" & RECORDING=$!; sleep 1.5; }
save() { sh_ pkill -INT screenrecord; wait "$RECORDING"; sleep 1; adb pull -q "/sdcard/$1.mp4" "$OUT/$1.mp4" >/dev/null; }

# Taps what is called $1, or the text box for @. Looking pauses the accessibility service, so it is not done while recording.
press() {
  local place="$PLACES/$(echo "$1" | tr -c 'a-zA-Z0-9\n' _)"
  if [ -n "$FINDING" ]; then
    sh_ uiautomator dump /sdcard/view.xml >/dev/null
    adb exec-out cat /sdcard/view.xml | python3 -c '
import re, sys, xml.etree.ElementTree as tree
want = sys.argv[1]
nodes = list(tree.fromstring(sys.stdin.read()).iter("node"))
found = [n for n in nodes if want == "@" and "EditText" in n.get("class")] + [n for n in nodes if n.get("content-desc") == want] + [n for n in nodes if n.get("text") == want]
if found:
    a, b, c, d = map(int, re.findall(r"\d+", found[0].get("bounds")))
    print((a + c) // 2, (b + d) // 2)
' "$1" > "$place"
    [ -s "$place" ] || { echo "cannot find $1"; adb exec-out screencap -p > "$OUT/lost.png"; }
  fi
  sh_ input tap $(cat "$place"); sleep "${2:-1.5}"
}

service() {
  # Android turns the service off shortly after the data is cleared, so try until it stays on.
  for _ in 1 2 3 4 5 6; do
    sleep 4
    ask | grep -q "on=true" && sh_ dumpsys accessibility | grep -q "Bound services:{Service" && break
    sh_ settings delete secure enabled_accessibility_services >/dev/null
    sh_ settings put secure enabled_accessibility_services $APP/$CODE.watch.WatchService
    sh_ settings put secure accessibility_enabled 1
  done
}

fresh() {
  key KEYCODE_HOME; sh_ pm clear $APP >/dev/null; service
  sh_ pm grant $APP android.permission.POST_NOTIFICATIONS
  sh_ cmd appops set $APP GET_USAGE_STATS allow
  ask --es do set "$@" >/dev/null
  ask --es do task --es title "LeetCode,\\ one\\ easy\\ problem" --es next "Try\\ problem\\ 167\\ without\\ hints" >/dev/null
  ask --es do week --es apps $SOCIAL,$WEB,com.google.android.apps.maps,com.google.android.contacts >/dev/null
  open_ $APP; sleep 6
}

SOCIAL=com.google.android.youtube
sh_ pm list packages | grep -qx "package:$SOCIAL" || SOCIAL=com.android.settings
sh_ settings put global hide_error_dialogs 1
sh_ settings put secure show_ime_with_hard_keyboard 0
sh_ "echo 'chrome --disable-fre --no-default-browser-check --no-first-run' > /data/local/tmp/chrome-command-line"
sh_ am set-debug-app --persistent $WEB >/dev/null
sh_ pm grant $WEB android.permission.POST_NOTIFICATIONS
sleep 45
go https://$SITE; sleep 20; key KEYCODE_HOME

group() {
  shot demo-today
  press "Add a task"
  type_ "Clear\\ the\\ kitchen"; press "Add"; shot demo-tasks
  press "Back"
  press "Limits" 2
  press "Add a group"
  press "@"; type_ "News"
  press "Pick apps" 3
  press "@"; type_ $SITE; press $SITE 2; shot demo-picker
  press "Done"
  press "15 min"; press "Less"; shot demo-group
  press "Save" 2; shot demo-limits
  press "Usage" 3; shot demo-usage
  press "Social" 2.5; shot demo-usage-social
  press "Today" 2
}
FINDING=1; fresh --es apps $SOCIAL,com.google.android.apps.photos --ei day 5400; group
FINDING=; fresh --es apps $SOCIAL,com.google.android.apps.photos --ei day 5400
record group 90; sleep 1; group; save group

# Ten minutes an hour, with all but the last of them used up.
fresh --es apps $SOCIAL --es others site:$SITE --es name News --ei window 600 --ei length 3600
ask --es do used --es app site:$SITE --ei seconds 532 >/dev/null
key KEYCODE_HOME 3
record site 110
sleep 1; go https://$SITE; sleep 12; shot demo-site-warning
for _ in 1 2 3 4; do sh_ input swipe 540 1500 540 900 600; sleep 2; done
sleep 57; shot demo-site-closed
sleep 2; sh_ input tap 910 1944; sleep 8; shot demo-site-start
sleep 4
save site
adb logcat -d -s Watch:I | tail -5
adb logcat -d -s AndroidRuntime:E | head -30
ls -la "$OUT"
