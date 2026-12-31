import Shared
import SwiftUI

/// The groups on the left, and what one of them does on the right.
struct LimitsPage: View {
    @EnvironmentObject private var model: Model
    enum Other { case close, sort, mornings, changes }
    @State var other: Other?
    @State private var turn = 0

    var body: some View {
        let now = model.now
        HStack(spacing: 0) {
            VStack(alignment: .leading, spacing: 0) {
                HStack {
                    Text("Limits").headline(32)
                    Spacer()
                    IconButton(glyph: .plus, name: "New group") { other = nil; model.edit(nil) }
                }.padding(.horizontal, 14).padding(.bottom, 14)
                ScrollView {
                    VStack(alignment: .leading, spacing: 2) {
                        // Next to the first list that is not closed, or whatever list there is.
                        let closable = !model.face.closables().isEmpty
                        part("Closed now", now.closed, close: closable && now.open.isEmpty)
                        part("Open", now.open, close: closable)
                        part("No limits of their own", now.quiet, close: closable && now.open.isEmpty && now.closed.isEmpty)
                        Rule().padding(.horizontal, 14).padding(.vertical, 12)
                        if let left = model.face.toSort() { setting("Sort your apps", left, .sort) }
                        setting("Mornings", now.gate ?? (model.desk.wanted.gate.on ? "Done for today" : "Off"), .mornings)
                        setting("Changes", "What changed, and when", .changes)
                    }
                }.scrollIndicators(.never)
                if now.waiting { Text("Something looser starts at 04:00").muted().padding(14) }
            }
            .padding(.top, 36).padding(.horizontal, 10).frame(width: 330)
            Rectangle().fill(Ink.line).frame(width: 1)
            Group2 {
                switch other {
                case .close: ClosePage { other = nil }
                case .sort: SortPage()
                case .mornings: MorningsPage()
                case .changes: ChangesPage()
                case nil: if let draft = model.editing { GroupPage(draft: draft) { other = nil }.id(ObjectIdentifier(draft)) } else { Color.clear }
                }
            }.frame(maxWidth: .infinity, maxHeight: .infinity)
        }
        .onAppear { if model.editing == nil { model.edit(now.standings.first?.id) } }
    }

    @ViewBuilder private func part(_ title: String, _ list: [Standing], close: Bool) -> some View {
        if !list.isEmpty {
            HStack {
                Text(title).muted()
                Spacer()
                if close { Button { other = .close } label: { Text("Close now").muted().frame(minHeight: 30) }.buttonStyle(Press()) }
            }.frame(height: 20).padding(.horizontal, 14).padding(.top, 12).padding(.bottom, 4)
            ForEach(list, id: \.id) { one in
                Button { other = nil; model.edit(one.id) } label: {
                    GroupLine(standing: one, full: true).padding(.horizontal, 14).frame(minHeight: 64).background(other == nil && model.editing?.id == one.id ? Ink.raised : .clear, in: RoundedRectangle(cornerRadius: 14))
                }.buttonStyle(Press())
            }
        }
    }

    private func setting(_ name: String, _ about: String, _ which: Other) -> some View {
        Button { other = which } label: {
            VStack(alignment: .leading, spacing: 1) { Text(name).strong(); Text(about).muted(13) }.padding(.horizontal, 14).frame(maxWidth: .infinity, minHeight: 54, alignment: .leading)
                .background(other == which ? Ink.raised : .clear, in: RoundedRectangle(cornerRadius: 14))
        }.buttonStyle(Press())
    }
}

/// A word in the sentence that can be changed.
struct Chip<Before: View>: View {
    let text: String
    var on = false
    let action: () -> Void
    @ViewBuilder var before: Before

    var body: some View {
        Button(action: action) {
            HStack(spacing: 8) { before; Text(text).strong(20) }.padding(.horizontal, 12).frame(height: 42)
                .background(LinearGradient(colors: [Color(red: 0.196, green: 0.18, blue: 0.16), Color(red: 0.153, green: 0.141, blue: 0.125)], startPoint: .top, endPoint: .bottom), in: RoundedRectangle(cornerRadius: 12))
                .overlay(RoundedRectangle(cornerRadius: 12).strokeBorder(on ? Ink.text : .white.opacity(0.06), lineWidth: 1.5))
        }.buttonStyle(Press())
    }
}

