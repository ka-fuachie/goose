import AppKit
import Shared
import SwiftUI

enum Ink {
    static let text = Color(red: 0xED / 255, green: 0xE8 / 255, blue: 0xDE / 255)
    static let muted = Color(red: 0xA5 / 255, green: 0x9D / 255, blue: 0x91 / 255)
    static let page = Color(red: 0x11 / 255, green: 0x10 / 255, blue: 0x0E / 255)
    static let raised = Color(red: 0x2A / 255, green: 0x27 / 255, blue: 0x23 / 255)
    static let line = Color(red: 0xED / 255, green: 0xE8 / 255, blue: 0xDE / 255).opacity(0.1)
    /// Only for what is running now.
    static let coral = Color(red: 0xEC / 255, green: 0x8A / 255, blue: 0x73 / 255)
    static let mint = Color(red: 0x8F / 255, green: 0xCA / 255, blue: 0xB8 / 255)
    static let tick = Color(red: 0x40 / 255, green: 0x3B / 255, blue: 0x35 / 255)
    static let glow = Color(red: 0x2B / 255, green: 0x26 / 255, blue: 0x21 / 255)
    static let cardTop = Color(red: 0x24 / 255, green: 0x21 / 255, blue: 0x1D / 255)
    static let cardEnd = Color(red: 0x1A / 255, green: 0x18 / 255, blue: 0x15 / 255)
}

/// Loaded from their files, because the weights of Geist all go by one name.
enum Fonts {
    static func file(_ name: String) -> URL { Bundle.main.resourceURL!.appendingPathComponent("Fonts/\(name).ttf") }

    private static let loaded: [String: CTFontDescriptor] = Dictionary(uniqueKeysWithValues: ["geist_regular", "geist_medium", "newsreader"].compactMap { name in
        (CTFontManagerCreateFontDescriptorsFromURL(file(name) as CFURL) as? [CTFontDescriptor])?.first.map { (name, $0) }
    })

    static func font(_ name: String, _ size: CGFloat) -> NSFont {
        guard let descriptor = loaded[name] else { return .systemFont(ofSize: size) }
        return CTFontCreateWithFontDescriptor(descriptor, size, nil) as NSFont
    }
}

extension Text {
    func plain(_ size: CGFloat = 15, _ color: Color = Ink.text) -> Text { font(Font(Fonts.font("geist_regular", size))).foregroundColor(color).monospacedDigit() }
    func strong(_ size: CGFloat = 15, _ color: Color = Ink.text) -> Text { font(Font(Fonts.font("geist_medium", size))).foregroundColor(color).monospacedDigit() }
    func muted(_ size: CGFloat = 14) -> Text { plain(size, Ink.muted) }
    /// One of these on each page.
    func headline(_ size: CGFloat, _ color: Color = Ink.text) -> Text { font(Font(Fonts.font("newsreader", size))).foregroundColor(color).tracking(-0.022 * size) }
}

/// Text with the parts that matter between stars.
func starred(_ text: String, _ size: CGFloat = 16) -> Text {
    text.components(separatedBy: "*").enumerated().reduce(Text("")) { $0 + ($1.offset % 2 == 1 ? Text($1.element).plain(size) : Text($1.element).muted(size)) }
}

extension View {
    func card(_ corner: CGFloat = 16) -> some View {
        background(LinearGradient(colors: [Ink.cardTop, Ink.cardEnd], startPoint: .top, endPoint: .bottom), in: RoundedRectangle(cornerRadius: corner))
            .overlay(RoundedRectangle(cornerRadius: corner).strokeBorder(LinearGradient(colors: [.white.opacity(0.1), .white.opacity(0.04)], startPoint: .top, endPoint: .bottom)))
    }

    /// A little warm light at the top.
    func glowing() -> some View {
        background {
            GeometryReader { size in
                RadialGradient(colors: [Ink.glow, Ink.page], center: .init(x: 0.5, y: 0), startRadius: 0, endRadius: 420)
                    .scaleEffect(x: max(1, size.size.width / 700), anchor: .top)
            }
            .background(Ink.page).ignoresSafeArea()
        }
    }
}

