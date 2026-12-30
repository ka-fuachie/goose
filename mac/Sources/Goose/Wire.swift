import Foundation
import Shared

/// Keeps this Mac and the other devices in step, for as long as it is part of a home.
@MainActor
final class Wire {
    enum Problem: Error { case gone, refused, old, unreachable }

    private let model: Model
    private var desk: Desk { model.desk }
    private var staying: Job?
    private var token: String?
    private var awake = true
    private var soon: Job?
    private var growing: Job?
    private var busy = false
    private var again = false
    /// Offered since this started.
    private var offered = false
    private(set) var online = false { didSet { if online != oldValue { model.changed() } } }
    private let session: URLSession = {
        let options = URLSessionConfiguration.ephemeral
        options.timeoutIntervalForRequest = 30
        options.waitsForConnectivity = false
        return URLSession(configuration: options)
    }()

    init(_ model: Model) {
        self.model = model
        desk.onNews = { [weak self] now in MainActor.assumeIsolated { now.boolValue ? self?.send() : self?.sendLater() } }
        settle()
    }

    func awake(_ on: Bool) {
        guard on != awake else { return }
        awake = on
        // The last use ends as the Mac goes to sleep, so that still has to go out.
        if !on { job { try? await self.exchange() } }
        settle()
    }

    /// Starts or stops staying connected, when that changed.
    func settle() {
        let wanted = awake ? desk.home?.token : nil
        guard wanted != token else { return }
        token = wanted
        staying?.cancel()
        online = false
        if wanted != nil { staying = job { await self.stay() } }
    }

    private func sendLater() {
        guard growing == nil else { return }
        growing = job {
            try? await later(10)
            self.growing = nil
            self.send()
        }
    }

    private func send() {
        guard token != nil, soon == nil else { return }
        soon = job {
            try? await later(0.15)
            self.soon = nil
            do { try await self.exchange() } catch { self.failed(error) }
        }
    }

    private func failed(_ error: Error) {
        log("wire: \(error)")
        if case Problem.gone = error {
            desk.leave()
            settle()
            model.changed()
        } else {
            online = false
            if case Problem.old = error, desk.home?.old == nil {
                desk.tooOld(yes: true)
                model.changed()
                model.updates?.look(again: true)
            }
        }
    }

    /// Connects, and connects again whenever that breaks.
    private func stay() async {
        var wait = 1.0
        while !stopped(), let home = desk.home {
            var request = URLRequest(url: URL(string: home.server.replacingOccurrences(of: "http", with: "ws", options: .anchored) + "/live")!)
            request.setValue("Bearer \(home.token)", forHTTPHeaderField: "Authorization")
            request.setValue("\(Server.shared.SPEAKS)", forHTTPHeaderField: Server.shared.HEADER)
            let socket = session.webSocketTask(with: request)
            socket.resume()
            let pings = job {
                while !stopped() {
                    try? await later(45)
                    socket.sendPing { if $0 != nil { socket.cancel() } }
                }
            }
            do {
                try await exchange()
                online = true
                wait = 1
                desk.tooOld(yes: false)
                try await settleIn()
                while true {
                    _ = try await socket.receive()
                    try await exchange()
                    online = true
                }
            } catch {
                if socket.closeCode.rawValue == 4001 || (socket.response as? HTTPURLResponse)?.statusCode == 401 { failed(Problem.gone) } else { failed(error) }
            }
            pings.cancel()
            socket.cancel()
            guard desk.home != nil, !stopped() else { return }
            // Only an update helps when this one is too old, so there is no hurry.
            try? await later(desk.home?.old == nil ? wait : 300)
            wait = min(wait * 2, 30)
        }
    }

    /// Sends what is new here and takes what is new elsewhere, until both sides have it all.
    private func exchange() async throws {
        if busy {
            again = true
            return
        }
        busy = true
        defer { busy = false }
        repeat {
            again = false
            for device in desk.due() {
                _ = try await call("DELETE", "/devices/\(device)")
                desk.removed(device: device)
                settle()
            }
            var more = true, rounds = 0
            let decided = desk.decided
            while more, rounds < 200, let home = desk.home {
                rounds += 1
                let asked = Date()
                let answer = String(decoding: try await call("POST", "/sync", Data(desk.ask().utf8)), as: UTF8.self)
                guard desk.home?.token == home.token else { return }
                more = try desk.answer(text: answer)
                if Date().timeIntervalSince(asked) < 3 { model.here.agree(desk.serverTime) }
            }
            // Something was closed or opened on another device. An app without a limit is only looked at twice a minute otherwise.
            if desk.decided != decided { model.watch?.again() }
            model.changed()
            await icons()
        } while again
    }

