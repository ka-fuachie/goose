import Foundation
import Shared
import SQLite3

/// Keeps what the Mac knows in one file.
final class Paper: Disk {
    private var db: OpaquePointer?
    private let forever = unsafeBitCast(-1, to: sqlite3_destructor_type.self)

    /// Kept in memory only without a file.
    init(_ file: URL?) {
        guard sqlite3_open(file?.path ?? ":memory:", &db) == SQLITE_OK else { fatalError("cannot open \(file?.path ?? "memory")") }
        for line in [
            "PRAGMA journal_mode = WAL", "PRAGMA synchronous = NORMAL", "PRAGMA busy_timeout = 3000",
            "CREATE TABLE IF NOT EXISTS kept (name TEXT PRIMARY KEY, at INTEGER NOT NULL, value TEXT NOT NULL) WITHOUT ROWID",
            "CREATE INDEX IF NOT EXISTS kept_at ON kept (at)",
        ] { sqlite3_exec(db, line, nil, nil, nil) }
    }

    private func run(_ sql: String, _ values: [Any], _ row: (OpaquePointer) -> Void = { _ in }) {
        var line: OpaquePointer?
        guard sqlite3_prepare_v2(db, sql, -1, &line, nil) == SQLITE_OK, let line else { fatalError(String(cString: sqlite3_errmsg(db))) }
        defer { sqlite3_finalize(line) }
        for (index, value) in values.enumerated() {
            if let number = value as? Int64 { sqlite3_bind_int64(line, Int32(index + 1), number) }
            else { sqlite3_bind_text(line, Int32(index + 1), value as? String, -1, forever) }
        }
        while sqlite3_step(line) == SQLITE_ROW { row(line) }
    }

    func read(from: Int64) -> [String: String] {
        var all: [String: String] = [:]
        run("SELECT name, value FROM kept WHERE at = 0 OR at >= ?", [from]) { all[String(cString: sqlite3_column_text($0, 0))] = String(cString: sqlite3_column_text($0, 1)) }
        return all
    }

    func one(key: String) -> String? {
        var found: String?
        run("SELECT value FROM kept WHERE name = ?", [key]) { found = String(cString: sqlite3_column_text($0, 0)) }
        return found
    }

    func write(key: String, at: Int64, value: String?) {
        if let value { run("INSERT OR REPLACE INTO kept (name, at, value) VALUES (?, ?, ?)", [key, at, value]) }
        else { run("DELETE FROM kept WHERE name = ?", [key]) }
    }
}
