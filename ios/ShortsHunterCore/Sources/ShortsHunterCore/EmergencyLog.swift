import Foundation

/// Pure helpers for the emergency-unlock log (timestamps). Mirrors Android `settings/EmergencyLog.kt`.
public enum EmergencyLog {
    /// Emergency unlocks allowed per local day (E4).
    public static let dailyLimit = 3
    /// Entries are kept this many days (Settings shows the last 30 days).
    public static let keepDays = 30

    /// Number of `entries` on the same local day as `now`.
    public static func countOnDay(_ entries: [Date], now: Date, timeZone: TimeZone) -> Int {
        let today = LocalDay.index(of: now, timeZone: timeZone)
        return entries.filter { LocalDay.index(of: $0, timeZone: timeZone) == today }.count
    }

    /// Unlocks left today. `usedToday == nil` means the log could not be read → 0 (fail-closed).
    public static func left(usedToday: Int?) -> Int {
        guard let used = usedToday else { return 0 }
        return max(0, dailyLimit - used)
    }

    /// Drops entries older than `keepDays` × 24 h before `now`; result sorted ascending.
    public static func prune(_ entries: [Date], now: Date, keepDays: Int = keepDays) -> [Date] {
        let cutoff = now.addingTimeInterval(-TimeInterval(keepDays) * 86_400)
        return entries.filter { $0 >= cutoff }.sorted()
    }

    /// JSON encoding (seconds since 1970).
    public static func encode(_ entries: [Date]) -> Data {
        (try? JSONEncoder().encode(entries.map { $0.timeIntervalSince1970 })) ?? Data("[]".utf8)
    }

    /// Strict decoding: corrupt data returns nil so callers fail closed (no emergency unlock).
    public static func decode(_ data: Data) -> [Date]? {
        guard let raw = try? JSONDecoder().decode([Double].self, from: data) else { return nil }
        return raw.map { Date(timeIntervalSince1970: $0) }
    }
}