struct Stepper2: View {
    let label: String
    let value: String
    let change: (Bool) -> Void

    var body: some View {
        HStack(spacing: 12) {
            VStack(alignment: .leading, spacing: 1) { Text(label).muted(); Text(value).strong(17) }
            Spacer()
            RoundButton(glyph: .minus, name: "Less", size: 38) { change(false) }
            RoundButton(glyph: .plus, name: "More", size: 38) { change(true) }
        }.padding(14).card(14)
    }
}

struct GroupPage: View {
    @EnvironmentObject private var model: Model
    let draft: Draft
    let done: () -> Void
    @State private var turn = 0
    @State private var chosen = ""
    @State private var name = ""
    @State private var picking: Picking?

    private func set(_ work: () -> Void) {
        work()
        turn += 1
    }

    var body: some View {
        // The draft is not SwiftUI's, so this says when to look at it again.
        let _ = turn
        VStack(alignment: .leading, spacing: 0) {
            ScrollView {
                VStack(alignment: .leading, spacing: 0) {
                    HStack(alignment: .top) {
                        TitleEntry(hint: "Name it", text: $name).onChange(of: name) { _, text in if text != draft.group.name { set { draft.name(text: text) } } }
                        if let countdown = model.now.standings.first(where: { $0.id == draft.id })?.countdown { Dots(text: countdown, height: 34) }
                    }.padding(.bottom, 18)
                    if let part = draft.partOf { Text(part).muted(15).padding(.bottom, 20) }
                    else if !draft.essentials {
                        HStack(spacing: 8) {
                            ForEach(Array(["Only some", "Everything", "Never close"].enumerated()), id: \.offset) { kind, text in Option(text: text, on: Int(draft.kind) == kind) { chosen = ""; set { draft.become(kind: Int32(kind)) } } }
                        }.padding(.bottom, 24)
                    }
                    VStack(alignment: .leading, spacing: 10) {
                        ForEach(Array(draft.lines.enumerated()), id: \.offset) { _, line in Flow { ForEach(Array(line.enumerated()), id: \.offset) { _, piece in show(piece) } } }
                    }
                    if !draft.missing.isEmpty {
                        HStack(spacing: 18) { ForEach(draft.missing, id: \.self) { part in TextButton(text: "+ " + ["visit": "breaks", "window": "every hour", "day": "daily total"][part]!) { chosen = part; set { draft.add(part: part) } } } }.padding(.top, 10)
                    }
                    if let step = draft.step(part: chosen) { Stepper2(label: step.label, value: step.value) { up in set { draft.change(part: chosen, up: up) } }.frame(maxWidth: 360).padding(.top, 12) }
                    ForEach(draft.notes, id: \.self) { starred($0, 15).padding(.top, 14) }
                    if draft.kind != 2 {
                        VStack(spacing: 0) {
                            choice("Closed while you focus", draft.inFocus) { draft.inFocus = $0 }
                            if draft.hasMorning { choice("Closed until your morning focus", draft.inMorning) { draft.inMorning = $0 } }
                            Rule()
                        }.padding(.top, 24)
                    }
                    if draft.plays.count == 2 { plays(draft.plays.map(\.int64Value)).padding(.top, 26) }
                    if draft.removable && !draft.fresh { TextButton(text: "Delete this group") { model.act { _ in draft.delete() }; model.edit(model.now.standings.first?.id) }.padding(.top, 18) }
                }.padding(.horizontal, 36).padding(.top, 40).padding(.bottom, 24).frame(maxWidth: 640, alignment: .leading)
            }.scrollIndicators(.never)
            if draft.changed {
                Rule()
                HStack(spacing: 14) {
                    Spacer()
                    TextButton(text: "Undo") { model.edit(draft.fresh ? model.now.standings.first?.id : draft.id) }
                    WideButton(text: "Save") { model.act { _ in draft.save() }; model.edit(draft.id); done() }.keyboardShortcut("s")
                }.padding(.horizontal, 24).padding(.vertical, 12)
            }
        }
        .onAppear { name = draft.group.name }
        .sheet(isPresented: Binding(get: { picking != nil }, set: { if !$0 { picking = nil } })) {
            if let picking { PickerSheet(picking: picking) { self.picking = nil; turn += 1 }.equatable().environmentObject(model).environmentObject(model.pictures) }
        }
    }

