import AppKit
import Network
import Shared

/// Serves the block page to browsers on this Mac, and to nothing outside it. The address holds a random key, because any other app here could ask too.
@MainActor
final class Pages {
    private static let port: UInt16 = 46673
    private let model: Model
    private let key = UUID().uuidString.replacingOccurrences(of: "-", with: "").lowercased()
    private var listener: NWListener?
    private var ready = false

    init(_ model: Model) {
        self.model = model
        open()
    }

    private func open() {
        let options = NWParameters.tcp
        options.requiredLocalEndpoint = .hostPort(host: "127.0.0.1", port: NWEndpoint.Port(rawValue: Pages.port)!)
        options.allowLocalEndpointReuse = true
        guard let made = try? NWListener(using: options) else { return }
        listener = made
        made.stateUpdateHandler = { [weak self] state in MainActor.assumeIsolated {
            guard let self else { return }
            log("pages \(state)")
            if case .ready = state { self.ready = true }
            if case .failed = state {
                self.ready = false
                made.cancel()
                DispatchQueue.main.asyncAfter(deadline: .now() + 5) { [weak self] in MainActor.assumeIsolated { self?.open() } }
            }
        } }
        made.newConnectionHandler = { [weak self] client in MainActor.assumeIsolated {
            client.start(queue: .main)
            self?.listen(client, Data())
        } }
        made.start(queue: .main)
    }

    /// Where a browser finds the page about [app], which it had open at [host]. Null when it cannot be served.
    func address(_ app: String, _ host: String) -> String? {
        guard ready, let name = app.addingPercentEncoding(withAllowedCharacters: .alphanumerics) else { return nil }
        return "http://127.0.0.1:\(Pages.port)/\(key)/\(name)/\(host)"
    }

    private func listen(_ client: NWConnection, _ before: Data) {
        client.receive(minimumIncompleteLength: 1, maximumLength: 16_384) { [weak self] data, _, done, problem in MainActor.assumeIsolated {
            guard let self, let data, problem == nil, before.count < 32_768 else { return client.cancel() }
            let all = before + data
            guard all.range(of: Data("\r\n\r\n".utf8)) != nil else { return done ? client.cancel() : self.listen(client, all) }
            let first = String(decoding: all, as: UTF8.self).components(separatedBy: "\r\n")[0].components(separatedBy: " ")
            guard first.count == 3 else { return client.cancel() }
            let (code, type, body, keep) = self.reply(first[0], first[1])
            let head = "HTTP/1.1 \(code)\r\nContent-Type: \(type)\r\nContent-Length: \(body.count)\r\nCache-Control: \(keep ? "max-age=604800" : "no-store")\r\nX-Content-Type-Options: nosniff\r\nX-Frame-Options: DENY\r\nConnection: close\r\n\r\n"
            client.send(content: Data(head.utf8) + body, completion: .contentProcessed { _ in client.cancel() })
        } }
    }

    private func reply(_ method: String, _ path: String) -> (String, String, Data, Bool) {
        let parts = path.split(separator: "?")[0].split(separator: "/").map(String.init)
        if parts.count == 2, parts[0] == "fonts", ["geist_regular", "geist_medium", "newsreader"].contains(parts[1]), let font = try? Data(contentsOf: Fonts.file(parts[1])) { return ("200 OK", "font/ttf", font, true) }
        // A tab from before Goose restarted. It has nothing to say any more, so it says nothing.
        guard parts.count == 3 || parts.count == 4, parts[0] == key, let app = parts[1].removingPercentEncoding, let host = SitesKt.hostIn(text: parts[2]) else {
            return ("404 Not Found", "text/html; charset=utf-8", Data("<!doctype html><meta name=color-scheme content=dark><title>Closed</title><body style=\"background:#11100e\">".utf8), false)
        }
        switch (method, parts.count == 4 ? parts[3] : "") {
        case ("GET", ""): return ("200 OK", "text/html; charset=utf-8", Data(model.face.page(app: app, host: host).utf8), false)
        case ("POST", "start"): model.act { $0.face.go() }
        case ("POST", "pass"): model.act { _ = $0.desk.usePass() }
        default: return ("404 Not Found", "text/plain", Data(), false)
        }
        return ("204 No Content", "text/plain", Data(), false)
    }
}
