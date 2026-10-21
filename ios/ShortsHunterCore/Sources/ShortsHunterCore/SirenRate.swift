import Foundation

/// Sound v1 (D15, `docs/06_SOUND.md`): the walking-screen siren loop slows down and drops in pitch as the user walks
/// ("deflating"). Playback rate falls linearly from ``full`` to ``full`` − ``drop`` as walked / total goes 0 → 1,
/// the same curve as Android's `PlaybackParams`.
public enum SirenRate {
    /// Rate at the start of a walk.
    public static let full: Float = 1.0
    /// Total fall of the rate over the walk (1.0 → 0.62).
    public static let drop: Float = 0.38

    /// Rate for `walked` of `total` steps; the progress is clamped to 0...1, and `total <= 0` means no progress.
    public static func rate(walked: Int, total: Int) -> Float {
        guard total > 0 else { return full }
        let progress = min(max(Float(walked) / Float(total), 0), 1)
        return full - drop * progress
    }
}
