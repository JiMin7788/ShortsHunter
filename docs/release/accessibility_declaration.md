# Accessibility API declaration + prominent disclosure (draft, v1)

Draft answers for Play Console > App content > **Accessibility API** declaration, plus the in-app prominent
disclosure text. Not legal advice; Google's review is the final word. Sources at the bottom (accessed 2026-10-21).
v1 changes: TikTok-family apps are detected from the package name only (D9); the disclosure, the service
description and the video shot list cover TikTok; the disclosure is shown in 5 languages. FIX2 (FY1, FY5): the
service reads the on-screen window list, and the disclosure and service description now say "which apps are on
screen" (incl. picture-in-picture). FIX6 (L-P1): a Short moved to picture-in-picture still counts as watching; the
PiP window of an enabled target app is read like its other windows (§2). The service description is unchanged
(still accurate); the disclosure line `onb_a11y_other_apps` drops its picture-in-picture example (§4).
FIX8 (D16, ads): the app now shows a Google AdMob banner on its own Home, Stats and Settings screens, so the merged
manifest has the INTERNET permission (added by the Google Mobile Ads SDK). Accessibility data is still never
transmitted and never reaches the ad SDK (§2a); `onb_a11y_not_stored` drops "This app has no internet permission"
(§4). **Resubmit the declaration** with the FIX8 release (new network use, [S1]).

## 1. Classification

- ShortsHunter is **not** an accessibility tool. Its primary purpose is digital wellbeing, not assisting people with
  disabilities, so `android:isAccessibilityTool` is **NOT claimed** (the attribute is absent from
  `res/xml/accessibility_service_config.xml`; leave it absent / `false`). [S1]
- Consequence: the app must show an in-app prominent disclosure and obtain affirmative consent, and must complete
  the Play Console declaration including a video. [S1]
- The policy prohibits using the API to let an app autonomously plan and carry out actions. ShortsHunter performs
  **no actions at all** on other apps (P3: no `performAction`, `dispatchGesture`, `performGlobalAction`), so this
  prohibition is not engaged. [S1]

## 2. Core-functionality justification (for reviewer notes / video captions)

> ShortsHunter helps users cut down on short-form video. Its single core feature is detecting when the user is
> watching YouTube Shorts, Instagram Reels or TikTok and then warning them (vibration, overlay, alarm siren that stops
> after the user walks a set number of steps). Android offers no public API that tells an app which screen *inside*
> another app is showing — UsageStats only reports the foreground package, which cannot distinguish Shorts from
> regular YouTube videos or Reels from the Instagram feed. The AccessibilityService is therefore the only way to read
> the view structure (resource IDs) of YouTube/Instagram windows and classify them. TikTok-family apps (TikTok,
> TikTok Lite, Douyin) are short-form end to end, so for them only the package name of the windows on screen is used;
> their screen content is not read. The service is read-only, never acts on other apps, processes everything on-device
> only, does not store screen content, and never sends screen information anywhere. The app's only network use is a
> Google AdMob banner on the app's own screens (Home, Stats, Settings), which never receives accessibility data. The
> service also hosts the warning overlay (`TYPE_ACCESSIBILITY_OVERLAY`), which never blocks touches outside its own
> card and never contains ads.

Why events from all packages are received (D4): window-change events from other apps (launcher, messenger) are the
only signal that the user has left the short-form video. The service lists the on-screen windows
(`flagRetrieveInteractiveWindows`); for other apps it looks only at each window's type, picture-in-picture flag and
package name (target app? keyboard? system UI?), never at their content. Floating windows of other apps (chat
heads, edge panels) are filtered so they do not count as leaving (M16 `GoneFilter`). FIX6 (L-P2) also subscribes to
`typeWindowsChanged` (no content, usually no package): while Shorts is visible it only triggers a throttled re-check, so
that closing a picture-in-picture Short is noticed.

