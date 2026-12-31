import AppKit
import Shared
import SwiftUI

/// The icon in the menu bar and the panel under it.
@MainActor
final class Bar: NSObject {
    private let model: Model
    private let item = NSStatusBar.system.statusItem(withLength: NSStatusItem.variableLength)
    private var panel: Panel?
    private var outside: Any?
    private var drawn = ""

    init(_ model: Model) {
        self.model = model
        super.init()
        item.button?.target = self
        item.button?.action = #selector(press)
        item.button?.setAccessibilityTitle("Goose")
        draw()
    }

    var isOpen: Bool { panel?.isVisible ?? false }

    func draw() {
        let timer = model.now.timer, busy = timer.busy
        let style = model.style
        // Only draws again when it would look different.
        let sign = "\(style) \(timer.running) \(timer.paused) \(timer.title) \(!busy ? "" : style == .timer ? timer.clock : style == .minutes ? "\(timer.minutes)" : style == .ring ? "\(Int(timer.part * 60))" : "")"
        guard sign != drawn else { return }
        drawn = sign
        let look = HStack(spacing: 5) {
            if busy && style == .ring { Ring(part: timer.part) }
            else if !(busy && style == .timer) { Icon(glyph: busy ? .target : .goose, size: busy ? 16 : 18, color: .black) }
            if busy && style == .minutes { Text("\(timer.minutes)m").strong(13, .black) }
            if busy && style == .timer { Dots(text: timer.clock, height: 11, color: .black).padding(.bottom, 1) }
        }
        .frame(height: 18).opacity(timer.paused ? 0.5 : 1)
        let picture = ImageRenderer(content: look)
        picture.scale = 2
        let image = picture.nsImage
        image?.isTemplate = true
        item.button?.image = image
        item.button?.toolTip = timer.running || timer.resting ? "\(timer.title), \(timer.clock)" : "Goose"
    }

    @objc private func press() { isOpen ? close() : open() }

    func open() {
        let panel = panel ?? Panel(PanelView(close: { [weak self] in self?.close() }).environmentObject(model).environmentObject(model.pictures))
        self.panel = panel
        guard let button = item.button, let frame = button.window?.convertToScreen(button.convert(button.bounds, to: nil)) else { return }
        panel.show(under: frame)
        outside = NSEvent.addGlobalMonitorForEvents(matching: [.leftMouseDown, .rightMouseDown]) { [weak self] _ in MainActor.assumeIsolated { self?.close() } }
        model.changed()
        model.updates?.look()
    }

    func close() {
        panel?.orderOut(nil)
        if let outside { NSEvent.removeMonitor(outside) }
        outside = nil
    }
}

struct Ring: View {
    let part: Double
    var body: some View {
        ZStack {
            Circle().stroke(.black.opacity(0.3), lineWidth: 2)
            Circle().trim(from: part, to: 1).stroke(.black, style: StrokeStyle(lineWidth: 2, lineCap: .round)).rotationEffect(.degrees(-90))
        }.padding(2).frame(width: 18, height: 18)
    }
}

/// Floats over other apps without taking them out of the front.
final class Panel: NSPanel {
    init(_ content: some View) {
        super.init(contentRect: .zero, styleMask: [.borderless, .nonactivatingPanel], backing: .buffered, defer: false)
        isOpaque = false
        backgroundColor = .clear
        hasShadow = true
        // A notice is for while another app is in front.
        hidesOnDeactivate = false
        level = .popUpMenu
        collectionBehavior = [.canJoinAllSpaces, .fullScreenAuxiliary]
        appearance = NSAppearance(named: .darkAqua)
        contentView = NSHostingView(rootView: content)
    }

    override var canBecomeKey: Bool { true }

    func show(under frame: NSRect) {
        let size = contentView!.fittingSize, screen = NSScreen.screens.first { $0.frame.intersects(frame) } ?? NSScreen.main!
        let x = min(max(frame.midX - size.width / 2, screen.visibleFrame.minX + 8), screen.visibleFrame.maxX - size.width - 8)
        setFrame(NSRect(x: x, y: frame.minY - size.height - 6, width: size.width, height: size.height), display: true)
        makeKeyAndOrderFront(nil)
    }

    /// On the right at the top, where nothing is pressed. It never takes the keys from what is in front.
    func showInCorner() {
        ignoresMouseEvents = true
        let size = contentView!.fittingSize, screen = (Eyes.screen() ?? NSScreen.main ?? NSScreen.screens[0]).visibleFrame
        setFrame(NSRect(x: screen.maxX - size.width - 14, y: screen.maxY - size.height - 14, width: size.width, height: size.height), display: true)
        orderFrontRegardless()
    }

    /// What Escape does, when that is more than putting it away.
    var onCancel: (() -> Void)?
    override func cancelOperation(_ sender: Any?) { if let onCancel { onCancel() } else { orderOut(nil) } }
}

struct PanelView: View {
    @EnvironmentObject private var model: Model
    let close: () -> Void

