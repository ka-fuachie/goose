#!/bin/bash
# mac/check.sh [parts]: runs the app that mac/build.sh made and sees whether it closes what it should. Only for a Mac on GitHub: it
# gives Goose permissions behind the back of macOS, which a normal Mac does not allow. Pictures and films are in mac/build/check.
# Name parts to run only those: limits sites slow picker share idle clock sort night close break update. "none" runs only the steps in $STEPS, which are written
# with what is in mac/hands.sh and run at the end, with Goose open, eight seconds of use allowed and ten seconds closed.
cd "$(dirname "$0")/.."
[ -n "${CI:-}" ] || { echo "Only for GitHub"; exit 1; }
. mac/hands.sh
ONLY=" $* "
part() { { [ "$ONLY" = "  " ] || [[ "$ONLY" == *" $1 "* ]]; } && { allow_ >/dev/null; true; }; }
mkdir -p "$OUT"; rm -rf "$DATA" "$LOG"; mkdir -p "$DATA"; touch "$LOG"
PS4='+ $SECONDS '; set -x
allow mine kTCCServiceAppleEvents $ID 0 $EDGE
for who in /bin/bash /usr/bin/osascript; do allow mine kTCCServiceAppleEvents $who 1 $EDGE; allow mine kTCCServiceAppleEvents $who 1 com.apple.systemevents; allow all kTCCServiceAccessibility $who 1; allow all kTCCServiceScreenCapture $who 1; done
hands; allow all kTCCServiceAccessibility "$PRESS" 1
sudo killall tccd 2>/dev/null; killall tccd 2>/dev/null

if part picker; then
"$APP/Contents/MacOS/Goose" --scroll "$OUT" && ok "the app picker can be scrolled to its end" || no "the app picker can be scrolled to its end"
"$APP/Contents/MacOS/Goose" --titles "$OUT" && ok "the title of a group is never cut off" || no "the title of a group is never cut off"
fi

# Eight seconds of use, ten seconds closed.
settings() { cat <<J
{"list":[{"from":0,"config":{"groups":[{"id":"social","name":"Social","apps":["mac:$EDIT","site:example.com"]}],
"limits":[{"id":"social-visit","counts":"social","closes":"social","allow":8000,"away":10000},{"id":"social-day","counts":"social","closes":"social","allow":2700000}],
"gate":{"on":false,"closes":[],"focus":600000,"early":7200000},"passes":{"perWeek":2,"length":8000},"focusCloses":["social"],"focusLength":60000,"dayStartHour":4}}]}
J
}
sqlite3 "$DATA/goose.db" "CREATE TABLE kept (name TEXT PRIMARY KEY, at INTEGER NOT NULL, value TEXT NOT NULL) WITHOUT ROWID; INSERT INTO kept VALUES ('note settings', 0, '$(settings | tr -d '\n')'); INSERT INTO kept VALUES ('task t1', 0, '{\"at\":1,\"body\":{\"title\":\"LeetCode, one easy problem\",\"next\":\"Try problem 167 without hints\",\"minutes\":10,\"goal\":null,\"place\":1,\"done\":null}}')"
defaults write dev.kwabena.goose.test met -bool true
goose() { open -n --env GOOSE_DATA="$DATA" --env GOOSE_LOG=1 --stderr "$LOG" "$APP" "$@"; }

echo "hello" > /tmp/note.txt
open -g -b $EDIT /tmp/note.txt; sleep 3
osascript -e "tell application \"System Events\" to set visible of (first process whose bundle identifier is \"$EDIT\") to false"
# The first start of Edge can keep "open" waiting.
xattr -dr com.apple.quarantine "/Applications/Microsoft Edge.app" 2>/dev/null || sudo xattr -dr com.apple.quarantine "/Applications/Microsoft Edge.app"
open -g -b $EDGE --args --no-first-run --no-default-browser-check --disable-features=Translate about:blank & sleep 9
goose; until_ 15 said "pages ready" && ok "starts and serves its page" || no "starts"
# From macOS 27 on it asks all the same.
[ "$(sw_vers -productVersion | cut -d. -f1)" -lt 27 ] || { sleep 3; allow_; sleep 1; picture asked; }
sleep 1; mark

