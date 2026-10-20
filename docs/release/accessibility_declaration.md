# Accessibility API declaration + prominent disclosure (draft)

Draft answers for Play Console > App content > **Accessibility API** declaration, plus the in-app prominent
disclosure text. Not legal advice; Google's review is the final word. Sources at the bottom (accessed 2026-10-21).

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
> watching YouTube Shorts or Instagram Reels and then warning them (vibration, overlay, alarm siren that stops after
> the user walks a set number of steps). Android offers no public API that tells an app which screen *inside* another
> app is showing — UsageStats only reports the foreground package, which cannot distinguish Shorts from regular
> YouTube videos or Reels from the Instagram feed. The AccessibilityService is therefore the only way to read the
> view structure (resource IDs) of YouTube/Instagram windows and classify them. The service is read-only, never acts
> on other apps, processes structure on-device only, does not store it, and the app has no internet permission.
> The service also hosts the warning overlay (`TYPE_ACCESSIBILITY_OVERLAY`), which never blocks touches outside its
> own card.

Why events from all packages are received (D4): window-change events from other apps (launcher, messenger) are the
only signal that the user has left Shorts. Those events are dropped on the first line of the handler; their content
is never classified or read beyond the package name.

## 3. Draft answers to Play Console questions [S1]

| Question | Draft answer |
|---|---|
| Is the app an accessibility tool (isAccessibilityTool)? | No |
| Why does your app use the AccessibilityService API? | **App functionality** only. (Not analytics, developer communications, fraud prevention, advertising/marketing, personalization, or account management.) |
| Does the app collect or share personal or sensitive user data via accessibility capabilities? | **No.** Screen structure is processed transiently on-device and never leaves the device; there is no INTERNET permission. ("Collect" in Play's data definitions means transmitting off the device [S3].) Basis: per decision D7 (`docs/00_PROJECT_OVERVIEW.md`), debug dump mode exists only in debug builds (gated by `BuildConfig.DEBUG`); the release build has no dump path or toggle, so screen structure is never stored or transmitted. |
| Data categories (only if Yes) | n/a |
| Video link | `<VIDEO_URL>` — see §5 for the required shot list |

If the API usage ever changes (new target apps, new data, any network use), the declaration must be resubmitted. [S1]

## 4. In-app prominent disclosure (Korean, shown in onboarding step 2 — M09)

Requirements this text must satisfy [S1]: inside the app; part of normal flow (onboarding, not hidden in settings);
describes what data is accessed and how it is used/shared; separate from any other disclosure; requires an
affirmative action; not only in the privacy policy or the service description string.

Meaning must stay aligned with M09 step 2: what is read (화면 구조, YouTube·Instagram만), why (쇼츠/릴스 감지),
not stored, not transmitted, no actions on other apps; button "동의하고 설정 열기".

**Title:** 접근성 권한 안내

**Body:**

> ShortsHunter는 Android **접근성 서비스**를 사용합니다.
>
> - **읽는 정보:** YouTube와 Instagram 앱의 화면 구조(화면 요소의 종류와 ID)
> - **이유:** 지금 보고 있는 화면이 쇼츠·릴스인지 판별해 경고(진동·경고창·사이렌)를 띄우기 위해서입니다.
> - **저장·전송하지 않음:** 화면 정보는 판별 직후 버려지며, 기기 밖으로 전송되지 않습니다. 이 앱에는 인터넷 권한이 없습니다.
> - **다른 앱을 조작하지 않음:** 화면을 읽기만 하며, 다른 앱을 대신 누르거나 움직이지 않습니다.
> - 다른 앱으로 이동했다는 사실은 "쇼츠를 벗어남"을 알기 위해서만 사용합니다.
>
> 아래 버튼을 누르면 이 내용에 동의하고 접근성 설정 화면으로 이동합니다. 설정에서 "ShortsHunter 감지"를 켜 주세요.
> 동의하지 않으면 감지 기능을 사용할 수 없으며, 언제든 이 화면으로 돌아와 다시 동의할 수 있습니다.

**Buttons:** `동의하고 설정 열기` (affirmative consent) · `이전`

Note: the `a11y_service_description` string (Lead-owned `res/values/strings.xml`) has been aligned with this
disclosure (reads structure only, does not store or transmit, does not operate other apps). The service description
alone does not satisfy the disclosure requirement; the in-app screen above is still needed. [S1]

## 5. Declaration video shot list [S1]

Record on a real device, ≤ ~1–2 min, add Korean/English captions:
1. Launch ShortsHunter from the launcher (fresh install).
2. Onboarding step 1 → step 2: show the full disclosure text (scroll slowly if needed).
3. **Non-consent path:** go back / do not enable; show that "다음" stays disabled and detection is off; show how to
   reach the disclosure again (onboarding re-run from Home).
4. **Consent path:** tap `동의하고 설정 열기` → system accessibility settings → enable "ShortsHunter 감지" → return; status 켜짐.
5. Core feature: open YouTube → Shorts → vibration + "쇼츠 시청 감지!!" overlay → siren → walk to stop (or show
   step counter progress). Caption: "Accessibility is used only to recognise the Shorts screen; no actions are performed."
6. Show regular YouTube video → no alert (demonstrates narrow scope).

## Sources (accessed 2026-10-21)

- [S1] Google Play Console Help — "Use of the AccessibilityService API":
  https://support.google.com/googleplay/android-developer/answer/10964491?hl=en
- [S2] Google Play Console Help — "User Data" policy (prominent disclosure & consent, privacy policy):
  https://support.google.com/googleplay/android-developer/answer/10144311?hl=en
- [S3] Google Play Console Help — "Provide information for Google Play's Data safety section":
  https://support.google.com/googleplay/android-developer/answer/10787469?hl=en
