import XCTest
@testable import ShortsHunterCore

final class LockStateMachineTests: XCTestCase {
    private let noon = at(12)
    private var today: Int { LocalDay.index(of: noon, timeZone: seoul) }

    private func reduce(_ s: LockSnapshot, _ e: LockEvent, _ c: HunterSettings, at date: Date? = nil,
                        log: [Date]? = []) -> (LockSnapshot, [LockEffect]) {
        let d = date ?? noon
        return LockStateMachine.reduce(s, e, env: env(d, settings: c, log: log), cfg: c)
    }

    // MARK: dayRolled

    func testDayRolledWithFreeTimeArmsFullFreeTime() {
        let (s, fx) = reduce(LockSnapshot(), .dayRolled, cfg(freeTime: 30))
        XCTAssertEqual(s.state, .monitoring)
        XCTAssertEqual(s.day, today)
        XCTAssertEqual(s.armedThresholdMin, 30)
        XCTAssertEqual(fx, [.removeShield, .startMonitoring(thresholdMin: 30)])
    }

    func testDayRolledWithoutFreeTimeAppliesStandingShield() {
        let (s, fx) = reduce(LockSnapshot(), .dayRolled, cfg(freeTime: 0, steps: 120))
        XCTAssertEqual(s.state, .shielded(stepsRemaining: 120))
        XCTAssertFalse(s.shieldCounted)
        XCTAssertEqual(s.shieldedAt, noon)
        XCTAssertEqual(fx, [.applyShield, .startMonitoring(thresholdMin: 0)])
    }

    func testDayRolledAtBedtimeNeverShields() {
        let night = at(2)
        let (s, fx) = reduce(LockSnapshot(), .dayRolled, cfg(freeTime: 0, sleep: true), at: night)
        XCTAssertEqual(s.state, .monitoring)
        XCTAssertEqual(fx, [.removeShield, .startMonitoring(thresholdMin: 1)])
    }

    func testDayRolledSameDayIsNoOp() {
        let start = snap(.shielded(stepsRemaining: 40), on: noon, counted: true)
        let (s, fx) = reduce(start, .dayRolled, cfg(freeTime: 30))
        XCTAssertEqual(s, start)
        XCTAssertTrue(fx.isEmpty)
    }

    func testDayRolledFromShieldDropsShieldAndStopsSiren() {
        let yesterday = at(22, dayOffset: -1)
        let start = snap(.shielded(stepsRemaining: 40), on: yesterday, usage: 30, counted: true)
        let (s, fx) = reduce(start, .dayRolled, cfg(freeTime: 30))
        XCTAssertEqual(s.state, .monitoring)
        XCTAssertEqual(s.usageMin, 0)
        XCTAssertEqual(fx, [.stopSiren, .removeShield, .startMonitoring(thresholdMin: 30)])
    }

    func testDayRolledCountsResistedForPreviousDay() {
        let yesterday = at(20, dayOffset: -1)
        let start = snap(.warned, on: yesterday, armed: 30)
        let (_, fx) = reduce(start, .dayRolled, cfg(freeTime: 30))
        XCTAssertEqual(fx.first, .stats(StatsDelta(day: today - 1, resisted: 1)))
    }

    func testEventOnNewDayRollsFirstThenApplies() {
        let yesterday = at(20, dayOffset: -1)
        let start = snap(.granted(untilUsageMin: 40), on: yesterday, usage: 30, armed: 10)
        // Warning arrives after midnight before intervalDidStart was handled: the day resets, then the warning
        // applies to the fresh monitoring state.
        let (s, fx) = reduce(start, .thresholdWarning, cfg(freeTime: 30))
        XCTAssertEqual(s.state, .warned)
        XCTAssertEqual(s.usageMin, 0)
        XCTAssertEqual(fx, [.removeShield, .startMonitoring(thresholdMin: 30), .notify(.warning)])
    }

    // MARK: warning

