import AppKit
import Shared
import SwiftUI

struct HomeView: View {
    @EnvironmentObject private var model: Model

    var body: some View {
        HStack(spacing: 0) {
            VStack(alignment: .leading, spacing: 3) {
                ForEach([Place.today, .limits, .usage], id: \.self, content: link)
                Spacer()
                ForEach([Place.devices, .settings], id: \.self, content: link)
            }
            .padding(.horizontal, 14).padding(.top, 52).padding(.bottom, 18).frame(width: 200)
            Rectangle().fill(Ink.line).frame(width: 1)
            Group2 {
                switch model.place {
                case .today: TodayPage()
                case .limits: LimitsPage()
                case .usage: UsagePage()
                case .devices: DevicesPage()
                case .settings: SettingsPage()
                }
            }
            .frame(maxWidth: .infinity, maxHeight: .infinity)
        }
        .frame(minWidth: 1000, minHeight: 640).glowing().ignoresSafeArea()
    }

    private func link(_ place: Place) -> some View {
        let on = model.place == place
        return Button { model.place = place } label: {
            HStack(spacing: 10) {
                Icon(glyph: [.today: .today, .limits: .lock, .usage: .usage, .devices: .phone, .settings: .gear][place]!, color: on ? Ink.text : Ink.muted)
                on ? Text(place.rawValue).strong() : Text(place.rawValue).muted(15)
                Spacer()
                if place == .settings && (!model.refusing.isEmpty || model.update.waiting) { Circle().fill(Ink.muted).frame(width: 6, height: 6) }
            }
            .padding(.horizontal, 12).frame(height: 36).background(on ? Ink.raised : .clear, in: RoundedRectangle(cornerRadius: 9))
        }.buttonStyle(Press()).accessibilityAddTraits(on ? .isSelected : [])
    }
}

/// SwiftUI has a Group for this, but so have the rules.
struct Group2<Content: View>: View {
    @ViewBuilder let content: Content
    var body: some View { content }
}

/// A column on the right that is a little lighter.
struct Side<Content: View>: View {
    var width: CGFloat = 340
    @ViewBuilder let content: Content
    var body: some View {
        content.padding(.horizontal, 30).padding(.top, 40).padding(.bottom, 24).frame(width: width).frame(maxHeight: .infinity, alignment: .top)
            .background(.white.opacity(0.018)).overlay(alignment: .leading) { Rectangle().fill(Ink.line).frame(width: 1) }
    }
}

struct TodayPage: View {
    @EnvironmentObject private var model: Model
    @State private var open: String?

    var body: some View {
        let now = model.now, timer = now.timer, busy = timer.running || timer.paused
        HStack(spacing: 0) {
            VStack(alignment: .leading, spacing: 0) {
                HStack { Text(now.date).muted(15); Spacer(); Text(now.time).muted(15) }
                Spacer()
                Text(timer.title).headline(56).lineLimit(3).minimumScaleFactor(0.6)
                if !timer.next.isEmpty { Text(timer.next).muted(17).padding(.top, 12) }
                if busy {
                    Dots(text: timer.clock, height: 92).padding(.top, 38)
                    Ruler(part: timer.part, on: true).frame(maxWidth: 440).frame(height: 24).padding(.top, 26)
                }
                HStack(spacing: 20) {
                    Controls(size: busy ? 64 : 84)
                    if busy { RoundButton(glyph: .stop, name: "Stop", size: 48) { model.act { $0.desk.stopFocus() } } }
                    Text(timer.line).strong(17)
                }.padding(.top, busy ? 30 : 38)
                Spacer()
                Spacer()
            }
            .padding(.horizontal, 40).padding(.top, 40).padding(.bottom, 24).frame(maxWidth: .infinity, alignment: .leading)
            Side {
                VStack(alignment: .leading, spacing: 0) {
                    ScrollView {
                        VStack(alignment: .leading, spacing: 0) {
                            Text("Tasks").strong().padding(.bottom, 6)
                            if now.tasks.isEmpty { Text("Nothing yet. Ten minutes of anything is fine too.").muted().padding(.vertical, 8) }
                            ForEach(now.tasks + now.done, id: \.id) { TaskLine(task: $0, first: $0.id == now.tasks.first?.id, open: $open) }
                            let groups = now.closed + now.open
                            if !groups.isEmpty {
                                Text("Distractions").strong().padding(.top, 30).padding(.bottom, 12)
                                VStack(spacing: 18) { ForEach(groups, id: \.id) { one in Button { model.edit(one.id) } label: { GroupLine(standing: one, wide: 84) }.buttonStyle(Press()) } }
                            }
                        }.frame(maxWidth: .infinity, alignment: .leading)
                    }.scrollIndicators(.never)
                    AddBox(hint: "Add a task") { text in model.act { $0.desk.addTask(title: text) } }.padding(.top, 14)
                }
            }
        }
    }
}

