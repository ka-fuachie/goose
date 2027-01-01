#!/usr/bin/env bash
# Checks the installed debug build on a connected phone or emulator, with limits of seconds in place of minutes.
# Name parts to run only those: visits dim focus break groups night close rest sort sites window split restart screens update share
# "none" runs only the steps in $STEPS, which are written with what is here and in hands.sh, and run at the end.
# It changes the app's settings and clears its data, so do not run it on a phone you use.
set -u

. "$(dirname "$0")/hands.sh"
# Not the phone, the clock or Settings, because those are never closed.
ONE=com.google.android.contacts
TWO=${TWO:-com.google.android.calendar}
FAILED=0
ONLY=" $* "
# Films each part that was named, three minutes of it at most.
part() { [ "$ONLY" = "  " ] || { [[ "$ONLY" == *" $1 "* ]] && reel "$1"; }; }
reel() { [ -z "${REEL:-}" ] || save "$REEL"; REEL=$1; [ -z "$1" ] || record "$1" 180; }

ask() { sh_ am broadcast -n $APP/$CODE.Remote "$@" | sed -n 's/.*data="\(.*\)"/\1/p'; }
state() { ask --es app "${1:-$ONE}"; }
used() { local n; n=$(state | grep -o "$1=[0-9]*" | cut -d= -f2); echo "${n:-0}"; }
top() { sh_ dumpsys activity activities | grep -m1 -E 'topResumedActivity|ResumedActivity' | grep -oE '[a-zA-Z0-9_.]+/[a-zA-Z0-9_.$]+' | head -1; }
said() { adb logcat -d -s Watch:I | grep -q "$1"; }
shot() { adb exec-out screencap -p > "$OUT/$1.png"; }
ok() { echo "  ok    $1"; }
bad() { echo "  FAIL  $1"; shot "fail-$(echo "$1" | tr -c 'a-z0-9\n' - | cut -c1-40)"; FAILED=$((FAILED + 1)); }
check() { if eval "$2"; then ok "$1"; else bad "$1 ($2) top=$(top) $(state)"; fi; }
until_() { for _ in $(seq 1 $(($2 * 4))); do if eval "$1"; then return 0; fi; sleep 0.25; done; return 1; }
blocked() { top | grep -q BlockActivity; }
asked() { top | grep -q AskActivity; }
in_app() { top | grep -q "^$1/"; }
press() {
  local at; for _ in 1 2 3; do at=$(place "$1") && [ -n "$at" ] && break; sleep 2; done
  [ -n "$at" ] || { bad "there is something called $1"; return 1; }
  # The first touch of a dark screen presses nothing.
  bright; sh_ input tap $at; sleep "${2:-1.5}"
}

awake() { sh_ dumpsys power | grep -q "mWakefulness=Awake"; }
wake() { key KEYCODE_WAKEUP; sh_ wm dismiss-keyguard; sleep 1; }
# The phone turns its screen off after 15 seconds, also with the cable in it, until it is patient again.
impatient() {
  PLUGGED=$(sh_ settings get global stay_on_while_plugged_in) AFTER=$(sh_ settings get system screen_off_timeout)
  sh_ settings put global stay_on_while_plugged_in 0; sh_ settings put system screen_off_timeout 15000
}
patient() { sh_ settings put global stay_on_while_plugged_in "$PLUGGED"; sh_ settings put system screen_off_timeout "$AFTER"; }

fresh() {
  adb logcat -c
  home
  sh_ pm clear $APP >/dev/null
  # Android turns the service off shortly after its data is cleared, so try until it stays on.
  for _ in 1 2 3 4 5 6; do
    sleep 3
    if state | grep -q "on=true" && sh_ dumpsys accessibility | grep -q "Bound services:{Service"; then break; fi
    sh_ settings delete secure enabled_accessibility_services >/dev/null
    sh_ settings put secure enabled_accessibility_services $APP/$CODE.watch.WatchService
    sh_ settings put secure accessibility_enabled 1
  done
  ask --es do set --es apps "${APPS:-$ONE,$TWO}" "$@" >/dev/null
  sleep 1
}