    func testWarningNotifiesAndMarksWarned() {
        let (s, fx) = reduce(snap(.monitoring, on: noon, armed: 30), .thresholdWarning, cfg(freeTime: 30))
        XCTAssertEqual(s.state, .warned)
        XCTAssertEqual(fx, [.notify(.warning)])
    }

    func testWarningDuringGrantAlsoNotifies() {
        let (s, fx) = reduce(snap(.granted(untilUsageMin: 40), on: noon, usage: 30, armed: 10),
                             .thresholdWarning, cfg(freeTime: 30))
        XCTAssertEqual(s.state, .warned)
        XCTAssertEqual(fx, [.notify(.warning)])
    }

    func testWarningSuppressedAtBedtime() {
        let late = at(23, 30)
        let start = snap(.monitoring, on: late, armed: 30)
        let (s, fx) = reduce(start, .thresholdWarning, cfg(freeTime: 30, sleep: true), at: late)
        XCTAssertEqual(s, start)
        XCTAssertTrue(fx.isEmpty)
    }

    // MARK: threshold

    func testThresholdReachedShieldsAndSirens() {
        let (s, fx) = reduce(snap(.warned, on: noon, armed: 30), .thresholdReached, cfg(freeTime: 30, steps: 100))
        XCTAssertEqual(s.state, .shielded(stepsRemaining: 100))
        XCTAssertEqual(s.usageMin, 30)
        XCTAssertEqual(s.armedThresholdMin, 0)
        XCTAssertTrue(s.shieldCounted)
        XCTAssertEqual(fx, [.applyShield, .notify(.siren), .playSiren,
                            .stats(StatsDelta(day: today, sessions: 1, sirens: 1))])
    }

    func testThresholdReachedAtBedtimeOnlyNotifiesSleep() {
        let late = at(23, 30)
        let (s, fx) = reduce(snap(.monitoring, on: late, armed: 30), .thresholdReached,
                             cfg(freeTime: 30, sleep: true), at: late)
        XCTAssertEqual(s.state, .sleepNotified)
        XCTAssertEqual(fx, [.notify(.sleep), .stats(StatsDelta(day: today, sessions: 1))])
        XCTAssertFalse(fx.contains(.applyShield))
    }

    func testThresholdReachedIgnoredWhenShielded() {
        let start = snap(.shielded(stepsRemaining: 10), on: noon, counted: true)
        let (s, fx) = reduce(start, .thresholdReached, cfg(freeTime: 30))
        XCTAssertEqual(s, start)
        XCTAssertTrue(fx.isEmpty)
    }

    func testGrantUsedReshields() {
        let start = snap(.granted(untilUsageMin: 40), on: noon, usage: 30, armed: 10)
        let (s, fx) = reduce(start, .grantUsed, cfg(freeTime: 30, steps: 50))
        XCTAssertEqual(s.state, .shielded(stepsRemaining: 50))
        XCTAssertEqual(s.usageMin, 40)
        XCTAssertEqual(fx.first, .applyShield)
    }

    func testGrantUsedIgnoredWhileMonitoring() {
        let start = snap(.monitoring, on: noon, armed: 30)
        XCTAssertTrue(reduce(start, .grantUsed, cfg(freeTime: 30)).1.isEmpty)
    }

    // MARK: steps

    func testStepsWalkedCountsDown() {
        let (s, fx) = reduce(snap(.shielded(stepsRemaining: 100), on: noon, counted: true), .stepsWalked(30), cfg())
        XCTAssertEqual(s.state, .shielded(stepsRemaining: 70))
        XCTAssertEqual(fx, [.stats(StatsDelta(day: today, stepsWalked: 30))])
    }

