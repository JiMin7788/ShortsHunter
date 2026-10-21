import Foundation

/// Where the selected apps stand today. Mirrors Android `AlertState`, adapted to Screen Time (D11).
public enum LockState: Codable, Equatable {
    /// Free time (or a strict 1-minute limit) is being counted; no shield.
    case monitoring
    /// The 1-minute warning was posted for the running threshold.
    case warned
    /// Shield is up; walking `stepsRemaining` steps lifts it.
    case shielded(stepsRemaining: Int)
    /// Unlocked by walking until today's known usage reaches `untilUsageMin`.
    case granted(untilUsageMin: Int)
    /// A threshold was reached at bedtime: only the sleep notification was posted.
    case sleepNotified
}

/// Inputs to the reducer. Sources: DeviceActivityMonitor callbacks, ShieldAction buttons, the pedometer, the app.
public enum LockEvent: Equatable {
    /// `eventWillReachThresholdWarning` (1 minute before the running threshold).
    case thresholdWarning
    /// `eventDidReachThreshold` of the free-time / strict limit event.
    case thresholdReached
    /// Steps counted on the walking screen since the previous report.
    case stepsWalked(Int)
    /// Shield secondary button.
    case emergencyUnlock
    /// `eventDidReachThreshold` of the grant event (unlock minutes used up).
    case grantUsed
    /// A new local day started (`intervalDidStart` of the daily activity, or noticed on app launch).
    case dayRolled
    /// Bedtime activity started.
    case sleepStarted
    /// Bedtime activity ended.
    case sleepEnded
    /// App selection changed or monitoring (re)started (onboarding done, apps picked again): re-applies the current
    /// state with the current settings and tokens. Same day: a shield is re-applied (steps left clamped to
    /// `unlockSteps`; an unused standing shield lifts if free time was just granted, R3); a running free-time or
    /// grant threshold is restarted from the last known usage (the new tokens must be in the event); after a warning
    /// (less than a minute left) the same event — grant or free-time limit, see `LockSnapshot.grantArmed` — is
    /// re-armed for 1 minute; after bedtime a used-up free time becomes a standing shield. New day or first start:
    /// same as ``dayRolled``. Part of the API (Lead decision Q2).
    case resync
    /// Steps, grant or bedtime changed (Lead decision Q3). Never restarts a running threshold (Screen Time can't
    /// report partial usage, so a restart would hand out fresh minutes): steps left of a running shield are clamped
    /// to the new `unlockSteps`, a new grant applies from the next walk, bedtime is applied now (bedtime turned off →
    /// used-up free time shields; bedtime moved over now → a standing shield lifts). A free-time change stays
    /// pending until the next day roll, except under an unused standing shield (R3: nothing can leak, so it applies
    /// now and the shield lifts when free time is > 0). New day or first start: same as ``dayRolled``.
    case settingsChanged
}

/// User-visible notifications (copy keys live in `Localizable.xcstrings`).
public enum NotificationKind: String, Codable, Equatable {
    /// "Caught you watching Shorts!" — 1 minute of free time left.
    case warning
    /// "🚨 Shorts alert 🚨" with the siren sound — shield is up.
    case siren
    /// "It's bedtime" — threshold reached during bedtime.
    case sleep
    /// "Walk to unlock" — posted by the shield's primary button; opens the walking screen.
    case walk
}

/// Effects the executor (app or extension) performs, in order.
public enum LockEffect: Equatable {
    /// Shield the selected apps (ManagedSettings).
    case applyShield
    /// Remove the shield.
    case removeShield
    /// (Re)start the daily DeviceActivity schedule with one threshold event of `thresholdMin` minutes of usage,
    /// counted from now. 0 = schedule only, no event (a standing shield needs no threshold).
    case startMonitoring(thresholdMin: Int)
    /// Post a local notification.
    case notify(NotificationKind)
    /// Start the siren loop (only the app's walking screen can play audio; extensions ignore this).
    case playSiren
    /// Stop the siren loop.
    case stopSiren
    /// Append to the emergency log.
    case recordEmergency(Date)
    /// Add to the daily counters.
    case stats(StatsDelta)
}

