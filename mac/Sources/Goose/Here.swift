import AppKit
import Shared

/// What this Mac says about the time.
final class MacTime: SystemTime {
    var wall: Int64 { Int64(Date().timeIntervalSince1970 * 1000) }
    /// Goes on while the Mac sleeps, and cannot be changed in settings.
    var elapsed: Int64 { Int64(clock_gettime_nsec_np(CLOCK_MONOTONIC_RAW) / 1_000_000) }
    let boot: Int32 = {
        var size = 0
        sysctlbyname("kern.bootsessionuuid", nil, &size, nil, 0)
        var text = [CChar](repeating: 0, count: max(size, 1))
        sysctlbyname("kern.bootsessionuuid", &text, &size, nil, 0)
        return String(cString: text).utf8.reduce(Int32(17)) { $0 &* 31 &+ Int32($1) }
    }()
    /// Whether the network sets the clock, as far as is known. Something that is being drawn can ask this, so it never waits for the
    /// answer. Until there is one it is false, and then a clock that was changed by hand is not believed.
    private(set) var automatic = false
    private let asking = DispatchSource.makeTimerSource(queue: .global(qos: .utility))
    /// What the switch in System Settings says. macOS has no public way to ask, and none of the commands say it to a normal user.
    private static let network = dlopen("/System/Library/PrivateFrameworks/CoreTime.framework/CoreTime", RTLD_NOW)
        .flatMap { dlsym($0, "TMIsAutomaticTimeEnabled") }.map { unsafeBitCast($0, to: (@convention(c) () -> Bool).self) }

    /// Asks now and then, because it can be turned off.
    init() {
        asking.schedule(deadline: .now(), repeating: 30, leeway: .seconds(2))
        asking.setEventHandler { [weak self] in
            let said = MacTime.network?() ?? true
            DispatchQueue.main.async { self?.automatic = said }
        }
        asking.resume()
    }

    deinit { asking.cancel() }

    var zoneName: String { TimeZone.current.identifier }
}

/// The same for as long as nobody can say otherwise, whatever the clock in the menu bar shows.
final class Here: Computer, Zone {
    private let clock: Shared.Clock
    let fixed = alwaysOpen
    var local: any Zone { self }
    private var name = ""
    private var place = TimeZone.current

    init(_ notes: UserDefaults) {
        let saved = notes.string(forKey: "clock.zone").map { Anchor(boot: Int32(notes.integer(forKey: "clock.boot")), offset: Int64(notes.integer(forKey: "clock.offset")), zoneName: $0) }
        clock = Shared.Clock(system: MacTime(), saved: saved) { anchor in
            notes.set(Int(anchor.boot), forKey: "clock.boot")
            notes.set(Int(anchor.offset), forKey: "clock.offset")
            notes.set(anchor.zoneName, forKey: "clock.zone")
        }
    }

    func now() -> Int64 { clock.now() }
    func agree(_ time: Int64) { clock.agree(time: time) }
    func doNewId() -> String { UUID().uuidString.lowercased() }

    func ahead(time: Int64) -> Int64 {
        if clock.zoneName != name {
            name = clock.zoneName
            place = TimeZone(identifier: name) ?? .current
        }
        return Int64(place.secondsFromGMT(for: Date(timeIntervalSince1970: Double(time) / 1000))) * 1000
    }
}

/// Runs a command and gives what it said.
@discardableResult
func tell(_ command: String, _ words: String...) -> String? {
    let process = Process(), pipe = Pipe()
    process.executableURL = URL(fileURLWithPath: command)
    process.arguments = words
    process.standardOutput = pipe
    process.standardError = FileHandle.nullDevice
    guard (try? process.run()) != nil else { return nil }
    let said = pipe.fileHandleForReading.readDataToEndOfFile()
    process.waitUntilExit()
    return String(decoding: said, as: UTF8.self)
}
