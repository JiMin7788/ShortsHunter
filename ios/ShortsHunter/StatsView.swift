import ShortsHunterCore
import SwiftUI

/// Stats (D10): 7-day bars of limits reached, 7-day totals, current and best streak. On-device counters only.
struct StatsView: View {
    @EnvironmentObject private var model: AppModel

    var body: some View {
        let today = model.today
        let week = StatsMath.lastSevenDays(model.stats, today: today)
        let totals = StatsMath.totals(week)
        let todaySessions = week.last?.sessions ?? 0
        ScrollView {
            VStack(alignment: .leading, spacing: Theme.Space.m) {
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
                LazyVGrid(columns: [GridItem(.flexible(), spacing: Theme.Space.m), GridItem(.flexible())],
                          spacing: Theme.Space.m) {
                    StatTile(value: Text(totals.sessions, format: .number), label: "stats_sessions")
                    StatTile(value: Text(totals.sirens, format: .number), label: "stats_sirens")
                    StatTile(value: Text(totals.stepsWalked, format: .number), label: "stats_steps")
                    StatTile(value: Text(totals.emergencyUnlocks, format: .number), label: "stats_emergency")
                    StatTile(value: Text(totals.resisted, format: .number), label: "stats_resisted", positive: true)
                }
                SectionHeader(text: "stats_streak_header")
                HStack(spacing: Theme.Space.m) {
                    StatTile(value: Text("stats_streak_days \(StatsMath.currentStreak(model.stats, today: today))"),
                             label: "stats_streak", positive: true)
                    StatTile(value: Text("stats_days \(StatsMath.bestStreak(model.stats, today: today))"),
                             label: "stats_best_streak", positive: true)
                }
                Caption(text: "stats_streak_caption")
            }
            .padding(.horizontal, Theme.Space.l)
            .padding(.vertical, Theme.Space.l)
        }
        .navigationTitle("stats_title")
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