    @ViewBuilder private func show(_ piece: Piece) -> some View {
        if piece.isWord { Text(piece.text).plain(21, Ink.muted) }
        else if piece.isNumber { Chip(text: piece.text, on: chosen == piece.part) { chosen = piece.part } before: { EmptyView() } }
        else if piece.isRemove { IconButton(glyph: .cross, name: "Remove \(piece.text)", size: 13) { set { draft.remove(part: piece.part) } } }
        else {
            Chip(text: piece.text) { model.findApps(); picking = Picking(draft: draft, face: model.face) } before: {
                if piece.isAll { Icon(glyph: .everything, color: Ink.muted) } else if !piece.apps.isEmpty { AppStack(apps: piece.apps, size: 24, ring: Color(red: 0.17, green: 0.157, blue: 0.14)) }
            }
        }
    }

    private func choice(_ name: String, _ on: Bool, _ change: @escaping (Bool) -> Void) -> some View {
        VStack(spacing: 0) {
            Rule()
            HStack { Text(name).plain(); Spacer(); Switch(name: name, on: on) { value in set { change(value) } } }.frame(minHeight: 50)
        }
    }

    /// Three visits and three breaks, starting at ten.
    private func plays(_ minutes: [Int64]) -> some View {
        let share = CGFloat(minutes[0]) / CGFloat(minutes[0] + minutes[1]), open = min(max(share, 0.3), 0.7)
        return VStack(alignment: .leading, spacing: 10) {
            Text("How it plays out").strong()
            GeometryReader { size in
                let pair = size.size.width / 3
                HStack(spacing: 0) {
                    ForEach(0..<6, id: \.self) { index in
                        let on = index % 2 == 0, start = Int64(index / 2) * (minutes[0] + minutes[1]) + (on ? 0 : minutes[0])
                        VStack(alignment: .leading, spacing: 8) {
                            Text(on ? "open" : "closed").strong(14, on ? Ink.page : Ink.muted).frame(maxWidth: .infinity).frame(height: 42).background(on ? Ink.text : .clear, in: RoundedRectangle(cornerRadius: 10))
                            Text(String(format: "%02d:%02d", 10 + start / 60, start % 60)).muted(13).padding(.leading, 4)
                        }.frame(width: pair * (on ? open : 1 - open))
                    }
                }
            }.frame(height: 70)
            if let note = draft.playsNote { Text(note).muted(15) }
        }
    }
}

struct PickerSheet: View, Equatable {
    let picking: Picking
    let done: () -> Void
    @State private var search = ""
    @State private var turn = 0
    @FocusState private var typing: Bool

    /// All the apps are there at once, so they are not drawn again every second when nothing about them changed.
    nonisolated static func == (one: PickerSheet, other: PickerSheet) -> Bool { MainActor.assumeIsolated { one.picking === other.picking } }

    var body: some View {
        let _ = turn
        let shown = picking.shown(search: search), away = picking.away(search: search)
        VStack(alignment: .leading, spacing: 0) {
            HStack {
                Text(picking.title).headline(30)
                Spacer()
                TextButton(text: "Cancel", action: done).padding(.trailing, 10).keyboardShortcut(.cancelAction)
                WideButton(text: "Done") { picking.done(search: search); done() }
            }
            Entry(hint: "Search, or type a site", text: $search) { if picking.take(search: search) { search = ""; turn += 1 } }
                .focused($typing).padding(.horizontal, 16).frame(height: 44).card(12).padding(.vertical, 16)
            ScrollView {
                VStack(alignment: .leading, spacing: 18) {
                    grid(shown)
                    if !away.isEmpty { Text(picking.awayTitle).muted(); grid(away) }
                }.padding(.vertical, 6)
            }.scrollIndicators(.never)
            HStack(spacing: 10) { Text(picking.count).strong(); Text(picking.note).muted().lineLimit(1) }.padding(.top, 14)
        }
        .padding(26).frame(width: 720, height: 600).background(Ink.page).onAppear { typing = true }
    }

    private func grid(_ picks: [Pick]) -> some View {
        Columns(count: 7, gap: 8, lines: 18) {
            ForEach(picks, id: \.key) { pick in
                PickButton(pick: pick, size: 52) { picking.toggle(key: pick.key); turn += 1 }
                    .contextMenu { if pick.both { Button("Only the one on this Mac") { picking.separate(key: pick.key); turn += 1 } } }
            }
        }
    }
}

