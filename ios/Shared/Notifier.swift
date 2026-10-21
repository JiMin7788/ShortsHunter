import Foundation
import os
import ShortsHunterCore
import UserNotifications

/// Local-only logging (never leaves the device; no screen content, no app names).
enum Log {
    static let screenTime = Logger(subsystem: "com.shortshunter.app", category: "screentime")
    static let audio = Logger(subsystem: "com.shortshunter.app", category: "audio")
}

/// Posts the local notifications of ``NotificationKind``. Copy keys are shared with Android where the concept is
/// the same (`overlay_*`). Works from the app and from the extensions (each bundles the String Catalog).
enum Notifier {
    /// userInfo key carrying `NotificationKind.rawValue`; the app opens the walking screen for `.walk` / `.siren`.
    static let routeKey = "route"
    /// Siren sound (≤ 30 s), bundled in the app and the ActivityMonitor extension and copied to the App Group
    /// `Library/Sounds`. Plays at ringer volume (no critical-alert entitlement).
    static let sirenSound = UNNotificationSoundName("siren.wav")

    static func post(_ kind: NotificationKind, stepsLeft: Int) {
        let content = UNMutableNotificationContent()
        switch kind {
        case .warning:
            content.title = String(localized: "overlay_warning_title")
            content.body = String(localized: "notif_warning_body \(ThresholdPlan.warningLeadMin)")
            content.sound = .default
            content.interruptionLevel = .timeSensitive
        case .siren:
            content.title = String(localized: "overlay_siren_title")
            content.body = String(localized: "notif_siren_body \(stepsLeft)")
            content.sound = UNNotificationSound(named: sirenSound)
            content.interruptionLevel = .timeSensitive
        case .sleep:
            content.title = String(localized: "overlay_sleep_title")
            content.body = String(localized: "overlay_sleep_body")
            content.sound = .default
            content.interruptionLevel = .active
        case .walk:
            content.title = String(localized: "walk_unlock")
            content.body = String(localized: "notif_walk_body \(stepsLeft)")
            content.sound = .default
            content.interruptionLevel = .timeSensitive
        }
        content.userInfo = [routeKey: kind.rawValue]
        let request = UNNotificationRequest(identifier: "shortshunter.\(kind.rawValue)", content: content, trigger: nil)
        UNUserNotificationCenter.current().add(request) { error in
            if let error {
                Log.screenTime.error("notification failed: \(String(describing: error), privacy: .public)")
            }
        }
    }
}
