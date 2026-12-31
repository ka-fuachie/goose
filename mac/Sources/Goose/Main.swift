import AppKit
import Shared
import SwiftUI

@main
@MainActor
final class Goose: NSObject, NSApplicationDelegate, NSWindowDelegate {
    private var model: Model!
    private var bar: Bar!
    private var home: NSWindow?
    private var wall: NSWindow?
    private var shownAt = Date.distantPast
    /// The question about an app, and which one that is. When the app is closed, macOS still has to bring another one to the front.
    private var asking: (app: String, panel: Panel, at: Date, leaving: Bool)?
    private var elsewhere: Any?

    static func main() {
        let words = CommandLine.arguments
        if words.count == 3, words[1] == "--shots" { return Shots.take(URL(fileURLWithPath: words[2])) }
        if words.count == 3, words[1] == "--icon" { return Shots.icon(URL(fileURLWithPath: words[2])) }
        if words.count == 3, words[1] == "--scroll" { exit(Scroll.take(URL(fileURLWithPath: words[2])) ? 0 : 1) }
        if words.count > 2, words[1] == "--titles" { exit(Titles.take(URL(fileURLWithPath: words[2]), windows: Int(words.last!) ?? 4) ? 0 : 1) }
        if words.count == 5, words[1] == "--over" { return print(Scroll.over(pid_t(words[2]) ?? 0, Double(words[3]) ?? 0, Double(words[4]) ?? 0)) }
        let app = NSApplication.shared, goose = Goose()
        app.delegate = goose
        app.setActivationPolicy(.accessory)
        withExtendedLifetime(goose) { app.run() }
    }

    func applicationDidFinishLaunching(_ notification: Notification) {
        // Somewhere else for tests, so they leave the real one alone.
        let test = ProcessInfo.processInfo.environment["GOOSE_DATA"]
        if test == nil, !Stay.shouldRun() { return NSApp.terminate(nil) }
        let folder = test.map { URL(fileURLWithPath: $0) } ?? FileManager.default.urls(for: .applicationSupportDirectory, in: .userDomainMask)[0].appendingPathComponent("Goose")
        model = Model(folder: folder, notes: test == nil ? .standard : UserDefaults(suiteName: "dev.kwabena.goose.test")!)
        bar = Bar(model)
        model.onChange = { [weak self] in
            guard let self else { return }
            bar.draw()
            if !model.now.timer.over { notice?.orderOut(nil); notice = nil }
        }
        model.onWall = { [weak self] app in self?.show(wall: app) }
        model.onOpen = { [weak self] _ in self?.showHome() }
        model.onAsk = { [weak self] app, frame in self?.ask(app, over: frame) }
        model.onRing = { [weak self] in self?.ring() }
        model.asked = { [weak self] in self?.asking?.app }
        model.watched = { [weak self] in self.map { $0.bar.isOpen || $0.asking != nil || $0.home?.occlusionState.contains(.visible) == true || $0.wall?.isVisible == true } ?? false }
        // Going on to something else puts it away. Hiding the closed app also brings another to the front, but right away.
        NSWorkspace.shared.notificationCenter.addObserver(forName: NSWorkspace.didActivateApplicationNotification, object: nil, queue: .main) { [weak self] note in MainActor.assumeIsolated {
            guard let self, let app = note.userInfo?[NSWorkspace.applicationUserInfoKey] as? NSRunningApplication, app.processIdentifier != getpid() else { return }
            if let asking = self.asking, app.activationPolicy == .regular, macApp + (app.bundleIdentifier ?? "") != asking.app {
                if asking.leaving { self.asking?.leaving = false } else if Date().timeIntervalSince(asking.at) > 1.5 { self.putAway() }
            }
            guard self.wall != nil else { return }
            if app.activationPolicy == .regular, Date().timeIntervalSince(self.shownAt) > 1.5 { self.show(wall: nil) }
        } }
        model.start()
        NSApp.mainMenu = menu()
        if !model.notes.bool(forKey: "met") || model.update.fresh {
            model.notes.set(true, forKey: "met")
            model.open(.settings)
        }
    }

    private var notice: Panel?

