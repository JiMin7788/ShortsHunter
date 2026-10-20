// swift-tools-version:5.10
import PackageDescription

/// Foundation-only core of the iOS app (settings, lock reducer, stats, emergency log, sleep window, store).
/// Testable with `swift test` on macOS, Linux or Windows; linked by the app and all three extensions.
let package = Package(
    name: "ShortsHunterCore",
    platforms: [.iOS(.v16), .macOS(.v13)],
    products: [
        .library(name: "ShortsHunterCore", targets: ["ShortsHunterCore"]),
    ],
    targets: [
        .target(name: "ShortsHunterCore"),
        .testTarget(name: "ShortsHunterCoreTests", dependencies: ["ShortsHunterCore"]),
    ]
)
