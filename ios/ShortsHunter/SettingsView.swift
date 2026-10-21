import FamilyControls
import ShortsHunterCore
import SwiftUI
import UIKit

/// Settings: one control per `HunterSettings` field (04 §8.4) plus apps, emergency log, language and about.
struct SettingsView: View {
    @EnvironmentObject private var model: AppModel
    @Environment(\.openURL) private var openURL
    @State private var showPicker = false
    @State private var draft = FamilyActivitySelection()

    var body: some View {
        let s = model.settings
        ScrollView {
            VStack(alignment: .leading, spacing: Theme.Space.m) {
                SectionHeader(text: "settings_section_apps")
                Card {
                    NavRow(label: "settings_apps", value: Text("settings_apps_value \(model.selectionCount)")) {
                        draft = model.selection
                        showPicker = true
                    }
                    // System-rendered labels: the app itself never learns which apps these are (P2).
                    ForEach(Array(model.selection.applicationTokens), id: \.self) { Label($0) }
                    ForEach(Array(model.selection.categoryTokens), id: \.self) { Label($0) }
                    ForEach(Array(model.selection.webDomainTokens), id: \.self) { Label($0) }
                }

                SectionHeader(text: "settings_section_free_time")
                Card {
                    // Lead decision Q3: the slider shows the value from tomorrow on; it applies at the day roll.
                    IntSliderRow(label: "settings_free_time", value: s.nextFreeTimeMin,
                                 range: HunterSettings.freeTimeRange, step: 5,
                                 valueText: freeTimeText) { v in model.requestFreeTime(v) }
                    if s.pendingFreeTimeMin != nil {
                        Caption(text: "settings_free_time_pending \(s.freeTimeMin)")
                    }
                    Caption(text: "settings_free_time_caption_ios")
                    Caption(text: "settings_free_time_next_day")
                }

                SectionHeader(text: "settings_section_unlock")
                Card {
                    IntSliderRow(label: "settings_unlock_steps", value: s.unlockSteps,
                                 range: HunterSettings.unlockStepsRange, step: 10,
                                 valueText: { Text("settings_unlock_steps_value \($0)") }) { v in
                        model.update { $0.unlockSteps = v }
                    }
                    IntSliderRow(label: "settings_grant", value: s.unlockGrantMin,
                                 range: HunterSettings.unlockGrantRange, step: 5,
                                 valueText: { Text("settings_minutes_value \($0)") }) { v in
                        model.update { $0.unlockGrantMin = v }
                    }
                    Caption(text: "settings_grant_caption")
                }

                SectionHeader(text: "settings_section_sleep")
                Card {
                    SwitchRow(label: "settings_sleep_enabled",
                              isOn: Binding(get: { s.sleepEnabled }, set: { v in model.update { $0.sleepEnabled = v } }),
                              caption: "settings_sleep_caption_ios")
                    if s.sleepEnabled {
                        TimeRow(label: "settings_sleep_start", minuteOfDay: s.sleepStartMinute) { m in
                            model.update { $0.sleepStartMinute = m }
                        }
                        TimeRow(label: "settings_sleep_end", minuteOfDay: s.sleepEndMinute) { m in
                            model.update { $0.sleepEndMinute = m }
                        }
                    }
                }

                SectionHeader(text: "settings_section_emergency")
                Card {
                    Text("settings_emergency_today \(model.emergencyUsed) \(EmergencyLog.dailyLimit)")
                        .font(Theme.Typography.body)
                    Caption(text: Self.emergencyCaption)
                    // Same 30-day window as the empty text, newest first.
                    let entries = EmergencyLog.prune(model.emergencyLog ?? [], now: Date()).sorted(by: >)
                    if entries.isEmpty {
                        Caption(text: "settings_emergency_empty")
                    } else {
                        ForEach(entries, id: \.self) { date in
                            Text(date.formatted(date: .abbreviated, time: .shortened))
                                .font(Theme.Typography.body)
                        }
                    }
                }

                SectionHeader(text: "settings_section_language")
                Card {
                    NavRow(label: "settings_language") {
                        if let url = URL(string: UIApplication.openSettingsURLString) { openURL(url) }
                    }
                    Caption(text: "settings_language_caption")
                }

                SectionHeader(text: "settings_section_about")
                Card {
                    Text("settings_version \(Self.version)").font(Theme.Typography.body)
                    Caption(text: "settings_privacy_body")
                    // Same place as Android (Settings › About); monitoring keeps running during setup.
                    NavRow(label: "settings_rerun_onboarding") { model.rerunOnboarding() }
                }
            }
            .padding(.horizontal, Theme.Space.l)
            .padding(.vertical, Theme.Space.l)
        }
        .screenBackground()
        .navigationTitle("settings_title")
        .familyActivityPicker(isPresented: $showPicker, selection: $draft)
        .onChange(of: draft) { _, newValue in model.setSelection(newValue) }
    }

    private func freeTimeText(_ minutes: Int) -> Text {
        minutes == 0 ? Text("settings_off") : Text("settings_free_time_value \(minutes)")
    }

    /// "Up to 3 a day. After one, for 30 min every limit is 1 min": rule numbers from the core (B2-6).
    private static var emergencyCaption: LocalizedStringKey {
        let window = LockStateMachine.strictWindowMin
        let limit = LockStateMachine.strictThresholdMin
        return "settings_emergency_caption_ios \(EmergencyLog.dailyLimit) \(window) \(limit)"
    }

    private static var version: String {
        Bundle.main.infoDictionary?["CFBundleShortVersionString"] as? String ?? ""
    }
}
