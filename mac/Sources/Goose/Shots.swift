import AppKit
import Shared
import SwiftUI

/// Draws every screen into a folder, with made up use, to see what they look like.
@MainActor
enum Shots {
    private final class Then: Computer, Zone {
        /// Tuesday 22 December 2026, 09:12.
        var time: Int64 = 1_797_930_720_000
        let fixed = alwaysOpen
        var local: any Zone { self }
        func ahead(time: Int64) -> Int64 { 0 }
        func now() -> Int64 { time }
        func doNewId() -> String { UUID().uuidString }
    }

    /// The same goose as in images/icon.svg, with the room around it that icons on a Mac have.
    static func icon(_ file: URL) {
        let parts: [(String, Color)] = [
            ("M70,38 L89.5,46.3 C91,48.5 88.5,50.3 85,50.3 L70,51 Z", Ink.coral),
            ("M40,112 C40,92 58,84 55,66 C53,54 50,50 52,43 C54,35 62,32 69,35 C76,38 78,45 75,50 C72,55 66,54 66,62 C66,76 74,88 74,112 Z", Ink.text),
            ("M61.6,42 h8 v1.3 h-1 a2.9,2.9 0 0,1 -5.8,0 h-1.2 Z", Ink.page),
        ]
        let side: CGFloat = 824, scale = side / 72
        let drawn = ZStack(alignment: .topLeading) {
            Color(red: 0x1F / 255, green: 0x1C / 255, blue: 0x19 / 255)
            // The picture starts at 18, 18 and the goose is moved by -8, 8.
            ForEach(parts, id: \.0) { data, color in
                Drawn(data, grid: 1).path(in: CGRect(x: 0, y: 0, width: 1, height: 1)).applying(CGAffineTransform(scaleX: scale, y: scale).translatedBy(x: -26, y: -10)).fill(color)
            }
        }
        .frame(width: side, height: side).clipShape(RoundedRectangle(cornerRadius: 185, style: .continuous)).padding((1024 - side) / 2)
        let picture = ImageRenderer(content: drawn)
        guard let image = picture.cgImage else { fatalError("no icon") }
        try! NSBitmapImageRep(cgImage: image).representation(using: .png, properties: [:])!.write(to: file)
    }