# A slow emulator says that its own parts are not responding, on top of whatever is being checked.
sh_ settings put global hide_error_dialogs 1
until_ '[ "$(sh_ cut -d. -f1 /proc/loadavg)" -lt 4 ]' 90
sh_ am broadcast -a android.intent.action.CLOSE_SYSTEM_DIALOGS >/dev/null
for app in $ONE $TWO; do sh_ pm grant $app android.permission.POST_NOTIFICATIONS; sh_ pm grant $app android.permission.READ_CONTACTS; done
open_ $ONE; sleep 5; open_ $TWO; sleep 5; home; sleep 2

if part visits; then
echo "visits"
fresh --ei visit 75 --ei away 40 --ei day 200
check "the service is on" 'state | grep -q "on=true"'
open_ $ONE; sleep 8
check "an open app is counted" '[ "$(used $ONE)" -ge 5 ]'
check "nothing closes early" 'in_app $ONE'
until_ 'said "warn $ONE"' 15; sleep 1; shot warning
check "a warning shows a minute before" 'said "warn $ONE"'
sleep 12; open_ $TWO; sleep 8
check "another app in the group is counted too" '[ "$(used $TWO)" -ge 1 ]'
until_ blocked 60; sleep 2; shot limit
check "the visit closes both" blocked
TOTAL=$(( $(used $ONE) + $(used $TWO) ))
check "after the visit is used ($TOTAL s)" '[ $TOTAL -ge 73 ] && [ $TOTAL -le 77 ]'
UNTIL=$(state | grep -o 'until=[0-9]*')
sh_ input keyevent KEYCODE_BACK; sleep 1.5
check "back goes home" '! blocked && ! in_app $TWO'
open_ $ONE
check "a closed app is covered at once" 'until_ blocked 3'
check "trying it does not move its opening time" '[ "$(state | grep -o "until=[0-9]*")" = "$UNTIL" ]'

echo "crash and clock"
sh_ run-as $APP kill -9 "$(sh_ pidof $APP)"; sleep 3
check "the service comes back after a crash" 'state | grep -q "on=true"'
check "the break is the same after a crash" '[ "$(state | grep -o "until=[0-9]*")" = "$UNTIL" ]'
if adb root >/dev/null 2>&1; then
  adb wait-for-device; sleep 1
  sh_ settings put global auto_time 0; sh_ date "@$(( $(sh_ date +%s) + 86400 ))" >/dev/null
  check "changing the clock does not end the break" '[ "$(state | grep -o "until=[0-9]*")" = "$UNTIL" ]'
  sh_ date "@$(( $(sh_ date +%s) - 86400 ))" >/dev/null; sh_ settings put global auto_time 1
fi
home; until_ 'state | grep -q "closed=null"' 45
open_ $ONE; sleep 2
check "it opens again after the break" 'in_app $ONE'
fi

if part dim; then
echo "the block screen left alone"
fresh --ei visit 5 --ei away 300
# The emulator has no animations otherwise, and this is one.
sh_ settings put global animator_duration_scale 1
open_ $ONE; until_ blocked 20; sleep 2; shot dim-before
check "it stays as it is at first" 'blocked && ! low'
sleep 6; shot dim
check "it goes dark when nobody touches it" 'blocked && low'
NEVER=$(place "Never mind")
check "a screen reader still finds the buttons" '[ -n "$NEVER" ]'
sh_ input tap $NEVER; sleep 0.7
check "a tap brings it back and presses nothing" 'blocked && ! low'; shot dim-back
sh_ input tap $NEVER; sleep 1.5
check "the next tap presses" '! blocked'
open_ $ONE; until_ blocked 8; sleep 7
check "it goes dark again the next time" low
home; sleep 1.5; shot dim-home
check "the home screen is not dark" '! blocked && ! low'
sh_ settings put global animator_duration_scale 0
open_ $ONE; until_ blocked 8; sleep 4; shot dim-still
check "without animations it goes dark too" low
fresh --ei visit 300 --ez gate true
open_ $ONE; until_ blocked 8; sleep 4; shot dim-gate
check "and in the morning, without a timer" 'low && state | grep -q Gate'

# This takes five minutes, and the whole check has to be done within 28. There, the part focus looks at the main things while it waits anyway.
if [ "$ONLY" != "  " ]; then
impatient
check "the block screen does not keep the phone on" 'until_ "! awake" 30'
wake; home

