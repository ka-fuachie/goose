import AppKit

/// Asks browsers which page they are on, and can send them to another. macOS asks once for each browser whether that is fine.
final class Browsers {
    enum Permission { case allowed, denied, unasked, closed }
    struct Page {
        let window: Int
        let frame: CGRect
        let address: String
    }

    private static let chrome = ["com.microsoft.edgemac", "com.google.Chrome", "com.brave.Browser", "com.vivaldi.Vivaldi", "com.operasoftware.Opera", "company.thebrowser.Browser", "org.chromium.Chromium",
                                 "com.microsoft.edgemac.Beta", "com.microsoft.edgemac.Dev", "com.microsoft.edgemac.Canary", "com.google.Chrome.beta", "com.google.Chrome.dev", "com.google.Chrome.canary", "com.google.chrome.for.testing"]
    private static let safari = ["com.apple.Safari", "com.apple.SafariTechnologyPreview"]
    /// These do not say where they are.
    private static let silent = ["org.mozilla.firefox", "org.mozilla.firefoxdeveloperedition", "app.zen-browser.zen", "com.duckduckgo.macos.browser", "com.kagi.kagimacOS"]

    static func has(_ id: String) -> Bool { chrome.contains(id) || safari.contains(id) }
    static func isSilent(_ id: String) -> Bool { silent.contains(id) }
    static var installed: [String] { (chrome + safari).filter { NSWorkspace.shared.urlForApplication(withBundleIdentifier: $0) != nil } }
    static var installedSilent: [String] { silent.filter { NSWorkspace.shared.urlForApplication(withBundleIdentifier: $0) != nil } }

    /// Browsers can take a while to answer, so nothing waits for them on the main thread.
    private let queue = DispatchQueue(label: "browsers", qos: .userInitiated)
    private var scripts: [String: NSAppleScript] = [:]
    /// Those that macOS lets it ask.
    private var allowed: Set<String> = []

    private func run(_ source: String, keep: Bool) -> (answer: NSAppleEventDescriptor?, late: Bool) {
        let script = scripts[source] ?? NSAppleScript(source: source)
        if keep { scripts[source] = script }
        var problem: NSDictionary?
        let answer = script?.executeAndReturnError(&problem)
        if let problem { log("browser: \(problem[NSAppleScript.errorNumber] ?? "") \(problem[NSAppleScript.errorMessage] ?? "")") }
        return (problem == nil ? answer : nil, problem?[NSAppleScript.errorNumber] as? Int == errAETimeout)
    }

    /// The windows of [id] with the page in front in each, from front to back. Null when it does not say, and then whether it was only too late.
    func pages(_ id: String, then: @escaping @MainActor ([Page]?, Bool) -> Void) {
        let tab = Browsers.safari.contains(id) ? "current tab" : "active tab"
        queue.async {
            // The question below gives up after two seconds, and what macOS asks the user would go away with it. This waits for them.
            if !self.allowed.contains(id), Browsers.permission(id, ask: true) == .allowed { self.allowed.insert(id) }
            let (answer, late) = self.run("""
            with timeout of 2 seconds
              tell application id "\(id)" to return {id of windows, bounds of windows, URL of \(tab) of windows}
            end timeout
            """, keep: true)
            var pages: [Page]?
            if let answer, answer.numberOfItems == 3, let ids = answer.atIndex(1), let frames = answer.atIndex(2), let addresses = answer.atIndex(3) {
                pages = (0..<ids.numberOfItems).map { index in
                    let frame = frames.atIndex(index + 1), sides = (1...4).map { CGFloat(frame?.atIndex($0)?.int32Value ?? 0) }
                    return Page(window: Int(ids.atIndex(index + 1)?.stringValue ?? "") ?? Int(ids.atIndex(index + 1)?.int32Value ?? 0),
                                frame: CGRect(x: sides[0], y: sides[1], width: sides[2] - sides[0], height: sides[3] - sides[1]), address: addresses.atIndex(index + 1)?.stringValue ?? "")
                }
            }
            DispatchQueue.main.async { [pages] in MainActor.assumeIsolated { then(pages, late) } }
        }
    }

    func send(_ id: String, window: Int, to address: String) {
        let tab = Browsers.safari.contains(id) ? "current tab" : "active tab"
        queue.async { _ = self.run("with timeout of 3 seconds\ntell application id \"\(id)\" to set URL of \(tab) of window id \(window) to \"\(address)\"\nend timeout", keep: false) }
    }

    /// Whether [id] may be asked. With [ask], macOS puts the question to the user, and this waits for the answer.
    static func permission(_ id: String, ask: Bool) -> Permission {
        var target = AEAddressDesc()
        let made = id.data(using: .utf8)!.withUnsafeBytes { AECreateDesc(typeApplicationBundleID, $0.baseAddress, $0.count, &target) }
        guard made == noErr else { return .closed }
        defer { AEDisposeDesc(&target) }
        switch AEDeterminePermissionToAutomateTarget(&target, typeWildCard, typeWildCard, ask) {
        case noErr: return .allowed
        case OSStatus(errAEEventNotPermitted): return .denied
        case OSStatus(procNotFound): return .closed
        default: return .unasked
        }
    }
}