if part limits; then
film limits 28
open -b $EDIT; until_ 5 said "seen.*$EDIT" && ok "sees an app" || no "sees an app"
until_ 6 said "warn mac:$EDIT" && ok "says it closes soon" || no "says it closes soon"; picture warning
until_ 14 said "block mac:$EDIT" && ok "closes an app" || no "closes an app"
sleep 1.5; hidden $EDIT && ok "the app is out of sight" || no "the app is out of sight"; picture wall
mark; open -b $EDIT; until_ 5 said "block mac:$EDIT" && ok "closes it again" || no "closes it again"
sleep 13; picture wall-open
grep "mac:$EDIT" "$DATA/closed.txt" | head -1 | grep -q "[78] s after the notice" && ok "writes down when the notice came" || no "writes down when the notice came"
keep
fi

if part sites; then
film sites 22; mark
go https://example.com/
until_ 8 said "seen.*site:example.com" && ok "sees a website" || no "sees a website"
until_ 16 said "turn away site:example.com" && ok "closes a website" || no "closes a website"
until_ 6 said "at http://127.0.0.1:46673" && ok "the browser shows the page" || no "the browser shows the page"; sleep 2; picture page
mark; go https://example.com/again
until_ 6 said "turn away" && ok "closes it again" || no "closes it again"
mark; go https://example.org/; until_ 5 said "at https://example.org"; sleep 3; ! said "turn away" && ok "other sites stay open" || no "other sites stay open"; picture other
keep
# From here on nobody touches the page. Focus is paused and stopped in the menu bar, and the page has to follow.
film sites-follow 36; sleep 8
press "Goose"; press "Start"; go https://example.com/focus
until_ 8 titled "until you stop" && ok "the page says that focus closes it" || no "the page says that focus closes it"; sleep 2; picture page-focus
press "Pause"; until_ 4 titled "is open" && ok "the page hears that focus is paused" || no "the page hears that focus is paused"; sleep 2; picture page-paused
press "Go on"; until_ 4 titled "until you stop" && ok "and that it goes on" || no "and that it goes on"; sleep 2
mark; press "Stop"; until_ 4 titled "is open" && ok "and that it stopped" || no "and that it stopped"; sleep 1; picture page-stopped
sleep 3; ! said "at https://example.com" && ok "and it stays where it is" || no "and it stays where it is"
press "Goose"
keep
fi

if part slow; then
# A browser that is on the screen and does not answer, because it was stopped. Apps close in time all the same.
film slow 18
answers() { pkill "-$1" -x "Microsoft Edge"; }
go https://example.org/slow; until_ 10 said "at https://example.org/slow" && ok "knows the page of a browser" || no "knows the page of a browser"
answers STOP; sleep 3; mark; open -b $EDIT
until_ 5 said "seen.*$EDIT" && ok "sees an app beside a browser that does not answer" || no "sees an app beside a browser that does not answer"; picture slow
until_ 14 said "block mac:$EDIT" && ok "and closes it in time" || no "and closes it in time"
sleep 1.5; hidden $EDIT && ok "and it is out of sight" || no "and it is out of sight"; picture slow-wall
answers CONT
keep
# One that answers, but takes more than a second for it nearly every time.
film slow-site 18
{ while sleep 0.3; do answers STOP; sleep 1.5; answers CONT; done; } 2>/dev/null & SLOW=$!
mark; go https://example.com/slow
until_ 30 said "turn away site:example.com" && ok "closes a website in a slow browser" || no "closes a website in a slow browser"
kill $SLOW; sleep 2; answers CONT
until_ 6 said "at http://127.0.0.1:46673" && ok "and it shows the page" || no "and it shows the page"; picture slow-page
mark; go https://example.org/; until_ 5 said "at https://example.org" && ok "and is heard again" || no "and is heard again"
keep
fi