    /// What does not have to be there at once: names of the devices, and the apps on each of them.
    private func settleIn() async throws {
        await lookAgain()
        guard !offered else { return }
        offered = true
        let apps = model.face.names
        let icons = await Job.detachedIcons(Array(apps.keys))
        var about: [String: About] = [:]
        let known = desk.offered
        for (app, name) in apps {
            let icon = icons[app]
            if let icon, !known.contains(icon.hash) { _ = try await call("PUT", "/icons/\(icon.hash)", icon.png, type: "image/png") }
            about[app] = About(name: name, icon: icon?.hash)
        }
        desk.offer(apps: about)
    }

    private func icons() async {
        for hash in Set(desk.elsewhere().compactMap(\.icon)) where !model.pictures.has(hash) {
            guard let png = try? await call("GET", "/icons/\(hash)"), Shelf.hash(png) == hash else { continue }
            model.pictures.keep(png, hash)
        }
    }

    private func call(_ method: String, _ path: String, _ body: Data? = nil, type: String = "application/json", server: String? = nil, token: String? = nil) async throws -> Data {
        guard let base = server ?? desk.home?.server, let url = URL(string: base + path) else { throw Problem.unreachable }
        var request = URLRequest(url: url)
        request.httpMethod = method
        request.setValue("\(Server.shared.SPEAKS)", forHTTPHeaderField: Server.shared.HEADER)
        request.httpBody = body
        if body != nil { request.setValue(type, forHTTPHeaderField: "Content-Type") }
        if server == nil, let home = desk.home { request.setValue("Bearer \(home.token)", forHTTPHeaderField: "Authorization") }
        let (data, answer) = try await session.data(for: request)
        switch (answer as? HTTPURLResponse)?.statusCode ?? 0 {
        case 200..<300: return data
        case 401: throw server == nil ? Problem.gone : Problem.refused
        case 403: throw Problem.refused
        case Int(Server.shared.TOO_OLD): throw Problem.old
        case let code:
            log("\(method) \(path) said \(code): \(String(decoding: data.prefix(200), as: UTF8.self))")
            throw Problem.unreachable
        }
    }

    // What the devices page does.

    /// Returns what went wrong, or null.
    func join(_ server: String, _ how: String, _ secret: String) async -> String? {
        let given = (Host.current().localizedName ?? "").trimmingCharacters(in: .whitespacesAndNewlines), name = given.isEmpty ? "Mac" : String(given.prefix(60))
        do {
            let answer = String(decoding: try await call("POST", "/join", Data(desk.joining(name: name, how: how, secret: secret).utf8), server: server), as: UTF8.self)
            offered = false
            guard desk.joined(server: server, answer: answer) else { throw Problem.unreachable }
            log("joined")
            settle()
            model.changed()
            return nil
        } catch Problem.refused { return how == "code" ? "That code does not work any more. Ask for a new one." : "The server does not know that link." }
        catch Problem.old { return Server.shared.JOIN_TOO_OLD }
        catch { log("could not join: \(error)"); return "\(URL(string: server)?.host() ?? "Your server") did not answer." }
    }

    func lookAgain() async {
        guard let answer = try? await call("GET", "/devices") else { return }
        try? desk.devices(answer: String(decoding: answer, as: UTF8.self))
        model.changed()
    }

    /// A code for another device, and until when it works.
    func code() async -> Code? {
        guard let answer = try? await call("POST", "/code", Data("{}".utf8)) else { return nil }
        return desk.code(answer: String(decoding: answer, as: UTF8.self))
    }
}

extension Job {
    static func detachedIcons(_ apps: [String]) async -> [String: (hash: String, png: Data)] {
        await withCheckedContinuation { back in
            DispatchQueue.global(qos: .utility).async {
                var all: [String: (hash: String, png: Data)] = [:]
                for app in apps { all[app] = Shelf.icon(app) }
                back.resume(returning: all)
            }
        }
    }
}
