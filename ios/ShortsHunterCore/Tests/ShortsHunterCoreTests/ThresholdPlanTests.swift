import XCTest
@testable import ShortsHunterCore

final class ThresholdPlanTests: XCTestCase {
    func testComponentsSplitHoursAndMinutes() {
        XCTAssertEqual(ThresholdPlan.components(minutes: 125), DateComponents(hour: 2, minute: 5))
        XCTAssertEqual(ThresholdPlan.components(minutes: 30), DateComponents(hour: 0, minute: 30))
        XCTAssertEqual(ThresholdPlan.components(minutes: -4), DateComponents(hour: 0, minute: 0))
    }

    func testWarningOnlyWhenThresholdLeavesRoom() {
        XCTAssertNil(ThresholdPlan.warningTime(minutes: 0))
        XCTAssertNil(ThresholdPlan.warningTime(minutes: 1), "strict 1-minute limits come without a warning")
        XCTAssertEqual(ThresholdPlan.warningTime(minutes: 2), DateComponents(minute: 1))
        XCTAssertEqual(ThresholdPlan.warningTime(minutes: 120), DateComponents(minute: 1))
    }
}