/// Persisted reducer state (App Group store).
public struct LockSnapshot: Codable, Equatable {
    public var state: LockState
    /// Local day index the state belongs to; nil = monitoring never started.
    public var day: Int?
    /// End of the strict window after an emergency unlock.
    public var strictUntil: Date?
    /// Known usage of the selected apps today, minutes (sum of thresholds reached).
    public var usageMin: Int
    /// Minutes of the threshold event currently armed (0 = none).
    public var armedThresholdMin: Int
    /// Whether the current shield was already counted as a siren (false for a standing shield).
    public var shieldCounted: Bool
    /// When the current shield went up (identifies the shield episode for the walking screen).
    public var shieldedAt: Date?
    /// The armed threshold is a grant (event `grant` → `grantUsed`), not a free-time / strict limit. Survives the
    /// `.warned` state so a resync re-arms the right event.
    public var grantArmed: Bool
    /// Steps the current shield started with (`unlockSteps` when it went up): the walking screen's progress total,
    /// so a later "Steps to unlock" change never distorts "n of N steps". nil when not shielded.
    public var shieldSteps: Int?

    public init(state: LockState = .monitoring, day: Int? = nil, strictUntil: Date? = nil, usageMin: Int = 0,
                armedThresholdMin: Int = 0, shieldCounted: Bool = false, shieldedAt: Date? = nil,
                grantArmed: Bool = false, shieldSteps: Int? = nil) {
        self.state = state
        self.day = day
        self.strictUntil = strictUntil
        self.usageMin = usageMin
        self.armedThresholdMin = armedThresholdMin
        self.shieldCounted = shieldCounted
        self.shieldedAt = shieldedAt
        self.grantArmed = grantArmed
        self.shieldSteps = shieldSteps
    }

    private enum CodingKeys: String, CodingKey {
        case state, day, strictUntil, usageMin, armedThresholdMin, shieldCounted, shieldedAt, grantArmed, shieldSteps
    }

    /// Tolerant decoding: a missing key keeps its default, so a stored snapshot survives new fields.
    public init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        state = try c.decodeIfPresent(LockState.self, forKey: .state) ?? .monitoring
        day = try c.decodeIfPresent(Int.self, forKey: .day)
        strictUntil = try c.decodeIfPresent(Date.self, forKey: .strictUntil)
        usageMin = try c.decodeIfPresent(Int.self, forKey: .usageMin) ?? 0
        armedThresholdMin = try c.decodeIfPresent(Int.self, forKey: .armedThresholdMin) ?? 0
        shieldCounted = try c.decodeIfPresent(Bool.self, forKey: .shieldCounted) ?? false
        shieldedAt = try c.decodeIfPresent(Date.self, forKey: .shieldedAt)
        grantArmed = try c.decodeIfPresent(Bool.self, forKey: .grantArmed) ?? false
        shieldSteps = try c.decodeIfPresent(Int.self, forKey: .shieldSteps)
    }

    /// Steps left when shielded, else nil.
    public var stepsRemaining: Int? {
        if case .shielded(let n) = state { return n }
        return nil
    }

    /// Progress total of the walking screen when shielded, else nil: the steps the shield started with, never
    /// below the steps left. `fallback` (the current `unlockSteps`) stands in for a snapshot stored before
    /// ``shieldSteps`` existed.
    public func walkTotal(fallback: Int) -> Int? {
        guard let remaining = stepsRemaining else { return nil }
        return max(shieldSteps ?? fallback, remaining)
    }
}

/// Environment sampled when an event is reduced.
public struct LockEnv: Equatable {
    public var now: Date
    /// Local day index of `now`.
    public var today: Int
    /// Bedtime is enabled and `now` is inside it.
    public var inSleepWindow: Bool
    /// Emergency unlocks used today; nil = log unreadable (fail-closed).
    public var emergencyUsedToday: Int?

    public init(now: Date, today: Int, inSleepWindow: Bool, emergencyUsedToday: Int?) {
        self.now = now
        self.today = today
        self.inSleepWindow = inSleepWindow
        self.emergencyUsedToday = emergencyUsedToday
    }

    /// Builds the environment from the clock, settings and the emergency log (nil log = unreadable).
    public static func make(now: Date, timeZone: TimeZone, settings: HunterSettings, emergencyLog: [Date]?) -> LockEnv {
        let cfg = settings.normalized()
        let minute = SleepWindow.minuteOfDay(now, timeZone: timeZone)
        let sleeping = cfg.sleepEnabled && SleepWindow.contains(
            startMinute: cfg.sleepStartMinute, endMinute: cfg.sleepEndMinute, minuteOfDay: minute)
        return LockEnv(
            now: now,
            today: LocalDay.index(of: now, timeZone: timeZone),
            inSleepWindow: sleeping,
            emergencyUsedToday: emergencyLog.map { EmergencyLog.countOnDay($0, now: now, timeZone: timeZone) })
    }
}

