import AppKit
import IOKit.pwr_mgt

/// What can be seen on the screens.
enum Eyes {
    struct Sight {
        let app: NSRunningApplication
        /// In front, so what is typed goes there.
        let front: Bool
        /// The windows of it that show for at least half.
        let frames: [CGRect]
    }

    /// The app in front, and others of which at least half a window shows.
    static func look() -> [Sight] {
        let front = NSWorkspace.shared.frontmostApplication
        let list = CGWindowListCopyWindowInfo([.optionOnScreenOnly, .excludeDesktopElements], kCGNullWindowID) as? [[String: Any]] ?? []
        var covered: [CGRect] = []
        var frames: [pid_t: [CGRect]] = [:]
        var order: [pid_t] = []
        for window in list {
            guard window[kCGWindowLayer as String] as? Int == 0, (window[kCGWindowAlpha as String] as? Double ?? 1) > 0.3,
                  let pid = window[kCGWindowOwnerPID as String] as? pid_t, let bounds = window[kCGWindowBounds as String] as? NSDictionary,
                  let frame = CGRect(dictionaryRepresentation: bounds), frame.width >= 200, frame.height >= 150 else { continue }
            if shows(frame, under: covered) >= 0.5 {
                if frames[pid] == nil { order.append(pid) }
                frames[pid, default: []].append(frame)
            }
            covered.append(frame)
        }
        var sights = order.compactMap { pid -> Sight? in
            guard let app = NSRunningApplication(processIdentifier: pid), counts(app) else { return nil }
            return Sight(app: app, front: pid == front?.processIdentifier, frames: frames[pid]!)
        }
        if let front, counts(front), !sights.contains(where: \.front) { sights.insert(Sight(app: front, front: true, frames: []), at: 0) }
        return sights
    }

    /// The screen that the app in front is on.
    static func screen() -> NSScreen? {
        // macOS counts from the top of the first screen, and windows from its bottom.
        guard let frame = look().first(where: \.front)?.frames.first, let first = NSScreen.screens.first else { return nil }
        let middle = CGPoint(x: frame.midX, y: first.frame.maxY - frame.midY)
        return NSScreen.screens.first { $0.frame.contains(middle) }
    }

    /// Apps that someone opened, and not this one or parts of macOS.
    private static func counts(_ app: NSRunningApplication) -> Bool {
        app.activationPolicy == .regular && app.processIdentifier != getpid() && app.bundleIdentifier != nil && !app.isHidden
    }

    /// How much of [frame] is not behind any of [covered], by looking at a hundred spots in it.
    static func shows(_ frame: CGRect, under covered: [CGRect]) -> Double {
        var seen = 0
        for row in 0..<10 { for column in 0..<10 {
            let spot = CGPoint(x: frame.minX + frame.width * (CGFloat(column) + 0.5) / 10, y: frame.minY + frame.height * (CGFloat(row) + 0.5) / 10)
            if !covered.contains(where: { $0.contains(spot) }) { seen += 1 }
        } }
        return Double(seen) / 100
    }

    /// Nobody has touched it for five minutes, and nothing is playing that keeps the screen on.
    static func away() -> Bool {
        let quiet = CGEventSource.secondsSinceLastEventType(.combinedSessionState, eventType: CGEventType(rawValue: ~0)!)
        guard quiet > 5 * 60 else { return false }
        var states: Unmanaged<CFDictionary>?
        guard IOPMCopyAssertionsStatus(&states) == kIOReturnSuccess, let all = states?.takeRetainedValue() as? [String: Int] else { return true }
        return (all[kIOPMAssertionTypePreventUserIdleDisplaySleep as String] ?? 0) == 0 && (all["NoDisplaySleepAssertion"] ?? 0) == 0
    }
}