/// Drawn on a 16 by 16 grid.
enum Glyph: String {
    case play = "M4.5 2.5v11l9-5.5z"
    case pause = "M4.5 2.5h1a1 1 0 0 1 1 1v9a1 1 0 0 1-1 1h-1a1 1 0 0 1-1-1v-9a1 1 0 0 1 1-1zM10.5 2.5h1a1 1 0 0 1 1 1v9a1 1 0 0 1-1 1h-1a1 1 0 0 1-1-1v-9a1 1 0 0 1 1-1z"
    case skip = "M3 3l7 5-7 5zM11.5 3h1.8v10h-1.8z"
    case stop = "M5.4 4h5.2a1.4 1.4 0 0 1 1.4 1.4v5.2a1.4 1.4 0 0 1-1.4 1.4H5.4A1.4 1.4 0 0 1 4 10.6V5.4A1.4 1.4 0 0 1 5.4 4z"
    case lock = "M4.9 7h6.2a1.4 1.4 0 0 1 1.4 1.4v3.7a1.4 1.4 0 0 1-1.4 1.4H4.9a1.4 1.4 0 0 1-1.4-1.4V8.4A1.4 1.4 0 0 1 4.9 7zM5.5 7V5.2a2.5 2.5 0 0 1 5 0V7"
    case today = "M2.2 8a5.8 5.8 0 1 0 11.6 0a5.8 5.8 0 1 0-11.6 0zM5.6 8.2l1.7 1.7 3.2-3.6"
    case usage = "M3.5 13V9M8 13V3M12.5 13V6.5"
    case site = "M2.2 8a5.8 5.8 0 1 0 11.6 0a5.8 5.8 0 1 0-11.6 0zM2.4 8h11.2M8 2.2c3 3.4 3 8.2 0 11.6c-3-3.4-3-8.2 0-11.6z"
    case everything = "M3 3h3.5v3.5H3zM9.5 3H13v3.5H9.5zM3 9.5h3.5V13H3zM9.5 9.5H13V13H9.5z"
    case phone = "M5.7 1.8h4.6a1.3 1.3 0 0 1 1.3 1.3v9.8a1.3 1.3 0 0 1-1.3 1.3H5.7a1.3 1.3 0 0 1-1.3-1.3V3.1A1.3 1.3 0 0 1 5.7 1.8zM7.2 12h1.6"
    case mac = "M4.3 3.2h7.4a1.2 1.2 0 0 1 1.2 1.2v5.8H3.1V4.4A1.2 1.2 0 0 1 4.3 3.2zM1.6 12.6h12.8"
    case plus = "M8 3v10M3 8h10"
    case minus = "M3 8h10"
    case right = "M6 4l4 4-4 4"
    case back = "M10 3L5 8l5 5"
    case up = "M8 13V3.5M4 7.5l4-4 4 4"
    case down = "M8 3v9.5M4 8.5l4 4 4-4"
    case copy = "M6.5 5.5h6a1 1 0 0 1 1 1v6a1 1 0 0 1-1 1h-6a1 1 0 0 1-1-1v-6a1 1 0 0 1 1-1zM3.5 10.5h-1v-8h8v1"
    case check = "M3.5 8.5l3 3 6-7"
    case cross = "M4 4l8 8M12 4l-8 8"
    case gear = "M2.5 5.5h6M12 5.5h1.5M2.5 10.5h1.5M7.5 10.5h6M8.5 5.5a1.7 1.7 0 1 0 3.4 0a1.7 1.7 0 1 0-3.4 0zM4.1 10.5a1.7 1.7 0 1 0 3.4 0a1.7 1.7 0 1 0-3.4 0z"
    case open = "M9.5 3H13v3.5M13 3L7.5 8.5M12 9.5V13H3V4h3.5"
    case target = "M2 8a6 6 0 1 0 12 0a6 6 0 1 0-12 0zM5.6 8a2.4 2.4 0 1 0 4.8 0a2.4 2.4 0 1 0-4.8 0z"
    case clock = "M2.2 8a5.8 5.8 0 1 0 11.6 0a5.8 5.8 0 1 0-11.6 0zM8 4.8V8l2.2 1.6"
    case unlock = "M4.8 7.2h6.4a1.6 1.6 0 0 1 1.6 1.6v3.4a1.6 1.6 0 0 1-1.6 1.6H4.8a1.6 1.6 0 0 1-1.6-1.6V8.8A1.6 1.6 0 0 1 4.8 7.2zM5.4 7.2V5a2.6 2.6 0 0 1 5-1"
    case out = "M2.2 8a5.8 5.8 0 1 0 11.6 0a5.8 5.8 0 1 0-11.6 0zM5.3 8h5.4"
    case heart = "M8 13.2C8 13.2 2.5 10 2.5 6.3A2.8 2.8 0 0 1 8 5.3a2.8 2.8 0 0 1 5.5 1C13.5 10 8 13.2 8 13.2z"
    case goose = "goose"

