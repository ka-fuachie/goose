import AppKit
import Shared
import SwiftUI

/// Scrolls the app picker to its end the way two fingers do, with long lists of apps and a window that draws again every second.
/// Says whether it went back by itself or put one app over another. Needs permission to scroll and to read the screen, so only for GitHub.
@MainActor
enum Scroll {
    private struct Try { let name: String, mac: Int, phone: Int, groups: Int, picked: Int, open: Bool }
    /// Lists of these lengths went wrong with a LazyVGrid for each of them.
    private static let tries = [Try(name: "essentials", mac: 83, phone: 75, groups: 2, picked: 93, open: true), Try(name: "social", mac: 71, phone: 80, groups: 0, picked: 0, open: false)]

    /// Draws again with the model, like the page of a group that is behind the picker.
    private struct Behind: View {
        @EnvironmentObject private var model: Model
        let picking: Picking
        var body: some View {
            let _ = model.now
            Ink.page.frame(width: 1000, height: 680).sheet(isPresented: .constant(true)) { PickerSheet(picking: picking) {}.equatable().environmentObject(model).environmentObject(model.pictures) }
        }
    }

    static func take(_ folder: URL) -> Bool {
        _ = NSApplication.shared
        NSApp.setActivationPolicy(.regular)
        NSApp.finishLaunching()
        NSApp.appearance = NSAppearance(named: .darkAqua)
        // One after the other, and all of them.
        return tries.map { run($0, folder) }.allSatisfy { $0 }
    }

