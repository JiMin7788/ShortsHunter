# Runtime harness (emulator) — never shipped

`fake-targets/` builds three tiny apps whose **package names and view IDs match the detection targets**
(`com.google.android.youtube` with `reel_recycler`, `com.instagram.android` with `clips_viewer_view_pager`,
`com.zhiliaoapp.musically` = TikTok whole app). Installed on an emulator next to the real ShortsHunter debug APK, they
let the real accessibility pipeline run end to end without the real apps (which are not on Google-APIs images).

Build: `cd tools/runtime/fake-targets && ./gradlew assembleDebug` (needs `local.properties` with `sdk.dir`, JDK 17-21).

Screens (launch with `adb shell am start -n <pkg>/<activity>`):
- YouTube: `.HomeActivity` (feed + 120 dp shelf with the marker → must NOT trigger), `.ShortsActivity` (full-screen
  marker → triggers), `.WatchActivity` (long-form, no marker).
- Instagram: `.FeedActivity` (no marker), `.ReelsActivity` (full-screen marker → triggers).
- TikTok: `.MainActivity` (whole app → triggers, D9).

Limits: YouTube marker IDs are confirmed on the emulator's real YouTube (runtime report §3); Instagram stays
PROVISIONAL. The emulator has no step detector, so every siren becomes the E6 hint (no siren, no emergency button):
siren, walking and emergency unlock stay device checks. Never run `uiautomator dump` during a warning test (it
unbinds the accessibility service).
