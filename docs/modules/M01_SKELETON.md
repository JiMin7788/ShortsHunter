# M01 — Skeleton, contracts, tooling (Lead) — DONE

- Gradle (AGP 8.7.3, Kotlin 2.1.0, Compose BOM 2024.12.01, DataStore 1.1.1, coroutines 1.9.0, JUnit 4.13.2).
- Manifest: VIBRATE, ACTIVITY_RECOGNITION, `uses-feature stepdetector required=false`. No INTERNET (P1).
- `accessibility_service_config.xml`: all packages (D4), window state/content/scroll events, view IDs.
- `res/raw/siren.wav` (2 s loopable wail, generated).
- Contracts: `alert/AlertContracts.kt`, `detect/UiNode.kt`.
- Tooling: `tools/verify/verify.sh` (+ JUnit shim, R stub generator).
- Stage-1 dump service `detect/ScreenDumpService.kt` (replaced by M07 debug dump mode).
