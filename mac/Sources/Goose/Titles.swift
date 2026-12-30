import AppKit
import Shared
import SwiftUI

/// Goes to the page of a group in one new window after another, and says whether its title was ever lower than its letters. That is up
/// to chance, so it takes many of them. A title could get the height of the smaller box on the page before, which cuts it in half.
@MainActor
enum Titles {
    private static let rounds = 80

    static func take(_ folder: URL) -> Bool {
        try? FileManager.default.createDirectory(at: folder, withIntermediateDirectories: true)
        _ = NSApplication.shared
        NSApp.setActivationPolicy(.regular)
        NSApp.finishLaunching()
        NSApp.appearance = NSAppearance(named: .darkAqua)
        var highs: [String: [Int: Int]] = [:], cut = 0
        for round in 0..<rounds {
            let model = Model(folder: nil, notes: UserDefaults(suiteName: "dev.kwabena.goose.shots")!, online: false)
            let window = NSWindow(contentRect: NSRect(x: 0, y: 60, width: 1000, height: 680), styleMask: [.titled, .closable, .miniaturizable, .resizable, .fullSizeContentView], backing: .buffered, defer: false)
            window.isReleasedWhenClosed = false
            let host = NSHostingView(rootView: HomeView().environmentObject(model).environmentObject(model.pictures)), wait = [0.05, 0.1, 0.2][round % 3]
            window.contentView = host
            window.makeKeyAndOrderFront(nil)
            NSApp.activate(ignoringOtherApps: true)
            pump(0.1)
            func look(_ how: String) {
                // The others in the window are for smaller letters. On a slow Mac the page takes longer than that to be there.
                func found() -> NSTextField? { fields(host).first { ($0.font?.pointSize ?? 0) > 30 } }
                pump(wait)
                for _ in 0..<40 where found() == nil { pump(0.05) }
                let title = found(), high = title?.frame.height ?? 0
                highs[how, default: [:]][Int(high), default: 0] += 1
                if let title, high >= title.intrinsicContentSize.height { return }
                cut += 1
                guard cut <= 3 else { return }
                print("\(how), window \(round): \(high) high, and it needs \(title?.intrinsicContentSize.height ?? 0)")
                guard let page = host.bitmapImageRepForCachingDisplay(in: host.bounds) else { return }
                host.cacheDisplay(in: host.bounds, to: page)
                try? page.representation(using: .png, properties: [:])?.write(to: folder.appendingPathComponent("title-cut-\(cut).png"))
            }
            for turn in ["the first time", "the second time", "the third time"] {
                model.place = round % 4 == 3 ? .devices : .today
                pump(wait)
                model.place = .limits
                // Once a second everything is drawn again, and that can be together with this.
                if round % 2 == 1 { model.changed() }
                look("from \(round % 4 == 3 ? "Devices" : "Today"), \(turn)")
            }
            model.edit("essentials"); look("another group")
            model.edit(nil); look("a new group")
            model.edit("social"); look("back again")
            window.setContentSize(NSSize(width: 1015, height: 640)); look("another size")
            window.orderOut(nil)
            window.contentView = nil
        }
        for (how, list) in highs.sorted(by: { $0.key < $1.key }) { print("\(how): " + list.sorted { $0.key < $1.key }.map { "\($0.value) times \($0.key) high" }.joined(separator: ", ")) }
        return cut == 0
    }

    private static func fields(_ view: NSView) -> [NSTextField] { (view as? NSTextField).map { [$0] } ?? view.subviews.flatMap(fields) }

    private static func pump(_ seconds: Double) {
        let end = Date().addingTimeInterval(seconds)
        while Date() < end { if let event = NSApp.nextEvent(matching: .any, until: Date().addingTimeInterval(0.005), inMode: .default, dequeue: true) { NSApp.sendEvent(event) } }
    }
}
