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
            AppIcon(app: app, size: 72, closed: wall.closed)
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
                else { RoundButton(glyph: .play, name: "Start", size: 46, fill: Ink.text, ink: Ink.page) { model.act { $0.face.go() } } }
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

/// Says that something closes in a minute, in the corner, without getting in the way.
@MainActor
final class Warning {
    private let panel: Panel

    init(_ model: Model, _ app: String) {
        panel = Panel(WarningView(app: app, until: Date().addingTimeInterval(60)).environmentObject(model).environmentObject(model.pictures))
        panel.ignoresMouseEvents = true
        let size = panel.contentView!.fittingSize, screen = (NSScreen.main ?? NSScreen.screens[0]).visibleFrame
        panel.setFrame(NSRect(x: screen.maxX - size.width - 14, y: screen.maxY - size.height - 14, width: size.width, height: size.height), display: true)
        panel.orderFrontRegardless()
    }

    func close() { panel.orderOut(nil) }
}

struct WarningView: View {
    @EnvironmentObject private var model: Model
    let app: String
    let until: Date

    var body: some View {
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