    var solid: Bool { self == .play || self == .pause || self == .stop || self == .skip }
}

/// Reads the lines of an SVG path.
struct Drawn: Shape {
    private let path: Path
    private let grid: CGFloat

    init(_ data: String, grid: CGFloat = 16) {
        path = Drawn.read(data)
        self.grid = grid
    }

    func path(in rect: CGRect) -> Path { path.applying(CGAffineTransform(scaleX: rect.width / grid, y: rect.height / grid)) }

    private static func read(_ data: String) -> Path {
        var path = Path(), letter: Character = "M", at = CGPoint.zero, start = CGPoint.zero
        var rest = Substring(data)
        func skip() { while let first = rest.first, first == " " || first == "," { rest.removeFirst() } }
        func more() -> Bool { skip(); return rest.first.map { $0.isNumber || $0 == "-" || $0 == "." } ?? false }
        func number() -> CGFloat {
            skip()
            var text = "", dot = false
            while let next = rest.first, next.isNumber || (next == "-" && text.isEmpty) || (next == "." && !dot) {
                dot = dot || next == "."
                text.append(next)
                rest.removeFirst()
            }
            return CGFloat(Double(text) ?? 0)
        }
        func flag() -> Bool { skip(); return rest.popFirst() == "1" }
        while true {
            skip()
            guard let next = rest.first else { return path }
            if next.isLetter { letter = next; rest.removeFirst() } else if !more() { return path }
            let from = letter.isLowercase ? at : .zero
            func point() -> CGPoint { let x = number(); return CGPoint(x: from.x + x, y: from.y + number()) }
            switch letter.lowercased() {
            case "m": at = point(); start = at; path.move(to: at); letter = letter == "m" ? "l" : "L"
            case "l": at = point(); path.addLine(to: at)
            case "h": at.x = from.x + number(); path.addLine(to: at)
            case "v": at.y = from.y + number(); path.addLine(to: at)
            case "c": let one = point(), two = point(); at = point(); path.addCurve(to: at, control1: one, control2: two)
            case "a": let radius = number(); _ = number(); _ = number(); let large = flag(), sweep = flag(), to = point(); arc(&path, at, to, radius, large, sweep); at = to
            case "z": path.closeSubpath(); at = start
            default: return path
            }
        }
    }

    private static func arc(_ path: inout Path, _ from: CGPoint, _ to: CGPoint, _ size: CGFloat, _ large: Bool, _ sweep: Bool) {
        let dx = to.x - from.x, dy = to.y - from.y, apart = (dx * dx + dy * dy).squareRoot()
        guard apart > 0 else { return }
        let radius = max(size, apart / 2), high = (radius * radius - apart * apart / 4).squareRoot() * (large == sweep ? -1 : 1)
        let middle = CGPoint(x: (from.x + to.x) / 2 - dy / apart * high, y: (from.y + to.y) / 2 + dx / apart * high)
        path.addArc(center: middle, radius: radius, startAngle: .radians(atan2(from.y - middle.y, from.x - middle.x)), endAngle: .radians(atan2(to.y - middle.y, to.x - middle.x)), clockwise: !sweep)
    }
}

