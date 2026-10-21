import Combine
import CoreMotion
import FamilyControls
import Foundation
import os
import ShortsHunterCore
import UserNotifications

/// Screens on the navigation stack (order of 04 §8.7: Home → Stats → Settings; Walk from the shield/notification).
enum Route: Hashable {
    case walk, stats, settings
}

/// App state for every screen: settings, lock snapshot, stats, permissions, and the walking session.
/// Writes go to the App Group store and through ``LockEngine`` so the extensions see the same state.
@MainActor
final class AppModel: ObservableObject {
    @Published private(set) var settings: HunterSettings
    @Published private(set) var snapshot: LockSnapshot
    @Published private(set) var stats: StatsHistory
    @Published private(set) var emergencyLog: [Date]?
    @Published private(set) var selection: FamilyActivitySelection
    @Published private(set) var screenTimeStatus: AuthorizationStatus
    @Published private(set) var motionStatus: CMAuthorizationStatus
    @Published private(set) var notificationStatus: UNAuthorizationStatus = .notDetermined
    /// The first asynchronous read of `notificationStatus` finished (no "notifications off" card flash at launch).
    @Published private(set) var notificationStatusLoaded = false
    /// Grant minutes of the walk just completed (walking screen "Unlocked!").
    @Published private(set) var lastGrantMin: Int?
    @Published var path: [Route] = []

    private let store: SharedStore
    private let siren: SirenAudio
    private let engine: LockEngine
    private let pedometer = PedometerSession()
    private let screenTime = ScreenTimeController()
    private var walk: WalkProgress?
    private var walking = false

    init(store: SharedStore = UserDefaultsSharedStore()) {
        let siren = SirenAudio()
        self.store = store
        self.siren = siren
        self.engine = LockEngine(store: store, siren: siren)
        self.settings = store.loadSettings()
        self.snapshot = store.loadSnapshot()
        self.stats = store.loadStats()
        self.emergencyLog = store.loadEmergencyLog()
        self.selection = SelectionCodec.load(from: store) ?? FamilyActivitySelection()
        self.screenTimeStatus = AuthorizationCenter.shared.authorizationStatus
        self.motionStatus = PedometerSession.authorization
        SirenSound.installForNotifications()
    }

    // MARK: Derived

    var selectionCount: Int { SelectionCodec.count(selection) }

    /// "Am I protected right now?" — setup finished, Screen Time approved, at least one app picked.
    var monitoringActive: Bool { settings.onboardingDone && screenTimeStatus == .approved && selectionCount > 0 }

    var today: Int { LocalDay.index(of: Date(), timeZone: .current) }

    /// Emergency unlocks left today (0 when the log can't be read: fail-closed).
    var emergencyLeft: Int {
        EmergencyLog.left(usedToday: emergencyLog.map { EmergencyLog.countOnDay($0, now: Date(), timeZone: .current) })
    }

    var emergencyUsed: Int { EmergencyLog.dailyLimit - emergencyLeft }

    /// End of the strict window if it is running.
    var strictUntil: Date? { snapshot.strictUntil.flatMap { $0 > Date() ? $0 : nil } }

    /// Bedtime is enabled and now is inside it (Home shows the bedtime line only then, L-Z2).
    var inSleepWindow: Bool {
        LockEnv.make(now: Date(), timeZone: .current, settings: settings, emergencyLog: emergencyLog).inSleepWindow
    }

    var motionAllowed: Bool { motionStatus == .authorized }

    /// Steps can't be counted (no sensor, or Motion & Fitness denied/restricted). Lead decision Q4: the shield
    /// stays; Home and Walk explain why, link to Settings and point to emergency unlock.
    var motionUnavailable: Bool {
        !PedometerSession.isAvailable || motionStatus == .denied || motionStatus == .restricted
    }

    var notificationsAllowed: Bool {
        notificationStatus == .authorized || notificationStatus == .provisional || notificationStatus == .ephemeral
    }

    /// FIX1 B2: notifications can't be shown (denied, or never asked because setup skipped the step), so there is
    /// no 1-minute warning, no siren sound when the shield goes up, and the shield can't open the walking screen.
    var notificationsOff: Bool { notificationStatusLoaded && !notificationsAllowed }

    // MARK: Lifecycle

    /// App became active: refresh permissions, catch up a missed day roll, reload shared state.
    func onForeground() {
        refreshPermissions()
        if monitoringActive {
            let rolled = engine.send(.dayRolled)
            // L-Z2: no event fires when the strict window ends; resume the normal flow now (standing shield when no
            // free time is left, else the rest of today's free time).
            let env = LockEnv.make(now: Date(), timeZone: .current, settings: store.loadSettings(),
                                   emergencyLog: store.loadEmergencyLog())
            if LockStateMachine.strictEnded(rolled, env: env) { engine.send(.resync) }
        }
        reload()
    }

    func reload() {
        settings = store.loadSettings()
        snapshot = store.loadSnapshot()
        stats = store.loadStats()
        emergencyLog = store.loadEmergencyLog()
    }

    func refreshPermissions() {
        screenTimeStatus = screenTime.status
        motionStatus = PedometerSession.authorization
        Task { await refreshNotificationStatus() }
    }

    // MARK: Permissions

    func requestScreenTime() async {
        screenTimeStatus = await screenTime.requestAuthorization()
    }

    func requestMotion() {
        pedometer.requestAuthorization { [weak self] in
            self?.motionStatus = PedometerSession.authorization
        }
    }