    func testStepsCompleteStartsGrant() {
        let start = snap(.shielded(stepsRemaining: 20), on: noon, usage: 30, counted: true)
        let (s, fx) = reduce(start, .stepsWalked(25), cfg(freeTime: 30, grant: 15))
        XCTAssertEqual(s.state, .granted(untilUsageMin: 45))
        XCTAssertEqual(s.armedThresholdMin, 15)
        XCTAssertNil(s.shieldedAt)
        XCTAssertEqual(fx, [.stopSiren, .removeShield, .startMonitoring(thresholdMin: 15),
                            .stats(StatsDelta(day: today, stepsWalked: 20))])
    }

    func testStandingShieldWalkedOffCountsSiren() {
        let start = snap(.shielded(stepsRemaining: 5), on: noon, counted: false)
        let (_, fx) = reduce(start, .stepsWalked(5), cfg(freeTime: 0))
        XCTAssertEqual(fx.last, .stats(StatsDelta(day: today, sessions: 1, sirens: 1, stepsWalked: 5)))
    }

    func testStepsIgnoredWhenNotShielded() {
        let start = snap(.monitoring, on: noon, armed: 30)
        let (s, fx) = reduce(start, .stepsWalked(50), cfg(freeTime: 30))
        XCTAssertEqual(s, start)
        XCTAssertTrue(fx.isEmpty)
        XCTAssertTrue(reduce(snap(.shielded(stepsRemaining: 9), on: noon), .stepsWalked(0), cfg()).1.isEmpty)
    }

    // MARK: emergency + strict

    func testEmergencyUnlockRemovesShieldAndStartsStrict() {
        let start = snap(.shielded(stepsRemaining: 80), on: noon, usage: 30, counted: true)
        let (s, fx) = reduce(start, .emergencyUnlock, cfg(freeTime: 30), log: [at(9)])
        XCTAssertEqual(s.state, .monitoring)
        XCTAssertEqual(s.strictUntil, noon.addingTimeInterval(30 * 60))
        XCTAssertEqual(s.armedThresholdMin, 1)
        XCTAssertEqual(fx, [.stopSiren, .removeShield, .recordEmergency(noon), .startMonitoring(thresholdMin: 1),
                            .stats(StatsDelta(day: today, emergencyUnlocks: 1))])
    }

    func testEmergencyRejectedAtDailyLimit() {
        let start = snap(.shielded(stepsRemaining: 80), on: noon, counted: true)
        let (s, fx) = reduce(start, .emergencyUnlock, cfg(), log: [at(8), at(9), at(10)])
        XCTAssertEqual(s, start)
        XCTAssertTrue(fx.isEmpty)
    }

    func testEmergencyLimitResetsOnNewDay() {
        let start = snap(.shielded(stepsRemaining: 80), on: noon, counted: true)
        let yesterdayLog = [at(8, dayOffset: -1), at(9, dayOffset: -1), at(10, dayOffset: -1)]
        XCTAssertEqual(reduce(start, .emergencyUnlock, cfg(), log: yesterdayLog).0.state, .monitoring)
    }

    func testEmergencyFailsClosedWhenLogUnreadable() {
        let start = snap(.shielded(stepsRemaining: 80), on: noon, counted: true)
        let (s, fx) = reduce(start, .emergencyUnlock, cfg(), log: nil)
        XCTAssertEqual(s, start)
        XCTAssertTrue(fx.isEmpty)
    }

    func testEmergencyIgnoredWhenNotShielded() {
        XCTAssertTrue(reduce(snap(.monitoring, on: noon, armed: 30), .emergencyUnlock, cfg(freeTime: 30)).1.isEmpty)
    }

    func testStrictWindowMakesGrantOneMinute() {
        let start = snap(.shielded(stepsRemaining: 10), on: noon, counted: true, strictUntil: noon.addingTimeInterval(600))
        let (s, fx) = reduce(start, .stepsWalked(10), cfg(freeTime: 30, grant: 20))
        XCTAssertEqual(s.armedThresholdMin, 1)
        XCTAssertTrue(fx.contains(.startMonitoring(thresholdMin: 1)))
    }