/// Something to pick, with a ring and a mark when it is.
struct PickButton: View {
    let pick: Pick
    let size: CGFloat
    let action: () -> Void

    var body: some View {
        Button(action: action) {
            VStack(spacing: 6) {
                Group2 {
                    if pick.group { Bundle4(apps: pick.apps, size: size) } else { AppIcon(app: pick.key, size: size, marks: true) }
                }
                .padding(5).overlay(RoundedRectangle(cornerRadius: size / 3).strokeBorder(pick.on ? Ink.text : .clear, lineWidth: 2))
                .overlay(alignment: .topTrailing) {
                    if pick.on { Icon(glyph: pick.always ? .lock : .check, size: 12, color: Ink.page, line: 2).frame(width: 20, height: 20).background(Ink.text, in: Circle()).offset(x: 4, y: -4) }
                }
                Text(pick.name).plain(13).lineLimit(1).truncationMode(.tail)
            }.frame(maxWidth: .infinity)
        }.buttonStyle(Press()).disabled(pick.always).accessibilityLabel(pick.name).accessibilityAddTraits(pick.on ? .isSelected : [])
    }
}

/// Closes groups for a while.
struct ClosePage: View {
    @EnvironmentObject private var model: Model
    @State var closing: Closing?
    @State private var turn = 0
    var done: () -> Void = {}

    var body: some View {
        let _ = turn
        VStack(alignment: .leading, spacing: 0) {
            if let closing {
                ScrollView {
                    VStack(alignment: .leading, spacing: 0) {
                        Text("Close something for a while").headline(38).fixedSize(horizontal: false, vertical: true)
                        VStack(spacing: 10) { ForEach(closing.groups, id: \.id) { group($0, closing.picks(group: $0.id)) } }.padding(.top, 24)
                        Flow(gap: 8, lines: 8) { ForEach(Array(closing.lengths.enumerated()), id: \.offset) { index, name in Option(text: name, on: closing.length == index) { closing.length = Int32(index); turn += 1 } } }.padding(.top, 24)
                    }.frame(maxWidth: .infinity, alignment: .leading)
                }.scrollIndicators(.never)
                Text(closing.warning).muted(15).frame(maxWidth: .infinity).padding(.vertical, 14)
                WideButton(text: closing.words, wide: true) { model.act { _ in closing.close() }; done() }.opacity(closing.ready ? 1 : 0.4).disabled(!closing.ready)
            }
        }
        .padding(.horizontal, 36).padding(.top, 40).padding(.bottom, 24).frame(maxWidth: 640, maxHeight: .infinity, alignment: .topLeading).frame(maxWidth: .infinity, alignment: .leading)
        .onAppear { if closing == nil { closing = Closing(desk: model.desk, face: model.face) } }
    }

    private func group(_ one: Closable, _ on: Bool) -> some View {
        Button { closing?.toggle(group: one.id); turn += 1 } label: {
            HStack(spacing: 14) {
                AppStack(apps: one.apps).frame(width: 98, alignment: .leading)
                VStack(alignment: .leading, spacing: 1) { Text(one.name).strong().lineLimit(1); Text(one.about).muted(13) }
                Spacer(minLength: 0)
            }.padding(.horizontal, 16).padding(.vertical, 13).card(16).overlay(RoundedRectangle(cornerRadius: 16).strokeBorder(on ? Ink.text : .clear, lineWidth: 2))
        }.buttonStyle(Press()).accessibilityLabel(one.name + (on ? ", chosen" : "")).accessibilityAddTraits(on ? .isSelected : [])
    }
}

/// Goes through the apps nobody sorted yet, several at a time.
struct SortPage: View {
    @EnvironmentObject private var model: Model
    @State var sorting: Sorting?
    @State private var turn = 0

