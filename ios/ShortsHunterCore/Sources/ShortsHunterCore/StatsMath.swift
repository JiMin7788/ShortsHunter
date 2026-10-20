import Foundation

/// Counter increments for one local day (D10). Produced by the reducer as `LockEffect.stats`.
public struct StatsDelta: Codable, Equatable {
    /// Local day index (``LocalDay``) the increments belong to.
    public var day: Int
    /// Thresholds reached (free time, grant or strict limit used up), plus standing shields walked off.
    public var sessions: Int
    /// Shields raised by usage, plus standing shields walked off.
    public var sirens: Int
    /// Steps that counted toward lifting a shield.
    public var stepsWalked: Int
    /// Emergency unlocks used.
    public var emergencyUnlocks: Int
    /// Days whose last warning was not followed by the threshold (left in time).
    public var resisted: Int

    public init(day: Int, sessions: Int = 0, sirens: Int = 0, stepsWalked: Int = 0,
                emergencyUnlocks: Int = 0, resisted: Int = 0) {
        self.day = day
        self.sessions = sessions
        self.sirens = sirens
        self.stepsWalked = stepsWalked
        self.emergencyUnlocks = emergencyUnlocks
        self.resisted = resisted
    }
}

/// Stored counters of one local day. Days without a record count as all zero.
public struct DayStats: Codable, Equatable {
    public var day: Int
    public var sessions: Int = 0
    public var sirens: Int = 0
    public var stepsWalked: Int = 0
    public var emergencyUnlocks: Int = 0
    public var resisted: Int = 0

    public init(day: Int, sessions: Int = 0, sirens: Int = 0, stepsWalked: Int = 0,
                emergencyUnlocks: Int = 0, resisted: Int = 0) {
        self.day = day
        self.sessions = sessions
        self.sirens = sirens
        self.stepsWalked = stepsWalked
        self.emergencyUnlocks = emergencyUnlocks
        self.resisted = resisted
    }

    /// A streak day: no siren and no emergency unlock (D10).
    public var isSirenFree: Bool { sirens == 0 && emergencyUnlocks == 0 }
}

/// Everything the Stats screen needs, persisted in the App Group store. On-device counters only (P1/P2).
public struct StatsHistory: Codable, Equatable {
    /// Ascending by day, at most ``StatsMath/keepDays`` days.
    public var days: [DayStats] = []
    /// First monitored local day; streaks never count days before it.
    public var trackingSince: Int?
    /// Latest day with a siren or emergency unlock.
    public var lastBadDay: Int?
    /// Longest finished streak (the current run is added on read).
    public var bestFinishedStreak: Int = 0

    public init() {}
}

/// Pure stats arithmetic: merge deltas, streaks, 7-day series, totals.
public enum StatsMath {
    /// D10: 90 days of daily counters.
    public static let keepDays = 90

    /// Starts streak tracking on `day` if it hasn't started yet.
    public static func startTracking(_ h: StatsHistory, day: Int) -> StatsHistory {
        var n = h
        if n.trackingSince == nil { n.trackingSince = day }
        return n
    }

    /// Merges `delta` into its day, keeps the last 90 days (relative to `today`), updates streak bookkeeping.
    public static func apply(_ delta: StatsDelta, to h: StatsHistory, today: Int) -> StatsHistory {
        var n = startTracking(h, day: min(h.trackingSince ?? delta.day, delta.day))
        var day = n.days.first { $0.day == delta.day } ?? DayStats(day: delta.day)
        day.sessions += delta.sessions
        day.sirens += delta.sirens
        day.stepsWalked += delta.stepsWalked
        day.emergencyUnlocks += delta.emergencyUnlocks
        day.resisted += delta.resisted
        n.days = (n.days.filter { $0.day != delta.day } + [day])
            .filter { $0.day > today - keepDays }
            .sorted { $0.day < $1.day }

        let bad = delta.sirens > 0 || delta.emergencyUnlocks > 0
        if bad, delta.day > (n.lastBadDay ?? Int.min) {
            let finished = (delta.day - 1) - boundary(n)
            n.bestFinishedStreak = max(n.bestFinishedStreak, finished)
            n.lastBadDay = delta.day
        }
        return n
    }

    /// Consecutive siren-free days from `today` back to the last bad day or the tracking start (today included).
    public static func currentStreak(_ h: StatsHistory, today: Int) -> Int {
        guard let since = h.trackingSince, today >= since else { return 0 }
        return max(0, today - boundary(h))
    }

    /// Best of the finished streaks and the current one.
    public static func bestStreak(_ h: StatsHistory, today: Int) -> Int {
        max(h.bestFinishedStreak, currentStreak(h, today: today))
    }

    /// Seven entries, oldest first, ending with `today`; missing days are zero.
    public static func lastSevenDays(_ h: StatsHistory, today: Int) -> [DayStats] {
        (0..<7).map { offset in
            let d = today - 6 + offset
            return h.days.first { $0.day == d } ?? DayStats(day: d)
        }
    }

    /// Whether any stored day has a non-zero counter (Stats shows its empty state otherwise, like Android).
    public static func hasData(_ h: StatsHistory) -> Bool {
        h.days.contains { $0 != DayStats(day: $0.day) }
    }

    /// Counters of `day` (zero if no record).
    public static func day(_ h: StatsHistory, _ day: Int) -> DayStats {
        h.days.first { $0.day == day } ?? DayStats(day: day)
    }

    /// Sum of `days` (the returned `day` is the last day, or 0 when empty).
    public static func totals(_ days: [DayStats]) -> DayStats {
        days.reduce(into: DayStats(day: days.last?.day ?? 0)) { t, d in
            t.sessions += d.sessions
            t.sirens += d.sirens
            t.stepsWalked += d.stepsWalked
            t.emergencyUnlocks += d.emergencyUnlocks
            t.resisted += d.resisted
        }
    }

    /// Last day that cannot be part of the current run.
    private static func boundary(_ h: StatsHistory) -> Int {
        let beforeTracking = (h.trackingSince ?? Int.max) - 1
        return max(beforeTracking, h.lastBadDay ?? Int.min)
    }
}