echo "focus left alone"
fresh --ei visit 300 --ei focus 130 --ei rest 75
sh_ pm grant $APP android.permission.POST_NOTIFICATIONS
sh_ settings put global animator_duration_scale 1
ask --es do task --es title "LeetCode" --es next "Problem_167" >/dev/null
wake; home
[ -z "${REEL:-}" ] || reel dim-focus
# Opened first, because that takes longer than the two seconds.
open_ $APP; sleep 6; ask --es do start >/dev/null; sleep 0.5; shot dim-focus-before
check "focus stays as it is at first" 'in_app $APP && ! low'
sleep 7; shot dim-focus
check "it goes dark when nobody touches it" 'awake && low'
sleep 60; shot dim-focus-later
check "and the phone is still on after a minute" 'awake && low'
PAUSE=$(place "Pause, something came up")
sh_ input tap $PAUSE; sleep 0.7
check "a tap brings it back and presses nothing" '! low && state | grep -q focus=true'; shot dim-focus-back
sleep 6
check "the ring brings it back too" 'low && until_ "! low" 60 && until_ "sh_ dumpsys notification --noredact | grep -q You.did.your" 3'; shot dim-focus-rings
sleep 7
check "and it goes dark again after that" 'awake && low && state | grep -q focus=true'
sh_ input tap $PAUSE; sleep 1; sh_ input tap $PAUSE; sleep 1; shot dim-paused
check "what is paused is not dark" '! low && state | grep -q focus=false'
check "and the phone turns off by itself" 'until_ "! awake" 30'
wake

echo "a break left alone"
ask --es do stop >/dev/null; home
[ -z "${REEL:-}" ] || reel dim-break
ask --es do start >/dev/null; open_ $APP; sleep 7
check "focus is dark" low
home; sleep 1.5; shot dim-focus-home
check "and the home screen is not" '! in_app $APP && ! low'
open_ $APP; sleep 2; press "Take a break" 1; shot dim-break-before
check "a break stays as it is at first" '! low && state | grep -q "rest=[1-9]"'
sleep 7; shot dim-break
check "it goes dark when nobody touches it" 'awake && low'
STOP=$(place "Stop")
sh_ input tap $STOP; sleep 0.7
check "a tap brings it back and presses nothing" '! low && state | grep -q "rest=[1-9]"'
sleep 25
check "and the phone stays on for it" 'awake && low'
check "the end of it brings it back" 'low && until_ "! low" 60 && until_ "sh_ dumpsys notification --noredact | grep -q Break.is.over" 3'; shot dim-break-over
check "and then the phone turns off by itself" 'until_ "! awake" 30'
wake; ask --es do stop >/dev/null
patient
fi
sh_ settings put global animator_duration_scale 0
home
fi

if part focus; then
echo "focus, gate and passes"
fresh --ei visit 300 --ei away 300 --ei focus 20 --ez gate true
sh_ pm grant $APP android.permission.POST_NOTIFICATIONS
ask --es do task --es title "LeetCode" --es next "Problem_167" >/dev/null
open_ $ONE; until_ blocked 4; sleep 2; shot gate
check "the gate closes it in the morning" 'blocked && state | grep -q Gate'
home; ask --es do pass >/dev/null; open_ $ONE; sleep 2
check "a pass opens it" 'in_app $ONE'
ask --es do start >/dev/null
check "starting focus ends the pass and closes it" 'until_ "in_app $APP" 3 && state | grep -qE "Gate|Focus"'
sleep 2; bright; shot focus
home; sleep 1; open_ $ONE; sleep 2; bright; shot focus-again
check "opening it again leads straight to the timer" 'in_app $APP && ! blocked'
impatient; TOUCHED=$(date +%s)
check "the timer goes dark when nobody touches it" 'until_ low 4'
until_ 'state | grep -q "closed=Focus"' 25
check "focus opens the gate and still closes it" 'state | grep -q "closed=Focus"'
check "it rings when the first stretch is done" 'until_ "sh_ dumpsys notification --noredact | grep -q You.did.your" 5'
sleep $(( 20 - $(date +%s) + TOUCHED > 0 ? 20 - $(date +%s) + TOUCHED : 0 )); shot focus-dark
check "and the phone stays on for it, and is dark again after the ring" 'awake && low'
patient
ask --es do stop >/dev/null
check "the break that follows a pass is still there" 'state | grep -q "closed=Break"'
fi