    var body: some View {
        let _ = turn
        VStack(alignment: .leading, spacing: 0) {
            if let sorting {
                let here = sorting.here, there = sorting.there, ready = sorting.ready
                Text(sorting.title).headline(38)
                if here.isEmpty && there.isEmpty { Spacer() } else {
                    Text("Pick the ones that belong together.").muted(16).padding(.top, 8).padding(.bottom, 14)
                    ScrollView {
                        SortGrid(here: here, there: there, title: sorting.thereTitle) { sorting.toggle(app: $0); turn += 1 }.equatable().padding(.vertical, 6)
                    }.scrollIndicators(.never)
                }
                if let said = sorting.said {
                    HStack { Text(said).plain(); Spacer(); TextButton(text: "Undo", ink: Ink.text) { model.act { _ in sorting.undo() }; turn += 1 } }
                        .padding(.horizontal, 16).frame(height: 48).background(Color(red: 0.184, green: 0.169, blue: 0.149), in: RoundedRectangle(cornerRadius: 14)).padding(.top, 12)
                }
                if !here.isEmpty || !there.isEmpty {
                    HStack(spacing: 8) {
                        answer(.clock, "Count", .count)
                        answer(.out, "Leave out", .leave)
                        answer(.heart, "Essential", .essential)
                    }.padding(.top, 10).opacity(ready ? 1 : 0.4).disabled(!ready)
                }
            }
        }
        .padding(.horizontal, 36).padding(.top, 40).padding(.bottom, 24).frame(maxWidth: 640, maxHeight: .infinity, alignment: .topLeading).frame(maxWidth: .infinity, alignment: .leading)
        .onAppear {
            model.findApps()
            if sorting == nil { sorting = Sorting(desk: model.desk, face: model.face) }
        }
    }

    private func answer(_ glyph: Glyph, _ name: String, _ answer: Answer) -> some View {
        Button { model.act { _ in sorting?.answer(answer: answer) }; turn += 1 } label: {
            HStack(spacing: 10) { Icon(glyph: glyph); Text(name).strong() }.frame(maxWidth: .infinity).frame(height: 46).background(Ink.raised, in: RoundedRectangle(cornerRadius: 14))
        }.buttonStyle(Press()).accessibilityLabel(name)
    }
}

/// Only drawn again when something about the apps is different, and not every second.
private struct SortGrid: View, Equatable {
    let here: [Pick]
    let there: [Pick]
    let title: String
    let toggle: (String) -> Void

    nonisolated static func == (one: SortGrid, other: SortGrid) -> Bool { MainActor.assumeIsolated { one.here == other.here && one.there == other.there && one.title == other.title } }

    var body: some View {
        VStack(alignment: .leading, spacing: 18) {
            if !here.isEmpty { grid(here) }
            if !there.isEmpty { Text(title).muted(); grid(there) }
        }
    }

    private func grid(_ picks: [Pick]) -> some View {
        Columns(count: 6, gap: 8, lines: 18) { ForEach(picks, id: \.key) { pick in PickButton(pick: pick, size: 48) { toggle(pick.key) } } }
    }
}

/// Up to four icons in one, for a group.
struct Bundle4: View {
    let apps: [String]
    let size: CGFloat
    var body: some View {
        let cell = size * 0.36
        Columns(count: 2, gap: size * 0.08, lines: size * 0.08) { ForEach(apps.prefix(4), id: \.self) { AppIcon(app: $0, size: cell) } }
            .frame(width: cell * 2 + size * 0.08).frame(width: size, height: size).background(Ink.raised, in: RoundedRectangle(cornerRadius: size * 0.26))
    }
}

struct MorningsPage: View {
    @EnvironmentObject private var model: Model
    @State var draft: Mornings?
    @State var chosen = "focus"
    @State private var turn = 0

