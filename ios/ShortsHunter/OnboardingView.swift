import FamilyControls
import ShortsHunterCore
import SwiftUI
import UIKit

/// Setup: intro → Screen Time (disclosure) → Motion & Fitness → notifications → pick apps → done.
/// Same step order and copy style as Android onboarding (04 §8.7).
struct OnboardingView: View {
    @EnvironmentObject private var model: AppModel
    @Environment(\.openURL) private var openURL
    @State private var step = Step.intro
    @State private var showPicker = false
    @State private var draft = FamilyActivitySelection()

    private enum Step: Int, CaseIterable {
        case intro, screenTime, motion, notifications, apps, done
    }

    var body: some View {
        VStack(alignment: .leading, spacing: Theme.Space.l) {
            VStack(alignment: .leading, spacing: Theme.Space.s) {
                // Android `onb_step_progress` is translatable="false": numbers only.
                Text(verbatim: "\(step.rawValue + 1) / \(Step.allCases.count)")
                    .font(Theme.Typography.caption)
                    .foregroundStyle(Theme.onSurfaceVariant)
                // Android LinearProgressIndicator: (step + 1) / step count.
                ProgressView(value: Double(step.rawValue + 1), total: Double(Step.allCases.count))
                    .tint(Theme.primary)
            }
            ScrollView {
                VStack(alignment: .leading, spacing: Theme.Space.l) {
                    page
                }
                .frame(maxWidth: .infinity, alignment: .leading)
            }
            HStack {
                if step != .intro {
                    Button("onb_prev") { move(-1) }
                        .frame(minHeight: Theme.minTouchTarget)
                }
                Spacer()
                if step == .done {
                    Button("onb_done_button") { model.completeOnboarding() }
                        .buttonStyle(PrimaryButtonStyle())
                        .frame(minHeight: Theme.minTouchTarget)
                } else {
                    Button(nextLabel) { move(1) }
                        .buttonStyle(PrimaryButtonStyle())
                        .frame(minHeight: Theme.minTouchTarget)
                        .disabled(!canContinue)
                }
            }
        }
        .padding(Theme.Space.xl)
        .screenBackground()
        .familyActivityPicker(isPresented: $showPicker, selection: $draft)
        .onChange(of: draft) { _, newValue in model.setSelection(newValue) }
        .onAppear {
            draft = model.selection
            model.refreshPermissions()
        }
    }

    @ViewBuilder private var page: some View {
        switch step {
        case .intro:
            title("onb_intro_title")
            paragraph("onb_intro_body_ios \(HunterSettings().unlockSteps)")
        case .screenTime:
            title("onb_screentime_title")
            paragraph("onb_screentime_intro")
            paragraph("onb_screentime_tokens")
            paragraph("onb_screentime_local")
            paragraph("onb_screentime_shield")
            if model.screenTimeStatus != .approved {
                Button("onb_screentime_button") { Task { await model.requestScreenTime() } }
                    .buttonStyle(PrimaryButtonStyle())
            }
            Text("onb_screentime_status \(allowed(model.screenTimeStatus == .approved))")
                .font(Theme.Typography.label)
            if model.screenTimeStatus != .approved {
                Caption(text: "onb_screentime_need")
            }
        case .motion:
            title("onb_motion_title")
            paragraph("onb_motion_body")
            if model.motionStatus == .notDetermined {
                Button("onb_motion_button") { model.requestMotion() }
                    .buttonStyle(PrimaryButtonStyle())
            } else if !model.motionAllowed {
                Button("onb_open_settings") { openAppSettings() }
            }
            Text("onb_motion_status \(allowed(model.motionAllowed))")
                .font(Theme.Typography.label)
            if !model.motionAllowed {
                Caption(text: "onb_motion_skip_warning")
            }
        case .notifications:
            title("onb_notif_title")
            paragraph("onb_notif_body \(ThresholdPlan.warningLeadMin)")
            if model.notificationStatus == .notDetermined {
                Button("onb_notif_button") { Task { await model.requestNotifications() } }
                    .buttonStyle(PrimaryButtonStyle())
            } else if !model.notificationsAllowed {
                Button("onb_open_settings") { openAppSettings() }
            }
            Text("onb_notif_status \(allowed(model.notificationsAllowed))")
                .font(Theme.Typography.label)
            if !model.notificationsAllowed {
                // Same consequence text as the Home card (FIX1 B2/B11).
                Caption(text: "notif_denied_body \(ThresholdPlan.warningLeadMin)")
            }
        case .apps:
            title("onb_apps_title")
            paragraph("onb_apps_body")
            Button("onb_apps_button") {
                draft = model.selection
                showPicker = true
            }
            .buttonStyle(PrimaryButtonStyle())
            Text("onb_apps_count \(model.selectionCount)")
                .font(Theme.Typography.label)
            if model.selectionCount == 0 {
                Caption(text: "onb_apps_need")
            }
        case .done:
            title("onb_done_title")
            paragraph("onb_done_body_ios")
        }
    }

    /// Screen Time and at least one app are required; motion and notifications can be skipped (with a warning).
    private var canContinue: Bool {
        switch step {
        case .screenTime: return model.screenTimeStatus == .approved
        case .apps: return model.selectionCount > 0
        default: return true
        }
    }

    /// "Skip" while a skippable step's permission is missing, else "Next" (Android parity).
    private var nextLabel: LocalizedStringKey {
        switch step {
        case .motion: return model.motionAllowed ? "onb_next" : "onb_skip"
        case .notifications: return model.notificationsAllowed ? "onb_next" : "onb_skip"
        default: return "onb_next"
        }
    }

    private func move(_ delta: Int) {
        step = Step(rawValue: step.rawValue + delta) ?? step
    }

    private func title(_ key: LocalizedStringKey) -> some View {
        Text(key).font(Theme.Typography.screenTitle)
    }

    private func paragraph(_ key: LocalizedStringKey) -> some View {
        Text(key).font(Theme.Typography.body).fixedSize(horizontal: false, vertical: true)
    }

    private func allowed(_ ok: Bool) -> String {
        ok ? String(localized: "onb_activity_granted") : String(localized: "onb_activity_denied")
    }

    private func openAppSettings() {
        if let url = URL(string: UIApplication.openSettingsURLString) { openURL(url) }
    }
}
