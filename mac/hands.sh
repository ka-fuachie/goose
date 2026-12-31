# mac/hands.sh: what mac/check.sh does things with: open, press and type, look, and write down what it saw. Its steps can use all of it.
#   press "Pick apps"     presses a button by its name. A row is called after all that is in it, and any of that will do.
#                         "Social#2" is the second one, "Goose" the icon in the menu bar. Shows what there is when it finds none
#   names                 what can be pressed now
#   type_ "text"          types into what was pressed last
#   window                opens Goose's own window
#   go https://...        opens a website in Edge
#   titled "until you"    whether that is in the title of the page in front there
#   mark; until_ 8 said "block mac:"    waits until Goose's log says that, from the mark on
#   allow_                answers what macOS asks, when it does. "film" does that first, because the Macs at GitHub ask things of their own
#   ok "..." / no "..."   it does, or it does not. "no" takes a picture and makes the check fail
#   picture <name>        film <name> <seconds>; ...; keep
OUT=$PWD/mac/build/check DATA=/tmp/goose-check LOG=/tmp/goose-check.log APP=$PWD/mac/build/Goose.app ID=dev.kwabena.goose
EDGE=com.microsoft.edgemac EDIT=com.apple.TextEdit PRESS=/tmp/goose-press
failed=0
ok() { echo "ok   $1"; }
no() { echo "FAIL $1"; failed=$((failed + 1)); picture "fail-$failed-${1// /-}"; tail -5 "$LOG"; }
picture() { screencapture -x "$OUT/$1.png"; }
film() { allow_ | grep -v "^windows"; screencapture -x -v -V "$2" "$OUT/$1.mov" & FILM=$! FILMED=$1; sleep 1; }
# Recording can take half a minute to begin, and then the film ends that much later. What is checked does not wait for that.
keep() { until_ 10 eval '! kill -0 "$FILM"' || kill -INT "$FILM"; wait "$FILM"; }
# Makes the films smaller, at the end and three at a time, because that takes a few seconds for each.
smaller() { ls "$OUT"/*.mov 2>/dev/null | sed 's/\.mov$//' | xargs -P 3 -I {} sh -c 'avconvert -s "{}.mov" -o "{}.mp4" -p Preset1920x1080 >/dev/null 2>&1 && rm "{}.mov"'; }
# until_ <seconds> <command...>
until_() { { set +x; } 2>/dev/null; local n=$(($1 * 5)); shift; for _ in $(seq $n); do "$@" >/dev/null 2>&1 && { set -x; return 0; }; sleep 0.2; done; set -x; return 1; }
said() { tail -n +"${FROM:-1}" "$LOG" | grep -q "$1"; }
mark() { FROM=$(($(wc -l < "$LOG") + 1)); }
# Without waiting for ever when macOS asks whether it may.
osascript() { perl -e 'alarm 8; exec @ARGV' /usr/bin/osascript "$@"; }
hidden() { [ "$(osascript -e "tell application \"System Events\" to get visible of (first process whose bundle identifier is \"$1\")")" = false ]; }
window() { open -a "$APP"; sleep "${1:-2}"; }
go() { open -b $EDGE "$1"; }
titled() { "$PRESS" --title $EDGE | grep -q "$1"; }
type_() { osascript -e "tell application \"System Events\" to keystroke \"$1\""; sleep 1; }
press() { "$PRESS" "$1"; local found=$?; sleep "${2:-1}"; return $found; }
names() { "$PRESS"; }
allow_() { "$PRESS" --allow; }

hands() { swiftc -o "$PRESS" - <<'S'
import AppKit
import ApplicationServices
var found: [(String, AXUIElement)] = []
func look(_ at: AXUIElement, _ deep: Int = 0) {
    var value: CFTypeRef?
    func text(_ what: String) -> String { AXUIElementCopyAttributeValue(at, what as CFString, &value) == .success ? (value as? String ?? "") : "" }
    func inner(_ at: AXUIElement) -> [AXUIElement] { AXUIElementCopyAttributeValue(at, "AXChildren" as CFString, &value) == .success ? value as? [AXUIElement] ?? [] : [] }
    if ["AXButton", "AXCheckBox", "AXTextField", "AXMenuBarItem", "AXMenuItem"].contains(text("AXRole")) {
        var name = [text("AXTitle"), text("AXDescription"), text("AXPlaceholderValue")].first { !$0.isEmpty } ?? ""
        if name.isEmpty { name = inner(at).compactMap { AXUIElementCopyAttributeValue($0, "AXValue" as CFString, &value) == .success ? value as? String : nil }.joined(separator: ", ") }
        if !name.isEmpty { found.append((name, at)) }
    }
    if deep < 40 { inner(at).forEach { look($0, deep + 1) } }
}
// What macOS itself asks. That is not a window of Goose, so it is found by who has windows on the screen.
if CommandLine.arguments.dropFirst().first == "--allow" {
    let windows = CGWindowListCopyWindowInfo([.optionOnScreenOnly], kCGNullWindowID) as? [[String: Any]] ?? []
    let owners = Set(windows.compactMap { $0[kCGWindowOwnerPID as String] as? pid_t })
    for owner in owners { look(AXUIElementCreateApplication(owner)) }
    // It hides where its buttons are, but not where it is: on the right, near the bottom.
    func high(_ window: [String: Any]) -> CGRect { CGRect(dictionaryRepresentation: window[kCGWindowBounds as String] as! CFDictionary) ?? .zero }
    let asks = windows.filter { $0[kCGWindowOwnerName as String] as? String == "UserNotificationCenter" && (200...420).contains(high($0).width) && high($0).height > 150 }
    print("windows:", windows.map { "\($0[kCGWindowOwnerName as String] ?? "?") \($0[kCGWindowLayer as String] ?? "?") \(high($0))" })
    guard let ask = asks.first else { print("nobody asks"); exit(1) }
    let frame = high(ask), at = CGPoint(x: frame.minX + frame.width * 0.727, y: frame.maxY - 29)
    if let allow = found.first(where: { $0.0 == "Allow" }) { print("pressed Allow: \(AXUIElementPerformAction(allow.1, "AXPress" as CFString).rawValue)") }
    usleep(500_000)
    for kind in [CGEventType.mouseMoved, .leftMouseDown, .leftMouseUp] {
        CGEvent(mouseEventSource: nil, mouseType: kind, mouseCursorPosition: at, mouseButton: .left)?.post(tap: .cghidEventTap)
        usleep(100_000)
    }
    exit(0)
}
// What the window of another app is called. A browser would have macOS ask first when it is asked itself.
if CommandLine.arguments.count == 3, CommandLine.arguments[1] == "--title" {
    for app in NSRunningApplication.runningApplications(withBundleIdentifier: CommandLine.arguments[2]) {
        var window: CFTypeRef?, title: CFTypeRef?
        guard AXUIElementCopyAttributeValue(AXUIElementCreateApplication(app.processIdentifier), "AXMainWindow" as CFString, &window) == .success, let window else { continue }
        if AXUIElementCopyAttributeValue(window as! AXUIElement, "AXTitle" as CFString, &title) == .success { print(title as? String ?? "") }
    }
    exit(0)
}
for app in NSRunningApplication.runningApplications(withBundleIdentifier: "dev.kwabena.goose") {
    let goose = AXUIElementCreateApplication(app.processIdentifier)
    // The icon in the menu bar comes first, because the menu of the app is called Goose too.
    var bar: CFTypeRef?
    if AXUIElementCopyAttributeValue(goose, "AXExtrasMenuBar" as CFString, &bar) == .success, let bar { look(bar as! AXUIElement) }
    look(goose)
}
let names = "can be pressed: " + found.map { "\"\($0.0)\"" }.joined(separator: " ")
guard CommandLine.arguments.count > 1 else { print(names); exit(0) }
let asked = CommandLine.arguments[1].split(separator: "#"), want = String(asked[0]), which = asked.count > 1 ? Int(asked[1]) ?? 1 : 1
let called = found.filter { $0.0 == want } + found.filter { $0.0 != want && $0.0.components(separatedBy: ", ").contains(want) }
guard called.count >= which, let one = Optional(called[which - 1]) else { print("no button called \(want), trusted: \(AXIsProcessTrusted()), \(names)"); exit(1) }
var kind: CFTypeRef?
AXUIElementCopyAttributeValue(one.1, "AXRole" as CFString, &kind)
let done = kind as? String == "AXTextField" ? AXUIElementSetAttributeValue(one.1, "AXFocused" as CFString, kCFBooleanTrue) : AXUIElementPerformAction(one.1, "AXPress" as CFString)
// It can be pressed and still take too long to say so, when that opens something.
let slow = done == .cannotComplete
print(done == .success || slow ? "pressed \(one.0)\(slow ? ", without an answer" : "")" : "\(one.0) could not be pressed: \(done.rawValue)")
exit(done == .success || slow ? 0 : 1)
S
}

# Goose and what drives it get their permissions behind the back of macOS.
allow() { # allow <database> <service> <who> <type> [about]
  $1 "INSERT OR REPLACE INTO access (service, client, client_type, auth_value, auth_reason, auth_version, indirect_object_identifier_type, indirect_object_identifier, flags) VALUES ('$2', '$3', $4, 2, 3, 1, 0, '${5:-UNUSED}', 0)"
}
mine() { sqlite3 "$HOME/Library/Application Support/com.apple.TCC/TCC.db" "$1"; }
all() { sudo sqlite3 "/Library/Application Support/com.apple.TCC/TCC.db" "$1"; }
