import AppKit
import Shared

func log(_ text: String) {
    if ProcessInfo.processInfo.environment["GOOSE_LOG"] != nil { FileHandle.standardError.write(Data("\(Date().timeIntervalSince1970) \(text)\n".utf8)) }
}

/// Tells the watcher what is on screen, and does what it asks.
@MainActor
final class Watch: Hands {
    private let model: Model
    private let browsers = Browsers()
    private let pages: Pages
    private var watcher: Watcher!
    private var ticking: DispatchWorkItem?
    private var looking: DispatchWorkItem?
    private var last: [Seen] = []
    private var resting = false
    private var asleep = false
    /// Which look is the latest, because browsers answer later.
    private var round = 0
    /// The page each website was on, to send the right window somewhere else.
    private var places: [String: (browser: String, window: Int, host: String)] = [:]
    private var warning: Warning?
    /// macOS slows down apps that show no window, and then a notice comes too late or not at all.
    private let awake = ProcessInfo.processInfo.beginActivity(options: .userInitiatedAllowingIdleSystemSleep, reason: "Watches the time that is left")
    private let diary: Diary
    /// The last address, for the log.
    private var at = ""

    init(_ model: Model) {
        self.model = model
        diary = Diary(model.folder)
        pages = Pages(model)
        watcher = Watcher(keeper: model.desk, hands: self)
        let center = NSWorkspace.shared.notificationCenter
        for name in [NSWorkspace.didActivateApplicationNotification, NSWorkspace.didLaunchApplicationNotification, NSWorkspace.didUnhideApplicationNotification, NSWorkspace.activeSpaceDidChangeNotification] { on(center, name) { $0.lookSoon() } }
        for name in [NSWorkspace.willSleepNotification, NSWorkspace.screensDidSleepNotification, NSWorkspace.sessionDidResignActiveNotification] { on(center, name) { $0.sleep(true) } }
        for name in [NSWorkspace.didWakeNotification, NSWorkspace.screensDidWakeNotification, NSWorkspace.sessionDidBecomeActiveNotification] { on(center, name) { $0.sleep(false) } }
        on(DistributedNotificationCenter.default(), Notification.Name("com.apple.screenIsLocked")) { $0.sleep(true) }
        on(DistributedNotificationCenter.default(), Notification.Name("com.apple.screenIsUnlocked")) { $0.sleep(false) }
        lookSoon()
    }

    private func on(_ center: NotificationCenter, _ name: Notification.Name, _ work: @escaping @MainActor (Watch) -> Void) {
        center.addObserver(forName: name, object: nil, queue: .main) { [weak self] _ in MainActor.assumeIsolated { if let self { work(self) } } }
    }

    private func sleep(_ on: Bool) {
        asleep = on
        if on { rest() } else { lookSoon() }
        model.awake(!on)
    }

    private func rest() {
        guard !resting else { return }
        resting = true
        round += 1
        last = []
        ticking?.cancel()
        watcher.rest()
        model.changed()
    }

    func stop() { rest() }

    /// Now, and once more when things have settled.
    func lookSoon() {
        look()
        schedule(0.4)
    }

    private func schedule(_ delay: Double) {
        looking?.cancel()
        let work = DispatchWorkItem { [weak self] in MainActor.assumeIsolated { self?.look() } }
        looking = work
        DispatchQueue.main.asyncAfter(deadline: .now() + delay, execute: work)
    }

    private func look() {
        guard !asleep else { return }
        diary.looked()
        if Eyes.away() {
            rest()
            return schedule(3)
        }
        resting = false
        round += 1
        let mine = round, sights = Eyes.look(), face = model.face
        var asked = 0
        var found: [[Seen]] = Array(repeating: [], count: sights.count)
        func finish() {
            guard mine == round else { return }
            // Beside what is in front, only what has a limit counts.
            var seen: [Seen] = []
            for (sight, list) in zip(sights, found) { for one in list where (sight.front || face.ruled(app: one.app)) && !seen.contains(one) { seen.append(one) } }
            tell(seen)
        }
        for (index, sight) in sights.enumerated() {
            let id = sight.app.bundleIdentifier!, app = macApp + id
            guard Browsers.has(id), face.looksAtSites else {
                found[index] = [Seen(app: app, floating: false, browser: nil)]
                continue
            }
            asked += 1
            browsers.pages(id) { [weak self] pages in
                guard let self else { return }
                asked -= 1
                model.answers(id, pages != nil)
                // The front page of the window in front, and of others that show.
                let shown = pages?.enumerated().filter { place, page in (place == 0 && sight.front) || sight.frames.contains { self.close($0, page.frame) } }.map(\.element) ?? []
                var list: [Seen] = []
                for page in shown {
                    if page.address != self.at { self.at = page.address; log("at \(page.address)") }
                    for one in face.seen(browser: app, address: page.address) where !list.contains(one) {
                        list.append(one)
                        if one.browser != nil { self.places[one.app] = (id, page.window, URL(string: page.address)?.host() ?? "") }
                    }
                }
                found[index] = list.isEmpty ? [Seen(app: app, floating: false, browser: nil)] : list
                if asked == 0 { finish() }
            }
        }
        if asked == 0 { finish() }
        // Nobody says when a tab or the size of a window changes, so keep looking.
        schedule(sights.contains { Browsers.has($0.app.bundleIdentifier!) } && face.looksAtSites ? 1 : 3)
    }