    func requestNotifications() async {
        do {
            _ = try await UNUserNotificationCenter.current().requestAuthorization(options: [.alert, .sound, .badge])
        } catch {
            Log.screenTime.error("notification authorization failed: \(String(describing: error), privacy: .public)")
        }
        await refreshNotificationStatus()
    }

    /// Reads the permission and saves it to the App Group store (on every foreground and after the request): the
    /// shield card then says "open ShortsHunter" instead of promising a notification that can't appear (FIX1 B2).
    private func refreshNotificationStatus() async {
        notificationStatus = await UNUserNotificationCenter.current().notificationSettings().authorizationStatus
        notificationStatusLoaded = true
        store.saveNotificationsAllowed(notificationsAllowed)
    }

    // MARK: Settings and selection

    /// Saves a settings change (normalized). Steps / grant / bedtime apply now without restarting a running
    /// threshold (`LockEvent.settingsChanged`); free time goes through ``requestFreeTime(_:)``.
    func update(_ change: (inout HunterSettings) -> Void) {
        // Start from the store: an extension may have rolled the day (and applied a pending free time) meanwhile.
        let current = store.loadSettings()
        var next = current
        change(&next)
        next = next.normalized()
        guard next != current else {
            reload()
            return
        }
        store.saveSettings(next)
        settings = next
        if monitoringActive {
            engine.send(.settingsChanged)
            if Self.bedtimeChanged(current, next) { ActivityScheduler.armBedtime(store.loadSettings()) }
        }
        reload()
    }

    private static func bedtimeChanged(_ a: HunterSettings, _ b: HunterSettings) -> Bool {
        a.sleepEnabled != b.sleepEnabled || a.sleepStartMinute != b.sleepStartMinute || a.sleepEndMinute != b.sleepEndMinute
    }

    /// Lead decision Q3: a new daily free time takes effect at the next day roll.
    func requestFreeTime(_ minutes: Int) {
        update { $0.requestFreeTime(minutes) }
    }

    func setSelection(_ newSelection: FamilyActivitySelection) {
        guard newSelection != selection else { return }
        let wasActive = monitoringActive
        selection = newSelection
        SelectionCodec.save(newSelection, to: store)
        applyMonitoring(starting: !wasActive)
    }

    func completeOnboarding() {
        var next = store.loadSettings()
        next.onboardingDone = true
        store.saveSettings(next)
        settings = next
        store.saveStats(StatsMath.startTracking(store.loadStats(), day: today))
        applyMonitoring(starting: true)
    }

    /// "Run setup again": shows onboarding; monitoring keeps running meanwhile.
    func rerunOnboarding() {
        var next = store.loadSettings()
        next.onboardingDone = false
        store.saveSettings(next)
        settings = next
        path = []
    }

    func openWalk() {
        guard settings.onboardingDone else { return }
        path = [.walk]
    }

    /// Re-applies the state after a selection change or when monitoring starts; the bedtime activity is (re)armed
    /// only when monitoring (re)starts (settings changes re-arm it in ``update(_:)`` when bedtime changed).
    private func applyMonitoring(starting: Bool) {
        if monitoringActive {
            engine.send(.resync)
            if starting { ActivityScheduler.armBedtime(store.loadSettings()) }
        } else if settings.onboardingDone && selectionCount == 0 {
            engine.stopMonitoring()
        }
        reload()
    }

    // MARK: Walking screen

    /// Walking screen visible and app active: siren on, pedometer counting from the walk start.
    func beginWalk() {
        // The shield may have been lifted elsewhere (emergency unlock, day roll) before RootView reloads.
        reload()
        guard !walking, let shieldedAt = snapshot.shieldedAt, snapshot.stepsRemaining != nil else { return }
        walking = true
        lastGrantMin = nil
        let saved = store.loadWalk()
        let progress = (saved?.shieldedAt == shieldedAt ? saved : nil)
            ?? WalkProgress(shieldedAt: shieldedAt, startedAt: Date())
        walk = progress
        store.saveWalk(progress)
        // No siren that cannot be walked off (E6); the shield itself stays (Lead decision Q4).
        guard !motionUnavailable else { return }
        updateSirenRate()
        siren.play()
        pedometer.start(from: progress.startedAt) { [weak self] cumulative in
            self?.counted(cumulative)
        }
    }

    /// Walking screen left or app inactive: siren off, pedometer paused (re-queried from the start on return).
    func endWalk() {
        walking = false
        pedometer.stop()
        siren.stop()
    }

    private func counted(_ cumulative: Int) {
        guard walking, var progress = walk else { return }
        let delta = progress.consume(cumulative: cumulative)
        walk = progress
        store.saveWalk(progress)
        guard delta > 0 else { return }
        let next = engine.send(.stepsWalked(delta))
        reload()
        guard next.stepsRemaining == nil else {
            updateSirenRate()
            return
        }
        if case .granted(let until) = next.state {
            lastGrantMin = until - next.usageMin
        }
        walking = false
        walk = nil
        store.saveWalk(nil)
        pedometer.stop()
        // Only a completed walk earns the fanfare (D15): the shield lifted into a grant. A step reduced after local
        // midnight (day roll), emergency unlocks and interruptions just stop.
        if case .granted = next.state {
            siren.playUnlock()
        } else {
            siren.stop()
        }
    }

    /// D15: the siren slows down and drops in pitch with the walking-screen progress (same total as "n of N").
    private func updateSirenRate() {
        guard let remaining = snapshot.stepsRemaining,
              let total = snapshot.walkTotal(fallback: settings.unlockSteps) else { return }
        siren.setProgress(walked: total - remaining, total: total)
    }
}
