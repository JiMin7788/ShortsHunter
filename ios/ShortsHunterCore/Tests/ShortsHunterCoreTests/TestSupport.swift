import Foundation
@testable import ShortsHunterCore

/// Fixed zone without DST so day math is deterministic.
let seoul = TimeZone(identifier: "Asia/Seoul")!

/// 2026-10-21 (Wednesday) at `hour:minute` in Seoul, plus `dayOffset` days.
func at(_ hour: Int, _ minute: Int = 0, dayOffset: Int = 0) -> Date {
    var cal = Calendar(identifier: .gregorian)
    cal.timeZone = seoul
    let base = cal.date(from: DateComponents(year: 2026, month: 10, day: 21, hour: hour, minute: minute))!
    return base.addingTimeInterval(TimeInterval(dayOffset) * 86_400)
}

/// Environment at `date` built through the production factory.
func env(_ date: Date, settings: HunterSettings = HunterSettings(), log: [Date]? = []) -> LockEnv {
    LockEnv.make(now: date, timeZone: seoul, settings: settings, emergencyLog: log)
}

/// Settings with free time and bedtime off unless given.
func cfg(freeTime: Int = 0, steps: Int = 100, grant: Int = 10, sleep: Bool = false) -> HunterSettings {
    HunterSettings(freeTimeMin: freeTime, unlockSteps: steps, unlockGrantMin: grant, sleepEnabled: sleep)
}

/// Snapshot already belonging to the day of `date`.
func snap(_ state: LockState, on date: Date, usage: Int = 0, armed: Int = 0, counted: Bool = false,
          strictUntil: Date? = nil, grant: Bool = false) -> LockSnapshot {
    LockSnapshot(state: state, day: LocalDay.index(of: date, timeZone: seoul), strictUntil: strictUntil,
                 usageMin: usage, armedThresholdMin: armed, shieldCounted: counted,
                 shieldedAt: state.isShielded ? date : nil, grantArmed: grant)
}

extension LockState {
    var isShielded: Bool {
        if case .shielded = self { return true }
        return false
    }
}

/// In-memory fake of the App Group store.
final class FakeStore: SharedStore {
    var settings = HunterSettings()
    var snapshot = LockSnapshot()
    var emergency: [Date]? = []
    var stats = StatsHistory()
    var selection: Data?
    var walk: WalkProgress?
    var notificationsAllowed: Bool?

    func loadSettings() -> HunterSettings { settings }
    func saveSettings(_ settings: HunterSettings) { self.settings = settings }
    func loadSnapshot() -> LockSnapshot { snapshot }
    func saveSnapshot(_ snapshot: LockSnapshot) { self.snapshot = snapshot }
    func loadEmergencyLog() -> [Date]? { emergency }
    func saveEmergencyLog(_ entries: [Date]) { emergency = entries }
    func loadStats() -> StatsHistory { stats }
    func saveStats(_ stats: StatsHistory) { self.stats = stats }
    func loadSelectionData() -> Data? { selection }
    func saveSelectionData(_ data: Data?) { selection = data }
    func loadWalk() -> WalkProgress? { walk }
    func saveWalk(_ walk: WalkProgress?) { self.walk = walk }
    func loadNotificationsAllowed() -> Bool? { notificationsAllowed }
    func saveNotificationsAllowed(_ allowed: Bool) { notificationsAllowed = allowed }
}
