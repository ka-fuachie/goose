import Foundation
import Shared
func mb() -> Double { var i = mach_task_basic_info(); var c = mach_msg_type_number_t(MemoryLayout.size(ofValue: i) / 4); _ = withUnsafeMutablePointer(to: &i) { $0.withMemoryRebound(to: integer_t.self, capacity: Int(c)) { task_info(mach_task_self_, task_flavor_t(MACH_TASK_BASIC_INFO), $0, &c) } }; return Double(i.resident_size) / 1048576 }
final class Nothing: Disk { func read(from: Int64) -> [String: String] { [:] }; func one(key: String) -> String? { nil }; func write(key: String, at: Int64, value: String?) {} }
final class Here: Computer { var fixed: Set<String> = ["mac:com.apple.finder"]; var zone: Zone = Utc(); func now() -> Int64 { 1_798_117_649_666 }; func doNewId() -> String { UUID().uuidString }; }
final class Utc: Zone { func ahead(time: Int64) -> Int64 { 0 } }
print("before", mb())
let desk = Desk(disk: Nothing(), computer: Here())
desk.change(wanted: desk.wanted.change(group: "social") { $0.doCopy(id: $0.id, name: $0.name, apps: ["a"], groups: $0.groups, kind: $0.kind) })
for i in 0..<2000 { let k = desk.startUse(app: i % 3 == 0 ? "a" : "b", now: 1_798_117_649_666 - Int64(i) * 60000); desk.endUse(key: k, now: 1_798_117_649_666 - Int64(i) * 60000 + 30000) }
_ = desk.status(app: "a", now: desk.now())
let t = Date(); for _ in 0..<1000 { _ = desk.status(app: "a", now: desk.now()) }
print("one look at 2000 uses:", Date().timeIntervalSince(t), "ms"); print("after", mb())
