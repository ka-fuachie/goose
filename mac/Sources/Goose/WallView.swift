import AppKit
import Shared
import SwiftUI

/// What comes up in place of an app that is closed.
struct WallView: View {
    @EnvironmentObject private var model: Model
    let app: String
    let close: () -> Void

    var body: some View {
        // Looks again every second, with the timer of the model.
        let _ = model.now, wall = model.face.wall(app: app)
        VStack(spacing: 0) {
            Spacer()
            AppIcon(app: app, size: 72, closed: wall.closed, marks: true)
            Text(wall.quiet).headline(50, Ink.muted).padding(.top, 24)
            Text(wall.loud).headline(50)
            if let clock = wall.clock { Dots(text: clock, height: 80).padding(.top, 30) }
            starred(wall.why, 17).multilineTextAlignment(.center).fixedSize(horizontal: false, vertical: true).padding(.top, 28)
            HStack(spacing: 40) {
                VStack(alignment: .leading, spacing: 2) {
                    Text(wall.label).muted()
                    Text(wall.title).strong()
                    if !wall.next.isEmpty { Text(wall.next).muted() }
                }
                Spacer(minLength: 0)
                if wall.running { RoundButton(glyph: .right, name: "Back to the timer", size: 46, fill: Ink.text, ink: Ink.page) { close() } }
                else if !wall.tomorrow { RoundButton(glyph: .play, name: "Start", size: 46, fill: Ink.text, ink: Ink.page) { model.act { $0.face.go() } } }
            }.padding(.leading, 20).padding([.trailing, .vertical], 14).frame(width: 380).card().padding(.top, 30)
            HStack(spacing: 32) {
                if wall.closed {
                    TextButton(text: "Never mind", ink: Ink.text, action: close)
                    if let pass = wall.pass { TextButton(text: pass) { model.act { _ = $0.desk.usePass() }; launch() } }
                } else { TextButton(text: "Open \(wall.name)", ink: Ink.text) { launch() } }
            }.padding(.top, 22)
            Spacer()
        }
        .padding(40).frame(width: 860, height: 640).glowing().ignoresSafeArea()
        .overlay(alignment: .topTrailing) { IconButton(glyph: .cross, name: "Close", size: 14, action: close).padding(14).keyboardShortcut(.cancelAction) }
    }

    private func launch() {
        close()
        if let url = NSWorkspace.shared.urlForApplication(withBundleIdentifier: String(app.dropFirst(macApp.count))) { NSWorkspace.shared.openApplication(at: url, configuration: NSWorkspace.OpenConfiguration()) }
    }
}

/// Asks whether an app nobody ever sorted should count.
struct AskView: View {
    @EnvironmentObject private var model: Model
    let app: String
    /// With nothing when it was closed without an answer.
    let done: (Answer?) -> Void

    var body: some View {
        // Looks again every second, because it can open or close in the meantime.
        let _ = model.now
        if let question = model.face.question(app: app) {
            VStack(alignment: .leading, spacing: 0) {
                HStack(spacing: 16) {
                    AppIcon(app: app, size: 54)
                    VStack(alignment: .leading, spacing: 5) {
                        Text(question.title).headline(30).fixedSize(horizontal: false, vertical: true)
                        Text(question.brief).muted().fixedSize(horizontal: false, vertical: true)
                    }
                    Spacer(minLength: 0)
                }.padding(.trailing, 14)
                HStack(alignment: .top, spacing: 10) {
                    choice(.clock, "Let it count", question.count, .count)
                    choice(.unlock, "Leave it out", question.leave, .leave)
                }.padding(.top, 22).fixedSize(horizontal: false, vertical: true)
                TextButton(text: "It is essential, never close it") { done(.essential) }.frame(maxWidth: .infinity).padding(.top, 10).padding(.bottom, -8)
            }
            .padding(26).frame(width: 460)
            .background(LinearGradient(colors: [Color(red: 0x26 / 255, green: 0x23 / 255, blue: 0x1F / 255), Color(red: 0x18 / 255, green: 0x16 / 255, blue: 0x13 / 255)], startPoint: .top, endPoint: .bottom), in: RoundedRectangle(cornerRadius: 24))
            .overlay(RoundedRectangle(cornerRadius: 24).strokeBorder(LinearGradient(colors: [.white.opacity(0.1), .white.opacity(0.05)], startPoint: .top, endPoint: .bottom)))
            .overlay(alignment: .topTrailing) { IconButton(glyph: .cross, name: "Close", size: 12) { done(nil) }.padding(8) }
        } else { Color.clear.frame(width: 460, height: 1).onAppear { done(nil) } }
    }

    private func choice(_ glyph: Glyph, _ name: String, _ about: String, _ answer: Answer) -> some View {
        Button { done(answer) } label: {
            VStack(alignment: .leading, spacing: 12) {
                Icon(glyph: glyph, size: 15).frame(width: 34, height: 34).background(.white.opacity(0.07), in: Circle())
                VStack(alignment: .leading, spacing: 2) { Text(name).strong(16); Text(about).muted().fixedSize(horizontal: false, vertical: true) }
                Spacer(minLength: 0)
            }.padding(14).frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .topLeading).background(Ink.raised, in: RoundedRectangle(cornerRadius: 14))
        }.buttonStyle(Press())
    }
}

/// Says that something closes in a minute or less, in the corner, without getting in the way.
@MainActor
final class Warning {
    final class Ending: ObservableObject { @Published var until = Date() }
    private let panel: Panel
    private let model: Model
    private let app: String
    private let ending = Ending()

    init(_ model: Model, _ app: String) {
        self.model = model
        self.app = app
        panel = Panel(WarningView(app: app, ending: ending).environmentObject(model).environmentObject(model.pictures))
        refresh()
        panel.showInCorner()
    }

    /// What is really left, which another device can make shorter.
    func refresh() {
        guard let left = model.desk.status(app: app, now: model.desk.now())?.left else { return }
        let until = Date().addingTimeInterval(Double(left.int64Value) / 1000)
        if abs(until.timeIntervalSince(ending.until)) > 0.5 { ending.until = until }
    }

    func close() { panel.orderOut(nil) }
}

/// The same card with only words in it.
struct NoticeView: View {
    let title: String
    let line: String

    var body: some View {
        VStack(alignment: .leading, spacing: 1) { Text(title).strong(14); Text(line).muted(13) }
            .padding(.horizontal, 16).padding(.vertical, 12).background(Ink.page, in: RoundedRectangle(cornerRadius: 16)).overlay(RoundedRectangle(cornerRadius: 16).strokeBorder(.white.opacity(0.1)))
    }
}

struct WarningView: View {
    @EnvironmentObject private var model: Model
    let app: String
    @ObservedObject var ending: Warning.Ending

    var body: some View {
        let until = ending.until
        TimelineView(.periodic(from: until, by: 1)) { time in
            let left = max(0, Int64(until.timeIntervalSince(time.date) * 1000))
            HStack(spacing: 12) {
                AppIcon(app: app, size: 28)
                VStack(alignment: .leading, spacing: 1) { Text(model.face.name(app: app)).strong(14); Text("closes in").muted(13) }
                Dots(text: WordsKt.countdown(time: left), height: 20).padding(.leading, 10)
            }
            .padding(.horizontal, 16).padding(.vertical, 12).background(Ink.page, in: RoundedRectangle(cornerRadius: 16)).overlay(RoundedRectangle(cornerRadius: 16).strokeBorder(.white.opacity(0.1)))
        }
    }
}
