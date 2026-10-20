import XCTest
@testable import ShortsHunterCore

final class SettingsTests: XCTestCase {
    func testDefaultsMatchSpec() {
        let s = HunterSettings()
        XCTAssertEqual(s.freeTimeMin, 0)
        XCTAssertEqual(s.unlockSteps, 100)
        XCTAssertEqual(s.unlockGrantMin, 10)
        XCTAssertTrue(s.sleepEnabled)
        XCTAssertEqual(s.sleepStartMinute, 1380)
        XCTAssertEqual(s.sleepEndMinute, 420)
        XCTAssertFalse(s.onboardingDone)
    }

    func testNormalizedClampsEveryRange() {
        let s = HunterSettings(freeTimeMin: 500, unlockSteps: 1, unlockGrantMin: 99,
                               sleepStartMinute: -5, sleepEndMinute: 5000).normalized()
        XCTAssertEqual(s.freeTimeMin, 120)
        XCTAssertEqual(s.unlockSteps, 10)
        XCTAssertEqual(s.unlockGrantMin, 60)
        XCTAssertEqual(s.sleepStartMinute, 0)
        XCTAssertEqual(s.sleepEndMinute, 1439)
        XCTAssertEqual(HunterSettings(freeTimeMin: -1, unlockSteps: 2000, unlockGrantMin: 1).normalized(),
                       HunterSettings(freeTimeMin: 0, unlockSteps: 1000, unlockGrantMin: 5))
    }

    func testDecodingMissingKeysKeepsDefaults() throws {
        let json = Data(#"{"freeTimeMin": 15, "onboardingDone": true}"#.utf8)
        let s = try JSONDecoder().decode(HunterSettings.self, from: json)
        XCTAssertEqual(s, HunterSettings(freeTimeMin: 15, onboardingDone: true))
        XCTAssertNil(s.pendingFreeTimeMin)
    }

    func testFreeTimeRequestWaitsForDayRoll() {
        var s = HunterSettings(freeTimeMin: 10)
        s.requestFreeTime(500)
        XCTAssertEqual(s.freeTimeMin, 10)
        XCTAssertEqual(s.pendingFreeTimeMin, 120, "clamped")
        XCTAssertEqual(s.nextFreeTimeMin, 120)
        XCTAssertEqual(s.rolledOver(), HunterSettings(freeTimeMin: 120))
        s.requestFreeTime(10)
        XCTAssertNil(s.pendingFreeTimeMin, "picking today's value cancels the request")
        XCTAssertEqual(HunterSettings(pendingFreeTimeMin: -3).normalized().pendingFreeTimeMin, 0)
    }

    func testPendingFreeTimeSurvivesEncoding() throws {
        let s = HunterSettings(freeTimeMin: 5, pendingFreeTimeMin: 25)
        XCTAssertEqual(try JSONDecoder().decode(HunterSettings.self, from: JSONEncoder().encode(s)), s)
    }

    func testReducerUsesNormalizedSettings() {
        let noon = at(12)
        let wild = HunterSettings(freeTimeMin: 0, unlockSteps: 5, sleepEnabled: false)
        let (s, _) = LockStateMachine.reduce(LockSnapshot(), .dayRolled, env: env(noon, settings: wild), cfg: wild)
        XCTAssertEqual(s.state, .shielded(stepsRemaining: 10))
    }
}

final class SleepWindowTests: XCTestCase {
    func testSameDayWindow() {
        XCTAssertTrue(SleepWindow.contains(startMinute: 60, endMinute: 120, minuteOfDay: 60))
        XCTAssertTrue(SleepWindow.contains(startMinute: 60, endMinute: 120, minuteOfDay: 119))
        XCTAssertFalse(SleepWindow.contains(startMinute: 60, endMinute: 120, minuteOfDay: 120))
        XCTAssertFalse(SleepWindow.contains(startMinute: 60, endMinute: 120, minuteOfDay: 59))
    }

    func testWindowWrapsMidnight() {
        XCTAssertTrue(SleepWindow.contains(startMinute: 1380, endMinute: 420, minuteOfDay: 1380))
        XCTAssertTrue(SleepWindow.contains(startMinute: 1380, endMinute: 420, minuteOfDay: 0))
        XCTAssertTrue(SleepWindow.contains(startMinute: 1380, endMinute: 420, minuteOfDay: 419))
        XCTAssertFalse(SleepWindow.contains(startMinute: 1380, endMinute: 420, minuteOfDay: 420))
        XCTAssertFalse(SleepWindow.contains(startMinute: 1380, endMinute: 420, minuteOfDay: 720))
    }

    func testEmptyWindowWhenStartEqualsEnd() {
        XCTAssertFalse(SleepWindow.contains(startMinute: 600, endMinute: 600, minuteOfDay: 600))
    }

