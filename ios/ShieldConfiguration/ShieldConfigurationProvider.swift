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

    /// Primary button: "Walk to unlock" (ShieldAction posts the notification that opens the walking screen).
    /// Secondary button: "Emergency unlock (n left)", hidden when none are left (a button that can't work is
    /// hidden, 04 §1); the subtitle then says so.
    private func sirenCard() -> ShieldConfiguration {
        let store = UserDefaultsSharedStore()
        let steps = store.loadSnapshot().stepsRemaining ?? store.loadSettings().unlockSteps
        let used = store.loadEmergencyLog().map { EmergencyLog.countOnDay($0, now: Date(), timeZone: .current) }
        let left = EmergencyLog.left(usedToday: used)
        let white = Theme.Alert.text
        let subtitle = left > 0
            ? String(localized: "overlay_siren_steps \(steps)")
            : String(localized: "shield_subtitle_no_emergency \(steps)")
        return ShieldConfiguration(
            backgroundBlurStyle: nil,
            backgroundColor: Theme.Alert.siren,
            icon: UIImage(systemName: "figure.walk")?.withTintColor(white, renderingMode: .alwaysOriginal),
            title: ShieldConfiguration.Label(text: String(localized: "overlay_siren_title"), color: white),
            subtitle: ShieldConfiguration.Label(text: subtitle, color: white),
            primaryButtonLabel: ShieldConfiguration.Label(text: String(localized: "walk_unlock"), color: Theme.Alert.siren),
            primaryButtonBackgroundColor: white,
            secondaryButtonLabel: left > 0
                ? ShieldConfiguration.Label(text: String(localized: "overlay_emergency \(left)"), color: white)
                : nil
        )
    }
}