Window list (FIX2, FY1; `flagRetrieveInteractiveWindows` in `res/xml/accessibility_service_config.xml`): to tell
whether a target app's Shorts window is actually visible, the service reads the list of on-screen windows
(`getWindows()`). For every window it looks at the window type, the package and whether it is in
picture-in-picture. The view structure is read only for application windows of an enabled target app (its
picture-in-picture window included, FIX6 L-P1), and only to classify Shorts/Reels, exactly as before. A Short moved to
picture-in-picture (e.g. Home with YouTube's auto-PiP) still counts as watching: if the PiP window does not classify,
the last result is kept, but only when it belongs to the same app whose Short was on screen; a non-classifying PiP
window of another target app counts as another app (L-P3). Closing the PiP window counts as "left" (FIX6 L-P1
replaces FIX2 L-R1, under which a Short in PiP counted as "left"). A freeform / pop-up window is a deliberate choice
and counts as watching. A dialog or sheet of the same target app over a Short does not count as leaving. Other apps'
windows (their picture-in-picture windows included) are never read beyond type, package and PiP flag, and nothing
from the window list is stored or sent. FY5 widened the in-app disclosure and the service description to match
(§4): "For other apps, including TikTok, only which apps are on screen (and whether one is in picture-in-picture) is
used" and "Which other apps are on screen … is used only to know that you've 'left the short-form video'". FIX6
removed that line's example "or when a video shrinks to picture-in-picture" (a Short moved to PiP is no longer
"left").

Scope in code: target packages are fixed in `detect/TargetApps.kt` — `com.google.android.youtube`,
`com.instagram.android`, and the TikTok family `com.zhiliaoapp.musically`, `com.ss.android.ugc.trill`,
`com.zhiliaoapp.musically.go`, `com.ss.android.ugc.aweme`, `com.ss.android.ugc.aweme.lite`. Each group has its own
toggle in Settings (TikTok on by default).

## 2a. Ads and the network (FIX8, D16)

- The INTERNET permission (plus `ACCESS_NETWORK_STATE`, `com.google.android.gms.permission.AD_ID` and the
  `ACCESS_ADSERVICES_*` permissions) is added to the merged manifest by the Google Mobile Ads SDK
  (`play-services-ads` 24.9.0) and the UMP consent SDK (4.0.0). It is used only by those SDKs, for the banner ad and
  the consent form on the app's own Activity screens (Home, Stats, Settings). The app's own code makes no network
  calls (P1).
- Ads never use accessibility data: no ad or consent code runs in the accessibility service; the ad request carries
  no custom targeting, keywords or content URL, and nothing from detection, the alert, stats or settings is passed to
  it (FIX8 L-AD5). No ad appears in the alert overlay, onboarding (this disclosure included) or over other apps
  (L-AD1).
- What the ad SDK itself collects (device identifiers, IP address, interactions, diagnostics) is declared in the Data
  safety form (`play_listing_draft.md` §5) and the privacy policy §4. It is independent of the accessibility service.

## 3. Draft answers to Play Console questions [S1]

