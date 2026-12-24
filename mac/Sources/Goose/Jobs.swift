// Not in a file that imports Shared, because that has a Task of its own.
typealias Job = Task<Void, Never>

func later(_ seconds: Double) async throws { try await Task.sleep(nanoseconds: UInt64(seconds * 1_000_000_000)) }

@MainActor @discardableResult
func job(_ work: @escaping @MainActor () async -> Void) -> Job { Task { @MainActor in await work() } }

/// Whether the job this is called from was called off.
func stopped() -> Bool { Task.isCancelled }
