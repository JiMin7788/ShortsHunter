import ShortsHunterCore
import SwiftUI
import UIKit

/// Walking screen: big remaining-steps counter + progress while the siren loops; the shield lifts at 0.
/// The siren stops when the steps are done, the screen is left or the app goes to the background.
struct WalkView: View {
    @EnvironmentObject private var model: AppModel
    @Environment(\.scenePhase) private var scenePhase
    @Environment(\.openURL) private var openURL

    var body: some View {
        ScrollView {
            VStack(spacing: Theme.Space.xl) {
                if let remaining = model.snapshot.stepsRemaining {
                    walking(remaining)
                } else if let grant = model.lastGrantMin {
                    unlocked(grant)
                } else {
                    Text("walk_nothing")
                        .font(Theme.Typography.body)
                        .foregroundStyle(Theme.onSurfaceVariant)
                }
            }
            .frame(maxWidth: .infinity)
            .padding(Theme.Space.xl)
        }
        .screenBackground()
        .navigationTitle("walk_unlock")
        .onAppear { model.beginWalk() }
        .onDisappear { model.endWalk() }
        .onChange(of: scenePhase) { _, phase in
            if phase == .active { model.beginWalk() } else { model.endWalk() }
        }
    }

    private func walking(_ remaining: Int) -> some View {
        // The steps this shield started with, so a later "Steps to unlock" change never distorts "n of N" (FIX1 B9).
        let total = model.snapshot.walkTotal(fallback: model.settings.unlockSteps) ?? remaining
        let done = total - remaining
        return VStack(spacing: Theme.Space.l) {
            Image(systemName: "figure.walk")
                .font(.system(size: 48))
                .foregroundStyle(Theme.primary)
                .accessibilityHidden(true)
            VStack(spacing: Theme.Space.xs) {
                Text(remaining, format: .number)
                    .font(Theme.Typography.counter)
                    .monospacedDigit()
                Text("walk_steps_left")
                    .font(Theme.Typography.label)
                    .foregroundStyle(Theme.onSurfaceVariant)
            }
            .accessibilityElement(children: .combine)
            ProgressView(value: Double(done), total: Double(total))
                .tint(Theme.primary)
            Text("walk_progress \(done) \(total)")
                .font(Theme.Typography.caption)
                .foregroundStyle(Theme.onSurfaceVariant)
            if model.motionUnavailable {
                MotionDeniedCard(emergencyLeft: model.emergencyLeft) {
                    if let url = URL(string: UIApplication.openSettingsURLString) { openURL(url) }
                }
            } else {
                Caption(text: "walk_siren_hint")
                Card {
                    if model.emergencyLeft > 0 {
                        Text("walk_emergency_hint \(model.emergencyLeft)").font(Theme.Typography.body)
                    } else {
                        Text("overlay_emergency_none").font(Theme.Typography.body)
                    }
                }
            }
        }
    }

    private func unlocked(_ grant: Int) -> some View {
        VStack(spacing: Theme.Space.l) {
            Image(systemName: "lock.open.fill")
                .font(.system(size: 48))
                .foregroundStyle(Theme.secondary)
                .accessibilityHidden(true)
            Text("walk_done_title").font(Theme.Typography.screenTitle)
            Text("walk_done_body \(grant)")
                .font(Theme.Typography.body)
                .multilineTextAlignment(.center)
        }
    }
}