/// Pure reducer for the iOS lock flow (D11). No clocks, no I/O, never throws; all time comes from ``LockEnv``.
///
/// Rules: free time → warning 1 min before → shield (siren) → walk N steps → grant of `unlockGrantMin` minutes →
/// shield again. Strict window (30 min after an emergency unlock): every limit is 1 minute, free time ignored.
/// Emergency limit 3/day, fail-closed. Bedtime: thresholds only post the sleep notification. New day: shields
/// drop and the full free time starts again.
public enum LockStateMachine {
    /// Length of the strict window after an emergency unlock (E4).
    public static let strictWindowMin = 30
    public static let strictWindow: TimeInterval = TimeInterval(strictWindowMin * 60)
    /// Threshold used in the strict window (and as the smallest threshold DeviceActivity supports).
    public static let strictThresholdMin = 1

    /// Settings in force for an event on `s`: a pending free-time change is applied when the event starts a new
    /// local day or the first start (Lead decision Q3), or right away under an unused standing shield (R3: no usage
    /// today, so no minutes can leak). Executors persist the result so the request clears.
    public static func settings(for s: LockSnapshot, env: LockEnv, cfg: HunterSettings) -> HunterSettings {
        s.day != env.today || unusedStandingShield(s) ? cfg.rolledOver() : cfg.normalized()
    }

    /// A shield raised because there is no free time (not by usage), with no usage of the apps today.
    public static func unusedStandingShield(_ s: LockSnapshot) -> Bool {
        s.stepsRemaining != nil && !s.shieldCounted && s.usageMin == 0
    }

    /// Reduces `e` against `s`; returns the next snapshot and the ordered effects.
    public static func reduce(_ s: LockSnapshot, _ e: LockEvent, env: LockEnv, cfg: HunterSettings)
        -> (LockSnapshot, [LockEffect]) {
        let cfg = settings(for: s, env: env, cfg: cfg)
        guard s.day == env.today else {
            // A new day (or the first start) always begins with the full free time.
            let (rolled, rollEffects) = startDay(s, env: env, cfg: cfg)
            switch e {
            case .dayRolled, .resync, .settingsChanged:
                return (rolled, rollEffects)
            default:
                let (next, effects) = reduceToday(rolled, e, env: env, cfg: cfg)
                return (next, rollEffects + effects)
            }
        }
        return reduceToday(s, e, env: env, cfg: cfg)
    }

    // MARK: - Rows

    private static func reduceToday(_ s: LockSnapshot, _ e: LockEvent, env: LockEnv, cfg: HunterSettings)
        -> (LockSnapshot, [LockEffect]) {
        switch e {
        case .dayRolled:
            return (s, [])
        case .resync:
            return resync(s, env: env, cfg: cfg)
        case .settingsChanged:
            return settingsChanged(s, env: env, cfg: cfg)
        case .thresholdWarning:
            guard !env.inSleepWindow else { return (s, []) }
            switch s.state {
            case .monitoring, .granted:
                var n = s
                n.state = .warned
                return (n, [.notify(.warning)])
            default:
                return (s, [])
            }
        case .thresholdReached:
            switch s.state {
            case .monitoring, .warned: return reached(s, env: env, cfg: cfg)
            default: return (s, [])
            }
        case .grantUsed:
            switch s.state {
            case .granted, .warned: return reached(s, env: env, cfg: cfg)
            default: return (s, [])
            }
        case .stepsWalked(let steps):
            return walked(s, steps: steps, env: env, cfg: cfg)
        case .emergencyUnlock:
            return emergency(s, env: env)
        case .sleepStarted:
            guard cfg.sleepEnabled else { return (s, []) }
            return bedtimeStarted(s, env: env, cfg: cfg)
        case .sleepEnded:
            var awake = env
            awake.inSleepWindow = false
            switch s.state {
            case .sleepNotified:
                return armLimit(s, env: awake, cfg: cfg)
            case .monitoring where freeTimeLeft(s, cfg) <= 0 && !strictActive(s, env):
                return armLimit(s, env: awake, cfg: cfg)
            default:
                return (s, [])
            }
        }
    }

    /// A standing shield is a block, not a siren: bedtime lifts it. A shield raised by usage stays until walked off
    /// (Android parity: a running siren is not stopped by the sleep window).
    private static func bedtimeStarted(_ s: LockSnapshot, env: LockEnv, cfg: HunterSettings)
        -> (LockSnapshot, [LockEffect]) {
        guard s.stepsRemaining != nil, !s.shieldCounted else { return (s, []) }
        var asleep = env
        asleep.inSleepWindow = true
        return armLimit(s, env: asleep, cfg: cfg)
    }