    func testStrictWindowIgnoresFreeTimeAcrossMidnight() {
        let lateYesterday = at(23, 50, dayOffset: -1)
        let start = snap(.monitoring, on: lateYesterday, armed: 1, strictUntil: lateYesterday.addingTimeInterval(1800))
        let justAfterMidnight = at(0, 5)
        let (s, fx) = reduce(start, .dayRolled, cfg(freeTime: 30), at: justAfterMidnight)
        XCTAssertEqual(fx, [.removeShield, .startMonitoring(thresholdMin: 1)])
        XCTAssertNotNil(s.strictUntil)
    }

    func testStrictExpiresAfterThirtyMinutes() {
        let start = snap(.shielded(stepsRemaining: 10), on: noon, counted: true, strictUntil: at(11, 59))
        let (s, _) = reduce(start, .stepsWalked(10), cfg(freeTime: 30, grant: 20))
        XCTAssertEqual(s.armedThresholdMin, 20)
    }

    // MARK: bedtime

    func testSleepStartedLiftsStandingShieldOnly() {
        let late = at(23)
        let c = cfg(freeTime: 0, sleep: true)
        let standing = snap(.shielded(stepsRemaining: 100), on: late, counted: false)
        let (s, fx) = reduce(standing, .sleepStarted, c, at: late)
        XCTAssertEqual(s.state, .monitoring)
        XCTAssertEqual(fx, [.removeShield, .startMonitoring(thresholdMin: 1)])

        let caught = snap(.shielded(stepsRemaining: 100), on: late, counted: true)
        XCTAssertTrue(reduce(caught, .sleepStarted, c, at: late).1.isEmpty)
    }

    func testSleepEndedAfterBedtimeThresholdRaisesStandingShield() {
        let morning = at(7)
        let start = snap(.sleepNotified, on: morning, usage: 30)
        let (s, fx) = reduce(start, .sleepEnded, cfg(freeTime: 30, sleep: true), at: morning)
        XCTAssertEqual(s.state, .shielded(stepsRemaining: 100))
        XCTAssertFalse(s.shieldCounted)
        XCTAssertEqual(fx, [.applyShield, .startMonitoring(thresholdMin: 0)])
        XCTAssertFalse(fx.contains(.notify(.siren)), "no siren sound at wake-up")
    }

    func testSleepEndedWithFreeTimeLeftIsNoOp() {
        let morning = at(7)
        let start = snap(.monitoring, on: morning, armed: 30)
        XCTAssertTrue(reduce(start, .sleepEnded, cfg(freeTime: 30, sleep: true), at: morning).1.isEmpty)
    }

    // MARK: resync

    func testResyncReappliesShieldAndClampsSteps() {
        let start = snap(.shielded(stepsRemaining: 500), on: noon, counted: true)
        let (s, fx) = reduce(start, .resync, cfg(steps: 100))
        XCTAssertEqual(s.state, .shielded(stepsRemaining: 100))
        XCTAssertEqual(fx, [.applyShield, .startMonitoring(thresholdMin: 0)])
    }

    func testResyncMonitoringArmsRemainingFreeTime() {
        let start = snap(.monitoring, on: noon, usage: 10, armed: 20)
        let (s, fx) = reduce(start, .resync, cfg(freeTime: 45))
        XCTAssertEqual(s.armedThresholdMin, 35)
        XCTAssertEqual(fx, [.removeShield, .startMonitoring(thresholdMin: 35)])
    }

    func testResyncWhenFreeTimeSetToZeroShieldsNow() {
        let start = snap(.monitoring, on: noon, armed: 30)
        XCTAssertEqual(reduce(start, .resync, cfg(freeTime: 0)).0.state, .shielded(stepsRemaining: 100))
    }

    func testResyncGrantRestartsRemainingGrant() {
        let start = snap(.granted(untilUsageMin: 40), on: noon, usage: 30, armed: 10)
        let (s, fx) = reduce(start, .resync, cfg(freeTime: 30, grant: 10))
        XCTAssertEqual(s.state, .granted(untilUsageMin: 40))
        XCTAssertEqual(fx, [.removeShield, .startMonitoring(thresholdMin: 10)])
    }

