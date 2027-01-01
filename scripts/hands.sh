# scripts/hands.sh: what phone.sh and demo.sh do things with on the emulator. The steps of phone.sh can use all of it.
#   open_ <package>       opens an app             home       goes to the home screen       go https://...   opens a website in Chrome
#   titled "until you"    whether that is in the title of the page in front in Chrome. Unlike names, asking does not stop anything
#   press "Pick apps"     taps what is called that, or the text box for @. Shows what there is when it finds nothing
#   names                 what is on the screen
#   type_ "two words"     types into the text box. Names of keys go to key: key KEYCODE_BACK
#   ask --es do start     tells the debug app something, and says where it stands. The words are in Remote.kt
#   low                   whether Goose dimmed the screen, because nobody touched it        bright    touches it when it did, which presses nothing
#   shot <name>           record <name> <seconds>; ...; save <name>
CODE=dev.kwabena.focus
APP=$CODE.debug
WEB=com.android.chrome
OUT=${OUT:-build/phone}
mkdir -p "$OUT"

sh_() { adb shell "$@" 2>/dev/null | tr -d '\r'; }
home() { sh_ input keyevent KEYCODE_HOME; }
key() { sh_ input keyevent "$1"; sleep "${2:-1}"; }
type_() { sh_ input text "$(printf %s "$1" | sed 's/\\\{0,1\} /\\ /g')"; sleep 1.5; }
open_() { sh_ monkey -p "$1" -c android.intent.category.LAUNCHER 1 >/dev/null; }
go() { sh_ am start -a android.intent.action.VIEW -d "$1" -p $WEB >/dev/null; }
titled() {
  adb forward tcp:9222 localabstract:chrome_devtools_remote >/dev/null
  timeout 10 node -e '
    const ask = tab => new Promise(done => {
      const line = new WebSocket(tab.webSocketDebuggerUrl)
      line.onopen = () => line.send(JSON.stringify({ id: 1, method: "Runtime.evaluate", params: { expression: "document.hidden ? \"\" : document.title" } }))
      line.onmessage = said => done(JSON.parse(said.data).result?.result?.value)
      line.onerror = () => done()
      setTimeout(done, 2000)
    })
    fetch("http://127.0.0.1:9222/json").then(list => list.json()).then(tabs => Promise.all(tabs.filter(tab => tab.type === "page" && tab.webSocketDebuggerUrl).map(ask)))
      .then(titles => { const title = titles.filter(Boolean).join(", "); console.error("title:", title); process.exit(title.includes(process.argv[1]) ? 0 : 1) }, () => process.exit(1))
  ' "$1"
}
# Whether the window in front asks for less light.
low() { sh_ dumpsys power | grep "mScreenBrightnessOverrideFromWindowManager" | grep -q "=0.0"; }
bright() { ! low || { sh_ input tap 540 900; sleep 0.7; }; }
record() { adb shell screenrecord --bit-rate 6000000 --time-limit "$2" "/sdcard/$1.mp4" & RECORDING=$!; sleep 1.5; }
save() { sh_ pkill -INT screenrecord; wait "$RECORDING"; sleep 1; adb pull -q "/sdcard/$1.mp4" "$OUT/$1.mp4" >/dev/null; }

# place [name]: where the middle of it is, or what there is. Looking pauses the accessibility service for a moment.
place() {
  sh_ uiautomator dump /sdcard/view.xml >/dev/null
  adb exec-out cat /sdcard/view.xml | python3 -c '
import re, sys, xml.etree.ElementTree as tree
want = sys.argv[1]
nodes = list(tree.fromstring(sys.stdin.read()).iter("node"))
found = [n for n in nodes if want == "@" and "EditText" in n.get("class")] + [n for n in nodes if n.get("content-desc") == want] + [n for n in nodes if n.get("text") == want and "EditText" not in n.get("class")]
if want and found:
    a, b, c, d = map(int, re.findall(r"\d+", found[0].get("bounds")))
    print((a + c) // 2, (b + d) // 2)
else:
    print("on screen:", [n.get("content-desc") or n.get("text") for n in nodes if n.get("content-desc") or n.get("text")], file=sys.stderr)
' "${1:-}"
}
names() { place 2>&1; }
