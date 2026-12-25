import AppKit
import Security
import Shared
import SwiftUI

/// What there is to say about updating.
struct UpdateState {
    /// The newer version, or this one right after it was put in.
    var newer: Newer?
    var fresh = false
    /// How much of it is here, in bytes, and how much there is. Null when it is not being fetched.
    var got: (done: Int64, all: Int64)?
    var opening = false
    var looking = false
    var problem: String?
    var waiting: Bool { newer != nil && !fresh }
}

/// Looks whether there is a newer version, and puts it in the place of this one when asked.
@MainActor
final class Updates {
    enum Problem: Error { case nothing, other, place }

    private let model: Model
    private var looked = Date.distantPast
    private var download: URLSessionDownloadTask?
    static let mine = Bundle.main.object(forInfoDictionaryKey: "CFBundleShortVersionString") as? String ?? ""
    /// Somewhere else in tests.
    private var place: String { model.notes.string(forKey: "news place") ?? News.shared.PLACE }

    init(_ model: Model) {
        self.model = model
        let before = model.notes.string(forKey: "version"), text = model.notes.string(forKey: "news") ?? ""
        model.notes.set(Updates.mine, forKey: "version")
        if let before, before != Updates.mine, let news = News.shared.newer(text: text, device: "mac", mine: before), news.version == Updates.mine {
            model.update = UpdateState(newer: news, fresh: true)
        } else { model.update = UpdateState(newer: News.shared.newer(text: text, device: "mac", mine: Updates.mine)) }
    }

    /// Asks GitHub, unless that was done in the last hour.
    func look(again: Bool = false) {
        guard !model.update.looking, again || Date().timeIntervalSince(looked) >= Double(News.shared.OFTEN) / 1000, let url = URL(string: place + "/goose.json") else { return }
        looked = Date()
        model.update.looking = true
        job {
            let answer = try? await URLSession.shared.data(for: URLRequest(url: url, cachePolicy: .reloadIgnoringLocalCacheData, timeoutInterval: 20))
            self.model.update.looking = false
            // Once there is a connection again, it should not take an hour.
            guard let answer else { self.looked = Date().addingTimeInterval(60 - Double(News.shared.OFTEN) / 1000); return }
            guard (answer.1 as? HTTPURLResponse)?.statusCode == 200 else { return }
            let text = String(decoding: answer.0, as: UTF8.self)
            self.model.notes.set(text, forKey: "news")
            guard let newer = News.shared.newer(text: text, device: "mac", mine: Updates.mine) else { return }
            self.model.update.newer = newer
            self.model.update.fresh = false
            log("newer \(newer.version)")
        }
    }

    func get() {
        guard model.update.got == nil, !model.update.opening, let url = URL(string: place + "/goose-mac.zip") else { return }
        model.update.problem = nil
        model.update.got = (0, 0)
        job {
            do {
                let zip = try await self.fetch(url)
                self.model.update.got = nil
                self.model.update.opening = true
                try await Updates.replace(with: zip)
                log("replaced")
                self.startAgain()
            } catch {
                log("update: \(error)")
                let stopped = (error as? URLError)?.code == .cancelled
                self.model.update.got = nil
                self.model.update.opening = false
                self.model.update.problem = stopped ? nil : error is URLError || error as? Problem == .nothing ? "It did not arrive. Check the connection and try again."
                    : error as? Problem == .other ? "What arrived was not signed by the same person, so it was thrown away." : "It could not be put in the place of this one. The install line in the readme can."
            }
        }
    }

    func stop() { download?.cancel() }

    private func fetch(_ url: URL) async throws -> URL {
        let to = FileManager.default.temporaryDirectory.appendingPathComponent("goose-\(UUID().uuidString).zip")
        let counting = job {
            while !stopped() {
                try? await later(0.2)
                if let download = self.download, self.model.update.got != nil { self.model.update.got = (download.countOfBytesReceived, max(0, download.countOfBytesExpectedToReceive)) }
            }
        }
        defer { counting.cancel(); download = nil }
        return try await withCheckedThrowingContinuation { back in
            download = URLSession.shared.downloadTask(with: url) { file, answer, problem in
                // The file is gone once this returns.
                guard let file, (answer as? HTTPURLResponse)?.statusCode == 200 else { return back.resume(throwing: problem ?? Problem.nothing) }
                do { try FileManager.default.moveItem(at: file, to: to); back.resume(returning: to) } catch { back.resume(throwing: Problem.place) }
            }
            download!.resume()
        }
    }

    private nonisolated static func replace(with zip: URL) async throws {
        try await withCheckedThrowingContinuation { (back: CheckedContinuation<Void, Error>) in
            DispatchQueue.global(qos: .userInitiated).async {
                do {
                    let files = FileManager.default, mine = Bundle.main.bundleURL
                    // On the same disk, so it changes places at once and there is never half an app.
                    guard let work = try? files.url(for: .itemReplacementDirectory, in: .userDomainMask, appropriateFor: mine, create: true) else { throw Problem.place }
                    defer { try? files.removeItem(at: work); try? files.removeItem(at: zip) }
                    tell("/usr/bin/ditto", "-x", "-k", zip.path, work.path)
                    let new = work.appendingPathComponent("Goose.app")
                    guard files.fileExists(atPath: new.path) else { throw Problem.nothing }
                    guard signedLikeThis(new) else { throw Problem.other }
                    do { _ = try files.replaceItemAt(mine, withItemAt: new) } catch { log("replace: \(error)"); throw Problem.place }
                    back.resume()
                } catch { back.resume(throwing: error) }
            }
        }
    }