    func testResyncSameDayIgnoresPendingFreeTime() {
        var c = cfg(freeTime: 30)
        c.requestFreeTime(90)
        let (s, fx) = reduce(snap(.monitoring, on: noon, usage: 0, armed: 30), .resync, c)
        XCTAssertEqual(s.armedThresholdMin, 30)
        XCTAssertEqual(fx, [.removeShield, .startMonitoring(thresholdMin: 30)])
    }

    // MARK: free-time change (Lead decision Q3) + settingsChanged

    func testDayRollAppliesPendingFreeTime() {
        var c = cfg(freeTime: 0)
        c.requestFreeTime(45)
        let yesterday = at(20, dayOffset: -1)
        let (s, fx) = reduce(snap(.shielded(stepsRemaining: 100), on: yesterday), .dayRolled, c)
        XCTAssertEqual(s.state, .monitoring)
        XCTAssertEqual(fx, [.stopSiren, .removeShield, .startMonitoring(thresholdMin: 45)])
    }

    func testSettingsForEventRollsPendingOnlyOnNewDay() {
        var c = cfg(freeTime: 10)
        c.requestFreeTime(20)
        let e = env(noon, settings: c)
        let sameDay = LockStateMachine.settings(for: snap(.monitoring, on: noon), env: e, cfg: c)
        XCTAssertEqual(sameDay.freeTimeMin, 10)
        XCTAssertEqual(sameDay.pendingFreeTimeMin, 20)
        let newDay = LockStateMachine.settings(for: snap(.monitoring, on: at(12, dayOffset: -1)), env: e, cfg: c)
        XCTAssertEqual(newDay.freeTimeMin, 20)
        XCTAssertNil(newDay.pendingFreeTimeMin)
        XCTAssertEqual(LockStateMachine.settings(for: LockSnapshot(), env: e, cfg: c).freeTimeMin, 20,
                       "first start counts as a day start")
    }

    func testSettingsChangedClampsShieldWithoutEffects() {
        let start = snap(.shielded(stepsRemaining: 300), on: noon, counted: true)
        let (s, fx) = reduce(start, .settingsChanged, cfg(steps: 50))
        XCTAssertEqual(s.state, .shielded(stepsRemaining: 50))
        XCTAssertTrue(fx.isEmpty)
        XCTAssertEqual(reduce(snap(.shielded(stepsRemaining: 20), on: noon), .settingsChanged, cfg(steps: 500)).0.state,
                       .shielded(stepsRemaining: 20), "raising steps never lengthens a running shield")
    }

    func testSettingsChangedNeverRestartsRunningThreshold() {
        let running = [snap(.monitoring, on: noon, usage: 0, armed: 30),
                       snap(.warned, on: noon, usage: 0, armed: 30),
                       snap(.granted(untilUsageMin: 40), on: noon, usage: 30, armed: 10, grant: true)]
        for start in running {
            let (s, fx) = reduce(start, .settingsChanged, cfg(freeTime: 30, steps: 200, grant: 5))
            XCTAssertEqual(s, start)
            XCTAssertTrue(fx.isEmpty, "\(start.state)")
        }
    }

    func testSleepModeTurnedOffAtBedtimeShieldsWithoutFreeTime() {
        let late = at(23, 30)
        let night = snap(.monitoring, on: late, usage: 0, armed: 1) // free time 0, bedtime 1-minute threshold
        let (s, fx) = reduce(night, .settingsChanged, cfg(freeTime: 0, sleep: false), at: late)
        XCTAssertEqual(s.state, .shielded(stepsRemaining: 100))
        XCTAssertEqual(fx, [.applyShield, .startMonitoring(thresholdMin: 0)])
    }