    var body: some View {
        let _ = turn
        VStack(alignment: .leading, spacing: 0) {
            if let draft {
                ScrollView {
                    VStack(alignment: .leading, spacing: 0) {
                        HStack { Text("Mornings").headline(38); Spacer(); Switch(name: "Morning gate", on: draft.on) { draft.on = $0; turn += 1 } }.padding(.bottom, 24)
                        if draft.on {
                            Flow { Text("Keep \(draft.closes) closed until I do").plain(21, Ink.muted); chip("focus", "\(draft.focus) min"); Text("of anything").plain(21, Ink.muted) }
                            if chosen == "focus" { step("Each morning", "\(draft.focus) min") }
                        }
                        Text("Focus").headline(28).padding(.top, 36).padding(.bottom, 16)
                        Flow { Text("Focus for").plain(21, Ink.muted); chip("timer", "\(draft.timer) min"); Text("then a break of").plain(21, Ink.muted); chip("rest", "\(draft.rest) min") }
                        if chosen == "timer" { step("Until it rings", "\(draft.timer) min") }
                        if chosen == "rest" { step("Each break", "\(draft.rest) min") }
                        Text("Passes").headline(28).padding(.top, 36).padding(.bottom, 16)
                        Flow { Text("Allow").plain(21, Ink.muted); chip("passes", "\(draft.passes)"); Text(draft.passes == 1 ? "pass a week, of" : "passes a week, of").plain(21, Ink.muted); chip("length", "\(draft.length) min") }
                        if chosen == "passes" { step("Each week", "\(draft.passes)") }
                        if chosen == "length" { step("Each pass", "\(draft.length) min") }
                        Text("A pass opens everything for a moment, for when you really need it.").muted(15).padding(.top, 14)
                        HStack { Text("Evenings").headline(28); Spacer(); Switch(name: "Wind-down", on: draft.winds) { draft.winds = $0; turn += 1 } }.padding(.top, 36).padding(.bottom, 16)
                        if draft.winds {
                            Flow { Text("Close").plain(21, Ink.muted); chip("closes", draft.evenings); Text("at").plain(21, Ink.muted); chip("from", draft.from); Text("until morning").plain(21, Ink.muted) }
                            if chosen == "from" { step("Each evening", draft.from) }
                            if chosen == "closes" {
                                VStack(spacing: 0) {
                                    ForEach(draft.choices, id: \.id) { one in
                                        Rule()
                                        HStack { Text(one.name).plain(); Spacer(); Switch(name: one.name, on: one.on) { draft.choose(group: one.id, on: $0); turn += 1 } }.frame(minHeight: 50)
                                    }
                                    Rule()
                                }.padding(.top, 14)
                            }
                        } else { Text("Nothing closes for the night.").muted(15) }
                        if let note = draft.note { starred(note, 15).padding(.top, 14) }
                    }.frame(maxWidth: .infinity, alignment: .leading)
                }.scrollIndicators(.never)
                if draft.changed { HStack { Spacer(); TextButton(text: "Undo") { self.draft = Mornings(desk: model.desk) }; WideButton(text: "Save") { model.act { _ in draft.save() }; self.draft = Mornings(desk: model.desk) }.padding(.leading, 10) } }
            }
        }
        .padding(.horizontal, 36).padding(.top, 40).padding(.bottom, 16).frame(maxWidth: 640, maxHeight: .infinity, alignment: .topLeading).frame(maxWidth: .infinity, alignment: .leading)
        .onAppear { if draft == nil { draft = Mornings(desk: model.desk) } }
    }

    private func chip(_ part: String, _ text: String) -> some View { Chip(text: text, on: chosen == part) { chosen = part } before: { EmptyView() } }
    private func step(_ label: String, _ value: String) -> some View { Stepper2(label: label, value: value) { up in draft?.change(part: chosen, up: up); turn += 1 }.frame(maxWidth: 360).padding(.top, 12) }
}

struct ChangesPage: View {
    @EnvironmentObject private var model: Model

    var body: some View {
        let log = model.face.log()
        ScrollView {
            VStack(alignment: .leading, spacing: 0) {
                Text("Changes").headline(38).padding(.bottom, 8)
                if log.isEmpty { Text("Nothing changed in the last week.").muted(15).padding(.top, 10) }
                ForEach(log, id: \.day) { day in
                    Text(day.day).muted().padding(.top, 22).padding(.bottom, 6)
                    ForEach(Array(day.entries.enumerated()), id: \.offset) { _, entry in
                        Rule()
                        HStack(alignment: .firstTextBaseline, spacing: 18) {
                            Text(entry.time).muted()
                            VStack(alignment: .leading, spacing: 4) {
                                ForEach(entry.lines, id: \.self) { Text($0).plain() }
                                if !entry.note.isEmpty { Text(entry.note).muted() }
                            }
                        }.padding(.vertical, 12).frame(maxWidth: .infinity, alignment: .leading)
                    }
                }
            }.padding(.horizontal, 36).padding(.top, 40).padding(.bottom, 24).frame(maxWidth: 640, alignment: .leading).frame(maxWidth: .infinity, alignment: .leading)
        }
    }
}