    private static func run(_ one: Try, _ folder: URL) -> Bool {
        let model = Model(folder: nil, notes: UserDefaults(suiteName: "dev.kwabena.goose.shots")!, online: false), desk = model.desk, face = model.face
        var names = Shelf.apps()
        for app in names.keys.sorted().dropFirst(one.mac) { names[app] = nil }
        for index in names.count..<max(one.mac, names.count) { names["mac:test.app\(index)"] = "More \(index)" }
        face.names = names
        let phone = (0..<one.phone).map { "test.app\($0)" }
        let rows = phone.enumerated().map { #"{"kind":"app","id":"there:\#($1)","at":1,"body":{"name":"Phone \#($0 + 100)","icon":null}}"# }.joined(separator: ",")
        desk.join(server: "https://goose.example", device: "here", token: "t")
        _ = try! desk.answer(text: #"{"now":1,"seq":1,"refused":[],"more":false,"rows":[\#(rows)]}"#)
        for group in 0..<one.groups {
            let draft = face.draft(group: nil, newId: "group\(group)")
            draft.pick(apps: Set(phone.dropFirst(group * 4).prefix(4)), groups: [])
            draft.save()
        }
        let draft = face.draft(group: "social", newId: "")
        if one.open { draft.become(kind: 2) }
        draft.pick(apps: Set(phone.prefix(one.picked / 2) + names.keys.sorted().prefix(one.picked - one.picked / 2)), groups: [])
        let window = NSWindow(contentRect: NSRect(x: 0, y: 60, width: 1000, height: 680), styleMask: [.titled], backing: .buffered, defer: false)
        window.isReleasedWhenClosed = false
        window.contentView = NSHostingView(rootView: Behind(picking: Picking(draft: draft, face: face)).environmentObject(model).environmentObject(model.pictures))
        window.makeKeyAndOrderFront(nil)
        NSApp.activate(ignoringOtherApps: true)
        pump(8) { scroller(window.attachedSheet?.contentView) != nil }
        pump(1)
        guard let sheet = window.attachedSheet, let list = scroller(sheet.contentView), let page = list.documentView else { print("\(one.name): no picker"); return false }

        // macOS counts from the top of the first screen, and windows from its bottom.
        let shown = sheet.convertToScreen(list.convert(list.bounds, to: nil)), area = CGRect(x: shown.minX, y: NSScreen.screens[0].frame.maxY - shown.maxY, width: shown.width, height: shown.height)
        var was: CGFloat = 0, wrong: [String] = [], done = false
        let eye = Timer(timeInterval: 0.01, repeats: true) { _ in MainActor.assumeIsolated {
            // A list that was pulled beyond its end comes back to it.
            let at = min(list.contentView.bounds.minY, page.frame.height - list.contentView.bounds.height)
            if at < was - 3 { wrong.append("went back from \(Int(was)) to \(Int(at))") }
            was = at
        } }
        let second = Timer(timeInterval: 1, repeats: true) { _ in MainActor.assumeIsolated { model.changed() } }
        for timer in [eye, second] { RunLoop.main.add(timer, forMode: .common) }
        var over = ""
        DispatchQueue.global(qos: .userInteractive).async {
            let middle = CGPoint(x: area.midX, y: area.midY)
            CGWarpMouseCursorPosition(middle)
            CGEvent(mouseEventSource: nil, mouseType: .mouseMoved, mouseCursorPosition: middle, mouseButton: .left)?.post(tap: .cghidEventTap)
            for _ in 0..<26 {
                // It begins, goes on and ends.
                send(16, 1)
                for _ in 0..<8 { send(16, 2) }
                send(0, 4)
                usleep(100_000)
            }
            usleep(1_500_000)
            // An app cannot ask itself where everything is.
            let found = tell(Bundle.main.executablePath!, "--over", "\(getpid())", "\(Int(area.minY))", "\(Int(area.maxY))") ?? ""
            tell("/usr/sbin/screencapture", "-x", folder.appendingPathComponent("picker-\(one.name).png").path)
            DispatchQueue.main.async { over = found.trimmingCharacters(in: .whitespacesAndNewlines); done = true }
        }
        pump(40) { done }
        eye.invalidate()
        second.invalidate()
        if over != "none" { wrong.append(over.isEmpty ? "no apps to be seen" : over) }
        let end = page.frame.height - list.contentView.bounds.height
        if was < end - 3 { wrong.append("stopped at \(Int(was)) of \(Int(end))") }
        print("\(one.name): \(wrong.isEmpty ? "right" : wrong.prefix(5).joined(separator: ", "))")
        window.endSheet(sheet)
        window.orderOut(nil)
        pump(0.3)
        return wrong.isEmpty
    }

    private static func pump(_ seconds: Double, until done: () -> Bool = { false }) {
        let end = Date().addingTimeInterval(seconds)
        while Date() < end, !done() { if let event = NSApp.nextEvent(matching: .any, until: Date().addingTimeInterval(0.01), inMode: .default, dequeue: true) { NSApp.sendEvent(event) } }
    }

    private static func scroller(_ view: NSView?) -> NSScrollView? {
        if let view = view as? NSScrollView { return view }
        for inner in view?.subviews ?? [] { if let found = scroller(inner) { return found } }
        return nil
    }

    nonisolated private static func send(_ by: Int32, _ phase: Int64) {
        guard let event = CGEvent(scrollWheelEvent2Source: nil, units: .pixel, wheelCount: 1, wheel1: -by, wheel2: 0, wheel3: 0) else { return }
        event.setIntegerValueField(.scrollWheelEventIsContinuous, value: 1)
        event.setIntegerValueField(.scrollWheelEventScrollPhase, value: phase)
        event.post(tap: .cghidEventTap)
        usleep(8_000)
    }

    /// Which apps in the picker of another Goose are over each other, between two heights on the screen.
    static func over(_ pid: pid_t, _ top: Double, _ bottom: Double) -> String {
        func get(_ at: AXUIElement, _ what: String) -> CFTypeRef? { var value: CFTypeRef?; return AXUIElementCopyAttributeValue(at, what as CFString, &value) == .success ? value : nil }
        func all(_ role: String, _ at: AXUIElement, _ deep: Int = 0) -> [AXUIElement] {
            if get(at, "AXRole") as? String == role { return [at] }
            return deep < 40 ? (get(at, "AXChildren") as? [AXUIElement] ?? []).flatMap { all(role, $0, deep + 1) } : []
        }
        let apps = all("AXSheet", AXUIElementCreateApplication(pid)).flatMap { all("AXButton", $0) }.compactMap { app -> (name: String, frame: CGRect)? in
            var place = CGPoint.zero, size = CGSize.zero
            guard let at = get(app, "AXPosition"), let wide = get(app, "AXSize"), AXValueGetValue(at as! AXValue, .cgPoint, &place), AXValueGetValue(wide as! AXValue, .cgSize, &size) else { return nil }
            // Cancel and Done are not as high.
            return size.height > 60 && place.y < bottom && place.y + size.height > top ? (get(app, "AXDescription") as? String ?? "?", CGRect(origin: place, size: size)) : nil
        }
        if apps.isEmpty { return "" }
        for (index, one) in apps.enumerated() { for other in apps[(index + 1)...] {
            let both = one.frame.intersection(other.frame)
            if both.width > 8, both.height > 8 { return "\(other.name) is over \(one.name)" }
        } }
        return "none"
    }
}
