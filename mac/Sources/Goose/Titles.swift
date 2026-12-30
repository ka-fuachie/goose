import AppKit
import Shared
import SwiftUI

/// Goes to the page of a group in one new window after another, and says how high its title was and, in the first windows, where its
/// letters are: a field can be high enough and still draw them too high.
/// A title could also get the height of the smaller box on the page before, which cuts it in half. That happened in Goose itself about
/// once in twenty times and hardly ever here, so this passing does not say that it cannot happen.
@MainActor
enum Titles {
    /// Without a number it is only a few: ten windows take a quarter of a minute, and the whole check has little time left.
    static func take(_ folder: URL, windows: Int) -> Bool {
        try? FileManager.default.createDirectory(at: folder, withIntermediateDirectories: true)
        _ = NSApplication.shared
        NSApp.setActivationPolicy(.regular)
        NSApp.finishLaunching()
        NSApp.appearance = NSAppearance(named: .darkAqua)
        var highs: [String: [Int: Int]] = [:], cut = 0
        for round in 0..<windows {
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
                let top = round < 2 ? title.flatMap { letters($0, host) } : nil
                if round < 2 { print("\(how), window \(round): the letters begin \(top.map { "\($0)" } ?? "nowhere") below the top") }
                if let title, high >= title.intrinsicContentSize.height, round >= 2 || top.map({ (0...5).contains($0) }) == true { return }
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
            if let title = fields(host).first(where: { ($0.font?.pointSize ?? 0) > 30 }) {
                window.makeFirstResponder(title)
                title.currentEditor()?.selectedRange = NSRange(location: title.stringValue.count, length: 0)
                look("while typing")
                window.makeFirstResponder(nil)
            }
            window.setContentSize(NSSize(width: 1015, height: 640)); look("another size")
            window.orderOut(nil)
            window.contentView = nil
        }
        for (how, list) in highs.sorted(by: { $0.key < $1.key }) { print("\(how): " + list.sorted { $0.key < $1.key }.map { "\($0.value) times \($0.key) high" }.joined(separator: ", ")) }
        return cut == 0
    }

    /// How far below the top of the field its letters begin, in a picture of the window.
    private static func letters(_ title: NSTextField, _ host: NSView) -> CGFloat? {
        let place = title.convert(title.bounds, to: host), size = host.bounds.size
        guard let page = NSBitmapImageRep(bitmapDataPlanes: nil, pixelsWide: Int(size.width) * 2, pixelsHigh: Int(size.height) * 2, bitsPerSample: 8, samplesPerPixel: 4, hasAlpha: true, isPlanar: false, colorSpaceName: .deviceRGB, bytesPerRow: 0, bitsPerPixel: 0) else { return nil }
        page.size = size
        host.cacheDisplay(in: host.bounds, to: page)
        let top = host.isFlipped ? place.minY : size.height - place.maxY
        // Only the first letter, without the cursor behind the last one.
        let row = (Int(top - 20) * 2..<Int(top + 38) * 2).first { row in (Int(place.minX) * 2..<Int(place.minX + 16) * 2).contains { (page.colorAt(x: $0, y: row)?.brightnessComponent ?? 0) > 0.4 } }
        return row.map { CGFloat($0) / 2 - top }
    }

    private static func fields(_ view: NSView) -> [NSTextField] { (view as? NSTextField).map { [$0] } ?? view.subviews.flatMap(fields) }

    private static func pump(_ seconds: Double) {
        let end = Date().addingTimeInterval(seconds)
        while Date() < end { if let event = NSApp.nextEvent(matching: .any, until: Date().addingTimeInterval(0.005), inMode: .default, dequeue: true) { NSApp.sendEvent(event) } }
    }
}