/// The goose of the icon, only its head and neck, so it can be made out in the menu bar.
struct GooseMark: View {
    let color: Color
    private static let head = "M40,112 C40,92 58,84 55,66 C53,54 50,50 52,43 C54,35 62,32 69,35 C76,38 78,45 75,50 C72,55 66,54 66,62 C66,76 74,88 74,112 Z M61.6,42 h8 v1.3 h-1 a2.9,2.9 0 0,1 -5.8,0 h-1.2 Z"
    /// Apart, because where it lies over the head the two would cancel out.
    private static let beak = "M70,38 L89.5,46.3 C91,48.5 88.5,50.3 85,50.3 L70,51 Z"

    var body: some View {
        Canvas { canvas, size in
            let place = CGAffineTransform(scaleX: size.width / 52, y: size.height / 52).translatedBy(x: -41, y: -32)
            func part(_ data: String) -> Path { Drawn(data, grid: 1).path(in: CGRect(x: 0, y: 0, width: 1, height: 1)).applying(place) }
            canvas.fill(part(GooseMark.head), with: .color(color), style: FillStyle(eoFill: true))
            canvas.fill(part(GooseMark.beak), with: .color(color))
        }
    }
}

struct Icon: View {
    let glyph: Glyph
    var size: CGFloat = 18
    var color = Ink.text
    var line: CGFloat = 1.4

    var body: some View {
        ZStack {
            if glyph == .goose { GooseMark(color: color) }
            else if glyph.solid { Drawn(glyph.rawValue).fill(color) }
            else { Drawn(glyph.rawValue).stroke(color, style: StrokeStyle(lineWidth: line * size / 16, lineCap: .round, lineJoin: .round)) }
        }
        .frame(width: size, height: size).accessibilityHidden(true)
    }
}

/// Running time, on a full grid of dots.
struct Dots: View {
    let text: String
    let height: CGFloat
    var color = Ink.text

    var body: some View {
        let cell = height / CGFloat(DotFont.shared.ROWS), dots = DotFont.shared.dots(text: text)
        Canvas { canvas, _ in
            for dot in dots {
                let side = cell * CGFloat(DotFont.shared.FILL)
                canvas.fill(Path(roundedRect: CGRect(x: CGFloat(dot.column) * cell, y: CGFloat(dot.row) * cell, width: side, height: side), cornerRadius: cell * 0.1), with: .color(color.opacity(dot.lit ? 1 : 0.12)))
            }
        }
        // The colon hangs a row lower.
        .frame(width: CGFloat(DotFont.shared.width(text: text)) * cell, height: height + cell).padding(.bottom, -cell)
        .accessibilityElement().accessibilityLabel(text)
    }
}

/// How far the focus timer is.
struct Ruler: View {
    let part: Double
    let on: Bool
    var color = Ink.coral

    var body: some View {
        Canvas { canvas, size in
            for mark in 0...50 {
                let x = 1 + CGFloat(mark) * (size.width - 2) / 50, top = mark % 5 == 0 ? 0 : size.height / 2
                canvas.stroke(Path { $0.move(to: CGPoint(x: x, y: top)); $0.addLine(to: CGPoint(x: x, y: size.height)) }, with: .color(on && Double(mark) <= part * 50 ? color : Ink.tick), lineWidth: 2)
            }
        }
        .accessibilityHidden(true)
    }
}

// Buttons

struct Press: ButtonStyle {
    func makeBody(configuration: Configuration) -> some View {
        configuration.label.contentShape(Rectangle()).scaleEffect(configuration.isPressed ? 0.96 : 1).animation(.easeOut(duration: 0.12), value: configuration.isPressed)
    }
}

struct RoundButton: View {
    let glyph: Glyph
    let name: String
    var size: CGFloat = 44
    var fill = Ink.raised
    var ink = Ink.text
    let action: () -> Void

    var body: some View {
        Button(action: action) { Icon(glyph: glyph, size: (size * 0.42).rounded(), color: ink).frame(width: size, height: size).background(fill, in: Circle()) }
            .buttonStyle(Press()).help(name).accessibilityLabel(name)
    }
}

struct IconButton: View {
    let glyph: Glyph
    let name: String
    var size: CGFloat = 18
    var ink = Ink.muted
    let action: () -> Void

