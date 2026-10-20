import AVFoundation
import Foundation
import os
import ShortsHunterCore

/// The walking screen's siren loop (`AVAudioSession` `.playback`, so it sounds even with the silent switch on).
///
/// P4 (calls always win): an incoming call, Siri or an alarm interrupts the audio session, and any interruption
/// stops the siren. While a call is active the non-mixable `.playback` session is expected to fail to activate,
/// so `play()` stays silent. CallKit (`CXCallObserver`) is deliberately not used — Lead decision Q5: apps linking
/// CallKit are rejected on the China App Store, and the interruption already covers calls. The screen also stops
/// the siren when it is left or the app goes to the background (E1).
final class SirenAudio: NSObject, SirenPlayer {
    private var player: AVAudioPlayer?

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
        guard player == nil, let url = Bundle.main.url(forResource: "siren", withExtension: "wav") else { return }
        let session = AVAudioSession.sharedInstance()
        do {
            try session.setCategory(.playback, mode: .default, options: [])
            try session.setActive(true)
            let p = try AVAudioPlayer(contentsOf: url)
            p.numberOfLoops = -1
            p.play()
            player = p
        } catch {
            Log.audio.error("siren failed: \(String(describing: error), privacy: .public)")
            try? session.setActive(false, options: .notifyOthersOnDeactivation)
        }
    }

    func stop() {
        guard let p = player else { return }
        p.stop()
        player = nil
        try? AVAudioSession.sharedInstance().setActive(false, options: .notifyOthersOnDeactivation)
    }

    /// Any interruption (began or ended) stops the siren; it restarts only when the walking screen is active again.
    @objc private func interrupted(_ note: Notification) {
        DispatchQueue.main.async { self.stop() }
    }
}

/// Puts `siren.wav` into the App Group's `Library/Sounds`, one of the places the system looks for custom
/// notification sounds, so the ActivityMonitor extension's siren notification can always find it.
enum SirenSound {
    static func installForNotifications() {
        let fm = FileManager.default
        guard let source = Bundle.main.url(forResource: "siren", withExtension: "wav"),
              let group = fm.containerURL(forSecurityApplicationGroupIdentifier: UserDefaultsSharedStore.appGroup)
        else { return }
        let dir = group.appendingPathComponent("Library/Sounds", isDirectory: true)
        let target = dir.appendingPathComponent("siren.wav")
        guard !fm.fileExists(atPath: target.path) else { return }
        try? fm.createDirectory(at: dir, withIntermediateDirectories: true)
        try? fm.copyItem(at: source, to: target)
    }
}
