import ShortsHunterCore
import SwiftUI
import UIKit

/// Home: status first (04 §1.4) — hero "protection on/off", setup problems, current lock state with "Walk to
/// unlock" when shielded, today tiles, streak, then Stats and Settings ("Run setup again" lives in Settings › About,
/// as on Android).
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
                        : Text("home_hero_off_body_ios"),
                    onClick: model.monitoringActive ? nil : { model.rerunOnboarding() }
                )
                if model.monitoringActive {
                    if model.motionUnavailable {
                        MotionDeniedCard(emergencyLeft: model.emergencyLeft, onOpenSettings: openAppSettings)
                    }
                    if model.notificationsOff {
                        NotificationsOffCard(
                            neverAsked: model.notificationStatus == .notDetermined,
                            onAllow: { Task { await model.requestNotifications() } },
                            onOpenSettings: openAppSettings
                        )
                    }
                    stateCard
                }
                todayTiles
                StatTile(
                    value: Text("home_streak_value \(StatsMath.currentStreak(model.stats, today: model.today))"),
                    label: "home_streak_label",
                    positive: true
                )
                Card {
                    NavRow(label: "stats_title") { model.path.append(.stats) }
                    NavRow(label: "settings_title") { model.path.append(.settings) }
                }
            }
            .padding(.horizontal, Theme.Space.xl)
            .padding(.vertical, Theme.Space.l)
        }
        .screenBackground()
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
                .buttonStyle(PrimaryButtonStyle())
            case .granted(let until):
                // The grant size, not time left: Screen Time reports no partial usage (FIX1 B9).
                stateLine(Text("home_state_granted \(max(0, until - model.snapshot.usageMin))"), "lock.open.fill")
            case .warned:
                stateLine(Text("home_state_warned \(ThresholdPlan.warningLeadMin)"), "exclamationmark.triangle.fill")
            case .sleepNotified:
                stateLine(Text("home_state_bedtime"), "moon.zzz.fill")
            case .monitoring:
                if model.inSleepWindow {
                    // Bedtime first: a limit reached now only posts the sleep notification, even in strict mode.
                    stateLine(Text("home_state_bedtime"), "moon.zzz.fill")
                } else if let until = model.strictUntil {
                    stateLine(strictText(until), "bolt.shield.fill")
                } else if model.settings.freeTimeMin > model.snapshot.usageMin {
                    stateLine(Text("home_state_free_time \(model.settings.freeTimeMin)"), "hourglass")
                } else {
                    // No free time left outside bedtime: only the armed last limit stands between the user and the
                    // shield (the foreground resync turns an ended strict window into the standing shield, L-Z2).
                    stateLine(Text("home_state_limit_next \(max(1, model.snapshot.armedThresholdMin))"),
                              "exclamationmark.triangle.fill")
                }
            }
        }
    }

    /// Strict line with the core's 1-minute limit (B2-6).
    private func strictText(_ until: Date) -> Text {
        let time = until.formatted(date: .omitted, time: .shortened)
        return Text("home_state_strict \(time) \(LockStateMachine.strictThresholdMin)")
    }

    private func stateLine(_ text: Text, _ symbol: String) -> some View {
        HStack(alignment: .firstTextBaseline, spacing: Theme.Space.m) {
            Image(systemName: symbol).foregroundStyle(Theme.primary).accessibilityHidden(true)
            text.font(Theme.Typography.body)
        }
    }

    /// "Today" tiles, same section and tile keys as Android Home. R2: no Resisted tile — iOS only knows "resisted"
    /// at day end (it stays in the 7-day Stats totals); no watch time — Screen Time reports none to the app.
    @ViewBuilder private var todayTiles: some View {
        let day = StatsMath.day(model.stats, model.today)
        SectionHeader(text: "home_today_header")
        LazyVGrid(columns: StatTile.gridColumns, spacing: Theme.Space.m) {
            StatTile(value: Text(day.sessions, format: .number), label: "stats_tile_limits \(day.sessions)")
            StatTile(value: Text(day.sirens, format: .number), label: "stats_tile_sirens \(day.sirens)")
            StatTile(value: Text(day.stepsWalked, format: .number), label: "stats_tile_steps \(day.stepsWalked)")
            // Android `home_fraction` is translatable="false": numbers only.
            StatTile(value: Text(verbatim: "\(model.emergencyUsed) / \(EmergencyLog.dailyLimit)"),
                     label: "home_tile_emergency_today")
        }
    }

    private func openAppSettings() {
        if let url = URL(string: UIApplication.openSettingsURLString) { openURL(url) }
    }
}
