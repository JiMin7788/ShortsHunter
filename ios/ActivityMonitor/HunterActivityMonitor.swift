import DeviceActivity
import ShortsHunterCore

/// Turns DeviceActivity callbacks into ``LockEvent``s: day roll, bedtime start/end, the 1-minute warning and the
/// threshold of the free-time / strict limit or of the grant. Runs in a small-memory extension: no UI, no audio
/// (the siren notification sound stands in for the siren).
final class HunterActivityMonitor: DeviceActivityMonitor {
    private let engine = LockEngine()

    override func intervalDidStart(for activity: DeviceActivityName) {
        super.intervalDidStart(for: activity)
        switch activity {
        case .daily: engine.send(.dayRolled)
        case .bedtime: engine.send(.sleepStarted)
        default: break
        }
    }

    override func intervalDidEnd(for activity: DeviceActivityName) {
        super.intervalDidEnd(for: activity)
        if activity == .bedtime {
            engine.send(.sleepEnded)
        }
    }

    override func eventWillReachThresholdWarning(_ event: DeviceActivityEvent.Name, activity: DeviceActivityName) {
        super.eventWillReachThresholdWarning(event, activity: activity)
        guard activity == .daily else { return }
        engine.send(.thresholdWarning)
    }

    override func eventDidReachThreshold(_ event: DeviceActivityEvent.Name, activity: DeviceActivityName) {
        super.eventDidReachThreshold(event, activity: activity)
        guard activity == .daily else { return }
        engine.send(event == .grant ? .grantUsed : .thresholdReached)
    }
}