    func testMinuteOfDayAndEnvUseTimeZone() {
        XCTAssertEqual(SleepWindow.minuteOfDay(at(23, 15), timeZone: seoul), 23 * 60 + 15)
        XCTAssertTrue(env(at(23, 15)).inSleepWindow)
        XCTAssertFalse(env(at(23, 15), settings: HunterSettings(sleepEnabled: false)).inSleepWindow)
        XCTAssertFalse(env(at(12)).inSleepWindow)
    }

    func testLocalDayIndexIsConsecutiveAndZoneAware() {
        let today = LocalDay.index(of: at(0, 1), timeZone: seoul)
        XCTAssertEqual(LocalDay.index(of: at(23, 59), timeZone: seoul), today)
        XCTAssertEqual(LocalDay.index(of: at(0, 0, dayOffset: 1), timeZone: seoul), today + 1)
        // 00:30 in Seoul is still the previous day in UTC.
        XCTAssertEqual(LocalDay.index(of: at(0, 30), timeZone: TimeZone(secondsFromGMT: 0)!), today - 1)
        let c = LocalDay.components(ofIndex: today)
        XCTAssertEqual([c.year, c.month, c.day], [2026, 10, 21])
    }
}

final class EmergencyLogTests: XCTestCase {
    func testCountOnDayUsesLocalDate() {
        let entries = [at(0, 10), at(23, 50), at(23, 50, dayOffset: -1)]
        XCTAssertEqual(EmergencyLog.countOnDay(entries, now: at(12), timeZone: seoul), 2)
    }

    func testLeftIsFailClosed() {
        XCTAssertEqual(EmergencyLog.left(usedToday: 0), 3)
        XCTAssertEqual(EmergencyLog.left(usedToday: 5), 0)
        XCTAssertEqual(EmergencyLog.left(usedToday: nil), 0)
        XCTAssertNil(env(at(12), log: nil).emergencyUsedToday)
    }

    func testPruneKeepsThirtyDaysSorted() {
        let now = at(12)
        let old = now.addingTimeInterval(-31 * 86_400)
        let recent = now.addingTimeInterval(-29 * 86_400)
        XCTAssertEqual(EmergencyLog.prune([now, old, recent], now: now), [recent, now])
    }

    func testCodecRoundTripAndCorruptData() {
        let entries = [at(9), at(10)]
        XCTAssertEqual(EmergencyLog.decode(EmergencyLog.encode(entries)), entries)
        XCTAssertNil(EmergencyLog.decode(Data("not json".utf8)))
    }

    func testStoreRecordsAndPrunes() {
        let store = FakeStore()
        store.emergency = [at(12).addingTimeInterval(-40 * 86_400)]
        store.recordEmergency(at(12))
        XCTAssertEqual(store.emergency, [at(12)])
    }
}

final class StatsMathTests: XCTestCase {
    private let today = LocalDay.index(of: at(12), timeZone: seoul)

    func testApplyMergesSameDay() {
        var h = StatsHistory()
        h = StatsMath.apply(StatsDelta(day: today, sessions: 1, sirens: 1), to: h, today: today)
        h = StatsMath.apply(StatsDelta(day: today, stepsWalked: 100), to: h, today: today)
        XCTAssertEqual(h.days, [DayStats(day: today, sessions: 1, sirens: 1, stepsWalked: 100)])
        XCTAssertEqual(h.trackingSince, today)
    }

    func testApplyKeepsNinetyDays() {
        var h = StatsHistory()
        h = StatsMath.apply(StatsDelta(day: today - 95, resisted: 1), to: h, today: today - 95)
        h = StatsMath.apply(StatsDelta(day: today - 89, resisted: 1), to: h, today: today - 89)
        h = StatsMath.apply(StatsDelta(day: today, resisted: 1), to: h, today: today)
        XCTAssertEqual(h.days.map(\.day), [today - 89, today])
    }

    func testStreakCountsSirenFreeDaysSinceTracking() {
        var h = StatsMath.startTracking(StatsHistory(), day: today - 4)
        h = StatsMath.apply(StatsDelta(day: today - 2, resisted: 2), to: h, today: today - 2)
        XCTAssertEqual(StatsMath.currentStreak(h, today: today), 5)
        XCTAssertEqual(StatsMath.currentStreak(StatsHistory(), today: today), 0)
    }

    func testSirenOrEmergencyBreaksStreakAndKeepsBest() {
        var h = StatsMath.startTracking(StatsHistory(), day: today - 10)
        h = StatsMath.apply(StatsDelta(day: today - 3, sirens: 1), to: h, today: today - 3)
        XCTAssertEqual(h.bestFinishedStreak, 7)
        XCTAssertEqual(StatsMath.currentStreak(h, today: today), 3)
        h = StatsMath.apply(StatsDelta(day: today, emergencyUnlocks: 1), to: h, today: today)
        XCTAssertEqual(StatsMath.currentStreak(h, today: today), 0)
        XCTAssertEqual(StatsMath.bestStreak(h, today: today), 7)
    }

