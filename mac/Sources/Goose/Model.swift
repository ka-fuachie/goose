import AppKit
import Shared
import SwiftUI

enum Place: String, CaseIterable { case today = "Today", limits = "Limits", usage = "Usage", devices = "Devices", settings = "Settings" }

/// How the menu bar shows the timer.
enum BarStyle: String, CaseIterable { case icon = "Icon only", ring = "Ring that empties", minutes = "Icon and minutes", timer = "Full timer" }

/// What all the screens look at. There is one.
@MainActor
final class Model: ObservableObject {
    let notes: UserDefaults
    let folder: URL?
    let here: Here
    let desk: Desk
    let face: Face
    let pictures: Pictures
    private(set) var wire: Wire!
    private(set) var updates: Updates?
    @Published var update = UpdateState()
    private(set) var watch: Watch?
    /// Tells the menu bar and the windows, which are not SwiftUI.
    var onChange: () -> Void = {}
    var onWall: (String?) -> Void = { _ in }
    var onOpen: (Place) -> Void = { _ in }
    /// Asks whether an app should count, over the window that is there.
    var onAsk: (String, CGRect?) -> Void = { _, _ in }
    /// A break is over.
    var onRing: () -> Void = {}
    /// The app there is a question about on the screen.
    var asked: () -> String? = { nil }

    @Published private(set) var now: Now
    @Published var place = Place.today
    /// The group being edited, and its draft.
    @Published var editing: Draft?
    /// A link that asks to share.
    @Published var invite: Invite?
    /// Browsers that would not say where they are.
    @Published private(set) var refusing: Set<String> = []
    @Published var style: BarStyle { didSet { notes.set(style.rawValue, forKey: "bar"); onChange() } }

    init(folder: URL?, notes: UserDefaults, computer: Computer? = nil, online: Bool = true) {
        self.notes = notes
        self.folder = folder
        here = Here(notes)
        if let folder { try? FileManager.default.createDirectory(at: folder, withIntermediateDirectories: true) }
        desk = Desk(disk: Paper(folder?.appendingPathComponent("goose.db")), computer: computer ?? here)
        face = Face(desk: desk)
        face.fixed = alwaysOpen
        pictures = Pictures(folder?.appendingPathComponent("pictures") ?? FileManager.default.temporaryDirectory.appendingPathComponent("goose-pictures"), online: online)
        style = BarStyle(rawValue: notes.string(forKey: "bar") ?? "") ?? .icon
        now = face.now()
        wire = online ? Wire(self) : nil
        updates = online ? Updates(self) : nil
    }

    func start() {
        findApps()
        watch = Watch(self)
        let timer = Timer(timeInterval: 1, repeats: true) { [weak self] _ in MainActor.assumeIsolated { self?.second() } }
        timer.tolerance = 0.1
        RunLoop.main.add(timer, forMode: .common)
    }

    /// Whether somebody can see a screen of ours.
    var watched: () -> Bool = { false }

    private func second() { if now.timer.running || now.timer.resting && !now.timer.over || watched() { changed() } }

    func findApps() {
        DispatchQueue.global(qos: .userInitiated).async {
            let apps = Shelf.apps()
            DispatchQueue.main.async { MainActor.assumeIsolated {
                self.face.names = apps
                self.changed()
            } }
        }
    }

    func changed() {
        let before = now.timer
        now = face.now()
        onChange()
        if before.resting, !before.over, now.timer.over { onRing() }
    }

    /// Does something that can open or close what is on screen.
    func act(_ work: (Model) -> Void) {
        work(self)
        watch?.again()
        changed()
    }

    func awake(_ on: Bool) { wire?.awake(on) }

    func isClosed(_ app: String) -> Bool { face.wall(app: app).closed }
    func showWall(_ app: String) { onWall(app) }
    func open(_ place: Place) {
        self.place = place
        onOpen(place)
    }

    func edit(_ group: String?) {
        editing = face.draft(group: group, newId: String(UUID().uuidString.lowercased().prefix(8)))
        place = .limits
    }

    func answers(_ browser: String, _ said: Bool) {
        if said == !refusing.contains(browser) { return }
        if said { refusing.remove(browser) } else { refusing.insert(browser) }
    }

    /// goose://join?server=...&key=..., or the same from the server's own page.
    func take(link: String) -> Bool {
        guard let found = Invite.companion.from(link: link, secure: ProcessInfo.processInfo.environment["GOOSE_DATA"] == nil) else { return false }
        invite = found
        open(.devices)
        return true
    }
}
