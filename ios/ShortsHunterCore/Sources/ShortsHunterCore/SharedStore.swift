import Foundation

/// App Group storage shared by the app and its extensions. All values are small JSON blobs.
public protocol SharedStore: AnyObject {
    func loadSettings() -> HunterSettings
    func saveSettings(_ settings: HunterSettings)
    func loadSnapshot() -> LockSnapshot
    func saveSnapshot(_ snapshot: LockSnapshot)
    /// nil = the log can't be read (container unavailable or corrupt) → callers fail closed.
    func loadEmergencyLog() -> [Date]?
    func saveEmergencyLog(_ entries: [Date])
    func loadStats() -> StatsHistory
    func saveStats(_ stats: StatsHistory)
    /// Opaque `FamilyActivitySelection` encoded by the app layer (tokens only, never app names or content).
    func loadSelectionData() -> Data?
    func saveSelectionData(_ data: Data?)
    func loadWalk() -> WalkProgress?
    func saveWalk(_ walk: WalkProgress?)
}

public extension SharedStore {
    /// Appends an emergency unlock and prunes entries older than 30 days.
    func recordEmergency(_ at: Date) {
        let entries = (loadEmergencyLog() ?? []) + [at]
        saveEmergencyLog(EmergencyLog.prune(entries, now: at))
    }

    /// Adds a stats delta (90-day window relative to `today`).
    func applyStats(_ delta: StatsDelta, today: Int) {
        saveStats(StatsMath.apply(delta, to: loadStats(), today: today))
    }
}

/// Progress of one walk on the walking screen. The pedometer reports steps cumulated since `startedAt`; only the
/// increase since the last report is sent to the reducer, so re-querying after a return to the foreground never
/// double counts.
public struct WalkProgress: Codable, Equatable {
    /// `LockSnapshot.shieldedAt` of the shield this walk belongs to.
    public var shieldedAt: Date
    /// Pedometer query start.
    public var startedAt: Date
    /// Cumulative steps already reported.
    public var reportedSteps: Int

    public init(shieldedAt: Date, startedAt: Date, reportedSteps: Int = 0) {
        self.shieldedAt = shieldedAt
        self.startedAt = startedAt
        self.reportedSteps = reportedSteps
    }

    /// Records a cumulative pedometer value and returns the new steps (never negative).
    public mutating func consume(cumulative: Int) -> Int {
        let delta = max(0, cumulative - reportedSteps)
        reportedSteps = max(reportedSteps, cumulative)
        return delta
    }
}

/// ``SharedStore`` on `UserDefaults(suiteName: appGroup)`.
public final class UserDefaultsSharedStore: SharedStore {
    /// App Group shared by `com.shortshunter.app` and its extensions.
    public static let appGroup = "group.com.shortshunter.app"

    private enum Key {
        static let settings = "settings.v1"
        static let snapshot = "snapshot.v1"
        static let emergency = "emergency.v1"
        static let stats = "stats.v1"
        static let selection = "selection.v1"
        static let walk = "walk.v1"
    }

    private let defaults: UserDefaults?

    /// `defaults == nil` models an unavailable App Group container.
    public init(defaults: UserDefaults?) {
        self.defaults = defaults
    }

    /// Store on the shared App Group container.
    public convenience init() {
        self.init(defaults: UserDefaults(suiteName: Self.appGroup))
    }

    public func loadSettings() -> HunterSettings { (decode(HunterSettings.self, Key.settings) ?? HunterSettings()).normalized() }
    public func saveSettings(_ settings: HunterSettings) { encode(settings.normalized(), Key.settings) }
    public func loadSnapshot() -> LockSnapshot { decode(LockSnapshot.self, Key.snapshot) ?? LockSnapshot() }
    public func saveSnapshot(_ snapshot: LockSnapshot) { encode(snapshot, Key.snapshot) }
    public func loadStats() -> StatsHistory { decode(StatsHistory.self, Key.stats) ?? StatsHistory() }
    public func saveStats(_ stats: StatsHistory) { encode(stats, Key.stats) }
    public func loadWalk() -> WalkProgress? { decode(WalkProgress.self, Key.walk) }
    public func saveWalk(_ walk: WalkProgress?) {
        guard let walk else { defaults?.removeObject(forKey: Key.walk); return }
        encode(walk, Key.walk)
    }

    public func loadEmergencyLog() -> [Date]? {
        guard let defaults else { return nil }
        guard let data = defaults.data(forKey: Key.emergency) else { return [] }
        return EmergencyLog.decode(data)
    }

    public func saveEmergencyLog(_ entries: [Date]) { defaults?.set(EmergencyLog.encode(entries), forKey: Key.emergency) }
    public func loadSelectionData() -> Data? { defaults?.data(forKey: Key.selection) }
    public func saveSelectionData(_ data: Data?) { defaults?.set(data, forKey: Key.selection) }

    private func decode<T: Decodable>(_ type: T.Type, _ key: String) -> T? {
        guard let data = defaults?.data(forKey: key) else { return nil }
        return try? JSONDecoder().decode(type, from: data)
    }

    private func encode<T: Encodable>(_ value: T, _ key: String) {
        guard let data = try? JSONEncoder().encode(value) else { return }
        defaults?.set(data, forKey: key)
    }
}