    var body: some View {
        Button(action: action) { Icon(glyph: glyph, size: size, color: ink).frame(width: 36, height: 36) }.buttonStyle(Press()).help(name).accessibilityLabel(name)
    }
}

struct WideButton: View {
    let text: String
    var main = true
    var wide = false
    let action: () -> Void

    var body: some View {
        Button(action: action) {
            Text(text).strong(15, main ? Ink.page : Ink.text).padding(.horizontal, 18).frame(maxWidth: wide ? .infinity : nil, minHeight: 42).background(main ? Ink.text : Ink.raised, in: RoundedRectangle(cornerRadius: 12))
        }.buttonStyle(Press())
    }
}

struct TextButton: View {
    let text: String
    var ink = Ink.muted
    var size: CGFloat = 15
    let action: () -> Void

    var body: some View { Button(action: action) { Text(text).strong(size, ink).frame(minHeight: 36) }.buttonStyle(Press()) }
}

struct Switch: View {
    let name: String
    let on: Bool
    let change: (Bool) -> Void

    var body: some View {
        Button { change(!on) } label: {
            Circle().fill(on ? Ink.page : Ink.muted).frame(width: 18, height: 18).padding(4).frame(width: 44, alignment: on ? .trailing : .leading)
                .background(on ? Ink.text : Ink.tick, in: Capsule()).animation(.easeOut(duration: 0.15), value: on)
        }
        .buttonStyle(.plain).accessibilityLabel(name).accessibilityValue(on ? "on" : "off").accessibilityAddTraits(.isToggle)
    }
}

/// A box to type in. Return hands over what was typed.
struct Entry: View {
    let hint: String
    @Binding var text: String
    var size: CGFloat = 15
    var done: () -> Void = {}

    var body: some View {
        TextField("", text: $text, prompt: Text(hint).muted(size))
            .textFieldStyle(.plain).font(Font(Fonts.font("geist_regular", size))).foregroundStyle(Ink.text).tint(Ink.text)
            .onSubmit(done).accessibilityLabel(hint)
    }
}

/// A headline to type in. It is not a TextField, because macOS sometimes gives one of those the height of a smaller one on the page
/// before, and then the lower half of the letters is missing.
struct TitleEntry: NSViewRepresentable {
    let hint: String
    @Binding var text: String
    var size: CGFloat = 38

    @MainActor final class Typed: NSObject, NSTextFieldDelegate {
        var text: Binding<String>
        init(_ text: Binding<String>) { self.text = text }
        func controlTextDidChange(_ note: Notification) {
            guard let field = note.object as? NSTextField else { return }
            // A name that was copied can bring a line break along.
            if field.stringValue.contains(where: \.isNewline) { field.stringValue = field.stringValue.split(whereSeparator: \.isNewline).joined(separator: " ") }
            text.wrappedValue = field.stringValue
        }
    }

    private final class Field: NSTextField {
        override func becomeFirstResponder() -> Bool {
            defer { (currentEditor() as? NSTextView)?.insertionPointColor = NSColor(Ink.text) }
            return super.becomeFirstResponder()
        }
    }

    func makeCoordinator() -> Typed { Typed($text) }

    func makeNSView(context: Context) -> NSTextField {
        let field = Field(string: text), font = Fonts.font("newsreader", size)
        field.isBordered = false
        field.drawsBackground = false
        field.focusRingType = .none
        field.font = font
        field.textColor = NSColor(Ink.text)
        field.placeholderAttributedString = NSAttributedString(string: hint, attributes: [.font: font, .foregroundColor: NSColor(Ink.muted)])
        // One line that moves along while typing. Not usesSingleLineMode, which draws these letters fifteen points too high.
        field.cell?.wraps = false
        field.cell?.isScrollable = true
        field.setAccessibilityLabel(hint)
        field.delegate = context.coordinator
        return field
    }

    func updateNSView(_ field: NSTextField, context: Context) {
        context.coordinator.text = $text
        if field.stringValue != text { field.stringValue = text }
    }

    func sizeThatFits(_ proposal: ProposedViewSize, nsView field: NSTextField, context: Context) -> CGSize? {
        CGSize(width: proposal.replacingUnspecifiedDimensions(by: CGSize(width: 300, height: 0)).width, height: field.intrinsicContentSize.height)
    }
}