struct TaskLine: View {
    @EnvironmentObject private var model: Model
    let task: Shared.Task
    let first: Bool
    @Binding var open: String?
    @State private var title = ""
    @State private var next = ""

    var body: some View {
        let done = task.doneAt != nil
        VStack(alignment: .leading, spacing: 0) {
            HStack(spacing: 12) {
                Button { model.act { $0.desk.finishTask(id: task.id, done: !done) } } label: {
                    Circle().strokeBorder(done ? Ink.muted : Ink.muted.opacity(0.7), lineWidth: 1.5).background(done ? Ink.muted : .clear, in: Circle()).frame(width: 20, height: 20)
                        .overlay { if done { Icon(glyph: .check, size: 11, color: Ink.page, line: 2) } }.frame(width: 28, height: 36)
                }.buttonStyle(Press()).accessibilityLabel(done ? "Not done, \(task.title)" : "Done, \(task.title)")
                Button { toggle() } label: {
                    VStack(alignment: .leading, spacing: 1) {
                        Text(task.title).strong(15, done ? Ink.muted : Ink.text).strikethrough(done).lineLimit(2).multilineTextAlignment(.leading)
                        if !task.next.isEmpty && !done { Text(task.next).muted().lineLimit(1) }
                    }.frame(maxWidth: .infinity, alignment: .leading)
                }.buttonStyle(Press())
                if !done && !first { IconButton(glyph: .up, name: "Do first", size: 15) { model.act { $0.desk.doFirst(id: task.id) } } }
            }.frame(minHeight: 50)
            if open == task.id {
                VStack(alignment: .leading, spacing: 10) {
                    Entry(hint: "What", text: $title, done: save)
                    Rule()
                    Entry(hint: "The first small step", text: $next, done: save)
                    HStack { TextButton(text: "Delete") { open = nil; model.act { $0.desk.removeTask(id: task.id) } }; Spacer(); TextButton(text: "Save", ink: Ink.text, action: save) }
                }.padding(14).card(12).padding(.bottom, 8)
            }
        }
    }

    private func toggle() {
        title = task.title
        next = task.next
        open = open == task.id ? nil : task.id
    }

    private func save() {
        open = nil
        model.act { $0.desk.nameTask(id: task.id, title: title, next: next) }
    }
}

struct UsagePage: View {
    @EnvironmentObject private var model: Model
    @State private var group: String?

    var body: some View {
        let week = model.face.week(group: group), groups = model.face.groups
        HStack(spacing: 0) {
            ScrollView {
                VStack(alignment: .leading, spacing: 0) {
                    Text(week.title).muted(15)
                    HStack(alignment: .bottom) {
                        total(week)
                        Spacer()
                        Text(week.mostly).headline(21).multilineTextAlignment(.trailing).frame(maxWidth: 170, alignment: .trailing).padding(.bottom, 10)
                    }.padding(.top, 2)
                    if let stops = week.stops { Text(stops).muted(15) }
                    if !groups.isEmpty {
                        Flow(gap: 8, lines: 8) {
                            Option(text: "Everything", on: group == nil) { group = nil }
                            ForEach(groups, id: \.id) { one in Option(text: one.name, on: group == one.id) { group = one.id } }
                        }.padding(.top, 20)
                    }
                    heat(week).padding(.top, 26)
                }
                .padding(.horizontal, 40).padding(.top, 40).padding(.bottom, 24)
            }.scrollIndicators(.never)
            Side {
                ScrollView {
                    VStack(alignment: .leading, spacing: 0) {
                        Text("The last seven days").muted(15)
                        Text(week.total).strong(36).tracking(-1.2).padding(.top, 4)
                        bars(week).padding(.vertical, 22)
                        Rule()
                        ForEach(week.apps, id: \.app) { one in
                            HStack(spacing: 12) {
                                AppIcon(app: one.app, size: 32, marks: true)
                                Text(one.name).strong().lineLimit(1)
                                Spacer(minLength: 4)
                                Text(one.compared).muted(13)
                                Text(one.time).plain().fixedSize()
                            }.frame(minHeight: 50)
                        }
                    }.frame(maxWidth: .infinity, alignment: .leading)
                }.scrollIndicators(.never)
            }
        }
    }