    /// Steps / grant / bedtime changed: never restarts a running threshold.
    private static func settingsChanged(_ s: LockSnapshot, env: LockEnv, cfg: HunterSettings)
        -> (LockSnapshot, [LockEffect]) {
        switch s.state {
        case .shielded where unusedStandingShield(s) && cfg.freeTimeMin > 0:
            return armLimit(s, env: env, cfg: cfg) // R3: free time granted while nothing was used → lift now
        case .shielded(let remaining):
            var n = s
            n.state = .shielded(stepsRemaining: min(remaining, cfg.unlockSteps))
            return env.inSleepWindow ? bedtimeStarted(n, env: env, cfg: cfg) : (n, [])
        case .sleepNotified where !env.inSleepWindow:
            return armLimit(s, env: env, cfg: cfg)
        case .monitoring where freeTimeLeft(s, cfg) <= 0 && !strictActive(s, env) && !env.inSleepWindow:
            return armLimit(s, env: env, cfg: cfg) // Sleep mode turned off at night: same as sleepEnded
        default:
            return (s, [])
        }
    }

    /// Threshold of the armed event reached: shield + siren, or at bedtime only the sleep notification.
    private static func reached(_ s: LockSnapshot, env: LockEnv, cfg: HunterSettings) -> (LockSnapshot, [LockEffect]) {
        var n = s
        n.usageMin = s.usageMin + s.armedThresholdMin
        n.armedThresholdMin = 0
        n.grantArmed = false
        if env.inSleepWindow {
            n.state = .sleepNotified
            return (n, [.notify(.sleep), .stats(StatsDelta(day: env.today, sessions: 1))])
        }
        n.state = .shielded(stepsRemaining: cfg.unlockSteps)
        n.shieldSteps = cfg.unlockSteps
        n.shieldCounted = true
        n.shieldedAt = env.now
        return (n, [.applyShield, .notify(.siren), .playSiren,
                    .stats(StatsDelta(day: env.today, sessions: 1, sirens: 1))])
    }

    /// Steps count down the shield; at zero the shield lifts for a grant (1 minute in the strict window).
    private static func walked(_ s: LockSnapshot, steps: Int, env: LockEnv, cfg: HunterSettings)
        -> (LockSnapshot, [LockEffect]) {
        guard steps > 0, case .shielded(let remaining) = s.state else { return (s, []) }
        let used = min(steps, remaining)
        let left = remaining - used
        var n = s
        guard left == 0 else {
            n.state = .shielded(stepsRemaining: left)
            return (n, [.stats(StatsDelta(day: env.today, stepsWalked: used))])
        }
        // A standing shield (no free time) counts as a siren once the user walks it off.
        let firstCount = s.shieldCounted ? 0 : 1
        let grant = strictActive(s, env) ? strictThresholdMin : cfg.unlockGrantMin
        n.state = .granted(untilUsageMin: s.usageMin + grant)
        n.armedThresholdMin = grant
        n.grantArmed = true
        n.shieldCounted = false
        n.shieldedAt = nil
        n.shieldSteps = nil
        return (n, [.stopSiren, .removeShield, .startMonitoring(thresholdMin: grant),
                    .stats(StatsDelta(day: env.today, sessions: firstCount, sirens: firstCount, stepsWalked: used))])
    }

    /// E4: 3/day, fail-closed; lifts the shield, logs, starts the 30-minute strict window (next limit 1 minute).
    private static func emergency(_ s: LockSnapshot, env: LockEnv) -> (LockSnapshot, [LockEffect]) {
        guard s.stepsRemaining != nil, EmergencyLog.left(usedToday: env.emergencyUsedToday) > 0 else { return (s, []) }
        var n = s
        n.state = .monitoring
        n.strictUntil = env.now.addingTimeInterval(strictWindow)
        n.armedThresholdMin = strictThresholdMin
        n.grantArmed = false
        n.shieldCounted = false
        n.shieldedAt = nil
        n.shieldSteps = nil
        return (n, [.stopSiren, .removeShield, .recordEmergency(env.now),
                    .startMonitoring(thresholdMin: strictThresholdMin),
                    .stats(StatsDelta(day: env.today, emergencyUnlocks: 1))])
    }