    /// Whether [app] is whole, and signed with the same certificate as the one that is running. macOS asks everything again otherwise.
    private nonisolated static func signedLikeThis(_ app: URL) -> Bool {
        var me: SecCode?, still: SecStaticCode?, rule: SecRequirement?, new: SecStaticCode?
        guard SecCodeCopySelf([], &me) == errSecSuccess, let me, SecCodeCopyStaticCode(me, [], &still) == errSecSuccess, let still,
              SecCodeCopyDesignatedRequirement(still, [], &rule) == errSecSuccess, let rule,
              SecStaticCodeCreateWithPath(app as CFURL, [], &new) == errSecSuccess, let new else { return false }
        return SecStaticCodeCheckValidity(new, SecCSFlags(rawValue: kSecCSCheckAllArchitectures | kSecCSStrictValidate), rule) == errSecSuccess
    }

    private func startAgain() {
        // macOS starts it again by itself, and at once when asked. Otherwise something has to wait until this one is gone.
        if Stay.kept { tell("/bin/launchctl", "kickstart", "-k", "gui/\(getuid())/\(Stay.name)") }
        let process = Process()
        process.executableURL = URL(fileURLWithPath: "/bin/sh")
        process.arguments = ["-c", "while kill -0 \(getpid()) 2>/dev/null; do sleep 0.2; done; open \"$0\"", Bundle.main.bundlePath]
        try? process.run()
        NSApp.terminate(nil)
    }
}

/// At the bottom of the panel.
struct UpdateLine: View {
    @EnvironmentObject private var model: Model
    let more: () -> Void

    var body: some View {
        let old = model.face.tooOld()
        if let title = old != nil ? Server.shared.UPDATE : model.update.waiting ? model.update.newer.map({ "\($0.version) is ready" }) : nil {
            HStack(spacing: 10) {
                Icon(glyph: .down, size: 15).frame(width: 32, height: 32).background(.white.opacity(0.07), in: Circle())
                VStack(alignment: .leading, spacing: 0) { Text(title).strong(); Text(old ?? model.update.newer?.line ?? "").muted(13) }.lineLimit(1)
                Spacer(minLength: 0)
                Button { more(); model.update.waiting ? model.updates?.get() : model.updates?.look(again: true) } label: { Text("Update").strong(14, Ink.page).padding(.horizontal, 14).frame(height: 34).background(Ink.text, in: RoundedRectangle(cornerRadius: 10)) }.buttonStyle(Press())
            }.padding(.leading, 14).padding([.trailing, .vertical], 12).background(Ink.raised, in: RoundedRectangle(cornerRadius: 14))
        }
    }
}

/// At the top of Settings.
struct UpdateCard: View {
    @EnvironmentObject private var model: Model

    var body: some View {
        let update = model.update
        if model.face.tooOld() != nil, !update.waiting {
            HStack(spacing: 14) {
                VStack(alignment: .leading, spacing: 1) { Text(Server.shared.UPDATE).strong(); Text("The new version can take a few minutes to show up here.").muted() }
                Spacer()
                WideButton(text: update.looking ? "Looking" : "Look again", main: false) { model.updates?.look(again: true) }
            }.padding(16).card()
        } else if let newer = update.newer {
            VStack(alignment: .leading, spacing: 0) {
                HStack(spacing: 16) {
                    Image(nsImage: NSApp.applicationIconImage).resizable().frame(width: 60, height: 60).padding(-4).accessibilityHidden(true)
                    VStack(alignment: .leading, spacing: 3) {
                        Text(newer.version).headline(26) + Text(update.fresh ? " is in" : " is ready").headline(26, Ink.muted)
                        Text(update.fresh ? "Your limits kept working" : "You have \(Updates.mine)").muted()
                    }
                    Spacer()
                    if update.fresh { Icon(glyph: .check, color: Ink.mint).accessibilityLabel("Updated") }
                    else if update.got != nil { TextButton(text: "Stop") { model.updates?.stop() } }
                    else if !update.opening { WideButton(text: "Update") { model.updates?.get() } }
                }
                if !newer.news.isEmpty {
                    VStack(alignment: .leading, spacing: 8) {
                        ForEach(newer.news, id: \.self) { line in
                            HStack(alignment: .firstTextBaseline, spacing: 12) { Circle().fill(Ink.muted).frame(width: 5, height: 5).offset(y: -3); Text(line).plain(15) }
                        }
                    }.padding(.top, 18)
                }
                if update.got != nil || update.opening {
                    let part = update.opening ? 1 : update.got!.all == 0 ? 0 : Double(update.got!.done) / Double(update.got!.all)
                    GeometryReader { size in Capsule().fill(Ink.text).frame(width: size.size.width * part) }.frame(height: 6).background(Ink.raised, in: Capsule()).padding(.top, 20)
                    Text(update.opening ? "Goose closes for a moment and comes back by itself." : "Getting it").muted().padding(.top, 10)
                }
                if let problem = update.problem { Text(problem).plain(15).padding(.top, 16) }
            }.padding(.horizontal, 24).padding(.vertical, 22).frame(maxWidth: .infinity, alignment: .leading).card()
        }
    }
}
