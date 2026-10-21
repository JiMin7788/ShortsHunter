import XCTest
@testable import ShortsHunterCore

final class SirenRateTests: XCTestCase {
    func testRateFallsLinearlyFromOneToPointSixTwo() {
        XCTAssertEqual(SirenRate.rate(walked: 0, total: 100), 1.0, accuracy: 0.0001)
        XCTAssertEqual(SirenRate.rate(walked: 50, total: 100), 0.81, accuracy: 0.0001)
        XCTAssertEqual(SirenRate.rate(walked: 100, total: 100), 0.62, accuracy: 0.0001)
        XCTAssertEqual(SirenRate.rate(walked: 30, total: 200), 1.0 - 0.38 * 0.15, accuracy: 0.0001)
    }

    func testRateIsClampedAndSafe() {
        XCTAssertEqual(SirenRate.rate(walked: 150, total: 100), 0.62, accuracy: 0.0001, "never below the floor")
        XCTAssertEqual(SirenRate.rate(walked: -5, total: 100), 1.0, accuracy: 0.0001)
        XCTAssertEqual(SirenRate.rate(walked: 10, total: 0), 1.0, "no total → no progress, no division by zero")
    }

    func testRateFollowsTheWalkingScreenTotal() {
        // Shield started at 100 steps, 70 left: 30 walked of 100 (LockSnapshot.walkTotal), whatever unlockSteps is now.
        var s = LockSnapshot(state: .shielded(stepsRemaining: 70), day: 1, shieldCounted: true, shieldedAt: Date())
        s.shieldSteps = 100
        let total = s.walkTotal(fallback: 200) ?? 0
        XCTAssertEqual(SirenRate.rate(walked: total - 70, total: total), 1.0 - 0.38 * 0.3, accuracy: 0.0001)
    }
}