    func testSettingsChangedBedtimeOffShieldsUsedUpFreeTime() {
        let late = at(23, 30)
        let start = snap(.sleepNotified, on: late, usage: 30)
        let (s, fx) = reduce(start, .settingsChanged, cfg(freeTime: 30, sleep: false), at: late)
        XCTAssertEqual(s.state, .shielded(stepsRemaining: 100))
        XCTAssertEqual(fx, [.applyShield, .startMonitoring(thresholdMin: 0)])
    }

    func testSettingsChangedIntoBedtimeLiftsStandingShield() {
        let late = at(23, 30)
        let standing = snap(.shielded(stepsRemaining: 100), on: late, counted: false)
        let (s, fx) = reduce(standing, .settingsChanged, cfg(freeTime: 0, sleep: true), at: late)
        XCTAssertEqual(s.state, .monitoring)
        XCTAssertEqual(fx, [.removeShield, .startMonitoring(thresholdMin: 1)])
    }

    func testSettingsChangedOnNewDayStartsTheDay() {
        var c = cfg(freeTime: 0)
        c.requestFreeTime(15)
        let (s, fx) = reduce(snap(.granted(untilUsageMin: 10), on: at(21, dayOffset: -1)), .settingsChanged, c)
        XCTAssertEqual(s.day, today)
        XCTAssertEqual(fx, [.removeShield, .startMonitoring(thresholdMin: 15)])
    }

    func testResyncAfterGrantWarningReArmsOneGrantMinute() {
        let start = snap(.warned, on: noon, usage: 30, armed: 10, grant: true)
        let (s, fx) = reduce(start, .resync, cfg(freeTime: 30))
        XCTAssertEqual(s.state, .warned)
        XCTAssertTrue(s.grantArmed)
        XCTAssertEqual(s.armedThresholdMin, 1)
        XCTAssertEqual(s.usageMin, 39, "usage + armed still ends at the grant's end (30 + 10)")
        XCTAssertEqual(fx, [.removeShield, .startMonitoring(thresholdMin: 1)])
        let (shielded, _) = reduce(s, .grantUsed, cfg(freeTime: 30))
        XCTAssertTrue(shielded.shieldCounted, "the grant ending is a counted siren, not a standing shield")
        XCTAssertFalse(shielded.grantArmed)
    }

    func testResyncAfterFreeTimeWarningReArmsOneLimitMinute() {
        let start = snap(.warned, on: noon, usage: 0, armed: 30)
        let (s, fx) = reduce(start, .resync, cfg(freeTime: 30))
        XCTAssertEqual(s.state, .warned)
        XCTAssertFalse(s.grantArmed)
        XCTAssertEqual(fx, [.removeShield, .startMonitoring(thresholdMin: 1)], "no fresh free time after a warning")
    }

    func testResyncAfterWarningBooksUsedMinutes() {
        let start = snap(.warned, on: noon, usage: 0, armed: 30)
        let (resynced, _) = reduce(start, .resync, cfg(freeTime: 30))
        XCTAssertEqual(resynced.usageMin, 29)
        let (reached, _) = reduce(resynced, .thresholdReached, cfg(freeTime: 30))
        XCTAssertEqual(reached.usageMin, 30, "free time fully booked, nothing handed out again later")
    }

    func testGrantFlagFollowsArmedEvent() {
        let (granted, _) = reduce(snap(.shielded(stepsRemaining: 5), on: noon, usage: 30, counted: true),
                                  .stepsWalked(5), cfg(freeTime: 30))
        XCTAssertTrue(granted.grantArmed)
        let (strict, _) = reduce(snap(.shielded(stepsRemaining: 5), on: noon, counted: true, grant: true),
                                 .emergencyUnlock, cfg())
        XCTAssertFalse(strict.grantArmed, "strict limit after an emergency is a limit event")
    }

    // MARK: R3 — free time under an unused standing shield