    var body: some View {
        let now = model.now, timer = now.timer, busy = timer.busy
        VStack(alignment: .leading, spacing: 15) {
            HStack(spacing: 6) {
                // From a hundred minutes on there are three digits, and as many buttons next to them.
                Dots(text: timer.clock, height: timer.running && timer.clock.count > 5 ? 38 : 46)
                Spacer(minLength: 0)
                if busy { RoundButton(glyph: .stop, name: "Stop", size: 36, ink: Ink.muted) { model.act { $0.face.stop() } } }
                if timer.running { RoundButton(glyph: .skip, name: "Take a break", size: 36, ink: Ink.muted) { model.act { $0.desk.startRest() } } }
                Controls(size: 50)
            }
            Ruler(part: timer.part, on: busy, color: timer.resting ? Ink.mint : Ink.coral).frame(height: 18)
            VStack(alignment: .leading, spacing: 3) {
                Text(timer.title).headline(23).lineLimit(2)
                Text(timer.next.isEmpty ? timer.line : timer.resting ? "\(timer.next)\n\(timer.line)" : timer.next).muted().lineLimit(2)
            }
            Rule()
            AddBox(hint: "Add a task") { text in model.act { $0.desk.addTask(title: text) } }
            let rest = now.tasks.filter { $0.title != timer.task }.prefix(3)
            if !rest.isEmpty {
                VStack(spacing: 0) {
                    ForEach(Array(rest), id: \.id) { task in
                        Button { model.act { $0.desk.startFocus(task: task.id) } } label: {
                            HStack { Text(task.title).plain().lineLimit(1); Spacer(); Icon(glyph: .play, size: 11, color: Ink.muted) }.frame(minHeight: 34)
                        }.buttonStyle(Press()).accessibilityLabel("Start \(task.title)")
                    }
                }
            }
            let groups = now.closed + now.open
            if !groups.isEmpty {
                Rule()
                ForEach(groups.prefix(4), id: \.id) { GroupLine(standing: $0, wide: 98) }
            }
            UpdateLine { close(); model.open(.settings) }
            HStack(spacing: 0) {
                IconButton(glyph: .open, name: "Open Goose") { close(); model.open(.today) }
                Spacer()
                if model.wire?.online == false && model.desk.home != nil { Text("Offline").muted(13).padding(.trailing, 6) }
                IconButton(glyph: .usage, name: "Usage") { close(); model.open(.usage) }
                IconButton(glyph: .gear, name: "Settings") { close(); model.open(.settings) }
            }
            .padding(.horizontal, -8).padding(.vertical, -7)
        }
        .padding(16).frame(width: 364)
        .background(LinearGradient(colors: [Color(red: 0.13, green: 0.12, blue: 0.1), Color(red: 0.09, green: 0.08, blue: 0.07)], startPoint: .top, endPoint: .bottom), in: RoundedRectangle(cornerRadius: 18))
        .overlay(RoundedRectangle(cornerRadius: 18).strokeBorder(.white.opacity(0.09)))
        .fixedSize(horizontal: false, vertical: true)
    }
}

/// Start, pause or go on. During a break it starts focus again.
struct Controls: View {
    @EnvironmentObject private var model: Model
    let size: CGFloat

    var body: some View {
        let timer = model.now.timer
        if timer.running { RoundButton(glyph: .pause, name: "Pause", size: size, fill: Ink.coral, ink: Ink.page) { model.act { $0.desk.pauseFocus() } } }
        else { RoundButton(glyph: .play, name: timer.paused ? "Go on" : timer.resting ? "Start focus" : "Start", size: size, fill: timer.resting ? Ink.mint : Ink.text, ink: Ink.page) { model.act { $0.face.go() } } }
    }
}

/// A group and where it stands.
struct GroupLine: View {
    @EnvironmentObject private var model: Model
    let standing: Standing
    var wide: CGFloat = 98
    /// In a list of groups there is room to say that something about it waits.
    var full = false

    var body: some View {
        HStack(spacing: 10) {
            Group2 {
                if standing.apps.isEmpty { Icon(glyph: .plus, size: 13, color: Ink.muted).frame(width: 28, height: 28).background(Ink.raised, in: RoundedRectangle(cornerRadius: 7)) }
                else { AppStack(apps: standing.apps, closed: standing.closed) }
            }.frame(width: wide, alignment: .leading)
            VStack(alignment: .leading, spacing: 1) {
                Text(standing.name).strong().lineLimit(1)
                Text(standing.closed ? standing.line + (full && standing.waits ? ". Changes at 04:00" : "") : full ? standing.about : standing.limits).muted(13).lineLimit(2)
            }
            Spacer(minLength: 4)
            if let countdown = standing.countdown { Dots(text: countdown, height: 15) }
            else if let left = model.face.left(standing: standing) {
                VStack(alignment: .trailing, spacing: 1) { Text(left).strong(); Text(standing.leftOf).muted(13) }.fixedSize()
            }
        }
        .accessibilityElement(children: .combine)
    }
}