    /// New local day: resisted bookkeeping for the old day, shields drop, full free time.
    private static func startDay(_ s: LockSnapshot, env: LockEnv, cfg: HunterSettings) -> (LockSnapshot, [LockEffect]) {
        var effects: [LockEffect] = []
        if let old = s.day, s.state == .warned {
            effects.append(.stats(StatsDelta(day: old, resisted: 1)))
        }
        var n = LockSnapshot(day: env.today)
        n.strictUntil = strictActive(s, env) ? s.strictUntil : nil
        if s.stepsRemaining != nil { effects.append(.stopSiren) }
        let (armed, armEffects) = armLimit(n, env: env, cfg: cfg)
        return (armed, effects + armEffects)
    }

    /// Re-applies the current state with the current settings and app selection.
    private static func resync(_ s: LockSnapshot, env: LockEnv, cfg: HunterSettings) -> (LockSnapshot, [LockEffect]) {
        switch s.state {
        case .shielded where unusedStandingShield(s) && cfg.freeTimeMin > 0:
            return armLimit(s, env: env, cfg: cfg) // R3
        case .shielded(let remaining):
            var n = s
            n.state = .shielded(stepsRemaining: min(remaining, cfg.unlockSteps))
            return (n, [.applyShield, .startMonitoring(thresholdMin: 0)])
        case .monitoring:
            return armLimit(s, env: env, cfg: cfg)
        case .warned:
            // Less than a minute was left when the warning came: re-arm 1 minute of the same event (grant or limit),
            // booking the rest as used so usage + armed still ends where the original threshold did.
            var n = s
            n.usageMin = s.usageMin + max(0, s.armedThresholdMin - strictThresholdMin)
            n.armedThresholdMin = strictThresholdMin
            return (n, [.removeShield, .startMonitoring(thresholdMin: strictThresholdMin)])
        case .granted(let until):
            let t = strictActive(s, env) ? strictThresholdMin : max(1, until - s.usageMin)
            var n = s
            n.state = .granted(untilUsageMin: s.usageMin + t)
            n.armedThresholdMin = t
            return (n, [.removeShield, .startMonitoring(thresholdMin: t)])
        case .sleepNotified:
            guard !env.inSleepWindow else { return (s, [.removeShield, .startMonitoring(thresholdMin: 0)]) }
            return armLimit(s, env: env, cfg: cfg)
        }
    }

    /// Arms the next free-time limit: a standing shield when no free time is left outside bedtime, otherwise a
    /// threshold of the remaining free time (1 minute in the strict window or at bedtime with none left).
    private static func armLimit(_ s: LockSnapshot, env: LockEnv, cfg: HunterSettings) -> (LockSnapshot, [LockEffect]) {
        var n = s
        if !strictActive(s, env) { n.strictUntil = nil } // an ended window is forgotten once the normal flow resumes
        n.shieldCounted = false
        n.grantArmed = false
        let left = freeTimeLeft(s, cfg)
        if strictActive(s, env) {
            n.state = .monitoring
            n.shieldedAt = nil
            n.shieldSteps = nil
            n.armedThresholdMin = strictThresholdMin
            return (n, [.removeShield, .startMonitoring(thresholdMin: strictThresholdMin)])
        }
        if left <= 0 && !env.inSleepWindow {
            n.state = .shielded(stepsRemaining: cfg.unlockSteps)
            n.shieldSteps = cfg.unlockSteps
            n.shieldedAt = env.now
            n.armedThresholdMin = 0
            return (n, [.applyShield, .startMonitoring(thresholdMin: 0)])
        }
        let t = max(strictThresholdMin, left)
        n.state = .monitoring
        n.shieldedAt = nil
        n.shieldSteps = nil
        n.armedThresholdMin = t
        return (n, [.removeShield, .startMonitoring(thresholdMin: t)])
    }

    private static func freeTimeLeft(_ s: LockSnapshot, _ cfg: HunterSettings) -> Int { cfg.freeTimeMin - s.usageMin }

    /// Lead decision L-Z2: the strict window has ended while today's state is still `.monitoring`, so its 1-minute
    /// limit is still armed (DeviceActivity sends no event when the window ends). The app sends ``LockEvent/resync``
    /// on foreground: the normal flow resumes (standing shield with no free time left, else the remaining free time).
    public static func strictEnded(_ s: LockSnapshot, env: LockEnv) -> Bool {
        guard s.day == env.today, s.state == .monitoring, let until = s.strictUntil else { return false }
        return env.now >= until
    }

    /// Whether the strict window is running at `env.now`.
    public static func strictActive(_ s: LockSnapshot, _ env: LockEnv) -> Bool {
        guard let until = s.strictUntil else { return false }
        return env.now < until
    }
}