    private func close(_ a: CGRect, _ b: CGRect) -> Bool { abs(a.minX - b.minX) < 12 && abs(a.minY - b.minY) < 12 && abs(a.width - b.width) < 24 && abs(a.height - b.height) < 24 }

    private func tell(_ seen: [Seen]) {
        if seen == last { return }
        last = seen
        log("seen \(seen.map(\.app))")
        watcher.see(apps: seen)
        model.changed()
    }

    /// A rule changed, or focus started.
    func again() {
        guard !resting, !asleep else { return }
        watcher.tick()
    }

    // Hands

    nonisolated func wake(delay: Int64) {
        MainActor.assumeIsolated {
            ticking?.cancel()
            let work = DispatchWorkItem { [weak self] in MainActor.assumeIsolated {
                guard let self, !self.resting else { return }
                self.watcher.tick()
                self.warning?.refresh()
                self.model.changed()
            } }
            ticking = work
            DispatchQueue.main.asyncAfter(deadline: .now() + .milliseconds(Int(delay)), execute: work)
        }
    }

    private func running(_ app: String) -> NSRunningApplication? { NSRunningApplication.runningApplications(withBundleIdentifier: String(app.dropFirst(macApp.count))).first }

    nonisolated func block(app: String) {
        MainActor.assumeIsolated {
            log("block \(app)")
            diary.closed(app)
            running(app)?.hide()
            model.showWall(app)
        }
    }

    nonisolated func turnAway(browser: String, app: String) {
        MainActor.assumeIsolated {
            log("turn away \(app)")
            diary.closed(app)
            guard let place = places[app], let address = pages.address(app, place.host) else { return block(app: browser) }
            browsers.send(place.browser, window: place.window, to: address)
        }
    }

    /// Something closed is still there.
    nonisolated func home() {
        MainActor.assumeIsolated {
            log("home")
            for one in last where model.isClosed(one.app) { running(one.browser ?? one.app)?.hide() }
            last = []
            lookSoon()
        }
    }

    nonisolated func dismiss(app: String) {}

    nonisolated func warn(app: String) {
        MainActor.assumeIsolated {
            log("warn \(app)")
            diary.noticed(app)
            warning?.close()
            warning = Warning(model, app)
        }
    }

    nonisolated func unwarn() {
        MainActor.assumeIsolated {
            warning?.close()
            warning = nil
        }
    }
}

/// Writes down when something closed and how long before that the notice came, to find out why there was none. Stays on this Mac.
@MainActor
final class Diary {
    private let file: URL?
    private var notices: [String: Date] = [:]
    private var last = Date()
    /// The longest it did not look, of late.
    private var gap = (long: 0.0, at: Date.distantPast)

    init(_ folder: URL?) { file = folder?.appendingPathComponent("closed.txt") }

    func looked() {
        let now = Date(), long = now.timeIntervalSince(last)
        last = now
        if long > gap.long || now.timeIntervalSince(gap.at) > 180 { gap = (long, now) }
    }

    func noticed(_ app: String) { notices[app] = Date() }

    func closed(_ app: String) {
        let now = Date(), before = notices.removeValue(forKey: app).map { "\(Int(now.timeIntervalSince($0))) s after the notice" } ?? "without a notice"
        guard let file else { return }
        let lines = ((try? String(contentsOf: file, encoding: .utf8)) ?? "").split(separator: "\n").suffix(200)
        let line = "\(now.formatted(.iso8601)) \(app) \(before), longest without looking \(Int(gap.long)) s"
        try? (lines.joined(separator: "\n") + (lines.isEmpty ? "" : "\n") + line + "\n").write(to: file, atomically: true, encoding: .utf8)
    }
}