if part break; then
echo "a break after focus"
fresh --ei visit 300 --ei away 300 --ei focus 600 --ei rest 26
sh_ pm grant $APP android.permission.POST_NOTIFICATIONS
ask --es do task --es title "LeetCode" --es next "Problem_167" >/dev/null
ask --es do start >/dev/null; open_ $ONE
check "focus closes an app" 'until_ "in_app $APP" 5 && state | grep -q "closed=Focus"'; sleep 1; shot break-before
press "Take a break" 1; shot break
check "a break ends focus and starts at the length that was set" 'state | grep -qE "focus=null rest=(2[0-9]|1[5-9])"'
open_ $ONE; sleep 2; shot break-app
check "an app that focus closes opens during it" 'in_app $ONE'
check "it rings when the break is over" 'until_ "sh_ dumpsys notification --noredact | grep -q Break.is.over" 35'
sleep 2; shot break-rings
check "and nothing starts or closes by itself" 'in_app $ONE && state | grep -q "closed=null.*focus=null rest=0"'
open_ $APP; sleep 3; bright; shot break-over
press "Start focus"; shot break-focus
check "focus starts when it is pressed" 'state | grep -q "focus=true rest=null"'
check "what it said is gone" '! sh_ cmd notification list | grep -qF "$APP|1|"'
open_ $ONE
check "and closes the app again" 'until_ "in_app $APP" 5 && state | grep -q "closed=Focus"'; sleep 1
press "Take a break" 1; press "Stop"; shot break-stopped
check "stop leads back to Today" 'state | grep -q "focus=null rest=null" && names | grep -q Limits'
home
fi

if part groups; then
echo "groups"
APPS=$ONE fresh --es others $TWO --ei visit 300 --ei window 12 --ei length 45
open_ $TWO; START=$(date +%s)
check "a group with a window closes by itself" 'until_ "state $TWO | grep -q closed=Window" 25'
sleep 2; shot window-limit
check "and is covered" blocked
open_ $ONE; sleep 2
check "the other group stays open" 'in_app $ONE'
home; until_ 'state $TWO | grep -q closed=null' 50
check "it opens when the window has passed ($(( $(date +%s) - START )) s)" 'state $TWO | grep -q closed=null'
fi

if part night; then
echo "the evening"
# It starts in 80 seconds, whatever the time is.
fresh --ei visit 3000 --ei night 80
ask --es do task --es title "System_design" >/dev/null
open_ $ONE
until_ 'said "warn $ONE"' 40; sleep 1; shot night-warning
check "a notice comes a minute before the evening" 'said "warn $ONE" && in_app $ONE'
check "it closes by itself at that time" 'until_ blocked 75 && state | grep -q "closed=Night"'; sleep 2; shot night
home; ask --es do pass >/dev/null; open_ $ONE; sleep 3
check "a pass opens it" 'in_app $ONE'
ask --es do start >/dev/null; sleep 2; ask --es do stop >/dev/null; sleep 1
check "focus opens nothing and does not end it" 'state | grep -q "closed=Night"'
home; open_ $APP; sleep 4; press "Limits"; sh_ input swipe 540 1700 540 700 300; sleep 1; shot night-limits
press "Wind-down"; sh_ input swipe 540 1700 540 700 300; sleep 1; shot night-set
press "Wind-down, on"; shot night-off; press "Save"
check "turning it off changes nothing before the morning" 'state | grep -q "closed=Night"'
open_ $ONE
check "and it still covers the app" 'until_ blocked 8'
home
fi

