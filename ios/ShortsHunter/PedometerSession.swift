import CoreMotion
import Foundation

/// Step counting for the walking screen (Motion & Fitness). `startUpdates(from:)` reports the steps cumulated
/// since the walk started, including steps taken while the app was in the background, so restarting it when the
/// app returns to the foreground catches up. Steps are only counted on the device.
final class PedometerSession {
    private let pedometer = CMPedometer()

    static var isAvailable: Bool { CMPedometer.isStepCountingAvailable() }

    static var authorization: CMAuthorizationStatus { CMPedometer.authorizationStatus() }

    /// Starts (or restarts) cumulative updates since `start`; `onCumulative` runs on the main actor.
    func start(from start: Date, onCumulative: @escaping @MainActor (Int) -> Void) {
        pedometer.stopUpdates()
        pedometer.startUpdates(from: start) { data, error in
            guard error == nil, let steps = data?.numberOfSteps.intValue else { return }
            Task { @MainActor in onCumulative(steps) }
        }
    }

    func stop() {
        pedometer.stopUpdates()
    }

    /// Shows the Motion & Fitness prompt (via a one-minute query) and calls back on the main actor.
    func requestAuthorization(_ done: @escaping @MainActor () -> Void) {
        let now = Date()
        pedometer.queryPedometerData(from: now.addingTimeInterval(-60), to: now) { _, _ in
            Task { @MainActor in done() }
        }
    }
}
