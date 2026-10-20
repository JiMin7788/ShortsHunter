import Foundation

/// Pure helpers for the bedtime window (minutes of day, 0...1439). Mirrors Android `env/SleepWindow.kt`.
public enum SleepWindow {
    /// Whether `minuteOfDay` falls inside [start, end).
    /// start == end → false (empty window); start < end → same day; start > end → wraps midnight.
    public static func contains(startMinute: Int, endMinute: Int, minuteOfDay: Int) -> Bool {
        if startMinute == endMinute { return false }
        if startMinute < endMinute { return minuteOfDay >= startMinute && minuteOfDay < endMinute }
        return minuteOfDay >= startMinute || minuteOfDay < endMinute
    }

    /// Minute of day (hour * 60 + minute) of `date` in `timeZone`.
    public static func minuteOfDay(_ date: Date, timeZone: TimeZone) -> Int {
        let c = LocalDay.gregorian(timeZone).dateComponents([.hour, .minute], from: date)
        return (c.hour ?? 0) * 60 + (c.minute ?? 0)
    }
}

/// Local calendar days as integer indexes (days since 1970-01-01 of the civil date), so "yesterday" is `today - 1`
/// across DST changes. Always Gregorian, whatever calendar the user picked.
public enum LocalDay {
    /// Index of the local civil date of `date` in `timeZone`.
    public static func index(of date: Date, timeZone: TimeZone) -> Int {
        let c = gregorian(timeZone).dateComponents([.year, .month, .day], from: date)
        guard let utcDate = utc.date(from: DateComponents(year: c.year, month: c.month, day: c.day)) else { return 0 }
        return Int((utcDate.timeIntervalSince1970 / 86_400).rounded(.down))
    }

    /// Year, month and day of a day index (for labels; format them with the user's locale).
    public static func components(ofIndex index: Int) -> DateComponents {
        let date = Date(timeIntervalSince1970: TimeInterval(index) * 86_400)
        return utc.dateComponents([.year, .month, .day], from: date)
    }

    static func gregorian(_ timeZone: TimeZone) -> Calendar {
        var cal = Calendar(identifier: .gregorian)
        cal.timeZone = timeZone
        return cal
    }

    private static let utc: Calendar = gregorian(TimeZone(secondsFromGMT: 0) ?? TimeZone.current)
}