    func testLastSevenDaysFillsZerosAndTotals() {
        var h = StatsHistory()
        h = StatsMath.apply(StatsDelta(day: today - 1, sessions: 2, sirens: 1), to: h, today: today)
        h = StatsMath.apply(StatsDelta(day: today - 9, sessions: 5), to: h, today: today)
        let week = StatsMath.lastSevenDays(h, today: today)
        XCTAssertEqual(week.map(\.day), Array((today - 6)...today))
        XCTAssertEqual(week.map(\.sessions), [0, 0, 0, 0, 0, 2, 0])
        XCTAssertEqual(StatsMath.totals(week).sirens, 1)
        XCTAssertTrue(StatsMath.day(h, today).isSirenFree)
    }

    func testHasDataOnlyWithANonZeroCounter() {
        XCTAssertFalse(StatsMath.hasData(StatsHistory()))
        var h = StatsMath.startTracking(StatsHistory(), day: today)
        h.days = [DayStats(day: today - 1), DayStats(day: today)]
        XCTAssertFalse(StatsMath.hasData(h), "tracking alone and all-zero days are empty")
        h = StatsMath.apply(StatsDelta(day: today - 3, resisted: 1), to: h, today: today)
        XCTAssertTrue(StatsMath.hasData(h))
    }

    func testResistedDeltaFromDayRollLandsOnPreviousDay() {
        let store = FakeStore()
        let yesterday = at(21, dayOffset: -1)
        let start = snap(.warned, on: yesterday, armed: 30)
        let (_, fx) = LockStateMachine.reduce(start, .dayRolled, env: env(at(0, 1)), cfg: cfg(freeTime: 30))
        for case .stats(let delta) in fx { store.applyStats(delta, today: today) }
        XCTAssertEqual(StatsMath.day(store.stats, today - 1).resisted, 1)
        XCTAssertEqual(StatsMath.day(store.stats, today).resisted, 0)
    }
}

final class PersistenceTests: XCTestCase {
    func testSnapshotCodableRoundTrip() throws {
        let s = LockSnapshot(state: .granted(untilUsageMin: 42), day: 20_000, strictUntil: at(12), usageMin: 32,
                             armedThresholdMin: 10, shieldCounted: true, shieldedAt: at(11))
        let back = try JSONDecoder().decode(LockSnapshot.self, from: JSONEncoder().encode(s))
        XCTAssertEqual(back, s)
        for state in [LockState.monitoring, .warned, .shielded(stepsRemaining: 7), .sleepNotified] {
            XCTAssertEqual(try JSONDecoder().decode(LockState.self, from: JSONEncoder().encode(state)), state)
        }
    }

    func testSnapshotDecodesWithoutNewerFields() throws {
        let old = Data(#"{"state":{"granted":{"untilUsageMin":40}},"day":20000,"usageMin":30,"armedThresholdMin":10,"shieldCounted":false}"#.utf8)
        let s = try JSONDecoder().decode(LockSnapshot.self, from: old)
        XCTAssertEqual(s.state, .granted(untilUsageMin: 40))
        XCTAssertFalse(s.grantArmed)
        XCTAssertNil(s.shieldedAt)
        XCTAssertNil(s.shieldSteps)
    }

    func testShieldStepsSurviveEncoding() throws {
        let s = LockSnapshot(state: .shielded(stepsRemaining: 40), day: 20_000, shieldCounted: true,
                             shieldedAt: at(11), shieldSteps: 100)
        XCTAssertEqual(try JSONDecoder().decode(LockSnapshot.self, from: JSONEncoder().encode(s)).shieldSteps, 100)
    }

    func testNotificationsAllowedRoundTrip() {
        let suite = "shortshunter.tests.\(UUID().uuidString)"
        let defaults = UserDefaults(suiteName: suite)!
        defer { defaults.removePersistentDomain(forName: suite) }
        let store = UserDefaultsSharedStore(defaults: defaults)
        XCTAssertNil(store.loadNotificationsAllowed(), "never saved")
        store.saveNotificationsAllowed(false)
        XCTAssertEqual(store.loadNotificationsAllowed(), false)
        store.saveNotificationsAllowed(true)
        XCTAssertEqual(store.loadNotificationsAllowed(), true)
        XCTAssertNil(UserDefaultsSharedStore(defaults: nil).loadNotificationsAllowed())
    }

    func testWalkProgressNeverDoubleCounts() {
        var w = WalkProgress(shieldedAt: at(12), startedAt: at(12, 1))
        XCTAssertEqual(w.consume(cumulative: 30), 30)
        XCTAssertEqual(w.consume(cumulative: 30), 0, "re-query after foreground repeats the same total")
        XCTAssertEqual(w.consume(cumulative: 55), 25)
        XCTAssertEqual(w.consume(cumulative: 10), 0, "a smaller total never subtracts")
        XCTAssertEqual(w.reportedSteps, 55)
    }

    func testUnavailableContainerFailsClosed() {
        let store = UserDefaultsSharedStore(defaults: nil)
        XCTAssertNil(store.loadEmergencyLog())
        XCTAssertEqual(store.loadSettings(), HunterSettings())
        XCTAssertEqual(store.loadSnapshot(), LockSnapshot())
    }
}