if part close; then
echo "closing a group for a while"
fresh --ei visit 3000
open_ $ONE; sleep 4; ask --es do shut --ei seconds 16 >/dev/null
check "it closes an open app at once" 'until_ blocked 5 && state | grep -q "closed=Shut"'; sleep 2; shot close-app
home; until_ 'state | grep -q closed=null' 20; open_ $ONE; sleep 2
check "and it opens by itself" 'in_app $ONE'
home; open_ $APP; sleep 4; press "Limits"; press "Close now"; shot close-now
press "1 hour"; press "Close Social for 1 hour"; shot close-limits
check "it can be closed on the screen" 'state | grep -q "closed=Shut"'
home; open_ $ONE
check "and closes the app" 'until_ blocked 8'; sleep 2; shot close-hour
ask --es do start >/dev/null; sleep 1; ask --es do stop >/dev/null; sleep 1
check "focus does not end it" 'state | grep -q "closed=Shut"'
home; open_ $APP; sleep 4; press "Limits"; press "Social"; sh_ input swipe 540 1700 540 500 300; sleep 1; press "Delete this group"
check "deleting the group does not open it" 'state | grep -q "closed=Shut"'
ask --es do pass >/dev/null; open_ $ONE; sleep 3
check "a pass opens it" 'in_app $ONE'
home
fi

