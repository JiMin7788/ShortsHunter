import Foundation

/// User settings shared by the app and its extensions through the App Group store.
///
/// Always read and written through ``normalized()``. Decoding is tolerant: a missing key keeps its default, so
/// older stored values survive new fields.
public struct HunterSettings: Codable, Equatable {
    /// D8: daily free time on the selected apps, minutes. 0 = no free time (shield at monitoring start).
    public var freeTimeMin: Int
    /// Steps to walk to lift the shield.
    public var unlockSteps: Int
    /// Usage minutes granted after a completed walk before the shield returns.
    public var unlockGrantMin: Int
    /// Bedtime (Sleep mode): thresholds only post the sleep notification, no shield.
    public var sleepEnabled: Bool
    /// Bedtime start, minute of day 0...1439 (D2: 23:00).
    public var sleepStartMinute: Int
    /// Bedtime end, minute of day 0...1439 (D2: 07:00).
    public var sleepEndMinute: Int
    /// Onboarding finished.
    public var onboardingDone: Bool

    public static let freeTimeRange = 0...120
    public static let unlockStepsRange = 10...1000
    public static let unlockGrantRange = 5...60
    public static let minuteRange = 0...1439

    public init(
        freeTimeMin: Int = 0,
        unlockSteps: Int = 100,
        unlockGrantMin: Int = 10,
        sleepEnabled: Bool = true,
        sleepStartMinute: Int = 1380,
        sleepEndMinute: Int = 420,
        onboardingDone: Bool = false
    ) {
        self.freeTimeMin = freeTimeMin
        self.unlockSteps = unlockSteps
        self.unlockGrantMin = unlockGrantMin
        self.sleepEnabled = sleepEnabled
        self.sleepStartMinute = sleepStartMinute
        self.sleepEndMinute = sleepEndMinute
        self.onboardingDone = onboardingDone
    }

    /// Returns a copy with every numeric field clamped into its valid range.
    public func normalized() -> HunterSettings {
        var s = self
        s.freeTimeMin = Self.clamp(freeTimeMin, Self.freeTimeRange)
        s.unlockSteps = Self.clamp(unlockSteps, Self.unlockStepsRange)
        s.unlockGrantMin = Self.clamp(unlockGrantMin, Self.unlockGrantRange)
        s.sleepStartMinute = Self.clamp(sleepStartMinute, Self.minuteRange)
        s.sleepEndMinute = Self.clamp(sleepEndMinute, Self.minuteRange)
        return s
    }

    private static func clamp(_ v: Int, _ r: ClosedRange<Int>) -> Int { min(max(v, r.lowerBound), r.upperBound) }

    private enum CodingKeys: String, CodingKey {
        case freeTimeMin, unlockSteps, unlockGrantMin, sleepEnabled, sleepStartMinute, sleepEndMinute, onboardingDone
    }

    public init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        let d = HunterSettings()
        freeTimeMin = try c.decodeIfPresent(Int.self, forKey: .freeTimeMin) ?? d.freeTimeMin
        unlockSteps = try c.decodeIfPresent(Int.self, forKey: .unlockSteps) ?? d.unlockSteps
        unlockGrantMin = try c.decodeIfPresent(Int.self, forKey: .unlockGrantMin) ?? d.unlockGrantMin
        sleepEnabled = try c.decodeIfPresent(Bool.self, forKey: .sleepEnabled) ?? d.sleepEnabled
        sleepStartMinute = try c.decodeIfPresent(Int.self, forKey: .sleepStartMinute) ?? d.sleepStartMinute
        sleepEndMinute = try c.decodeIfPresent(Int.self, forKey: .sleepEndMinute) ?? d.sleepEndMinute
        onboardingDone = try c.decodeIfPresent(Bool.self, forKey: .onboardingDone) ?? d.onboardingDone
    }
}