    private func total(_ week: Week) -> Text {
        func number(_ value: Int64) -> Text { Text("\(value)").strong(80).tracking(-4.4) }
        func unit(_ name: String) -> Text { Text(" \(name)  ").plain(28, Ink.muted) }
        let hours = number(week.hours) + unit("h"), minutes = number(week.minutes) + unit("min")
        return week.hours == 0 ? minutes : week.minutes == 0 ? hours : hours + minutes
    }

    private static let warmth = [Color(red: 0.106, green: 0.098, blue: 0.086), Color(red: 0.2, green: 0.176, blue: 0.157), Color(red: 0.427, green: 0.294, blue: 0.255), Color(red: 0.753, green: 0.455, blue: 0.373)]

    private func heat(_ week: Week) -> some View {
        VStack(alignment: .leading, spacing: 6) {
            ForEach(Array(week.rows.enumerated()), id: \.offset) { _, row in
                HStack(spacing: 6) {
                    Text(row.day).muted(13).frame(width: 20, alignment: .leading)
                    ForEach(Array(row.heat.enumerated()), id: \.offset) { _, warm in RoundedRectangle(cornerRadius: 6).fill(UsagePage.warmth[warm.intValue]).frame(height: 24) }
                }
            }
            HStack(spacing: 6) {
                Color.clear.frame(width: 20, height: 1)
                ForEach(week.hoursAlong, id: \.self) { Text($0).muted(13).frame(maxWidth: .infinity, alignment: .leading) }
            }
        }.accessibilityElement().accessibilityLabel("\(week.total) in the last seven days")
    }

    private func bars(_ week: Week) -> some View {
        let days = week.days.map(\.int64Value), most = max(days.max() ?? 0, 1)
        return HStack(alignment: .bottom, spacing: 8) {
            ForEach(Array(days.enumerated()), id: \.offset) { index, minutes in
                VStack(spacing: 6) {
                    RoundedRectangle(cornerRadius: 6).fill(minutes > 0 ? UsagePage.warmth[index == days.count - 1 ? 3 : 2] : UsagePage.warmth[1]).frame(height: max(3, 90 * CGFloat(minutes) / CGFloat(most)))
                    Text(week.rows[index].day).muted(13)
                }
            }
        }.frame(height: 114, alignment: .bottom).accessibilityHidden(true)
    }
}

struct Option: View {
    let text: String
    let on: Bool
    let action: () -> Void
    var body: some View {
        Button(action: action) { Text(text).strong(14, on ? Ink.page : Ink.muted).padding(.horizontal, 14).frame(height: 34).background(on ? Ink.text : Ink.raised, in: Capsule()) }.buttonStyle(Press()).accessibilityAddTraits(on ? .isSelected : [])
    }
}

struct DevicesPage: View {
    @EnvironmentObject private var model: Model
    @State private var link = ""
    @State private var server = ""
    @State private var code = ""
    @State private var busy = false
    @State private var problem: String?
    @State private var given: Code?

    var body: some View {
        let devices = model.face.devices()
        ScrollView {
            VStack(alignment: .leading, spacing: 0) {
                if !devices.isEmpty { together(devices) } else if let invite = model.invite { asked(invite) } else { alone }
                if let problem { Text(problem).plain().padding(.top, 14) }
            }
            .frame(maxWidth: 480, alignment: .leading).padding(.horizontal, 40).padding(.top, 60).padding(.bottom, 24).frame(maxWidth: .infinity, alignment: .leading)
        }
        .task(id: devices.count) { if !devices.isEmpty { given = nil; await model.wire?.lookAgain() } }
    }