| Question | Draft answer |
|---|---|
| Is the app an accessibility tool (isAccessibilityTool)? | No |
| Why does your app use the AccessibilityService API? | **App functionality** only. (Not analytics, developer communications, fraud prevention, advertising/marketing, personalization, or account management.) |
| Does the app collect or share personal or sensitive user data via accessibility capabilities? | **No.** Screen structure (YouTube/Instagram) and the on-screen window list (each window's type, picture-in-picture flag and package name: TikTok family, "left" signal) are processed transiently on-device and never leave the device; the INTERNET permission exists only for the AdMob banner on the app's own screens, and no accessibility data is ever passed to the ad SDK (§2a). ("Collect" in Play's data definitions means transmitting off the device [S3].) The v1 statistics are counts per day, stored only on the device, with no package names or screen content (D10). Debug dump mode exists only in debug builds (D7, `BuildConfig.DEBUG`); the release build has no dump path or toggle, so screen structure is never stored or transmitted. |
| Data categories (only if Yes) | n/a |
| Video link | `<VIDEO_URL>` — see §5 for the required shot list |

If the API usage ever changes (new target apps, new data, any network use), the declaration must be resubmitted. [S1]
v1 adds the TikTok family as targets: **resubmit the declaration (and a new video) with the v1 release.**
FIX8 adds network use (ads): resubmit with that release too; the video's §5 step 2 shows the updated
`onb_a11y_not_stored` line, and §5 step 10 shows that the banner is only on the app's own screens.

## 4. In-app prominent disclosure (onboarding step 2 — M17 `ui/onboarding/OnboardingScreen.kt`)

Requirements this text must satisfy [S1]: inside the app; part of normal flow (onboarding, not hidden in settings);
describes what data is accessed and how it is used/shared; separate from any other disclosure; requires an
affirmative action; not only in the privacy policy or the service description string.

Screen order (code): title → intro → what it reads → why → not stored/sent → no actions → other apps →
(debug builds only: debug-dump line) → consent hint → button `onb_a11y_consent_button` → status card
(`onb_a11y_status`, On/Off) → `onb_a11y_need_enable` while off. "Next" stays disabled until the service is on; the
user can go back (`onb_prev`) and reach the screen again later from Settings > "Run setup again".

The texts below are copied verbatim from `res/values*/strings_onboarding.xml` and `strings.xml` (escapes resolved);
`docs/reports/M18_report.md` records the script check that they match the resources exactly. English is the source
of truth; Korean is the original product copy.

<!-- DISCLOSURE:BEGIN -->
### 4.1 English (`values/`)

```text
[onb_a11y_title]
About accessibility access

[onb_a11y_intro]
ShortsHunter uses an Android accessibility service.

[onb_a11y_read]
• What it reads: the screen structure of the YouTube and Instagram apps (the types and IDs of on-screen elements). For other apps, including TikTok, only which apps are on screen (and whether one is in picture-in-picture) is used.

[onb_a11y_why]
• Why: to detect Shorts and Reels on the screen you're viewing right now, or that TikTok is open, so it can show a warning (vibration, warning pop-up, siren).

[onb_a11y_not_stored]
• Not stored or sent: screen information is discarded right after the check and is never sent anywhere. This app uses the internet only for ads on its own screens.

[onb_a11y_no_actions]
• No actions in other apps: it only reads the screen. It never taps or moves anything in other apps on your behalf.

[onb_a11y_other_apps]
• Which other apps are on screen (for example after you switch apps) is used only to know that you've "left the short-form video".

[onb_a11y_debug_dump] (debug builds only)
The screen structure, including on-screen text, is written to a file on your device and to the debug log only if you turn on the developer option "Debug screen-structure dump" yourself. It's off by default.

[onb_a11y_consent_hint]
Tapping the button below means you agree to the above and takes you to Accessibility settings. There, turn on "ShortsHunter Detection".
If you don't agree, you can't use detection. You can come back to this screen and agree at any time.

[onb_a11y_consent_button]
Agree and open settings

[onb_prev]
Back

[onb_a11y_status]
Accessibility service

[onb_status_on]
On

[onb_status_off]
Off

[onb_a11y_need_enable]
Turn on the accessibility service to continue.

[a11y_service_label] (Android Accessibility settings)
ShortsHunter Detection

[a11y_service_description] (Android Accessibility settings)
Reads the screen structure of YouTube and Instagram, and which apps are on screen (for example TikTok, or a video in picture-in-picture), only to detect when you're watching short-form videos. Screen content is never stored or sent off your device, and the app never performs actions in other apps.
```

### 4.2 Korean (`values-ko/`)

```text
[onb_a11y_title]
접근성 권한 안내

[onb_a11y_intro]
ShortsHunter는 Android 접근성 서비스를 사용합니다.

[onb_a11y_read]
• 읽는 정보: YouTube와 Instagram 앱의 화면 구조(화면 요소의 종류와 ID). TikTok을 포함한 다른 앱은 화면에 어떤 앱이 있는지(그리고 PIP 모드인지)만 사용합니다.

[onb_a11y_why]
• 이유: 지금 보고 있는 화면이 쇼츠·릴스인지, 또는 TikTok이 열려 있는지 판별해 경고(진동·경고창·사이렌)를 띄우기 위해서입니다.

[onb_a11y_not_stored]
• 저장·전송하지 않음: 화면 정보는 판별 직후 버려지며, 어디로도 전송되지 않습니다. 이 앱은 앱 자체 화면의 광고에만 인터넷을 사용합니다.

[onb_a11y_no_actions]
• 다른 앱을 조작하지 않음: 화면을 읽기만 하며, 다른 앱을 대신 누르거나 움직이지 않습니다.

[onb_a11y_other_apps]
• 화면에 어떤 다른 앱이 있는지(예: 앱을 전환했을 때)는 "숏폼을 벗어남"을 알기 위해서만 사용합니다.

[onb_a11y_debug_dump] (debug builds only)
개발용 디버그 덤프 모드를 직접 켠 경우에만, 화면에 보이는 텍스트를 포함한 화면 구조를 기기 내부 파일과 디버그 로그에 기록합니다. 기본값은 꺼짐입니다.

[onb_a11y_consent_hint]
아래 버튼을 누르면 이 내용에 동의하고 접근성 설정 화면으로 이동합니다. 설정에서 "ShortsHunter 감지"를 켜 주세요.
동의하지 않으면 감지 기능을 사용할 수 없으며, 언제든 이 화면으로 돌아와 다시 동의할 수 있습니다.

[onb_a11y_consent_button]
동의하고 설정 열기

[onb_prev]
이전

[onb_a11y_status]
접근성 서비스

[onb_status_on]
켜짐

[onb_status_off]
꺼짐

[onb_a11y_need_enable]
다음으로 넘어가려면 접근성 서비스를 켜 주세요.

[a11y_service_label] (Android Accessibility settings)
ShortsHunter 감지

[a11y_service_description] (Android Accessibility settings)
YouTube·Instagram의 화면 구조와 화면에 어떤 앱이 있는지(예: TikTok, PIP 모드로 재생 중인 동영상)만 확인해 숏폼 시청 여부를 판별합니다. 화면 내용은 저장하거나 기기 밖으로 전송하지 않으며, 다른 앱을 조작하지 않습니다.
```

### 4.3 Japanese (`values-ja/`)

```text
[onb_a11y_title]
ユーザー補助の権限について

[onb_a11y_intro]
ShortsHunter は Android のユーザー補助サービスを使用します。

[onb_a11y_read]
• 読み取る情報：YouTube アプリと Instagram アプリの画面構造（画面上の要素の種類と ID）。TikTok を含むその他のアプリについては、画面にどのアプリが表示されているか（とピクチャー イン ピクチャーかどうか）だけを使います。

[onb_a11y_why]
• 目的：今見ている画面のショートやリール、または TikTok が開いていることを検出して、警告（バイブレーション、警告ポップアップ、サイレン）を出すためです。

[onb_a11y_not_stored]
• 保存・送信しません：画面の情報は判定後すぐに破棄され、どこにも送信されることはありません。このアプリがインターネットを使うのは、アプリ自身の画面に表示する広告のためだけです。

[onb_a11y_no_actions]
• 他のアプリを操作しません：画面を読み取るだけで、あなたの代わりに他のアプリをタップしたり動かしたりすることはありません。

[onb_a11y_other_apps]
• 画面にほかのどのアプリが表示されているか（アプリを切り替えたときなど）は、「ショート動画から離れた」ことを知るためだけに使います。

[onb_a11y_debug_dump] (debug builds only)
開発者向けオプション「画面構造のデバッグダンプ」を自分でオンにした場合にのみ、画面上のテキストを含む画面構造が端末内のファイルとデバッグログに書き込まれます。デフォルトではオフです。

[onb_a11y_consent_hint]
下のボタンをタップすると、上記の内容に同意したことになり、ユーザー補助の設定画面に移動します。そこで「ShortsHunter 検出」をオンにしてください。
同意しない場合は、検出機能を使えません。いつでもこの画面に戻って同意できます。

[onb_a11y_consent_button]
同意して設定を開く

[onb_prev]
戻る

[onb_a11y_status]
ユーザー補助サービス

[onb_status_on]
オン

[onb_status_off]
オフ

[onb_a11y_need_enable]
続けるには、ユーザー補助サービスをオンにしてください。

[a11y_service_label] (Android Accessibility settings)
ShortsHunter 検出

[a11y_service_description] (Android Accessibility settings)
ショート動画を見ているかどうかを検出するためだけに、YouTube と Instagram の画面構造と、画面に表示されているアプリ（TikTok や、ピクチャー イン ピクチャーで再生中の動画など）を読み取ります。画面の内容が保存されたり端末の外に送信されたりすることはなく、他のアプリを操作することもありません。
```

### 4.4 Chinese, Simplified (`values-b+zh+Hans/`)

```text
[onb_a11y_title]
关于无障碍权限

[onb_a11y_intro]
ShortsHunter 使用 Android 无障碍服务。

[onb_a11y_read]
• 读取的信息：YouTube 和 Instagram 应用的屏幕结构（屏幕元素的类型和 ID）。对于包括 TikTok（抖音）在内的其他应用，只会用到屏幕上有哪些应用（以及是否有应用处于画中画模式）。

[onb_a11y_why]
• 原因：为了检测你当前正在看的屏幕是否为 Shorts 或 Reels，或者 TikTok（抖音）是否已打开，以便发出警告（振动、警告弹窗、警报）。

[onb_a11y_not_stored]
• 不存储、不发送：屏幕信息在检测后会立即丢弃，绝不会发送到任何地方。本应用只为在自己的页面上显示广告而联网。

[onb_a11y_no_actions]
• 不操作其他应用：只读取屏幕，绝不会代替你在其他应用中点按或移动任何内容。

[onb_a11y_other_apps]
• 屏幕上有哪些其他应用（例如你切换应用后），仅用于判断你已“离开短视频”。

[onb_a11y_debug_dump] (debug builds only)
只有在你自己开启开发者选项“屏幕结构调试转储”时，屏幕结构（包括屏幕上的文字）才会写入设备上的文件和调试日志。该选项默认关闭。

[onb_a11y_consent_hint]
点按下方按钮即表示你同意上述内容，并将前往无障碍设置。请在该页面中开启“ShortsHunter 检测”。
如果你不同意，将无法使用检测功能。你可以随时回到此页面并表示同意。

[onb_a11y_consent_button]
同意并打开设置

[onb_prev]
上一步

[onb_a11y_status]
无障碍服务

[onb_status_on]
已开启

[onb_status_off]
已关闭

[onb_a11y_need_enable]
请开启无障碍服务以继续。

[a11y_service_label] (Android Accessibility settings)
ShortsHunter 检测

[a11y_service_description] (Android Accessibility settings)
仅为检测你是否在看短视频，读取 YouTube 和 Instagram 的屏幕结构，以及屏幕上有哪些应用，例如 TikTok（抖音）或以画中画模式播放的视频。屏幕内容绝不会被存储或发送到设备之外，本应用也绝不会在其他应用中执行任何操作。
```

### 4.5 Chinese, Traditional (`values-b+zh+Hant/`)

```text
[onb_a11y_title]
關於無障礙權限

[onb_a11y_intro]
ShortsHunter 會使用 Android 無障礙服務。

[onb_a11y_read]
• 讀取的資訊：YouTube 和 Instagram 應用程式的畫面結構（畫面元素的類型和 ID）。至於包括 TikTok 在內的其他應用程式，只會用到畫面上有哪些應用程式（以及是否有應用程式處於子母畫面）。

[onb_a11y_why]
• 原因：為了偵測你目前正在看的畫面是否為 Shorts 或 Reels，或者 TikTok 是否已開啟，以便發出警告（震動、警告彈出視窗、警報）。

[onb_a11y_not_stored]
• 不儲存、不傳送：畫面資訊在檢查後會立即捨棄，絕不會傳送到任何地方。本應用程式只為了在自己的畫面上顯示廣告而使用網際網路。

[onb_a11y_no_actions]
• 不操作其他應用程式：只讀取畫面，絕不會代替你在其他應用程式中輕觸或移動任何內容。

[onb_a11y_other_apps]
• 畫面上有哪些其他應用程式（例如你切換應用程式後），只會用來判斷你已「離開短影音」。

[onb_a11y_debug_dump] (debug builds only)
只有在你自行開啟開發人員選項「畫面結構偵錯轉存」時，畫面結構（包括畫面上的文字）才會寫入裝置上的檔案和偵錯記錄。此選項預設為關閉。

[onb_a11y_consent_hint]
輕觸下方按鈕即表示你同意上述內容，並會前往無障礙設定。請在該處開啟「ShortsHunter 偵測」。
如果你不同意，就無法使用偵測功能。你可以隨時回到這個畫面並表示同意。

[onb_a11y_consent_button]
同意並開啟設定

[onb_prev]
上一步

[onb_a11y_status]
無障礙服務

[onb_status_on]
已開啟

[onb_status_off]
已關閉

[onb_a11y_need_enable]
請開啟無障礙服務以繼續。

[a11y_service_label] (Android Accessibility settings)
ShortsHunter 偵測

[a11y_service_description] (Android Accessibility settings)
僅為偵測你是否在看短影音，讀取 YouTube 和 Instagram 的畫面結構，以及畫面上有哪些應用程式（例如 TikTok，或以子母畫面播放的影片）。畫面內容絕不會被儲存或傳送到裝置之外，本應用程式也絕不會在其他應用程式中執行任何操作。
```

<!-- DISCLOSURE:END -->

The service description (`a11y_service_description`, shown by Android in Accessibility settings) is aligned with the
disclosure (reads structure / which apps are on screen only, does not store or transmit, does not operate other apps). The
service description alone does not satisfy the disclosure requirement; the in-app screen above is still needed. [S1]

## 5. Declaration video shot list [S1]

Scene-by-scene recording script with timings and EN/KO captions: `declaration_video_script.md`.

Record on a real device, ≤ ~1–2 min, app language English (add Korean captions, or record a second take in Korean).
The recording phone needs YouTube to move Shorts into picture-in-picture automatically on Home (e.g. YouTube
Premium) for step 7:
1. Launch ShortsHunter from the launcher (fresh install).
2. Onboarding step 1 → step 2: show the full disclosure text (scroll slowly if needed), including the TikTok lines.
3. **Non-consent path:** go back / do not enable; show that "Next" stays disabled and detection is off; show how to
   reach the disclosure again (Settings > "Run setup again").
4. **Consent path:** tap `Agree and open settings` → system Accessibility settings → enable "ShortsHunter Detection"
   → return; status "On".
5. Core feature: open YouTube → Shorts → vibration + "Caught you watching Shorts!" overlay → siren → walk to stop it
   (or show the step counter progress). Caption: "Accessibility is used only to recognise the Shorts screen; no
   actions are performed."
6. Open TikTok → the same warning starts. Caption: "For TikTok and other apps only which apps are on screen is used;
   their screen content is not read."
7. Return to a YouTube Short → warning; press Home so the Short continues in picture-in-picture → the warning
   continues; close the PiP window → the warning stops. Caption: "A Short in picture-in-picture is still being
   watched; closing it counts as leaving."
8. Show a regular YouTube video and the Instagram feed → no alert (demonstrates narrow scope).
9. Settings → "What to detect": the per-app toggles (YouTube Shorts, Instagram Reels, TikTok).
10. FIX8: show the banner at the bottom of Home / Stats / Settings, and that the warning overlay and siren (step 5)
    contain no ad. Caption: "Ads appear only on ShortsHunter's own screens; no accessibility data is used for ads."

## Sources (accessed 2026-10-21; FIX8 additions 2026-10-23)

- [S1] Google Play Console Help — "Use of the AccessibilityService API":
  https://support.google.com/googleplay/android-developer/answer/10964491?hl=en
- [S2] Google Play Console Help — "User Data" policy (prominent disclosure & consent, privacy policy):
  https://support.google.com/googleplay/android-developer/answer/10144311?hl=en
- [S3] Google Play Console Help — "Provide information for Google Play's Data safety section":
  https://support.google.com/googleplay/android-developer/answer/10787469?hl=en
