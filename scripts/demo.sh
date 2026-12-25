#!/usr/bin/env bash
# Records the app being used on an emulator. Clears the debug app's data. Name parts to record only those.
# Each part runs twice: once to find where everything is, and once in front of the recorder.
set -u

CODE=dev.kwabena.focus
APP=$CODE.debug
OUT=${OUT:-build/phone}
WEB=com.android.chrome
SITE=news.ycombinator.com
PLACES=$(mktemp -d)
FINDING=
PART=
STEP=0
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
  # By number, because the same words can be in another place later.
  STEP=$((STEP + 1)); local place="$PLACES/$PART-$STEP"
  if [ -n "$FINDING" ]; then
    for _ in 1 2 3; do
      sh_ uiautomator dump /sdcard/view.xml >/dev/null
      adb exec-out cat /sdcard/view.xml | python3 -c '
import re, sys, xml.etree.ElementTree as tree
want = sys.argv[1]
nodes = list(tree.fromstring(sys.stdin.read()).iter("node"))
found = [n for n in nodes if want == "@" and "EditText" in n.get("class")] + [n for n in nodes if n.get("content-desc") == want] + [n for n in nodes if n.get("text") == want and "EditText" not in n.get("class")]
if found:
    a, b, c, d = map(int, re.findall(r"\d+", found[0].get("bounds")))
    print((a + c) // 2, (b + d) // 2)
else:
    print("on screen:", [n.get("content-desc") or n.get("text") for n in nodes if n.get("content-desc") or n.get("text")], file=sys.stderr)
' "$1" > "$place"
      [ -s "$place" ] && break
      sleep 3
    done
    # Going on would only press the wrong things.
    [ -s "$place" ] || { echo "cannot find $1"; adb exec-out screencap -p > "$OUT/lost-$PART.png"; exit 1; }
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
for app in $WEB $SOCIAL; do sh_ pm grant $app android.permission.POST_NOTIFICATIONS; done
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

rest() {
  press "Limits" 2; shot rest-limits
  press "Essentials" 2; press "Essentials" 3
  press "Maps" 1; shot rest-essentials
  press "Done" 2; press "Save" 2
  press "Add a group"; press "@"; type_ "Everything\\ else"
  press "Everything" 1.5
  press "+ daily total"; press "Remove the window" 1.5; shot rest-everything
  press "Save" 2
  press "Add a group"; press "@"; type_ "Reading"
  press "Pick apps" 3; press "@"; type_ $SITE; press $SITE 5
  press "Social" 2; shot rest-picker
  press "Done" 2; shot rest-reading; press "Save" 2; shot rest-all
  sh_ input swipe 540 1700 540 600 300; sleep 1.5
  press "Changes" 3; shot rest-changes
}

gate() {
  key KEYCODE_HOME 2
  open_ $SOCIAL; sleep 6; shot gate-first
  press "Start LeetCode, one easy problem" 5; shot gate-timer
  key KEYCODE_HOME 2
  open_ $SOCIAL; sleep 6; shot gate-again
}

PARTS=" ${*:-rest gate share} "
start() {
  [ "$PART" != share ] || scripts/local.sh start
  [ "$PART" != join ] || { scripts/local.sh start; node scripts/mac.mjs join http://127.0.0.1:8787 "a key that is only for tests, and long enough"; }
  if [ "$PART" = update ]; then
    adb install -r -d app/build/outputs/apk/debug/app-debug.apk >/dev/null; sh_ appops set $APP REQUEST_INSTALL_PACKAGES default
  fi
  fresh --es apps $SOCIAL,com.google.android.apps.photos --es open com.google.android.dialer,com.android.settings,com.google.android.deskclock "$@"
  if [ "$PART" = update ]; then ask --es do news --es at http://127.0.0.1:8788 >/dev/null; sleep 4; fi
}
# part <name> <seconds> <settings>: finds the way through it, then records it.
part() {
  PART=$1; local seconds=$2; shift 2
  [[ "$PARTS" == *" $PART "* ]] || return 0
  # On its own, so getting lost ends this part and not the rest.
  ( STEP=0; FINDING=1; start "$@"; $PART; STEP=0; FINDING=; start "$@"; record $PART "$seconds"; sleep 1; $PART; save $PART )
}
part group 90 --ei day 5400
part rest 120 --ei day 5400
share() {
  key KEYCODE_HOME 1
  sh_ "am start -a android.intent.action.VIEW -d 'goose://join?server=http%3A%2F%2F127.0.0.1%3A8787&key=a%20key%20that%20is%20only%20for%20tests%2C%20and%20long%20enough' -p $APP" >/dev/null; sleep 4; shot share-asked
  press "Share" 5
  press "Add a device" 3; shot share-code
  node scripts/mac.mjs join http://127.0.0.1:8787 "a key that is only for tests, and long enough"; node scripts/mac.mjs apps; sleep 4; shot share-devices
  press "Back" 2; press "Social" 2; press "Social" 3
  press "Only on your Mac" 2; press "Chess" 1.5; shot share-picker
  press "Done" 2; shot share-group; press "Save" 2; shot share-limits
  key KEYCODE_HOME 1; open_ $SOCIAL; sleep 6
  node scripts/mac.mjs use mac:com.apple.Chess 310; sleep 5; shot share-closed-here
  open_ $APP; sleep 2; press "Usage" 3; shot share-usage
  # The server only talks to newer ones from now on.
  press "Today" 2; OLDEST=2 scripts/local.sh again; sleep 12; shot share-old
}
part gate 60 --ez gate true
# Joins by typing a code, and then shows one.
join() {
  press "Limits" 2; press "Devices" 3; shot join-alone
  press "Code, or paste a link"; type_ "$(node scripts/mac.mjs code)"
  press "Server"; type_ http://127.0.0.1:8787; key KEYCODE_ESCAPE 1; shot join-typed
  press "Join" 5; shot join-devices
  press "Add a device" 4; shot join-add
  press "Copy link" 3
}
# From one version to the next, which are in $NEWS with their goose.json. Android has to be told once that this is fine.
confirm() {
  sh_ uiautomator dump /sdcard/view.xml >/dev/null
  adb exec-out cat /sdcard/view.xml | grep -oE 'resource-id="android:id/button1"[^>]*bounds="[^"]*"' | grep -oE '[0-9]+' | tail -4 | paste -sd' ' | awk '{ print int(($1 + $3) / 2), int(($2 + $4) / 2) }' | tee "$PLACES/confirm"
}
update() {
  shot update-today
  press "0.4.9 is ready" 2; shot update-news
  press "Update" 9; shot update-allow
  press "Settings" 4; press "Allow from this source" 3; shot update-allowed
  for _ in 1 2 3; do sh_ dumpsys activity activities | grep -m1 topResumedActivity | grep -q com.android.settings || break; key KEYCODE_BACK 3; done
  shot update-asks
  # It opens again by itself.
  if sh_ dumpsys activity activities | grep -m1 topResumedActivity | grep -q packageinstaller; then sh_ input tap $(cat "$PLACES/confirm" 2>/dev/null || confirm); fi
  sleep 15; shot update-done
}
if [[ "$PARTS" == *" join "* ]]; then
  part join 90 --ei day 5400
fi
if [[ "$PARTS" == *" update "* ]] && [ -f "${NEWS:-}/goose.apk" ]; then
  (cd "$NEWS" && exec python3 -m http.server 8788 --bind 127.0.0.1) >/dev/null 2>&1 & SERVING=$!
  adb reverse tcp:8788 tcp:8788
  version() { sh_ dumpsys package $APP | grep -m1 versionName | cut -d= -f2; }
  part update 90 --ei day 5400
  echo "it was 0.4.8 and is now $(version)"
  # The next one, without a word from Android.
  sed -i 's/0\.4\.9/0.4.10/' "$NEWS/goose.json"
  WAS=$(sh_ dumpsys package $APP | grep -m1 lastUpdateTime); ask --es do news --es at http://127.0.0.1:8788 >/dev/null; open_ $APP; sleep 5
  PART=again STEP=0 FINDING=1; press "Update" 20; adb exec-out screencap -p > "$OUT/update-again.png"
  [ "$(sh_ dumpsys package $APP | grep -m1 lastUpdateTime)" != "$WAS" ] && echo "and the next one goes by itself" || echo "Android asks again for the next one"
  sleep 5; echo "it is open again: $(sh_ dumpsys activity activities | grep -m1 topResumedActivity | cut -c1-120), as $(version)"
  adb logcat -d -s Updates | tail -5
  kill $SERVING
fi
[ -d server/node_modules ] && part share 120 --ei day 5400
if [[ "$PARTS" == *" site "* ]]; then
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
fi
adb logcat -d -s Watch:I | tail -5
adb logcat -d -s AndroidRuntime:E | head -30
ls -la "$OUT"