    static func take(_ folder: URL) {
        try? FileManager.default.createDirectory(at: folder, withIntermediateDirectories: true)
        _ = NSApplication.shared
        NSApp.appearance = NSAppearance(named: .darkAqua)
        let then = Then(), notes = UserDefaults(suiteName: "dev.kwabena.goose.shots")!
        let model = Model(folder: nil, notes: notes, computer: then, online: false)
        model.face.names = Shelf.apps()
        let minute: Int64 = 60_000, desk = model.desk, face = model.face
        func shot(_ name: String, _ size: NSSize?, _ view: some View) {
            model.changed()
            let host = NSHostingView(rootView: view.environmentObject(model).environmentObject(model.pictures))
            host.appearance = NSAppearance(named: .darkAqua)
            let fit = size ?? host.fittingSize, window = NSWindow(contentRect: NSRect(origin: .zero, size: fit), styleMask: [.borderless], backing: .buffered, defer: false)
            window.contentView = host
            window.backgroundColor = NSColor(red: 0.25, green: 0.21, blue: 0.19, alpha: 1)
            host.frame = NSRect(origin: .zero, size: fit)
            for _ in 0..<3 { host.layoutSubtreeIfNeeded(); RunLoop.main.run(until: Date().addingTimeInterval(0.15)) }
            guard let page = NSBitmapImageRep(bitmapDataPlanes: nil, pixelsWide: Int(fit.width) * 2, pixelsHigh: Int(fit.height) * 2, bitsPerSample: 8, samplesPerPixel: 4, hasAlpha: true, isPlanar: false, colorSpaceName: .deviceRGB, bytesPerRow: 0, bitsPerPixel: 0) else { return }
            page.size = fit
            host.cacheDisplay(in: host.bounds, to: page)
            try? page.representation(using: .png, properties: [:])!.write(to: folder.appendingPathComponent(name + ".png"))
        }
        func use(_ app: String, _ minutes: Int64) {
            let key = desk.startUse(app: app, now: then.time)
            then.time += minutes * minute
            desk.endUse(key: key, now: then.time)
        }
        let home = NSSize(width: 1120, height: 720)
        shot("bar", nil, HStack(spacing: 30) { Icon(glyph: .goose, size: 18); Icon(glyph: .goose, size: 90); Icon(glyph: .target, size: 16); Ring(part: 0.3).colorInvert() }.padding(20))
        shot("first", home, HomeView())
        model.place = .limits
        shot("limits-first", home, HomeView())

        let site = ImageRenderer(content: Text("e").strong(84, Ink.page).frame(width: 128, height: 128).background(Ink.mint))
        model.pictures.keep(NSBitmapImageRep(cgImage: site.cgImage!).representation(using: .png, properties: [:])!, "example.com")
        let social = face.draft(group: "social", newId: "")
        social.pick(apps: ["mac:com.apple.MobileSMS", "com.instagram.android", "com.twitter.android", "mac:com.apple.FaceTime"], groups: [])
        social.save()
        let rest = face.draft(group: nil, newId: "rest")
        rest.name(text: "Video")
        rest.pick(apps: ["com.google.android.youtube", "site:example.com", "mac:com.apple.TV", "mac:com.apple.news"], groups: [])
        rest.save()
        for title in ["LeetCode, one easy problem", "System design, rate limiters", "Clear the kitchen"] { desk.addTask(title: title) }
        desk.nameTask(id: desk.tasks[0].id, title: desk.tasks[0].title, next: "Try problem 167 without hints")
        model.place = .today
        shot("today", home, HomeView())
        shot("panel", nil, PanelView {})
        desk.startFocus(task: desk.tasks[0].id)
        then.time += 3 * minute + 18_000
        shot("focus", home, HomeView())
        shot("panel-focus", nil, PanelView {})
        shot("wall-focus", NSSize(width: 860, height: 640), WallView(app: "mac:com.apple.MobileSMS") {})
        then.time += 8 * minute
        desk.startRest()
        then.time += minute + 40_000
        model.place = .today
        shot("break", home, HomeView())
        shot("panel-break", nil, PanelView {})
        then.time += 4 * minute
        shot("break-over", home, HomeView())
        shot("panel-break-over", nil, PanelView {})
        shot("notice", nil, NoticeView(title: model.now.timer.title, line: model.now.timer.line))
        desk.endRest()
        use("mac:com.microsoft.edgemac", 24)
        use("com.google.android.youtube", 9)
        use("mac:com.apple.Terminal", 38)
        use("com.instagram.android", 5)
        then.time += 72_000
        let news = ["Scrolling the app list no longer jumps back", "A group shows the same apps on both devices", "The one minute notice shows the time that is left"]
        model.update = UpdateState(newer: Newer(version: "0.5.1", news: news, line: "Three fixes"))
        shot("panel-closed", nil, PanelView {})
        shot("wall", NSSize(width: 860, height: 640), WallView(app: "mac:com.apple.MobileSMS") {})
        use("site:example.com", 22)
        shot("wall-site", NSSize(width: 860, height: 640), WallView(app: "site:example.com") {})
        shot("panel-site", nil, PanelView {})
        let soon = Warning.Ending()
        soon.until = Date().addingTimeInterval(48)
        shot("warning", nil, WarningView(app: "mac:com.apple.MobileSMS", ending: soon))
        model.edit("social")
        shot("limits", home, HomeView())
        model.editing!.change(part: "visit", up: true)
        shot("limits-changed", home, HomeView())
        shot("picker", NSSize(width: 720, height: 600), PickerSheet(picking: Picking(draft: face.draft(group: "social", newId: ""), face: face)) {})
        shot("picker-site", NSSize(width: 720, height: 600), PickerSheet(picking: Picking(draft: face.draft(group: "rest", newId: ""), face: face)) {})
        shot("mornings", NSSize(width: 640, height: 640), MorningsPage().glowing())
        shot("mornings-break", NSSize(width: 640, height: 720), MorningsPage(chosen: "rest").glowing())
        let before = Mornings(desk: desk)
        before.winds = true
        for _ in 0..<54 { before.change(part: "from", up: false) }
        shot("evenings", NSSize(width: 640, height: 900), MorningsPage(draft: before, chosen: "closes").glowing())
        shot("changes", NSSize(width: 640, height: 640), ChangesPage().glowing())
        model.place = .usage
        shot("usage", home, HomeView())
        model.place = .devices
        shot("devices", home, HomeView())
        desk.join(server: "https://goose.example", device: "here", token: "t")
        try! desk.devices(answer: #"{"devices":[{"id":"here","name":"MacBook Air","kind":"mac","seen":0},{"id":"there","name":"Galaxy Note20","kind":"phone","seen":\#(then.time)}]}"#)
        desk.tooOld(yes: true)
        shot("panel-old", nil, PanelView {})
        desk.tooOld(yes: false)
        shot("devices-together", home, HomeView())
        _ = desk.ask()
        _ = try! desk.answer(text: #"{"now":1,"seq":1,"more":false,"rows":[],"refused":[{"kind":"config","id":"config","why":"bad"}]}"#)
        shot("devices-stuck", home, HomeView())
        _ = try! desk.answer(text: #"{"now":1,"seq":1,"more":false,"rows":[],"refused":[]}"#)
        shot("devices-add", home, HStack(spacing: 0) { DevicesPage(); Side(width: 380) { Adding(given: Code(code: "K7M4QX2P", until: then.time + 272_000)) {} } }.glowing())
        desk.leave()
        model.place = .settings
        shot("settings", home, HomeView())
        model.update.got = (12, 18)
        shot("settings-getting", home, HomeView())
        let all = face.draft(group: nil, newId: "all")
        all.name(text: "Everything")
        all.become(kind: 1)
        all.save()
        shot("ask", nil, AskView(app: "mac:com.apple.TextEdit") { _ in }.padding(30))
        use("mac:com.apple.TextEdit", 15)
        shot("ask-closed", nil, AskView(app: "mac:com.apple.TextEdit") { _ in }.padding(30))
        model.place = .limits
        desk.join(server: "https://goose.example", device: "here", token: "t")
        let phone = ["bank": "Bank", "rides": "Rides", "food": "Food", "camera": "Camera"].map { #"{"kind":"app","id":"there:com.example.\#($0)","at":1,"body":{"name":"\#($1)","icon":null}}"# }.sorted().joined(separator: ",")
        _ = try! desk.answer(text: #"{"now":1,"seq":1,"more":false,"refused":[],"rows":[\#(phone)]}"#)
        let sorting = Sorting(desk: desk, face: face)
        shot("sort", home, LimitsPage(other: .sort).glowing())
        for app in sorting.here.prefix(3) { sorting.toggle(app: app.key) }
        shot("sort-picked", NSSize(width: 640, height: 720), SortPage(sorting: sorting).glowing())
        sorting.answer(answer: .leave)
        shot("sort-answered", NSSize(width: 640, height: 720), SortPage(sorting: sorting).glowing())
        for app in sorting.here + sorting.there { sorting.toggle(app: app.key) }
        sorting.answer(answer: .count)
        shot("sort-done", NSSize(width: 640, height: 720), SortPage(sorting: sorting).glowing())
        shot("close-now", home, LimitsPage(other: .close).glowing())
        let closing = Closing(desk: desk, face: face)
        closing.toggle(group: "social")
        closing.length = 1
        shot("close-now-picked", NSSize(width: 640, height: 720), ClosePage(closing: closing).glowing())
        closing.close()
        model.edit("social")
        shot("limits-shut", home, HomeView())
        shot("wall-shut", NSSize(width: 860, height: 640), WallView(app: "mac:com.apple.MobileSMS") {})
    }
}