struct AddBox: View {
    let hint: String
    let add: (String) -> Void
    @State private var text = ""

    private func done() {
        guard !text.trimmingCharacters(in: .whitespaces).isEmpty else { return }
        add(text)
        text = ""
    }

    var body: some View {
        HStack(spacing: 10) {
            Entry(hint: hint, text: $text, done: done)
            Button(action: done) { Icon(glyph: .plus, color: Ink.muted) }.buttonStyle(Press()).accessibilityLabel("Add")
        }
        .padding(.horizontal, 13).frame(height: 42).background(Ink.raised, in: RoundedRectangle(cornerRadius: 11))
    }
}

// Apps

struct AppIcon: View {
    @EnvironmentObject private var model: Model
    @EnvironmentObject private var pictures: Pictures
    let app: String
    var size: CGFloat = 28
    var closed = false
    var marks = false
    var corner: CGFloat = 0.26

    var body: some View {
        // A website that was picked by itself. Like on the phone it looks the same when it is closed.
        if marks && app.hasPrefix(SitesKt.SITE) { SiteWindow(size: size) { AppIcon(app: app, size: size * 0.5, corner: 0.2) } }
        else {
            plain.overlay(alignment: .bottomTrailing) {
                if marks && model.face.marked(app: app) {
                    Icon(glyph: .site, size: size * 0.27, line: 1.6).frame(width: size * 0.38, height: size * 0.38).background(Ink.raised, in: Circle()).overlay(Circle().strokeBorder(Ink.page, lineWidth: 1.5)).offset(x: 3, y: 3)
                }
            }
            .accessibilityElement().accessibilityLabel(model.face.name(app: app))
        }
    }

    private var plain: some View {
        let face = model.face, image = pictures.icon(app, hash: face.iconOf(app: app), site: face.siteFor(app: app))
        return ZStack {
            if app == "*" { Icon(glyph: .everything, size: size * 0.5, color: Ink.muted).frame(width: size, height: size).background(Ink.raised, in: shape) }
            else if let image {
                // Icons on a Mac have room around them, and others do not.
                Image(nsImage: image).resizable().interpolation(.high).scaledToFill().frame(width: size, height: size).clipShape(app.hasPrefix("mac:") ? AnyShape(Rectangle()) : AnyShape(shape)).scaleEffect(app.hasPrefix("mac:") ? 1.14 : 1)
            } else {
                Text(String(face.name(app: app).prefix(1)).uppercased()).strong(size * 0.42).frame(width: size, height: size).background(Color(red: 0.23, green: 0.29, blue: 0.27), in: shape)
            }
        }
        .frame(width: size, height: size).saturation(closed ? 0.35 : 1).opacity(closed ? 0.6 : 1)
    }

    private var shape: RoundedRectangle { RoundedRectangle(cornerRadius: size * corner) }
}

/// A small browser window with the icon of a website in it, with the sizes it has on the phone.
struct SiteWindow<Inside: View>: View {
    let size: CGFloat
    @ViewBuilder let icon: Inside
    private let edge = Color(red: 0x6B / 255, green: 0x64 / 255, blue: 0x5A / 255)

    var body: some View {
        let line = size * 0.024, shape = RoundedRectangle(cornerRadius: size * 0.19)
        VStack(spacing: 0) {
            HStack(spacing: size * 0.045) { ForEach(0..<3, id: \.self) { _ in Circle().fill(Ink.muted).frame(width: size * 0.062, height: size * 0.062) } }
                .padding(.leading, size * 0.1).frame(width: size, height: size * 0.21, alignment: .leading)
            Rectangle().fill(edge).frame(height: line)
            icon.frame(maxWidth: .infinity, maxHeight: .infinity)
        }
        .frame(width: size, height: size).background(Ink.cardTop, in: shape).overlay(shape.strokeBorder(edge, lineWidth: line)).clipShape(shape)
    }
}

/// A few icons over each other, and how many more there are.
struct AppStack: View {
    let apps: [String]
    var size: CGFloat = 28
    var show = 3
    var closed = false
    var ring = Ink.cardEnd