if part rest; then
echo "everything but some"
APPS=com.android.vending fresh --es others "'*'" --es open $ONE --ei window 15 --ei length 600 --ei visit 300
# (The star has its own quotes, or the phone would make file names of it.)
# Starting again adds what is always open, and installing it over itself is how an update does that.
adb install -r "${DEBUG:-app/build/outputs/apk/debug/app-debug.apk}" >/dev/null
check "Settings is kept open after an update" 'until_ "state com.android.settings | grep -q open=essentials" 20'
until_ 'sh_ dumpsys accessibility | grep -q "Bound services:{Service"' 20
# Nobody ever said anything about this one, so it is asked about before it counts.
open_ $TWO; until_ asked 8; press "Let it count"
check "an app nobody picked closes" 'until_ "state $TWO | grep -q closed=Window" 30 && until_ blocked 5'
open_ $ONE; sleep 3
check "what is left out stays open" 'in_app $ONE'
open_ com.android.settings; sleep 3
check "so does Settings" 'in_app com.android.settings'
# An app that Android leaves out of the app drawer, like Digital Wellbeing on a Samsung. It is not in the picker, so nothing may close it.
# Other apps only see a system app like that, or one that is installed as if it were.
BARE=dev.kwabena.bare
bare() {
  local tools; tools=$(ls -d "$ANDROID_HOME"/build-tools/* | tail -1); local at; at=$(mktemp -d)
  cat > "$at/AndroidManifest.xml" <<X
<manifest xmlns:android="http://schemas.android.com/apk/res/android" package="$BARE" android:versionCode="1">
  <uses-sdk android:minSdkVersion="26" android:targetSdkVersion="33"/>
  <application android:hasCode="false" android:label="No icon"><activity android:name="android.app.Activity" android:exported="true">
    <intent-filter><action android:name="android.intent.action.MAIN"/><category android:name="android.intent.category.INFO"/></intent-filter>
  </activity></application>
</manifest>
X
  "$tools/aapt2" link -o "$at/bare.apk" --manifest "$at/AndroidManifest.xml" -I "$(ls -d "$ANDROID_HOME"/platforms/android-* | tail -1)/android.jar" &&
    "$tools/apksigner" sign --ks app/debug.keystore --ks-pass pass:android "$at/bare.apk" && adb install -r --force-queryable "$at/bare.apk" >/dev/null
}
check "there is an app without an icon" 'bare && sh_ pm list packages | grep -qx "package:$BARE"'
sh_ am start -n $BARE/android.app.Activity >/dev/null; sleep 4; shot rest-no-icon
check "it is left alone" 'in_app $BARE && ! state $BARE | grep -q "$BARE=" '
adb uninstall $BARE >/dev/null
open_ $TWO; until_ blocked 8
adb emu gsm call 5551234 >/dev/null; sleep 6; shot call
adb emu gsm accept 5551234 >/dev/null; sleep 5; shot call-answered
check "a call comes through" 'sh_ dumpsys telecom | grep -q "ACTIVE" && ! adb logcat -d -s Watch:I | grep -E "block .*(dialer|incall|telecom)"'
adb emu gsm cancel 5551234 >/dev/null; sleep 2; home
fi

if part sort; then
echo "apps nobody sorted"
THREE=${THREE:-com.google.android.apps.photos}
APPS=com.android.vending fresh --es others "'*'" --es name Counting --es open com.android.settings --ei window 30 --ei length 600 --ei visit 300
open_ $ONE
check "an app nobody sorted is asked about" 'until_ asked 8'
# Contacts opens a second screen a moment later, and the question has to come back over that.
sleep 6; shot ask
check "and the question stays" asked
BEFORE=$(used $ONE); sleep 8
check "time does not count behind it" 'asked && [ "$(used $ONE)" = "$BEFORE" ]'
key KEYCODE_BACK 4
check "closing the question leaves the app open" 'in_app $ONE'
sleep 7
check "and does not ask again while it is used" 'in_app $ONE'
home; sleep 7; open_ $ONE
check "it is asked again the next time" 'until_ asked 8'; sleep 3
press "Let it count"
check "letting it count goes on to the app" 'in_app $ONE && state | grep -q asks=false'
check "and it counts until it closes" 'until_ blocked 45'; sleep 1; shot ask-counted
home; sleep 1; open_ $TWO
check "it is asked too when it is closed" 'until_ asked 8'; sleep 1; shot ask-closed
press "Leave it out" 5
check "leaving it out opens it at once" 'in_app $TWO && state $TWO | grep -q "closed=null left=null"'
home; ask --es do start >/dev/null; open_ $THREE
check "it is asked too during focus" 'until_ asked 8'; sleep 1; shot ask-focus
press "It is essential, never close it" 5
check "what is essential opens at once" 'in_app $THREE && state $THREE | grep -q open=essentials'
home; sleep 1; ask --es do stop >/dev/null
open_ $APP; sleep 4; press "Limits"; shot sort-limits; press "Sort your apps" 3; shot sort
names | cut -c1-600
check "Chrome was never sorted" 'state $WEB | grep -q asks=true'
press "Chrome"; press "Count"; shot sort-answered
check "an answer from the list counts" 'state $WEB | grep -q asks=false && ! state $WEB | grep -q left=null'
press "Undo"
check "and can be undone" 'state $WEB | grep -q asks=true'
press "Chrome"; press "Leave out"
check "also when it opens something" 'state $WEB | grep -q "closed=null left=null.*asks=false"'
press "Undo"
check "which closes it again" 'state $WEB | grep -q asks=true && ! state $WEB | grep -q closed=null'
home
fi

if part sites; then
echo "websites"
SITE=site:example.com
sh_ "echo 'chrome --disable-fre --no-default-browser-check --no-first-run --remote-allow-origins=*' > /data/local/tmp/chrome-command-line"
sh_ am set-debug-app --persistent $WEB >/dev/null
sh_ pm grant $WEB android.permission.POST_NOTIFICATIONS
site() { local n; n=$(state $SITE | grep -o "$SITE=[0-9]*" | cut -d= -f2); echo "${n:-0}"; }
go https://www.iana.org; sleep 15; home
APPS=$SITE fresh --ei visit 25 --ei away 60 --ei focus 20
go https://www.iana.org; sleep 8
check "other websites are not counted" '[ "$(site)" = 0 ]'
go https://example.com; until_ '[ "$(site)" -ge 3 ]' 20; shot site
check "a chosen website is counted" '[ "$(site)" -ge 3 ]'
sh_ input swipe 540 1700 540 700 200; sleep 1; BEFORE=$(site); sleep 4; shot site-scrolled
check "also with the address bar scrolled away" '[ "$(site)" -gt "$BEFORE" ]'
go https://www.iana.org; sleep 4; BEFORE=$(site); sleep 6
check "counting stops on another page ($BEFORE s)" '[ "$(site)" = "$BEFORE" ]'
go https://example.com
check "it closes when its time is up" 'until_ "said \"turn away $SITE\"" 40'
sleep 6; shot site-closed
check "and the browser stays open, on another page" 'in_app $WEB && ! state $SITE | grep -q "closed=null"'
COUNT=$(adb logcat -d -s Watch:I | grep -c "turn away"); sleep 8
check "the page is left alone after that" '[ "$(adb logcat -d -s Watch:I | grep -c "turn away")" = "$COUNT" ]'
go https://example.com; sleep 6; shot site-again
check "opening it again is turned away too" '[ "$(adb logcat -d -s Watch:I | grep -c "turn away")" -gt "$COUNT" ]'
sh_ input tap 910 1944; sleep 5; shot site-start
check "start on the page starts focus" 'state $SITE | grep -q closed=Focus && in_app $APP'
# From here on nobody touches the page.
go https://example.com; sleep 4
check "the page says that focus closes it" 'until_ "titled \"until you stop\"" 4'; shot site-focus
ask --es do stop >/dev/null
check "and hears that it stopped" 'until_ "! titled \"until you stop\"" 4 && titled "example.com is"'; sleep 1; shot site-stopped
go https://www.iana.org; sleep 4
sh_ input keycombination 113 48; sleep 5; shot new-tab
COUNT=$(adb logcat -d -s Watch:I | grep -c "turn away"); sleep 4
check "a new tab is fine" '[ "$(adb logcat -d -s Watch:I | grep -c "turn away")" = "$COUNT" ]'
adb logcat -d -s Watch:D | grep "bar " | uniq -f 7 | tail -25
home
fi

if part window; then
echo "beside another app"
fresh --ei visit 12 --ei away 60
open_ $TWO; sleep 1; home; sleep 1
sh_ am start --windowingMode 5 -n "$(sh_ cmd package resolve-activity --brief $ONE | tail -1)" >/dev/null; sleep 2; shot window
until_ '! sh_ dumpsys activity activities | grep -m1 ResumedActivity | grep -q $ONE' 25
check "an app in a window closes too" '! in_app $ONE'
fi

if part split; then
echo "split screen"
APPS=$ONE fresh --ei visit 15 --ei away 60
open_ $TWO; sleep 2; open_ $ONE; sleep 1
TASK=$(sh_ am stack list | grep "$ONE" | grep -oE 'taskId=[0-9]+' | head -1 | cut -d= -f2)
sh_ dumpsys activity service SystemUIService WMShell splitscreen moveToSideStage "$TASK" 1 >/dev/null
sleep 2; open_ $TWO; sleep 3; shot split
until_ 'said "block $ONE"' 25; sleep 7; shot split-closed
check "an app in split screen closes too" 'blocked || ! sh_ dumpsys window windows | grep -A30 "$ONE/" | grep -q "isOnScreen=true"'
fi

if part restart; then
echo "restart"
fresh --ei visit 5 --ei away 900
open_ $ONE; until_ blocked 20
UNTIL=$(state | grep -o 'until=[0-9]*')
sleep 2; adb reboot; adb wait-for-device; until_ '[ "$(sh_ getprop sys.boot_completed)" = 1 ]' 180; sleep 15
check "the service is back after a restart" 'until_ "state | grep -q on=true" 20'
check "the break is the same after a restart" '[ -n "$UNTIL" ] && [ "$(state | grep -o "until=[0-9]*")" = "$UNTIL" ]'
open_ $ONE
check "it still covers the app" 'until_ blocked 20'
home
fi

if part screens; then
echo "screens"
sleep 5; open_ $APP
check "the app opens" 'until_ "in_app $APP" 20'
sleep 5; check "and stays open" 'in_app $APP'; shot today
adb logcat -d -v time | grep -E "I/Watch|I/ActivityTaskManager.*START|has died|Killing|ANR in" | tail -45 | cut -c1-230
if sh_ pm list packages | grep -qx "package:$CODE"; then
  open_ $CODE; sleep 4; shot release-setup
  check "the release build opens on first run" 'in_app $CODE'
fi
fi

if part update && [ -f "${OLD:-}" ] && [ -f "${NEW:-}" ]; then
echo "updating"
DB=/data/data/$CODE/databases/focus.db
adb root >/dev/null; adb wait-for-device; sleep 3
adb uninstall $CODE >/dev/null; adb install "$OLD" >/dev/null
open_ $CODE; sleep 6; sh_ am force-stop $CODE
# Something to lose. Written as root, so give it back to the app.
sh_ "sqlite3 $DB \"INSERT INTO task VALUES ('kept', 'phone', 'Water the plants', '', 10, NULL, 1, NULL)\"; chown \$(stat -c %u:%g $DB) $DB*; restorecon -R /data/data/$CODE/databases"
sh_ settings put secure enabled_accessibility_services $CODE/$CODE.watch.WatchService
sh_ settings put secure accessibility_enabled 1
open_ $CODE; sleep 5
info() { sh_ dumpsys package $CODE | grep -m1 "$1" | xargs; }
WAS=$(info versionName) SINCE=$(info firstInstallTime)
check "the new version installs over the last release" 'adb install -r "$NEW" | grep -q Success'
open_ $CODE; sleep 5; shot updated
check "and opens ($WAS, now $(info versionName))" 'in_app $CODE'
check "it is an update and not a new app" '[ -n "$SINCE" ] && [ "$(info firstInstallTime)" = "$SINCE" ]'
check "what was there is still there" 'sh_ "sqlite3 $DB \"SELECT title FROM task\"" | grep -q "Water the plants"'
check "it is still allowed to watch" 'until_ "sh_ dumpsys accessibility | grep \"Bound services\" | grep -q Service" 20'
sh_ dumpsys accessibility | grep -E "(Bound|Enabled|Binding|Crashed) services" | cut -c1-160
if [ -f "${FORGED:-}" ]; then
  ANSWER=$(adb install -r -d "$FORGED" 2>&1)
  check "one signed with only the old key is refused" 'echo "$ANSWER" | grep -q INSTALL_FAILED_UPDATE_INCOMPATIBLE'
  echo "$ANSWER" | tail -1 | cut -c1-200
fi
adb unroot >/dev/null; adb wait-for-device; sleep 2
fi

if part share && [ -d server/node_modules ]; then
echo "sharing with a Mac"
SERVER=http://127.0.0.1:8787 KEY="a key that is only for tests, and long enough"
mac() { node scripts/mac.mjs "$@"; }
scripts/local.sh start
mac join $SERVER "$KEY"; mac apps
fresh --ei visit 40 --ei away 30 --ei day 3000
open_ $TWO; sleep 6; home; sleep 1
ask --es do join --es server $SERVER --es key "'$KEY'" >/dev/null
check "the phone joins" 'until_ "state | grep -q link=Live" 20'
check "the Mac hears what was used before that" 'until_ "[ \$(mac saw $TWO) -ge 4 ]" 5'
open_ $ONE; sleep 4
check "an app is open" 'in_app $ONE'
mac use $TWO 45
check "time on the Mac closes it on the phone" 'until_ blocked 6'; shot share-closed
home; until_ 'state | grep -q closed=null' 45
open_ $ONE; sleep 3
mac focus start
check "focus on the Mac closes it here" 'until_ "state | grep -q closed=Focus" 5 && until_ "! in_app $ONE" 5'; sleep 2; bright; shot share-focus
mac focus stop
check "and stops here too" 'until_ "state | grep -q focus=null" 5'
mac rest start 40
check "a break on the Mac is one here" 'until_ "state | grep -q rest=[1-9]" 5'; open_ $APP; sleep 2; bright; shot share-break
press "Stop"
check "and it is ended there from here" 'until_ "[ \"\$(mac rested)\" = \"40 ended\" ]" 5'
open_ $ONE; sleep 3; mac shut social 12
check "closing a group on the Mac closes it here" 'until_ "state | grep -q closed=Shut" 5 && until_ blocked 5'
until_ 'state | grep -q closed=null' 20; ask --es do shut --ei seconds 5 >/dev/null
check "and the Mac hears of one that was closed here" 'until_ "[ \$(mac closes social) = 5 ]" 5'; sleep 5
home; mac pick social com.google.android.deskclock.not
check "an app picked on the Mac is in the group here" 'until_ "state com.google.android.deskclock.not | grep -q left=[0-9]" 5'
WAS=$(mac saw $TWO); scripts/local.sh stop; sleep 1
until_ 'state $TWO | grep -q closed=null' 45; open_ $TWO; sleep 8; home
check "it says that it is offline" 'until_ "state | grep -q link=Offline" 40'
scripts/local.sh again
check "what was used without a connection arrives later" 'until_ "[ \$(mac saw $TWO) -ge $((WAS + 6)) ]" 20'
open_ $APP; sleep 4; shot share-today
adb logcat -d -s Link:V | tail -12 | cut -c1-200
scripts/local.sh stop
fi

reel ""
if [ -n "${STEPS:-}" ]; then
echo "steps"
eval "$STEPS"
fi

home
echo; adb logcat -d -s Watch:I | tail -40; adb logcat -d -s AndroidRuntime:E | grep -A12 "$APP" | head -40
if [ $FAILED = 0 ]; then echo "all good"; else echo "$FAILED failed"; exit 1; fi
