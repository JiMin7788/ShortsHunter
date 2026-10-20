import ShortsHunterCore
import SwiftUI
import UIKit

/// Home: status first (04 §1.4) — hero "protection on/off", current lock state with "Walk to unlock" when
/// shielded, today card, streak, then Stats and Settings.
struct HomeView: View {
    @EnvironmentObject private var model: AppModel
    @Environment(\.openURL) private var openURL

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: Theme.Space.m) {
                HeroStatusCard(
                    active: model.monitoringActive,
                    title: model.monitoringActive ? Text("home_hero_on_title") : Text("home_hero_off_title"),
                    detail: model.monitoringActive
                        ? Text("home_hero_on_body \(model.selectionCount)")
                        : Text("home_hero_off_body"),
                    onClick: model.monitoringActive ? nil : { model.rerunOnboarding() }
                )
                if model.monitoringActive {
                    if model.motionUnavailable {
                        MotionDeniedCard(emergencyLeft: model.emergencyLeft) {
                            if let url = URL(string: UIApplication.openSettingsURLString) { openURL(url) }
                        }
                    }
                    stateCard
                }
                todayCard
                StatTile(
                    value: Text("stats_streak_days \(StatsMath.currentStreak(model.stats, today: model.today))"),
                    label: "stats_streak",
                    positive: true
                )
                Card {
                    NavRow(label: "stats_title") { model.path.append(.stats) }
                    NavRow(label: "settings_title") { model.path.append(.settings) }
                }
                Button("home_rerun_onboarding") { model.rerunOnboarding() }
                    .font(Theme.Typography.label)
                    .frame(minHeight: Theme.minTouchTarget)
            }
            .padding(.horizontal, Theme.Space.xl)
            .padding(.vertical, Theme.Space.l)
        }
        .navigationTitle("home_title")
    }

    @ViewBuilder private var stateCard: some View {
        Card {
            switch model.snapshot.state {
            case .shielded(let steps):
                stateLine(Text("home_state_shielded \(steps)"), "lock.fill")
                Button {
                    model.path.append(.walk)
                } label: {
                    Label("walk_unlock", systemImage: "figure.walk")
                        .frame(maxWidth: .infinity, minHeight: Theme.minTouchTarget)
                }
                .buttonStyle(.borderedProminent)
            case .granted(let until):
                stateLine(Text("home_state_granted \(max(0, until - model.snapshot.usageMin))"), "lock.open.fill")
            case .warned:
                stateLine(Text("home_state_warned"), "exclamationmark.triangle.fill")
            case .sleepNotified:
                stateLine(Text("home_state_bedtime"), "moon.zzz.fill")
            case .monitoring:
                if let until = model.strictUntil {
                    stateLine(Text("home_state_strict \(until.formatted(date: .omitted, time: .shortened))"),
                              "bolt.shield.fill")
                } else if model.settings.freeTimeMin > 0 {
                    stateLine(Text("home_state_free_time \(model.settings.freeTimeMin)"), "hourglass")
                } else {
                    // No free time and not shielded: only possible at bedtime.
                    stateLine(Text("home_state_bedtime"), "moon.zzz.fill")
                }
            }
        }
    }

    private func stateLine(_ text: Text, _ symbol: String) -> some View {
        HStack(alignment: .firstTextBaseline, spacing: Theme.Space.m) {
            Image(systemName: symbol).foregroundStyle(Theme.primary).accessibilityHidden(true)
            text.font(Theme.Typography.body)
        }
    }

    private var todayCard: some View {
        let day = StatsMath.day(model.stats, model.today)
        return VStack(alignment: .leading, spacing: Theme.Space.m) {
            Text("home_today_header")
                .font(Theme.Typography.section)
                .foregroundStyle(Theme.primary)
            HStack(spacing: Theme.Space.m) {
                StatTile(value: Text(day.sirens, format: .number), label: "stats_sirens")
                StatTile(value: Text(day.stepsWalked, format: .number), label: "stats_steps")
                StatTile(value: Text(day.resisted, format: .number), label: "stats_resisted", positive: true)
            }
            Card {
                HStack {
                    Text("home_emergency_label").font(Theme.Typography.body)
                    Spacer()
                    Text("home_emergency_value \(model.emergencyUsed) \(EmergencyLog.dailyLimit)")
                        .font(Theme.Typography.label)
                }
            }
        }
    }
}
