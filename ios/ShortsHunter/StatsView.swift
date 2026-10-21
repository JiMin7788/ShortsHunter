import ShortsHunterCore
import SwiftUI

/// Stats (D10): 7-day bars of limits reached, 7-day totals, current and best streak. On-device counters only.
/// Until any counter is recorded, an empty-state text replaces the chart and totals (Android parity); the streak
/// stays.
struct StatsView: View {
    @EnvironmentObject private var model: AppModel

    var body: some View {
        let today = model.today
        ScrollView {
            VStack(alignment: .leading, spacing: Theme.Space.m) {
                if StatsMath.hasData(model.stats) {
                    week(today: today)
                } else {
                    Text("stats_empty_ios")
                        .font(Theme.Typography.body)
                        .foregroundStyle(Theme.onSurfaceVariant)
                        .fixedSize(horizontal: false, vertical: true)
                }
                SectionHeader(text: "stats_streak_header")
                HStack(spacing: Theme.Space.m) {
                    StatTile(value: Text("stats_streak_days \(StatsMath.currentStreak(model.stats, today: today))"),
                             label: "stats_streak_current", positive: true)
                    StatTile(value: Text("stats_streak_days \(StatsMath.bestStreak(model.stats, today: today))"),
                             label: "stats_streak_best", positive: true)
                }
                Caption(text: "stats_streak_caption")
            }
            .padding(.horizontal, Theme.Space.l)
            .padding(.vertical, Theme.Space.l)
        }
        .screenBackground()
        .navigationTitle("stats_title")
    }

    /// "Last 7 days": chart of limits reached (last bar = today) and the 7-day totals.
    @ViewBuilder private func week(today: Int) -> some View {
        let week = StatsMath.lastSevenDays(model.stats, today: today)
        let totals = StatsMath.totals(week)
        let todaySessions = week.last?.sessions ?? 0
        SectionHeader(text: "stats_week_header")
        Card {
            WeeklyBarChart(
                values: week.map(\.sessions),
                labels: week.map { Self.weekday($0.day) },
                todayGood: week.last?.isSirenFree ?? true,
                description: Text("stats_chart_a11y \(totals.sessions) \(todaySessions)")
            )
            Caption(text: "stats_chart_caption")
        }
        LazyVGrid(columns: StatTile.gridColumns, spacing: Theme.Space.m) {
            StatTile(value: Text(totals.sessions, format: .number), label: "stats_tile_limits \(totals.sessions)")
            StatTile(value: Text(totals.sirens, format: .number), label: "stats_tile_sirens \(totals.sirens)")
            StatTile(value: Text(totals.stepsWalked, format: .number),
                     label: "stats_tile_steps \(totals.stepsWalked)")
            StatTile(value: Text(totals.emergencyUnlocks, format: .number),
                     label: "stats_tile_emergency \(totals.emergencyUnlocks)")
            // iOS counts at most one per day, at the day roll (FIX1 B8): labelled and explained as days.
            StatTile(value: Text(totals.resisted, format: .number),
                     label: "stats_tile_resisted_days \(totals.resisted)", positive: true)
        }
        Caption(text: "stats_resisted_caption_ios \(ThresholdPlan.warningLeadMin)")
    }

    /// Narrow weekday name of a local day index in the user's locale (05 §3).
    private static func weekday(_ dayIndex: Int) -> String {
        let c = LocalDay.components(ofIndex: dayIndex)
        var cal = Calendar(identifier: .gregorian)
        cal.timeZone = .current
        let date = cal.date(from: DateComponents(year: c.year, month: c.month, day: c.day, hour: 12)) ?? Date()
        return date.formatted(.dateTime.weekday(.narrow))
    }
}
