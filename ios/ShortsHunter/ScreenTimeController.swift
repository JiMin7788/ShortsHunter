import FamilyControls
import Foundation
import os

/// Screen Time authorization for this device's own user (FamilyControls `.individual`).
/// The app only ever receives opaque tokens from `FamilyActivityPicker` — never app names, content or usage data.
struct ScreenTimeController {
    var status: AuthorizationStatus { AuthorizationCenter.shared.authorizationStatus }

    /// Shows the system Screen Time prompt (Face ID / passcode) and returns the resulting status.
    func requestAuthorization() async -> AuthorizationStatus {
        do {
            try await AuthorizationCenter.shared.requestAuthorization(for: .individual)
        } catch {
            Log.screenTime.error("authorization failed: \(String(describing: error), privacy: .public)")
        }
        return AuthorizationCenter.shared.authorizationStatus
    }
}