    private func attempt(_ work: @escaping @MainActor () async -> String?) {
        busy = true
        problem = nil
        job { problem = await work(); busy = false }
    }

    private var alone: some View {
        VStack(alignment: .leading, spacing: 0) {
            Text("One limit,\nevery device").headline(44)
            starred("What you use on one device counts on all of them, and focus closes apps on all of them.").padding(.top, 16)
            starred("On your phone, open *Limits*, then *Devices*, then *Add a device*. It shows a code and your server.").padding(.top, 12)
            VStack(spacing: 0) {
                Entry(hint: "Code from your phone", text: $code, done: withCode).frame(height: 46).padding(.horizontal, 16)
                Rule()
                Entry(hint: "Server, or paste a link to join", text: $server, done: withCode).frame(height: 46).padding(.horizontal, 16)
            }.card(14).padding(.top, 24)
            WideButton(text: busy ? "One moment" : "Join") { withCode() }.padding(.top, 14)
        }
    }

    private func withCode() {
        let at = server.trimmingCharacters(in: .whitespacesAndNewlines)
        if at.contains("join") {
            problem = model.take(link: at) ? nil : "That is not a link from your server."
            return
        }
        let digits = code.filter { !$0.isWhitespace && $0 != "-" }
        guard !digits.isEmpty, !at.isEmpty, !busy else { return }
        let host = at.contains("://") ? at : "https://" + at
        guard Invite.companion.from(link: "\(host)/join#code=\(digits)", secure: ProcessInfo.processInfo.environment["GOOSE_DATA"] == nil) != nil else { return problem = "That does not look like a server." }
        attempt { await model.wire.join(host, "code", digits) }
    }

    private func asked(_ invite: Invite) -> some View {
        VStack(alignment: .leading, spacing: 0) {
            Text("Share with").headline(44, Ink.muted)
            Text("your server?").headline(44)
            Text(invite.host).strong(17).padding(.top, 20)
            starred("Everything this Mac has recorded goes there, and from there to your other devices: which apps and sites you used and when, your groups and your tasks.").padding(.top, 12)
            starred("Only go on if this is a server you set up yourself.").padding(.top, 12)
            HStack(spacing: 14) {
                WideButton(text: busy ? "One moment" : "Share") {
                    if !busy { attempt { let failed = await model.wire.join(invite.server, invite.how, invite.secret); if failed == nil { model.invite = nil }; return failed } }
                }
                TextButton(text: "Not now") { model.invite = nil; problem = nil }
            }.padding(.top, 26)
        }
    }

    private func together(_ devices: [DeviceLine]) -> some View {
        VStack(alignment: .leading, spacing: 0) {
            Text("Devices").headline(44)
            Text(model.face.tooOld() != nil ? "Update Goose to go on sharing." : model.wire?.online ?? true ? "They share their limits" : "Offline. What the others used comes in later.").muted(15).padding(.top, 6).padding(.bottom, 20)
            ForEach(devices, id: \.id) { device in
                Rule()
                HStack(spacing: 16) {
                    Icon(glyph: device.mac ? .mac : .phone, size: 24, color: Ink.muted)
                    VStack(alignment: .leading, spacing: 1) { Text(device.name).strong(); Text(device.line).muted() }
                    Spacer()
                    if device.leaving { TextButton(text: "Keep") { model.act { $0.desk.keepDevice(device: device.id) } } }
                    else { IconButton(glyph: .cross, name: "Take out \(device.name)", size: 14) { model.act { $0.desk.remove(device: device.id) } } }
                }.frame(minHeight: 68)
            }
            Rule()
            if let given, given.until > model.desk.now() {
                VStack(alignment: .leading, spacing: 12) {
                    Text("Works once, until \(model.face.clock(time: given.until))").muted()
                    Text(given.code).strong(36).tracking(4).textSelection(.enabled)
                    starred("Type it on the other device, and *\(model.desk.home?.host ?? "")* as the server.", 15)
                }.padding(20).frame(maxWidth: .infinity, alignment: .leading).card().padding(.top, 24)
            } else {
                WideButton(text: busy ? "One moment" : "Add a device", main: false) { if !busy { attempt { given = await model.wire.code(); return given == nil ? "Your server did not answer." : nil } } }.padding(.top, 24)
            }
        }
    }
}

