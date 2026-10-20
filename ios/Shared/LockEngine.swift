import DeviceActivity
import Foundation
import ShortsHunterCore

/// Siren loop; only the app's walking screen has one (extensions pass nil and rely on the notification sound).
protocol SirenPlayer: AnyObject {
    func play()
    func stop()
}

/// Loads the shared state, reduces one ``LockEvent`` with ``LockStateMachine``, saves, then performs the effects.
/// Used by the app (steps, settings), ShieldAction (emergency unlock) and ActivityMonitor (thresholds, day roll,
/// bedtime). Each call is one short load → reduce → save transaction.
final class LockEngine {
    let store: SharedStore
    private let siren: SirenPlayer?

    init(store: SharedStore = UserDefaultsSharedStore(), siren: SirenPlayer? = nil) {
        self.store = store
        self.siren = siren
    }

    /// Current persisted snapshot.
    var snapshot: LockSnapshot { store.loadSnapshot() }

    @discardableResult
    func send(_ event: LockEvent, now: Date = Date()) -> LockSnapshot {
        let stored = store.loadSettings()
        let snapshot = store.loadSnapshot()
        let env = LockEnv.make(now: now, timeZone: .current, settings: stored, emergencyLog: store.loadEmergencyLog())
        // A pending free-time change takes effect when this event starts a new day (Lead decision Q3).
        let settings = LockStateMachine.settings(for: snapshot, env: env, cfg: stored)
        if settings != stored {
            store.saveSettings(settings)
        }
        let (next, effects) = LockStateMachine.reduce(snapshot, event, env: env, cfg: settings)
        store.saveSnapshot(next)
        for effect in effects {
            perform(effect, next: next, settings: settings, env: env)
        }
        if event == .resync || event == .settingsChanged {
            ActivityScheduler.armBedtime(settings)
        }
        return next
    }

    /// Turns monitoring off: no shield, no schedules, state forgotten (stats are kept).
    func stopMonitoring() {
        ShieldController.clear()
        ActivityScheduler.stopAll()
        siren?.stop()
        store.saveSnapshot(LockSnapshot())
    }

    private func perform(_ effect: LockEffect, next: LockSnapshot, settings: HunterSettings, env: LockEnv) {
        switch effect {
        case .applyShield:
            ShieldController.apply(SelectionCodec.load(from: store))
        case .removeShield:
            ShieldController.clear()
        case .startMonitoring(let minutes):
            var name = DeviceActivityEvent.Name.limit
            if case .granted = next.state { name = .grant }
            ActivityScheduler.startDaily(thresholdMin: minutes, event: name, selection: SelectionCodec.load(from: store))
        case .notify(let kind):
            Notifier.post(kind, stepsLeft: next.stepsRemaining ?? settings.unlockSteps)
        case .playSiren:
            siren?.play()
        case .stopSiren:
            siren?.stop()
        case .recordEmergency(let date):
            store.recordEmergency(date)
        case .stats(let delta):
            store.applyStats(delta, today: env.today)
        }
    }
}