KEY="a key that is only for tests, and long enough"
phone() { KIND=phone node scripts/mac.mjs "$@"; }
# A server with a phone in it.
INSTALLED=
server() { { [ -n "$INSTALLED" ] || (cd server && npm ci --silent >/dev/null 2>&1); } && INSTALLED=1 && scripts/local.sh start && phone join http://127.0.0.1:8787 "$KEY"; }

if part share; then
# Together with a phone, through the server. First something to tell it about.
open -b $EDIT; sleep 6
film share 88
if server; then
  open -a "$APP" "goose://join?server=http%3A%2F%2F127.0.0.1%3A8787&code=$(phone code)"; sleep 3; picture join
  press Share
  until_ 15 said "joined" && ok "joins" || no "joins"; sleep 3; picture devices
  press "Add a device"; sleep 3; picture devices-add; press Close
  sleep 8; mark; phone use "mac:$EDIT" 8
  open -b $EDIT; until_ 8 said "block mac:$EDIT" && ok "time on the phone closes it here" || no "time on the phone closes it here"; picture wall-phone
  sleep 12; open -b $EDIT; sleep 3; mark; phone focus start
  until_ 6 said "block mac:$EDIT" && ok "focus on the phone closes it here" || no "focus on the phone closes it here"; sleep 1; picture wall-focus
  phone focus stop
  seconds=$(phone saw "mac:$EDIT"); [ "${seconds:-0}" -ge 8 ] && ok "the phone hears what was used here ($seconds s)" || no "the phone hears what was used here"
  # A server that only talks to newer ones
  mark; OLDEST=2 scripts/local.sh again; until_ 40 said "wire: old" && ok "hears that it is too old" || no "hears that it is too old"; sleep 1; picture old
  sleep 12; mark; open -b $EDIT; until_ 14 said "block mac:$EDIT" && ok "its limits go on" || no "its limits go on"
  cp /tmp/goose-server.log "$OUT/server.log" 2>/dev/null; scripts/local.sh stop
else no "the server starts"; fi
keep
fi

PID=$(pgrep -f "$APP/Contents/MacOS/Goose")
if part idle; then
# What it takes while nothing happens, with a browser in front
go https://example.org/quiet; sleep 6
busy() { ps -o time= -p "$PID" | awk -F: '{print $1 * 60 + $2}'; }
was=$(busy); sleep 30; echo "uses $(echo "($(busy) - $was) / 30 * 100" | bc -l | cut -c1-5)% of a processor at rest"
ps -o rss=,time=,%cpu= -p "$PID" | awk '{print "uses " $1/1024 " MB, " $2 " of processor time"}'; footprint "$PID" 2>/dev/null | grep -i "footprint" | head -2
fi

if part picker; then
film picker 24
window; press "Limits"; press "New group"; press "Name it"; type_ "News"; press "Pick apps" 2
type_ "example.net"; press "example.net" 2; picture picker-typed
press "Done"; picture picker-group; press "Save" 2; picture picker-saved
kept() { sqlite3 "$DATA/goose.db" "SELECT value FROM kept WHERE name = 'note settings'"; }
kept | grep -q '"News"' && kept | grep -q "site:example.net" && ok "a group that is made is kept" || no "a group that is made is kept"
mark; go https://example.net/; until_ 8 said "seen.*site:example.net" && ok "and its site counts" || no "and its site counts"
keep
fi

if part clock; then
# Typing draws the page of a group again and again. Running a command in the middle of that has macOS draw again inside of it, and
# then Goose can quit. In these 36 seconds it has to hear that the network does not set the clock any more.
anchor() { defaults read dev.kwabena.goose.test clock.offset; }
later() { sudo date "$(date "-v$1" +%m%d%H%M%Y.%S)"; }
film clock 60
sudo systemsetup -setusingnetworktime off
window; press "Limits"; press "New group"; press "Name it"
sudo sample "$PID" 36 1 -file "$OUT/clock-sample.txt" >/dev/null & LOOKS=$!
for _ in $(seq 100); do kill -0 $LOOKS 2>/dev/null || break; type_ "drawn again and again "; done; wait $LOOKS; picture clock
sudo chown "$USER" "$OUT/clock-sample.txt"
drawing() { awk '/^ +[0-9]+ Thread_/ { on = /main-thread|Main Thread/ } on' "$OUT/clock-sample.txt"; }
drawing | grep -q "NSApplication run" && ! drawing | grep -q "waitUntilExit" && ok "runs no command while it draws" || no "runs no command while it draws"
kill -0 "$PID" && ok "and goes on" || no "and goes on"
# Set by hand, five minutes on, which would be the end of a break of ten seconds.
WAS=$(anchor); mark; open -b $EDIT; until_ 14 said "block mac:$EDIT" || no "closes an app before the clock is changed"
later +5M; mark; open -b $EDIT; until_ 5 said "block mac:$EDIT" && ok "a clock that is changed by hand opens nothing" || no "a clock that is changed by hand opens nothing"; picture clock-changed
# After the part about sharing there are things here that no server has heard of, which it has to start with too.
kill "$PID"; sleep 1; mark; goose; until_ 15 said "pages ready" && sleep 1 && pgrep -qf "$APP/Contents/MacOS/Goose" && ok "starts again with what it knows" || no "starts again with what it knows"
[ -n "$WAS" ] && [ "$(anchor)" = "$WAS" ] && ok "also not right after Goose starts" || no "also not right after Goose starts"
PID=$(pgrep -f "$APP/Contents/MacOS/Goose")
later -5M; sudo systemsetup -setusingnetworktime on
keep
fi

if part sort; then
# Apps nobody ever said anything about, in a group with everything but Edge in it that opens for eight seconds in ten minutes.
ONE=com.apple.calculator TWO=com.apple.Dictionary THREE=com.apple.Chess
now() { sqlite3 "$DATA/goose.db" "SELECT value FROM kept WHERE name = 'note settings'"; }
kill "$PID"; sleep 1; mark
sqlite3 "$DATA/goose.db" "UPDATE kept SET value = '{\"list\":[{\"from\":0,\"config\":{\"groups\":[{\"id\":\"social\",\"name\":\"Social\",\"apps\":[\"mac:$EDIT\"]},{\"id\":\"all\",\"name\":\"Counting\",\"kind\":\"Everything\",\"apps\":[\"mac:$EDGE\"]}],\"limits\":[{\"id\":\"all-window\",\"counts\":\"all\",\"closes\":\"all\",\"allow\":8000,\"window\":600000}],\"gate\":{\"on\":false,\"closes\":[],\"focus\":600000,\"early\":7200000},\"passes\":{\"perWeek\":2,\"length\":8000},\"focusCloses\":[\"all\"],\"focusLength\":60000,\"dayStartHour\":4}}]}' WHERE name = 'note settings'"
# What the parts before this one used counts in this group too, and it would be closed from the start.
sqlite3 "$DATA/goose.db" "DELETE FROM kept WHERE name LIKE 'used %' OR name LIKE 'unsent used %'"
# The server of the part about sharing is gone.
sqlite3 "$DATA/goose.db" "DELETE FROM kept WHERE name IN ('note home', 'note since', 'note agreed', 'note arrived')"
goose; until_ 15 said "pages ready" || no "starts with an app to ask about"; PID=$(pgrep -f "$APP/Contents/MacOS/Goose")
film sort 39
open -b $ONE; until_ 6 said "ask mac:$ONE" && ! said "block mac:$ONE" && ok "asks about an app nobody sorted" || no "asks about an app nobody sorted"; sleep 1; picture ask
press "Leave it out" || no "the question can be answered"
now | grep -q "\"apps\":\[\"mac:$ONE\",\"mac:$EDGE\"\]" && ok "leaving it out is kept" || no "leaving it out is kept"
# Longer than the eight seconds it may be open.
mark; open -b $TWO; until_ 6 said "ask mac:$TWO"; sleep 10; picture ask-waiting
! said "block mac:$TWO" && ! said "warn mac:$TWO" && ok "time stands still during the question" || no "time stands still during the question"
press "Let it count"
until_ 14 said "block mac:$TWO" && ok "what counts closes" || no "what counts closes"; sleep 1.5; picture ask-counted
said "ask mac:$TWO.*" && [ "$(tail -n +"$FROM" "$LOG" | grep -c "ask mac:$TWO")" = 1 ] && ok "and is not asked about again" || no "and is not asked about again"
mark; open -b $THREE; until_ 6 said "ask mac:$THREE" && ok "asks in place of the closed screen" || no "asks in place of the closed screen"; sleep 1.5; picture ask-closed
# macOS does not hide an app that is still starting, and Chess takes a few seconds for that.
until_ 8 hidden $THREE && ok "with the app out of sight" || no "with the app out of sight"; sleep 1
mark; press "It is essential, never close it" 3
! hidden $THREE && ! said "block" && ok "what is essential opens at once" || no "what is essential opens at once"; picture ask-essential
killall Calculator Dictionary Chess
keep
# The same for many at once, in the list, with a phone that hears of it. The group is closed by now.
FOUR=mac:com.apple.Automator FIVE=mac:com.apple.Console SIX=mac:com.apple.ActivityMonitor
heard() { [ "$(phone sorted "$1")" = "$2" ]; }
server && phone apps || no "the server starts"
film sort-list 32
open -a "$APP" "goose://join?server=http%3A%2F%2F127.0.0.1%3A8787&code=$(phone code)"; sleep 2; press Share; until_ 15 said "joined"; sleep 2
press "Limits"; picture sort-row; press "Sort your apps" 2; picture sort-list
press "Automator"; press "Console"; picture sort-chosen; press "Leave out"
until_ 10 heard $FOUR out && heard $FIVE out && ok "apps are left out in the list, and the phone hears of it" || no "apps are left out in the list, and the phone hears of it"; picture sort-left-out
mark; open -b com.apple.Console; until_ 8 said "seen.*com.apple.Console"; sleep 2; said "seen.*com.apple.Console" && ! said "block" && ! said "ask" && ok "and open at once" || no "and open at once"; killall Console; window
press "Undo"; until_ 10 heard $FOUR nothing && heard $FIVE nothing && ok "that can be undone" || no "that can be undone"
press "Automator"; press "Bank"; press "Count"; until_ 10 heard $FOUR counts && heard com.example.bank counts && ok "apps count, also one that is only on the phone" || no "apps count, also one that is only on the phone"; picture sort-counted
press "Activity Monitor"; press "Essential"; until_ 10 heard $SIX essential && ok "and one is essential" || no "and one is essential"; picture sort-essential
scripts/local.sh stop
keep
fi

if part night; then
# The evening starts 20 seconds from now, whatever the time is, so the notice comes at once. Before four it belongs to the day before.
SINCE=$(($(date +%s) + $(date +%z | sed -E 's/(.)(..)(..)/\1(10#\2*3600+10#\3*60)/')))
FALLS=$((SINCE % 86400 + 20)); [ $((SINCE % 86400)) -ge 14400 ] || FALLS=$((FALLS + 86400))
kill "$PID"; sleep 1; mark
sqlite3 "$DATA/goose.db" "DELETE FROM kept WHERE name LIKE 'used %' OR name LIKE 'unsent used %' OR name LIKE 'pass %' OR name IN ('note home', 'note since', 'note agreed', 'note arrived')"
sqlite3 "$DATA/goose.db" "UPDATE kept SET value = '{\"list\":[{\"from\":0,\"config\":{\"groups\":[{\"id\":\"social\",\"name\":\"Social\",\"apps\":[\"mac:$EDIT\"]}],\"limits\":[],\"gate\":{\"on\":false,\"closes\":[],\"focus\":600000,\"early\":7200000},\"passes\":{\"perWeek\":2,\"length\":8000},\"focusCloses\":[],\"focusLength\":60000,\"dayStartHour\":4,\"night\":{\"on\":true,\"closes\":[\"social\"],\"from\":$((FALLS * 1000))}}}]}' WHERE name = 'note settings'"
goose; until_ 15 said "pages ready" || no "starts with an evening"; PID=$(pgrep -f "$APP/Contents/MacOS/Goose")
film night 28
mark; open -b $EDIT; until_ 10 said "warn mac:$EDIT" && ok "a notice comes before the evening" || no "a notice comes before the evening"; picture night-warning
until_ 25 said "block mac:$EDIT" && ok "it closes by itself at that time" || no "it closes by itself at that time"; sleep 1.5; picture night
window; press "Limits"; press "Mornings"; picture night-set; press "Wind-down"; picture night-off; press "Save"
mark; open -b $EDIT; until_ 5 said "block mac:$EDIT" && ok "turning it off changes nothing before the morning" || no "turning it off changes nothing before the morning"
keep
fi

if part close; then
# A group that nothing else ever closes, with a phone that hears of it.
kill "$PID"; sleep 1; mark
sqlite3 "$DATA/goose.db" "DELETE FROM kept WHERE name LIKE 'used %' OR name LIKE 'unsent %' OR name LIKE 'pass %' OR name LIKE 'edit %' OR name IN ('note home', 'note since', 'note agreed', 'note arrived')"
sqlite3 "$DATA/goose.db" "UPDATE kept SET value = '{\"list\":[{\"from\":0,\"config\":{\"groups\":[{\"id\":\"social\",\"name\":\"Social\",\"apps\":[\"mac:$EDIT\"]}],\"limits\":[],\"gate\":{\"on\":false,\"closes\":[],\"focus\":600000,\"early\":7200000},\"passes\":{\"perWeek\":2,\"length\":8000},\"focusCloses\":[],\"focusLength\":60000,\"dayStartHour\":4}}]}' WHERE name = 'note settings'"
server || no "the server starts"
goose; until_ 15 said "pages ready" || no "starts with a group to close"; PID=$(pgrep -f "$APP/Contents/MacOS/Goose")
film close 42
open -a "$APP" "goose://join?server=http%3A%2F%2F127.0.0.1%3A8787&code=$(phone code)"; sleep 2; press Share; until_ 15 said "joined"
open -b $EDIT; until_ 5 said "seen.*$EDIT"; sleep 1; mark; phone shut social 10
until_ 6 said "block mac:$EDIT" && ok "closing a group on the phone closes its app here at once" || no "closing a group on the phone closes its app here at once"; sleep 1; picture close-phone
sleep 10; mark; open -b $EDIT; until_ 5 said "seen.*$EDIT"; sleep 1.5; ! said "block" && ok "and it opens by itself" || no "and it opens by itself"
window; press "Limits"; press "Close now"; picture close-now; press "Close Social for 30 min"; picture close-limits
until_ 5 eval '[ "$(phone closes social)" = 1800 ]' && ok "the phone hears that it was closed here" || no "the phone hears that it was closed here"
# It was in the settings from the start, so deleting it waits until the morning as well.
press "Social"; press "Delete this group"
mark; open -b $EDIT; until_ 5 said "block mac:$EDIT" && ok "it is closed, and deleting its group does not open it" || no "it is closed, and deleting its group does not open it"; sleep 1.5; picture close-wall
mark; press "Use a pass, 2 left"; until_ 5 said "seen.*$EDIT"; ! hidden $EDIT && ! said "block" && ok "a pass opens it" || no "a pass opens it"
until_ 14 said "block mac:$EDIT" && ok "and it closes again after that" || no "and it closes again after that"
scripts/local.sh stop
keep
fi

if part break; then
# Focus closes the app, and a break of 14 seconds opens it. A phone hears of it, and starts one too.
kill "$PID"; sleep 1; mark
sqlite3 "$DATA/goose.db" "DELETE FROM kept WHERE name LIKE 'used %' OR name LIKE 'unsent %' OR name LIKE 'pass %' OR name LIKE 'edit %' OR name LIKE 'shut %' OR name LIKE 'session %' OR name LIKE 'run %' OR name IN ('note home', 'note since', 'note agreed', 'note arrived')"
sqlite3 "$DATA/goose.db" "UPDATE kept SET value = '{\"list\":[{\"from\":0,\"config\":{\"groups\":[{\"id\":\"social\",\"name\":\"Social\",\"apps\":[\"mac:$EDIT\"]}],\"limits\":[],\"gate\":{\"on\":false,\"closes\":[],\"focus\":600000,\"early\":7200000},\"passes\":{\"perWeek\":2,\"length\":8000},\"focusCloses\":[\"social\"],\"focusLength\":60000,\"dayStartHour\":4,\"rest\":14000}}]}' WHERE name = 'note settings'"
server || no "the server starts"
goose; until_ 15 said "pages ready" || no "starts with a break to take"; PID=$(pgrep -f "$APP/Contents/MacOS/Goose")
film break 44
open -a "$APP" "goose://join?server=http%3A%2F%2F127.0.0.1%3A8787&code=$(phone code)"; sleep 2; press Share; until_ 15 said "joined"; sleep 1
press "Goose"; press "Start"; mark; open -b $EDIT; until_ 5 said "block mac:$EDIT" && ok "focus closes an app" || no "focus closes an app"
mark; press "Take a break"; picture break-panel; press "Goose"; open -b $EDIT; until_ 5 said "seen.*$EDIT"; sleep 1.5
! said "block" && ! hidden $EDIT && ok "it can be opened during a break" || no "it can be opened during a break"
[ "$(phone rested)" = 14 ] && ok "the phone hears of the break" || no "the phone hears of the break"
until_ 16 said "ring: Break is over, on the phone" && ok "the break is over by itself" || no "the break is over by itself"; sleep 1; picture break-over
sleep 2; ! said "block" && ok "and nothing closes before focus starts" || no "and nothing closes before focus starts"
press "Goose"; press "Start focus"; until_ 5 said "block mac:$EDIT" && ok "the next focus closes it again" || no "the next focus closes it again"; sleep 1; picture break-wall
press "Goose"; window; press "Today"; press "Stop"; phone rest start 40
until_ 6 eval 'names | grep -q "\"Start focus\""' && ok "a break on the phone is one here" || no "a break on the phone is one here"; sleep 1; picture break-window
press "Stop"; until_ 6 eval '[ "$(phone rested)" = "40 ended" ]' && ok "and can be ended here" || no "and can be ended here"
sleep 1; picture break-stopped
scripts/local.sh stop
keep
fi

if [ -n "${STEPS:-}" ]; then
echo "steps"; mark
eval "$STEPS"
fi

kill "$PID"
cat "$LOG" > "$OUT/log.txt"; cp "$DATA/closed.txt" "$OUT/" 2>/dev/null

if part update; then
# Installed, it stays
AGENT=~/Library/LaunchAgents/$ID.plist
(cd mac/build/newer && exec python3 -m http.server 8788 --bind 127.0.0.1) >"$OUT/news.log" 2>&1 & NEWS=$!
until_ 20 curl -sf http://127.0.0.1:8788/goose.json || no "there is something to update to"
defaults write $ID "news place" http://127.0.0.1:8788
ditto "$APP" /Applications/Goose.app; open /Applications/Goose.app; sleep 6
one() { [ "$(pgrep -f /Applications/Goose.app/Contents/MacOS/Goose | wc -l)" -eq 1 ]; }
one && launchctl print "gui/$(id -u)/$ID" | grep -q "state = running" && ok "macOS keeps it running" || no "macOS keeps it running"; picture first-run
version() { defaults read /Applications/Goose.app/Contents/Info CFBundleShortVersionString; }
WAS=$(pgrep -f /Applications/Goose.app/Contents/MacOS/Goose); updated() { [ "$(version)" = 0.4.9 ] && one && [ "$(pgrep -f /Applications/Goose.app/Contents/MacOS/Goose)" != "$WAS" ]; }
press Update; sleep 1; picture update-getting
until_ 40 updated && ok "updates itself" || no "updates itself"; sleep 5; picture updated
codesign --verify --strict -R="$(codesign -d -r- "$APP" 2>/dev/null | sed 's/^.*=> //')" /Applications/Goose.app && ok "and is signed the same" || no "and is signed the same"
pkill -9 -f /Applications/Goose.app/Contents/MacOS/Goose; sleep 1; until_ 20 one && ok "comes back after it was stopped" || no "comes back after it was stopped"
launchctl bootout "gui/$(id -u)/$ID"; sleep 1; one && no "can be taken away" || ok "can be taken away"; rm -rf "$AGENT" /Applications/Goose.app; kill $NEWS
fi
smaller
[ $failed = 0 ] || mac/crash.sh
exit $((failed > 0))
