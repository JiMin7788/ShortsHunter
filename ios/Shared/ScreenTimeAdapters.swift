import DeviceActivity
import FamilyControls
import Foundation
import ManagedSettings
import os
import ShortsHunterCore

// Screen Time adapters shared by the app and the ShieldAction / ActivityMonitor extensions.
// P2: only opaque tokens from FamilyActivityPicker are stored and used; no app names, no content.
// P3: nothing here acts inside other apps; shields are drawn by the system.

extension DeviceActivityName {
    /// 00:00–23:59 every day: day roll + the threshold event (free time, grant or strict limit).
    static let daily = DeviceActivityName("daily")
    /// Bedtime window (Sleep mode): start/end callbacks only.
    static let bedtime = DeviceActivityName("bedtime")
}

extension DeviceActivityEvent.Name {
    /// Free-time or strict limit → `LockEvent.thresholdReached`.
    static let limit = DeviceActivityEvent.Name("limit")
    /// Unlock minutes after a walk → `LockEvent.grantUsed`.
    static let grant = DeviceActivityEvent.Name("grant")
}

extension ManagedSettingsStore.Name {
    /// The one settings store the app and its extensions write shields to.
    static let hunter = ManagedSettingsStore.Name("hunter")
}

/// Persists the picker selection (tokens only) in the App Group store.
enum SelectionCodec {
    static func load(from store: SharedStore) -> FamilyActivitySelection? {
        guard let data = store.loadSelectionData() else { return nil }
        return try? JSONDecoder().decode(FamilyActivitySelection.self, from: data)
    }

    static func save(_ selection: FamilyActivitySelection, to store: SharedStore) {
        store.saveSelectionData(try? JSONEncoder().encode(selection))
    }

    /// Number of picked apps, categories and websites.
    static func count(_ s: FamilyActivitySelection) -> Int {
        s.applicationTokens.count + s.categoryTokens.count + s.webDomainTokens.count
    }
}

/// Applies / removes the shield (ManagedSettings). The system never shields Phone or emergency calls.
enum ShieldController {
    /// Shields the selected apps. Returns false — and shields nothing — when there is no readable, non-empty
    /// selection, so callers never record a shield that wasn't applied (fail-closed, see `LockEngine`).
    static func apply(_ selection: FamilyActivitySelection?) -> Bool {
        guard let s = selection, SelectionCodec.count(s) > 0 else {
            Log.screenTime.error("shield not applied: no readable app selection")
            return false
        }
        let store = ManagedSettingsStore(named: .hunter)
        store.shield.applications = s.applicationTokens.isEmpty ? nil : s.applicationTokens
        store.shield.applicationCategories = s.categoryTokens.isEmpty ? nil : .specific(s.categoryTokens)
        store.shield.webDomains = s.webDomainTokens.isEmpty ? nil : s.webDomainTokens
        store.shield.webDomainCategories = s.categoryTokens.isEmpty ? nil : .specific(s.categoryTokens)
        return true
    }

    static func clear() {
        ManagedSettingsStore(named: .hunter).clearAllSettings()
    }
}

/// Starts the DeviceActivity schedules that drive the ActivityMonitor extension.
enum ActivityScheduler {
    /// Restarts the daily activity with one threshold event of `thresholdMin` usage minutes counted from now
    /// (0 = schedule only). The 1-minute warning (`eventWillReachThresholdWarning`) comes from
    /// `ThresholdPlan.warningTime` (none for strict 1-minute limits, as on Android).
    static func startDaily(thresholdMin: Int, event: DeviceActivityEvent.Name, selection: FamilyActivitySelection?) {
        let center = DeviceActivityCenter()
        center.stopMonitoring([.daily])
        let schedule = DeviceActivitySchedule(
            intervalStart: DateComponents(hour: 0, minute: 0),
            intervalEnd: DateComponents(hour: 23, minute: 59),
            repeats: true,
            warningTime: ThresholdPlan.warningTime(minutes: thresholdMin)
        )
        var events: [DeviceActivityEvent.Name: DeviceActivityEvent] = [:]
        if thresholdMin > 0, let selection {
            events[event] = makeEvent(selection, minutes: thresholdMin)
        }
        do {
            try center.startMonitoring(.daily, during: schedule, events: events)
        } catch {
            Log.screenTime.error("startMonitoring(daily) failed: \(String(describing: error), privacy: .public)")
        }
    }

    /// (Re)arms the bedtime activity, or stops it when Sleep mode is off or the window is empty.
    static func armBedtime(_ settings: HunterSettings) {
        let center = DeviceActivityCenter()
        center.stopMonitoring([.bedtime])
        let s = settings.normalized()
        guard s.sleepEnabled, s.sleepStartMinute != s.sleepEndMinute else { return }
        let schedule = DeviceActivitySchedule(
            intervalStart: DateComponents(hour: s.sleepStartMinute / 60, minute: s.sleepStartMinute % 60),
            intervalEnd: DateComponents(hour: s.sleepEndMinute / 60, minute: s.sleepEndMinute % 60),
            repeats: true
        )
        do {
            try center.startMonitoring(.bedtime, during: schedule)
        } catch {
            // Windows under 15 minutes are rejected; thresholds still check the bedtime window themselves.
            Log.screenTime.error("startMonitoring(bedtime) failed: \(String(describing: error), privacy: .public)")
        }
    }

    /// Stops every activity (no apps selected or monitoring turned off).
    static func stopAll() {
        DeviceActivityCenter().stopMonitoring()
    }

    /// Lead decision R1 (iOS 17.4+): `includesPastActivity: false` makes a re-armed threshold count only usage
    /// after (re)arming, so a grant really is N more minutes and the strict limit 1 more minute.
    private static func makeEvent(_ s: FamilyActivitySelection, minutes: Int) -> DeviceActivityEvent {
        DeviceActivityEvent(
            applications: s.applicationTokens,
            categories: s.categoryTokens,
            webDomains: s.webDomainTokens,
            threshold: ThresholdPlan.components(minutes: minutes),
            includesPastActivity: false
        )
    }
}
