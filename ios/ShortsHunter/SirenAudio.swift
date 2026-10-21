import AVFoundation
import Foundation
import os
import ShortsHunterCore

/// The walking screen's siren (`AVAudioSession` `.playback`, so it sounds even with the silent switch on).
///
/// Sound v1 (D15, `docs/06_SOUND.md`): `siren_loop.wav` loops with `enableRate`; ``setProgress(walked:total:)``
/// slows it down and lowers its pitch as the user walks (``SirenRate``, 1.0 → 0.62). ``playUnlock()`` plays
/// `unlock_fanfare.wav` once when the walk completes — only then, never after an emergency unlock, a day roll or an
/// interruption (those call ``stop()``). A new siren or a stop cuts the fanfare.
///
/// P4 (calls always win): an incoming call, Siri or an alarm interrupts the audio session, and any interruption
/// stops the siren and the fanfare. While a call is active the non-mixable `.playback` session is expected to fail
/// to activate, so `play()` stays silent. CallKit (`CXCallObserver`) is deliberately not used — Lead decision Q5:
/// apps linking CallKit are rejected on the China App Store, and the interruption already covers calls. The screen
/// also stops the siren when it is left or the app goes to the background (E1).
final class SirenAudio: NSObject, SirenPlayer, AVAudioPlayerDelegate {
    private var player: AVAudioPlayer?
    private var fanfare: AVAudioPlayer?
    /// Last rate from ``setProgress(walked:total:)``; a loop (re)started mid-walk resumes at it.
    private var rate = SirenRate.full

    override init() {
        super.init()
        NotificationCenter.default.addObserver(
            self,
            selector: #selector(interrupted(_:)),
            name: AVAudioSession.interruptionNotification,
            object: AVAudioSession.sharedInstance()
        )
    }

    func play() {
        guard player == nil, let url = Bundle.main.url(forResource: "siren_loop", withExtension: "wav") else { return }
        stopFanfare()
        do {
            try activateSession()
            let p = try AVAudioPlayer(contentsOf: url)
            p.enableRate = true // must be set before prepareToPlay / play
            p.numberOfLoops = -1
            p.prepareToPlay()
            p.rate = rate
            p.play()
            player = p
        } catch {
            Log.audio.error("siren failed: \(String(describing: error), privacy: .public)")
            deactivateSession()
        }
    }

    /// Walking progress → playback rate ("deflating" siren). Safe to call with no loop running.
    func setProgress(walked: Int, total: Int) {
        rate = SirenRate.rate(walked: walked, total: total)
        player?.rate = rate
    }

    func stop() {
        rate = SirenRate.full
        stopFanfare()
        guard let p = player else { return }
        p.stop()
        player = nil
        deactivateSession()
    }

    /// The walk is complete: the loop stops and the unlock fanfare plays once (the session is released when it ends).
    func playUnlock() {
        stop()
        guard let url = Bundle.main.url(forResource: "unlock_fanfare", withExtension: "wav") else { return }
        do {
            try activateSession()
            let f = try AVAudioPlayer(contentsOf: url)
            f.delegate = self
            f.numberOfLoops = 0
            f.play()
            fanfare = f
        } catch {
            Log.audio.error("unlock fanfare failed: \(String(describing: error), privacy: .public)")
            deactivateSession()
        }
    }

    func audioPlayerDidFinishPlaying(_ finished: AVAudioPlayer, successfully flag: Bool) {
        fanfareEnded(finished)
    }

    func audioPlayerDecodeErrorDidOccur(_ failed: AVAudioPlayer, error: Error?) {
        Log.audio.error("unlock fanfare decode error: \(String(describing: error), privacy: .public)")
        fanfareEnded(failed)
    }

    /// The fanfare ended or failed: drop it and release the session unless a siren loop took over.
    private func fanfareEnded(_ ended: AVAudioPlayer) {
        DispatchQueue.main.async {
            guard ended === self.fanfare else { return }
            self.fanfare = nil
            if self.player == nil { self.deactivateSession() }
        }
    }

    /// Any interruption (began or ended) stops the siren and the fanfare; the siren restarts only when the walking
    /// screen is active again.
    @objc private func interrupted(_ note: Notification) {
        DispatchQueue.main.async { self.stop() }
    }

    private func stopFanfare() {
        guard let f = fanfare else { return }
        f.stop()
        fanfare = nil
        if player == nil { deactivateSession() }
    }

    private func activateSession() throws {
        let session = AVAudioSession.sharedInstance()
        try session.setCategory(.playback, mode: .default, options: [])
        try session.setActive(true)
    }

    private func deactivateSession() {
        try? AVAudioSession.sharedInstance().setActive(false, options: .notifyOthersOnDeactivation)
    }
}

/// Puts `siren.wav` (the notification sound: whoop + loop ×3, ≤ 30 s) into the App Group's `Library/Sounds`, one of
/// the places the system looks for custom notification sounds, so the ActivityMonitor extension's siren notification
/// can always find it. A copy from an older build is replaced when the bundled file changed (sound swaps keep the
/// file name, `docs/06_SOUND.md`).
enum SirenSound {
    static func installForNotifications() {
        let fm = FileManager.default
        guard let source = Bundle.main.url(forResource: "siren", withExtension: "wav"),
              let group = fm.containerURL(forSecurityApplicationGroupIdentifier: UserDefaultsSharedStore.appGroup)
        else { return }
        let dir = group.appendingPathComponent("Library/Sounds", isDirectory: true)
        let target = dir.appendingPathComponent("siren.wav")
        if fm.fileExists(atPath: target.path) {
            guard !fm.contentsEqual(atPath: source.path, andPath: target.path) else { return }
            try? fm.removeItem(at: target)
        }
        try? fm.createDirectory(at: dir, withIntermediateDirectories: true)
        try? fm.copyItem(at: source, to: target)
    }
}