    func testFreeTimeChangeAppliesNowUnderUnusedStandingShield() {
        var c = cfg(freeTime: 0)
        c.requestFreeTime(20)
        let standing = snap(.shielded(stepsRemaining: 100), on: noon, usage: 0, counted: false)
        XCTAssertEqual(LockStateMachine.settings(for: standing, env: env(noon, settings: c), cfg: c),
                       cfg(freeTime: 20))
        let (s, fx) = reduce(standing, .settingsChanged, c)
        XCTAssertEqual(s.state, .monitoring)
        XCTAssertEqual(s.armedThresholdMin, 20)
        XCTAssertEqual(fx, [.removeShield, .startMonitoring(thresholdMin: 20)])
    }

    func testFreeTimeChangeWaitsWhenShieldFollowsUsage() {
        var c = cfg(freeTime: 0)
        c.requestFreeTime(20)
        for start in [snap(.shielded(stepsRemaining: 100), on: noon, usage: 10, counted: false),
                      snap(.shielded(stepsRemaining: 100), on: noon, usage: 0, counted: true)] {
            XCTAssertEqual(LockStateMachine.settings(for: start, env: env(noon, settings: c), cfg: c).pendingFreeTimeMin, 20)
            let (s, fx) = reduce(start, .settingsChanged, c)
            XCTAssertEqual(s.state, .shielded(stepsRemaining: 100))
            XCTAssertTrue(fx.isEmpty)
        }
    }

    func testFirstResyncStartsTheDay() {
        let (s, fx) = reduce(LockSnapshot(), .resync, cfg(freeTime: 15))
        XCTAssertEqual(s.day, today)
        XCTAssertEqual(fx, [.removeShield, .startMonitoring(thresholdMin: 15)])
    }

    // MARK: FIX1 B9 — walking screen total = the shield's starting steps

    func testShieldRecordsStartingSteps() {
        let (reached, _) = reduce(snap(.warned, on: noon, armed: 30), .thresholdReached, cfg(freeTime: 30, steps: 120))
        XCTAssertEqual(reached.shieldSteps, 120)
        XCTAssertEqual(reached.walkTotal(fallback: 999), 120)
        let (standing, _) = reduce(LockSnapshot(), .dayRolled, cfg(freeTime: 0, steps: 80))
        XCTAssertEqual(standing.shieldSteps, 80, "a standing shield records its steps too")
    }

    func testRaisingStepsMidShieldKeepsWalkTotal() {
        // Shield started at 100 steps, 70 left; "Steps to unlock" raised to 200 → still "30 of 100", not "130 of 200".
        var start = snap(.shielded(stepsRemaining: 70), on: noon, usage: 30, counted: true)
        start.shieldSteps = 100
        for event in [LockEvent.settingsChanged, .resync] {
            let (s, _) = reduce(start, event, cfg(freeTime: 30, steps: 200))
            XCTAssertEqual(s.stepsRemaining, 70, "\(event)")
            XCTAssertEqual(s.walkTotal(fallback: 200), 100, "\(event)")
        }
    }

    func testLoweringStepsMidShieldStaysWithinTotal() {
        var start = snap(.shielded(stepsRemaining: 70), on: noon, usage: 30, counted: true)
        start.shieldSteps = 100
        let (s, _) = reduce(start, .settingsChanged, cfg(freeTime: 30, steps: 50))
        XCTAssertEqual(s.stepsRemaining, 50)
        XCTAssertEqual(s.walkTotal(fallback: 50), 100, "progress never goes negative or above the total")
    }

    func testShieldStepsClearedWhenShieldLifts() {
        var shield = snap(.shielded(stepsRemaining: 10), on: noon, usage: 30, counted: true)
        shield.shieldSteps = 100
        let (granted, _) = reduce(shield, .stepsWalked(10), cfg(freeTime: 30))
        XCTAssertNil(granted.shieldSteps)
        XCTAssertNil(granted.walkTotal(fallback: 100))
        let (unlocked, _) = reduce(shield, .emergencyUnlock, cfg(freeTime: 30))
        XCTAssertNil(unlocked.shieldSteps)
        let (rolled, _) = reduce(shield, .dayRolled, cfg(freeTime: 30), at: at(12, dayOffset: 1))
        XCTAssertNil(rolled.shieldSteps)
    }

