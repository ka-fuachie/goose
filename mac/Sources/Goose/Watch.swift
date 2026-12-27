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
    /// What could be seen at the last look.
    private var sights: [Eyes.Sight] = []
    /// What each browser on the screen said last and when, or when it came there if it has not said anything yet.
    private var told: [String: (at: TimeInterval, pages: [Browsers.Page]?)] = [:]
    /// Browsers that have not answered yet, and are not asked again before they do.
    private var asked: Set<String> = []
    /// How long a browser may take before it counts as an app without a page.
    private static let patience = 5.0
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
        last = []
        sights = []
        told = [:]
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
        sights = Eyes.look()
        let ids = Set(sights.map { $0.app.bundleIdentifier! }.filter(Browsers.has))
        told = told.filter { ids.contains($0.key) }
        if model.face.looksAtSites { ids.forEach(ask) }
        tell()
        // Nobody says when a tab or the size of a window changes, so keep looking.
        schedule(!ids.isEmpty && model.face.looksAtSites ? 1 : 3)
    }

    private var uptime: TimeInterval { ProcessInfo.processInfo.systemUptime }

    /// Nothing waits for the answer. When it comes, what is seen is worked out again.
    private func ask(_ id: String) {
        if told[id] == nil { told[id] = (uptime, nil) }
        guard asked.insert(id).inserted else { return }
        browsers.pages(id) { [weak self] pages, late in
            guard let self else { return }
            asked.remove(id)
            model.answers(id, pages != nil)
            // It may be out of sight by now. When it was only late, what it said before still stands for a while.
            guard told[id] != nil, !late else { return }
            told[id] = (uptime, pages ?? [])
            tell()
        }
    }

    /// Works out what is seen from the last look and what browsers said last.
    private func tell() {
        let face = model.face
        // Time stands still for what is asked about. When it closes meanwhile, it still has to go away.
        let asked = model.asked().flatMap { model.isClosed($0) ? nil : $0 }
        var seen: [Seen] = []
        for sight in sights {
            // Beside what is in front, only what has a limit counts.
            for one in apps(sight) where (sight.front || face.ruled(app: one.app)) && one.app != asked && !seen.contains(one) { seen.append(one) }
        }
        tell(seen)
    }

    private func apps(_ sight: Eyes.Sight) -> [Seen] {
        let id = sight.app.bundleIdentifier!, app = macApp + id, plain = [Seen(app: app, floating: false, browser: nil)]
        guard Browsers.has(id), model.face.looksAtSites, let (when, pages) = told[id], uptime - when < Watch.patience else { return plain }
        // Not known yet. It could be a page that is always open, so it is not called anything.
        guard let pages else { return [] }
        // The front page of the window in front, and of others that show.
        let shown = pages.enumerated().filter { place, page in (place == 0 && sight.front) || sight.frames.contains { close($0, page.frame) } }.map(\.element)
        var list: [Seen] = []
        for page in shown {
            if page.address != self.at { self.at = page.address; log("at \(page.address)") }
            for one in model.face.seen(browser: app, address: page.address) where !list.contains(one) {
                list.append(one)
                if one.browser != nil { places[one.app] = (id, page.window, URL(string: page.address)?.host() ?? "") }
            }
        }
        return list.isEmpty ? plain : list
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

    /// An app that is still starting does not listen, so it is told again for as long as it is closed and there.
    private func hide(_ app: String, tries: Int = 8) {
        running(app)?.hide()
        guard tries > 0 else { return }
        DispatchQueue.main.asyncAfter(deadline: .now() + 0.3) { [weak self] in MainActor.assumeIsolated {
            guard let self, self.model.isClosed(app), self.running(app)?.isHidden == false else { return }
            self.hide(app, tries: tries - 1)
        } }
    }

    nonisolated func block(app: String) {
        MainActor.assumeIsolated {
            log("block \(app)")
            diary.closed(app)
            let place = frame(app)
            hide(app)
            if model.face.question(app: app) != nil { log("ask \(app)"); model.onAsk(app, place) } else { model.showWall(app) }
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
            // It has to say again where it is.
            told = [:]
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

    /// Only about what is in front, because that is what somebody opened.
    nonisolated func ask(app: String) -> Bool {
        MainActor.assumeIsolated {
            guard model.asked() == nil, let front = sights.first(where: \.front), macApp + front.app.bundleIdentifier! == app else { return false }
            log("ask \(app)")
            model.onAsk(app, frame(app))
            // Not from in here, because the watcher is in the middle of looking.
            DispatchQueue.main.async { [weak self] in MainActor.assumeIsolated { self?.tell() } }
            return true
        }
    }

    private func frame(_ app: String) -> CGRect? { sights.first { macApp + $0.app.bundleIdentifier! == app }?.frames.first }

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
