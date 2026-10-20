import AVFoundation
import CallKit
import Foundation
import ShortsHunterCore

/// The walking screen's siren loop (`AVAudioSession` `.playback`, so it sounds even with the silent switch on).
/// P4 (calls always win): never starts during a call, stops on any audio-session interruption (incoming call,
/// Siri, alarm) and as soon as a call starts (`CXCallObserver`). The screen also stops it when it is left or the
/// app goes to the background (E1).
final class SirenAudio: NSObject, SirenPlayer, CXCallObserverDelegate {
    private var player: AVAudioPlayer?
    private let callObserver = CXCallObserver()

    override init() {
        super.init()
        callObserver.setDelegate(self, queue: nil)
        NotificationCenter.default.addObserver(
            self,
            selector: #selector(interrupted(_:)),
            name: AVAudioSession.interruptionNotification,
            object: AVAudioSession.sharedInstance()
        )
    }

    private var inCall: Bool { callObserver.calls.contains { !$0.hasEnded } }

    func play() {
        guard player == nil, !inCall,
              let url = Bundle.main.url(forResource: "siren", withExtension: "wav") else { return }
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

    @objc private func interrupted(_ note: Notification) {
        DispatchQueue.main.async { self.stop() }
    }

    func callObserver(_ callObserver: CXCallObserver, callChanged call: CXCall) {
        if !call.hasEnded { stop() }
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
