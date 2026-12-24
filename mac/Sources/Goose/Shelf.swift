import AppKit
import CryptoKit
import Shared

let macApp = "mac:"

/// Never closed: the way out of anything, the phone and the clock.
let alwaysOpen: Set<String> = Set(["com.apple.finder", "com.apple.systempreferences", "com.apple.clock", "com.apple.mobilephone"]
    .filter { NSWorkspace.shared.urlForApplication(withBundleIdentifier: $0) != nil }.map { macApp + $0 })

/// The apps on this Mac.
enum Shelf {
    /// By id, with their names. Reads a hundred or so small files, so not from the main thread.
    static func apps() -> [String: String] {
        let files = FileManager.default
        var found = ["/System/Library/CoreServices/Finder.app"]
        for folder in ["/Applications", "/System/Applications", NSHomeDirectory() + "/Applications"] {
            for item in (try? files.contentsOfDirectory(atPath: folder)) ?? [] {
                let path = "\(folder)/\(item)"
                if item.hasSuffix(".app") { found.append(path) }
                else if !item.hasPrefix("."), let inner = try? files.contentsOfDirectory(atPath: path) { found += inner.filter { $0.hasSuffix(".app") }.map { "\(path)/\($0)" } }
            }
        }
        // Safari is somewhere else and only looks as if it were in Applications.
        if let safari = NSWorkspace.shared.urlForApplication(withBundleIdentifier: "com.apple.Safari") { found.append(safari.path) }
        var apps: [String: String] = [:]
        for path in found {
            guard let bundle = Bundle(path: path), let id = bundle.bundleIdentifier, id != Bundle.main.bundleIdentifier else { continue }
            let hidden = (bundle.infoDictionary?["LSUIElement"] as? NSNumber)?.boolValue ?? false
            if hidden || bundle.infoDictionary?["LSBackgroundOnly"] != nil { continue }
            let name = files.displayName(atPath: path)
            apps[macApp + id] = name.hasSuffix(".app") ? String(name.dropLast(4)) : name
        }
        return apps
    }

    /// The icon as other devices get it, and what it is called there.
    static func icon(_ app: String) -> (hash: String, png: Data)? {
        guard let url = NSWorkspace.shared.urlForApplication(withBundleIdentifier: String(app.dropFirst(macApp.count))) else { return nil }
        guard let png = small(NSWorkspace.shared.icon(forFile: url.path), 128), png.count <= 64 * 1024 else { return nil }
        return (hash(png), png)
    }

    static func hash(_ data: Data) -> String { SHA256.hash(data: data).map { String(format: "%02x", $0) }.joined() }

    static func small(_ image: NSImage, _ size: Int) -> Data? {
        guard let page = NSBitmapImageRep(bitmapDataPlanes: nil, pixelsWide: size, pixelsHigh: size, bitsPerSample: 8, samplesPerPixel: 4, hasAlpha: true, isPlanar: false, colorSpaceName: .deviceRGB, bytesPerRow: 0, bitsPerPixel: 0) else { return nil }
        NSGraphicsContext.saveGraphicsState()
        defer { NSGraphicsContext.restoreGraphicsState() }
        NSGraphicsContext.current = NSGraphicsContext(bitmapImageRep: page)
        NSGraphicsContext.current?.imageInterpolation = .high
        image.draw(in: NSRect(x: 0, y: 0, width: size, height: size))
        return page.representation(using: .png, properties: [:])
    }
}

/// Pictures of apps and websites, from wherever they are.
@MainActor
final class Pictures: ObservableObject {
    /// Goes up when another one has arrived.
    @Published private(set) var version = 0
    private var kept: [String: NSImage] = [:]
    private var tried: Set<String> = []
    private let folder: URL
    private let online: Bool

    init(_ folder: URL, online: Bool) {
        self.folder = folder
        self.online = online
        try? FileManager.default.createDirectory(at: folder, withIntermediateDirectories: true)
    }

    func icon(_ app: String, hash: String?, site: String?) -> NSImage? {
        if let image = kept[app] { return image }
        var image: NSImage?
        if app.hasPrefix(macApp), let url = NSWorkspace.shared.urlForApplication(withBundleIdentifier: String(app.dropFirst(macApp.count))) { image = NSWorkspace.shared.icon(forFile: url.path) }
        if image == nil, let hash { image = NSImage(contentsOf: file(hash)) }
        if image == nil, let site {
            image = NSImage(contentsOf: file(site))
            if image == nil { find(site) }
        }
        if let image { kept[app] = image }
        return image
    }

    func file(_ name: String) -> URL { folder.appendingPathComponent(name.replacingOccurrences(of: "/", with: "") + ".png") }
    func has(_ name: String) -> Bool { FileManager.default.fileExists(atPath: file(name).path) }

    func keep(_ png: Data, _ name: String) {
        try? png.write(to: file(name), options: .atomic)
        version += 1
    }

    /// Gets the icon of a website from the website itself, one time.
    private func find(_ host: String) {
        guard online, tried.insert(host).inserted else { return }
        job {
            var best: NSImage?
            for start in ["https://\(host)/", "https://www.\(host)/"] where best == nil {
                guard let (page, at) = await Pictures.read(start, 600_000) else { continue }
                let links = IconLinksKt.iconsIn(page: String(decoding: page, as: UTF8.self), address: at.absoluteString)
                for link in links.prefix(3) + [URL(string: "/favicon.ico", relativeTo: at)!.absoluteString] {
                    guard let (data, _) = await Pictures.read(link, 1_000_000), let image = NSImage(data: data), let wide = image.representations.map(\.pixelsWide).max() else { continue }
                    if wide > best?.representations.map(\.pixelsWide).max() ?? 0 { best = image }
                    if wide >= 96 { break }
                }
            }
            if let best, let png = Shelf.small(best, 128) { self.keep(png, host) }
        }
    }

    private static func read(_ address: String, _ most: Int) async -> (Data, URL)? {
        guard let url = URL(string: address) else { return nil }
        var request = URLRequest(url: url, timeoutInterval: 8)
        request.setValue("Mozilla/5.0 (Macintosh) Goose", forHTTPHeaderField: "User-Agent")
        guard let (data, answer) = try? await URLSession.shared.data(for: request), (answer as? HTTPURLResponse)?.statusCode == 200 else { return nil }
        return (data.prefix(most), answer.url ?? url)
    }
}
