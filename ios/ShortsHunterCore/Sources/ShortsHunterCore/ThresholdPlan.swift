import Foundation

/// DeviceActivity threshold arithmetic, kept pure so it is unit-tested. Thresholds count usage from the moment the
/// event is (re)armed: the app targets iOS 17.4+ and always passes `includesPastActivity: false` (Lead decision R1).
public enum ThresholdPlan {
    /// Minutes before a threshold at which the warning (`eventWillReachThresholdWarning`) is requested.
    public static let warningLeadMin = 1

    /// Threshold components for `minutes` of usage (hours + minutes; negative counts as 0).
    public static func components(minutes: Int) -> DateComponents {
        let m = max(0, minutes)
        return DateComponents(hour: m / 60, minute: m % 60)
    }

    /// Schedule warning time for a threshold of `minutes`: only when the threshold leaves room for it (>= 2 minutes),
    /// so strict 1-minute limits come without a warning, as on Android.
    public static func warningTime(minutes: Int) -> DateComponents? {
        minutes > warningLeadMin ? DateComponents(minute: warningLeadMin) : nil
    }
}