    /// Says that a break is over, in the corner. The phone rings for it, so this Mac only does when there is no phone.
    private func ring() {
        let phone = model.desk.home?.others.contains { $0.kind == "phone" } ?? false
        log("ring: \(model.now.timer.title), \(phone ? "on the phone" : "here")")
        if !phone { NSSound(named: "Glass")?.play() }
        notice?.orderOut(nil)
        // Whoever looks at Goose sees it there, and it would be in the way of the buttons.
        guard !bar.isOpen, home?.isKeyWindow != true else { return }
        let panel = Panel(NoticeView(title: model.now.timer.title, line: model.now.timer.line))
        panel.showInCorner()
        notice = panel
        DispatchQueue.main.asyncAfter(deadline: .now() + 8) { [weak panel] in panel?.orderOut(nil) }
    }

    func applicationWillTerminate(_ notification: Notification) { model?.watch?.stop() }

    func applicationShouldHandleReopen(_ sender: NSApplication, hasVisibleWindows: Bool) -> Bool {
        showHome()
        return false
    }

    func application(_ application: NSApplication, open urls: [URL]) { for url in urls { _ = model.take(link: url.absoluteString) } }

    private func window(_ content: some View, _ size: NSSize) -> NSWindow {
        let window = NSWindow(contentRect: NSRect(origin: .zero, size: size), styleMask: [.titled, .closable, .miniaturizable, .resizable, .fullSizeContentView], backing: .buffered, defer: false)
        window.titlebarAppearsTransparent = true
        window.titleVisibility = .hidden
        window.isReleasedWhenClosed = false
        window.appearance = NSAppearance(named: .darkAqua)
        window.backgroundColor = NSColor(Ink.page)
        window.contentView = NSHostingView(rootView: content.environmentObject(model).environmentObject(model.pictures))
        window.setContentSize(size)
        window.delegate = self
        window.center()
        return window
    }

    private func showHome() {
        show(wall: nil)
        let home = home ?? window(HomeView(), NSSize(width: 1120, height: 720))
        home.title = "Goose"
        self.home = home
        NSApp.setActivationPolicy(.regular)
        home.makeKeyAndOrderFront(nil)
        NSApp.activate(ignoringOtherApps: true)
        model.changed()
        model.updates?.look()
    }

    private func show(wall app: String?) {
        wall?.close()
        wall = nil
        if let elsewhere { NSEvent.removeMonitor(elsewhere) }
        elsewhere = nil
        guard let app else { return }
        // The app behind it can be in front already as far as macOS is concerned, so a click there is all there is to go by.
        elsewhere = NSEvent.addGlobalMonitorForEvents(matching: .leftMouseDown) { [weak self] _ in MainActor.assumeIsolated { self?.show(wall: nil) } }
        let window = window(WallView(app: app) { [weak self] in self?.show(wall: nil) }, NSSize(width: 860, height: 640))
        window.styleMask.remove([.resizable, .miniaturizable])
        for button in [NSWindow.ButtonType.closeButton, .miniaturizeButton, .zoomButton] { window.standardWindowButton(button)?.isHidden = true }
        window.isMovableByWindowBackground = true
        window.collectionBehavior = [.moveToActiveSpace, .fullScreenAuxiliary]
        // Over everything at first, because macOS does not always let it come to the front, and like any other window after that.
        window.level = .floating
        DispatchQueue.main.asyncAfter(deadline: .now() + 1.5) { [weak window] in window?.level = .normal }
        window.title = "Closed"
        wall = window
        shownAt = Date()
        window.makeKeyAndOrderFront(nil)
        NSApp.activate(ignoringOtherApps: true)
        model.changed()
    }

    private func ask(_ app: String, over frame: CGRect?) {
        // An app that is still starting can need a second try to go away. It can also have closed while it was asked about.
        if asking?.app == app { asking?.leaving = model.isClosed(app); return }
        putAway()
        show(wall: nil)
        let panel = Panel(AskView(app: app) { [weak self] in self?.answered(app, $0) }.environmentObject(model).environmentObject(model.pictures))
        panel.onCancel = { [weak self] in self?.answered(app, nil) }
        // macOS counts from the top of the first screen, and windows from its bottom.
        let size = panel.contentView!.fittingSize, screen = (Eyes.screen() ?? NSScreen.main ?? NSScreen.screens[0]).visibleFrame
        let middle = frame.map { CGPoint(x: $0.midX, y: NSScreen.screens[0].frame.maxY - $0.midY) } ?? CGPoint(x: screen.midX, y: screen.midY)
        let x = min(max(middle.x - size.width / 2, screen.minX + 8), screen.maxX - size.width - 8), y = min(max(middle.y - size.height / 2, screen.minY + 8), screen.maxY - size.height - 8)
        panel.setFrame(NSRect(x: x, y: y, width: size.width, height: size.height), display: true)
        panel.title = "Question"
        asking = (app, panel, Date(), model.isClosed(app))
        panel.makeKeyAndOrderFront(nil)
    }

