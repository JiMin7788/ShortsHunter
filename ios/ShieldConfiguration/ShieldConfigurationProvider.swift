import ManagedSettings
import ManagedSettingsUI
import ShortsHunterCore
import UIKit

/// The siren card the system draws over the selected apps while they are shielded.
/// Alert palette (`Theme.Alert`, 04 §2), white text, SF Symbols only; copy keys shared with the Android siren card.
final class ShieldConfigurationProvider: ShieldConfigurationDataSource {
    override func configuration(shielding application: Application) -> ShieldConfiguration {
        sirenCard()
    }

    override func configuration(shielding application: Application, in category: ActivityCategory) -> ShieldConfiguration {
        sirenCard()
    }

    override func configuration(shielding webDomain: WebDomain) -> ShieldConfiguration {
        sirenCard()
    }

    override func configuration(shielding webDomain: WebDomain, in category: ActivityCategory) -> ShieldConfiguration {
        sirenCard()
    }

    /// Primary button: "Walk to unlock" (ShieldAction posts the notification that opens the walking screen and
    /// closes the app). With notifications off (as last seen by the app, FIX1 B2) that notification can't appear:
    /// the subtitle says to open ShortsHunter and the button is labelled for what it does, "Close".
    /// Secondary button: "Emergency unlock (n left)", hidden when none are left (a button that can't work is
    /// hidden, 04 §1); the subtitle then says so.
    private func sirenCard() -> ShieldConfiguration {
        let store = UserDefaultsSharedStore()
        let steps = store.loadSnapshot().stepsRemaining ?? store.loadSettings().unlockSteps
        let used = store.loadEmergencyLog().map { EmergencyLog.countOnDay($0, now: Date(), timeZone: .current) }
        let left = EmergencyLog.left(usedToday: used)
        // Never saved yet (app not opened since install/update): keep the walk copy.
        let canNotify = store.loadNotificationsAllowed() ?? true
        let white = Theme.Alert.text
        let subtitle: String
        switch (canNotify, left > 0) {
        case (true, true): subtitle = String(localized: "overlay_siren_steps \(steps)")
        case (true, false): subtitle = String(localized: "shield_subtitle_no_emergency \(steps)")
        case (false, true): subtitle = String(localized: "shield_subtitle_open_app \(steps)")
        case (false, false): subtitle = String(localized: "shield_subtitle_open_app_no_emergency \(steps)")
        }
        let primary = canNotify ? String(localized: "walk_unlock") : String(localized: "shield_close")
        return ShieldConfiguration(
            backgroundBlurStyle: nil,
            backgroundColor: Theme.Alert.siren,
            icon: UIImage(systemName: "figure.walk")?.withTintColor(white, renderingMode: .alwaysOriginal),
            title: ShieldConfiguration.Label(text: String(localized: "overlay_siren_title"), color: white),
            subtitle: ShieldConfiguration.Label(text: subtitle, color: white),
            primaryButtonLabel: ShieldConfiguration.Label(text: primary, color: Theme.Alert.siren),
            primaryButtonBackgroundColor: white,
            secondaryButtonLabel: left > 0
                ? ShieldConfiguration.Label(text: String(localized: "overlay_emergency \(left)"), color: white)
                : nil
        )
    }
}
