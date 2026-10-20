import ManagedSettings
import ShortsHunterCore

/// Shield buttons. Extensions can't open the host app, so the primary button posts the "Walk to unlock"
/// notification (tapping it opens the walking screen) and closes the shielded app. With notifications off the card
/// labels that button "Close" and tells the user to open ShortsHunter (FIX1 B2); posting stays harmless. The
/// secondary button is the emergency unlock (E4: 3/day, logged, 30-minute strict window; fail-closed if the log
/// can't be read).
final class ShieldActionHandler: ShieldActionDelegate {
    private let engine = LockEngine()

    override func handle(action: ShieldAction, for application: ApplicationToken,
                         completionHandler: @escaping (ShieldActionResponse) -> Void) {
        completionHandler(respond(to: action))
    }

    override func handle(action: ShieldAction, for webDomain: WebDomainToken,
                         completionHandler: @escaping (ShieldActionResponse) -> Void) {
        completionHandler(respond(to: action))
    }

    override func handle(action: ShieldAction, for category: ActivityCategoryToken,
                         completionHandler: @escaping (ShieldActionResponse) -> Void) {
        completionHandler(respond(to: action))
    }

    private func respond(to action: ShieldAction) -> ShieldActionResponse {
        switch action {
        case .primaryButtonPressed:
            let steps = engine.snapshot.stepsRemaining ?? engine.store.loadSettings().unlockSteps
            Notifier.post(.walk, stepsLeft: steps)
            return .close
        case .secondaryButtonPressed:
            let next = engine.send(.emergencyUnlock)
            // Shield removed → let the system re-evaluate (the app becomes usable); rejected → keep the card.
            return next.stepsRemaining == nil ? .defer : .none
        @unknown default:
            return .close
        }
    }
}