struct SettingsPage: View {
    @EnvironmentObject private var model: Model
    @State private var states: [String: Browsers.Permission] = [:]

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 0) {
                Text("Settings").headline(44)
                UpdateCard().padding(.top, 24)
                if model.desk.home == nil {
                    HStack(spacing: 14) {
                        Icon(glyph: .phone, size: 24, color: Ink.muted)
                        VStack(alignment: .leading, spacing: 1) { Text("Goose on your phone?").strong(); Text("Share its limits with this Mac").muted() }
                        Spacer()
                        WideButton(text: "Share", main: false) { model.place = .devices }
                    }.padding(16).card().padding(.top, 24)
                }
                Text("Websites").strong(17).padding(.top, 28)
                Text("To close a site, Goose asks the browser which page it is on. macOS wants you to allow that for each one.").muted(15).padding(.top, 4).padding(.bottom, 14)
                ForEach(Browsers.installed, id: \.self, content: browser)
                ForEach(Browsers.installedSilent, id: \.self) { id in
                    line(id, "Does not say which page it is on, so only the whole app can be closed") { EmptyView() }
                }
                Rule()
                Text("Menu bar").strong(17).padding(.top, 34).padding(.bottom, 12)
                HStack(spacing: 8) { ForEach(BarStyle.allCases, id: \.self) { style in Option(text: style.rawValue, on: model.style == style) { model.style = style } } }
                Text("It only shows the time while the timer runs.").muted().padding(.top, 10)
                Text("Goose \(Bundle.main.object(forInfoDictionaryKey: "CFBundleShortVersionString") as? String ?? "")").muted(13).padding(.top, 34)
            }
            .frame(maxWidth: 560, alignment: .leading).padding(.horizontal, 40).padding(.top, 60).padding(.bottom, 24).frame(maxWidth: .infinity, alignment: .leading)
        }
        .onAppear(perform: look)
        // Said once.
        .onDisappear { if model.update.fresh { model.update = UpdateState() } }
        .onReceive(NotificationCenter.default.publisher(for: NSApplication.didBecomeActiveNotification)) { _ in look() }
    }

    private func look() {
        for id in Browsers.installed { DispatchQueue.global().async { let state = Browsers.permission(id, ask: false); DispatchQueue.main.async { states[id] = state } } }
    }

    private func line(_ id: String, _ about: String, @ViewBuilder _ end: () -> some View) -> some View {
        VStack(spacing: 0) {
            Rule()
            HStack(spacing: 14) {
                AppIcon(app: macApp + id, size: 32)
                VStack(alignment: .leading, spacing: 1) { Text(model.face.name(app: macApp + id)).strong(); Text(about).muted() }
                Spacer()
                end()
            }.frame(minHeight: 62)
        }
    }

    private func browser(_ id: String) -> some View {
        let state = states[id]
        return line(id, state == .allowed ? "Sites can be closed" : state == .denied ? "You said no. It can be changed in System Settings" : state == .closed ? "Open it once to allow it" : "Not allowed yet") {
            switch state {
            case .allowed: Icon(glyph: .check, color: Ink.mint).accessibilityLabel("Allowed")
            case .denied: WideButton(text: "Open settings", main: false) { NSWorkspace.shared.open(URL(string: "x-apple.systempreferences:com.apple.preference.security?Privacy_Automation")!) }
            default: WideButton(text: "Allow") { allow(id) }
            }
        }
    }

    private func allow(_ id: String) {
        let ask = { DispatchQueue.global().async { let state = Browsers.permission(id, ask: true); DispatchQueue.main.async { states[id] = state } } }
        guard states[id] == .closed, let url = NSWorkspace.shared.urlForApplication(withBundleIdentifier: id) else { return ask() }
        NSWorkspace.shared.openApplication(at: url, configuration: NSWorkspace.OpenConfiguration()) { _, _ in DispatchQueue.main.asyncAfter(deadline: .now() + 2) { ask() } }
    }
}