    var body: some View {
        // As many icons as on the phone, so they are closer together when there are more.
        HStack(spacing: -size * (apps.count > show ? 0.46 : 0.28)) {
            ForEach(Array(apps.prefix(show).enumerated()), id: \.element) { index, app in
                AppIcon(app: app, size: size, closed: closed, marks: app.hasPrefix(SitesKt.SITE)).padding(2).background(ring, in: RoundedRectangle(cornerRadius: size * 0.3)).zIndex(Double(-index))
            }
            if apps.count > show {
                Text("+\(apps.count - show)").strong(size * 0.42, Ink.muted).padding(.leading, size * 0.3).frame(width: size * 1.25, height: size).background(Ink.raised, in: RoundedRectangle(cornerRadius: size * 0.26)).padding(2).background(ring, in: RoundedRectangle(cornerRadius: size * 0.3)).zIndex(-9)
            }
        }
        .accessibilityElement(children: .combine)
    }
}

struct Rule: View { var body: some View { Rectangle().fill(Ink.line).frame(height: 1) } }

/// Puts pieces next to each other and goes on below when there is no more room.
struct Flow: Layout {
    var gap: CGFloat = 9
    var lines: CGFloat = 9

    private func place(_ width: CGFloat, _ views: Subviews) -> (CGSize, [CGRect]) {
        var frames: [CGRect] = [], x: CGFloat = 0, y: CGFloat = 0, high: CGFloat = 0, widest: CGFloat = 0, start = 0
        func center() { for index in start..<frames.count { frames[index].origin.y = y + (high - frames[index].height) / 2 } }
        for view in views {
            let size = view.sizeThatFits(.unspecified)
            if x > 0, x + size.width > width {
                center()
                (x, y, high, start) = (0, y + high + lines, 0, frames.count)
            }
            frames.append(CGRect(origin: CGPoint(x: x, y: y), size: size))
            x += size.width + gap
            high = max(high, size.height)
            widest = max(widest, x - gap)
        }
        center()
        return (CGSize(width: widest, height: y + high), frames)
    }

    func sizeThatFits(proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) -> CGSize { place(proposal.width ?? .infinity, subviews).0 }
    func placeSubviews(in bounds: CGRect, proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) {
        for (view, frame) in zip(subviews, place(bounds.width, subviews).1) { view.place(at: CGPoint(x: bounds.minX + frame.minX, y: bounds.minY + frame.minY), proposal: .unspecified) }
    }
}

/// Columns of the same width. Measures all that is in it, where a LazyVGrid guesses: when the window draws again, two of those
/// in one list guess again, and then the list goes back or puts the one over the other.
struct Columns: Layout {
    let count: Int
    let gap: CGFloat
    let lines: CGFloat

    private func wide(_ width: CGFloat) -> CGFloat { max(0, (width - gap * CGFloat(count - 1)) / CGFloat(count)) }
    /// How high each line is.
    private func highs(_ width: CGFloat, _ views: Subviews) -> [CGFloat] {
        stride(from: 0, to: views.count, by: count).map { from in views[from..<min(from + count, views.count)].map { $0.sizeThatFits(ProposedViewSize(width: wide(width), height: nil)).height }.max() ?? 0 }
    }

    func sizeThatFits(proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) -> CGSize {
        let width = proposal.replacingUnspecifiedDimensions(by: CGSize(width: 600, height: 0)).width, highs = highs(width, subviews)
        return CGSize(width: width, height: highs.reduce(0, +) + lines * CGFloat(max(0, highs.count - 1)))
    }

    func placeSubviews(in bounds: CGRect, proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) {
        let wide = wide(bounds.width)
        var y = bounds.minY
        for (line, high) in highs(bounds.width, subviews).enumerated() {
            for (column, view) in subviews[(line * count)..<min((line + 1) * count, subviews.count)].enumerated() {
                view.place(at: CGPoint(x: bounds.minX + CGFloat(column) * (wide + gap), y: y), proposal: ProposedViewSize(width: wide, height: high))
            }
            y += high + lines
        }
    }
}