    func testWalkTotalFallbackForSnapshotsWithoutShieldSteps() {
        let legacy = snap(.shielded(stepsRemaining: 70), on: noon, counted: true)
        XCTAssertNil(legacy.shieldSteps)
        XCTAssertEqual(legacy.walkTotal(fallback: 100), 100)
        XCTAssertEqual(legacy.walkTotal(fallback: 50), 70, "never below the steps left")
    }

    // MARK: FIX3 L-Z2 — strict window ended without usage → foreground resync resumes the normal flow

    func testStrictEndedOnlyAfterTheWindowWhileMonitoring() {
        let unlock = at(11)
        let (afterUnlock, _) = reduce(snap(.shielded(stepsRemaining: 100), on: unlock, counted: true), .emergencyUnlock,
                                      cfg(freeTime: 0), at: unlock)
        XCTAssertEqual(afterUnlock.armedThresholdMin, LockStateMachine.strictThresholdMin)
        XCTAssertFalse(LockStateMachine.strictEnded(afterUnlock, env: env(at(11, 29))), "window still running")
        XCTAssertTrue(LockStateMachine.strictEnded(afterUnlock, env: env(at(11, 31))))
        XCTAssertFalse(LockStateMachine.strictEnded(afterUnlock, env: env(at(12, dayOffset: 1))), "a new day rolls instead")
        var shielded = afterUnlock
        shielded.state = .shielded(stepsRemaining: 100)
        XCTAssertFalse(LockStateMachine.strictEnded(shielded, env: env(at(11, 31))))
        XCTAssertFalse(LockStateMachine.strictEnded(snap(.monitoring, on: noon, armed: 30), env: env(noon)))
    }

    func testResyncAfterStrictEndedWithoutFreeTimeRaisesStandingShield() {
        let start = snap(.monitoring, on: noon, usage: 0, armed: 1, strictUntil: at(11, 30))
        let (s, fx) = reduce(start, .resync, cfg(freeTime: 0, steps: 100))
        XCTAssertEqual(s.state, .shielded(stepsRemaining: 100))
        XCTAssertFalse(s.shieldCounted, "a standing shield, not a siren")
        XCTAssertNil(s.strictUntil, "the ended window is forgotten")
        XCTAssertEqual(fx, [.applyShield, .startMonitoring(thresholdMin: 0)])
        XCTAssertFalse(LockStateMachine.strictEnded(s, env: env(noon)))
    }

    func testResyncAfterStrictEndedWithFreeTimeLeftArmsTheRest() {
        let start = snap(.monitoring, on: noon, usage: 5, armed: 1, strictUntil: at(11, 30))
        let (s, fx) = reduce(start, .resync, cfg(freeTime: 20))
        XCTAssertEqual(s.state, .monitoring)
        XCTAssertEqual(s.armedThresholdMin, 15)
        XCTAssertNil(s.strictUntil)
        XCTAssertEqual(fx, [.removeShield, .startMonitoring(thresholdMin: 15)])
        XCTAssertFalse(LockStateMachine.strictEnded(s, env: env(noon)), "fires once")
    }

    func testResyncInsideStrictWindowKeepsIt() {
        let start = snap(.monitoring, on: noon, usage: 0, armed: 1, strictUntil: at(12, 20))
        let (s, fx) = reduce(start, .resync, cfg(freeTime: 0))
        XCTAssertEqual(s.strictUntil, at(12, 20))
        XCTAssertEqual(fx, [.removeShield, .startMonitoring(thresholdMin: 1)])
    }

    func testStrictWindowConstantsAgree() {
        XCTAssertEqual(LockStateMachine.strictWindow, TimeInterval(LockStateMachine.strictWindowMin * 60))
        XCTAssertEqual(LockStateMachine.strictWindowMin, 30)
    }
}