    private func putAway() {
        guard let asked = asking else { return }
        asked.panel.orderOut(nil)
        asking = nil
        // Its time goes on from here, once what was said about it is known.
        DispatchQueue.main.async { [weak self] in MainActor.assumeIsolated { self?.model.watch?.lookSoon() } }
    }

    /// Without an answer the app counts, and is asked about again the next time it is opened.
    private func answered(_ app: String, _ answer: Answer?) {
        let closed = model.isClosed(app)
        putAway()
        guard let answer else { return model.desk.letBe(app: app) }
        model.act { $0.face.answer(app: app, answer: answer) }
        guard closed else { return }
        if model.isClosed(app) { return show(wall: app) }
        // Only what is in front may bring something else to the front, and the question never took that place.
        let id = String(app.dropFirst(macApp.count))
        NSApp.activate(ignoringOtherApps: true)
        NSRunningApplication.runningApplications(withBundleIdentifier: id).first?.unhide()
        NSApp.yieldActivation(toApplicationWithBundleIdentifier: id)
        if let url = NSWorkspace.shared.urlForApplication(withBundleIdentifier: id) { NSWorkspace.shared.openApplication(at: url, configuration: NSWorkspace.OpenConfiguration()) }
    }

    func windowWillClose(_ notification: Notification) { if notification.object as? NSWindow === home { NSApp.setActivationPolicy(.accessory) } }

    /// Without one, copy and paste do not work.
    private func menu() -> NSMenu {
        let menu = NSMenu()
        func add(_ title: String, _ items: [(String, Selector, String)]) {
            let part = NSMenu(title: title), holder = NSMenuItem()
            for (name, action, key) in items { part.addItem(withTitle: name, action: action, keyEquivalent: key) }
            holder.submenu = part
            menu.addItem(holder)
        }
        add("Goose", [("Hide Goose", #selector(NSApplication.hide(_:)), "h")])
        add("Edit", [("Undo", Selector(("undo:")), "z"), ("Cut", #selector(NSText.cut(_:)), "x"), ("Copy", #selector(NSText.copy(_:)), "c"), ("Paste", #selector(NSText.paste(_:)), "v"), ("Select All", #selector(NSText.selectAll(_:)), "a")])
        add("Window", [("Close", #selector(NSWindow.performClose(_:)), "w"), ("Minimize", #selector(NSWindow.performMiniaturize(_:)), "m")])
        return menu
    }
}

/// Has macOS start Goose with the Mac, and start it again when it stops.
enum Stay {
    static let name = "dev.kwabena.goose"
    /// Whether macOS started this one, and will again.
    static var kept: Bool { ProcessInfo.processInfo.environment["XPC_SERVICE_NAME"] == name }

    /// False when macOS has just started another one that stays.
    static func shouldRun() -> Bool {
        let program = Bundle.main.executablePath!
        // Not from a disk or the downloads folder, which would be gone later.
        guard program.hasPrefix("/Applications/") || program.hasPrefix(NSHomeDirectory() + "/Applications/") else { return true }
        let file = URL(fileURLWithPath: NSHomeDirectory() + "/Library/LaunchAgents/\(name).plist")
        let wanted: NSDictionary = ["Label": name, "ProgramArguments": [program], "RunAtLoad": true, "KeepAlive": ["PathState": [program: true]], "ProcessType": "Interactive", "LimitLoadToSessionType": "Aqua", "AssociatedBundleIdentifiers": [Bundle.main.bundleIdentifier ?? name]]
        if kept { return true }
        try? FileManager.default.createDirectory(at: file.deletingLastPathComponent(), withIntermediateDirectories: true)
        if NSDictionary(contentsOf: file) != wanted { wanted.write(to: file, atomically: true) }
        let home = "gui/\(getuid())"
        tell("/bin/launchctl", "bootout", "\(home)/\(name)")
        tell("/bin/launchctl", "bootstrap", home, file.path)
        for _ in 0..<25 {
            if tell("/bin/launchctl", "print", "\(home)/\(name)")?.contains("state = running") == true { return false }
            Thread.sleep(forTimeInterval: 0.2)
        }
        // Better one that does not stay than none.
        tell("/bin/launchctl", "bootout", "\(home)/\(name)")
        return true
    }
}
