# Play listing draft

Store copy is Korean (primary market). Notes are English. Placeholders: `<...>`. Not legal advice.
Sources at the bottom (accessed 2026-10-21).

## 1. Store listing (KO)

**App name (≤30 chars):** ShortsHunter - 쇼츠 경보기

**Short description (≤80 chars):**
> 쇼츠·릴스를 보면 사이렌이 울립니다. 끄려면 걸으세요. 인터넷 권한 없는 숏폼 절제 앱.

**Full description (≤4000 chars):**
> 무심코 넘기던 쇼츠, 이제 온 동네가 알게 됩니다.
>
> ShortsHunter는 YouTube 쇼츠나 Instagram 릴스를 보기 시작하면 바로 알아차리고 경고합니다.
> 차단 대신 **사이렌**. 그리고 사이렌을 끄는 유일한 방법은 **직접 걸어 다니는 것**입니다.
>
> ■ 작동 방식
> 1. 쇼츠/릴스 화면 감지
> 2. 진동 + "쇼츠 시청 감지!!" 경고창
> 3. 3초 안에 나가면 그대로 종료
> 4. 계속 보면 알람 사이렌 시작
> 5. 정해진 걸음 수(기본 100걸음)를 걸으면 사이렌 해제
>
> ■ 원하는 대로 설정
> - 진동 횟수, 대기 시간, 사이렌 볼륨, 해제 걸음 수
> - 수면 시간대(기본 23:00–07:00): 사이렌 없이 진동·경고만
> - 앱별(YouTube / Instagram) 감지 켜기·끄기
> - 쇼츠를 나가면 사이렌도 멈출지 선택
>
> ■ 안전 장치
> - 전화가 오거나 통화 중이면 즉시 중지
> - 화면이 꺼지면 즉시 중지
> - 정말 급할 때를 위한 긴급 해제 (하루 3회, 이후 30분 엄격 모드)
> - 사이렌 중에도 경고창 밖의 화면은 그대로 사용할 수 있습니다
>
> ■ 개인정보
> - 인터넷 권한이 없습니다. 어떤 데이터도 수집·전송하지 않습니다.
> - 접근성 서비스는 YouTube·Instagram 화면 구조를 읽어 쇼츠/릴스인지 판별하는 데에만 사용하며, 저장하지 않고 다른 앱을 조작하지 않습니다.
> - 걸음 수는 기기 안에서만 계산합니다.
>
> ■ 꼭 알아두세요
> - 사이렌은 실제로 큽니다. 조용한 장소에서는 주의하세요.
> - 삼성 등 일부 기기에서는 배터리 최적화를 꺼야 안정적으로 동작합니다.
> - 걸음 감지 센서가 없는 기기에서는 걸음 해제를 사용할 수 없습니다.
> - 이 앱은 YouTube, Instagram 및 각 회사와 관련이 없습니다.

Listing notes:
- Do not use YouTube/Instagram logos or imply affiliation (trademark / impersonation). Plain-text mentions with the
  non-affiliation line above only. `<REVIEW: confirm wording against Play's Impersonation / IP policies before submit.>`
- Screenshots: onboarding disclosure, warning overlay, siren + step counter, settings. Do not include third-party
  app UI that shows other people's content.
- Privacy policy URL: `<PRIVACY_POLICY_URL>` (host `privacy_policy_ko.md`, e.g. GitHub Pages; not PDF). [S2]
- Contact email: `<CONTACT_EMAIL>`.

## 2. Category

- Recommended: **생산성 (Productivity)**. Alternative: 라이프스타일 (Lifestyle).
- Avoid "건강/피트니스": steps are only an unlock mechanism, not a fitness feature; that category invites health-app
  expectations. The **Health apps declaration** must be completed anyway — every app on any track (incl. closed
  testing) must fill it; answer "no health features" `<REVIEW: decide whether step counting for unlock counts as an activity feature; draft answer: none of the listed health features>`. [S4]
- Tags: digital wellbeing, focus, habit.

## 3. Content rating notes (IARC questionnaire)

- Category: Utility/Productivity (not a game).
- No violence, sexual content, profanity, gambling, controlled substances.
- No user-generated content, no user-to-user interaction, no location sharing, no purchases, no ads.
- Expected result: all-ages (전체이용가) `<CONFIRM after questionnaire>`.
- Target audience (App content > Target audience): 18+ recommended (or 13+), **not** designed for children —
  avoids Families policy obligations. Loud siren is unsuitable for kids. `<DECIDE>`
- Ads declaration: **No ads.**

## 4. Data safety form answers [S3]

"Collect" = transmitting data off the device; data processed only on-device need not be declared. The form must
still be completed and a privacy policy link provided even when nothing is collected. [S3]

| Question | Answer | Basis |
|---|---|---|
| Does your app collect or share any of the required user data types? | **No** | No INTERNET permission (manifest has only VIBRATE, ACTIVITY_RECOGNITION); no SDKs/analytics (P1) |
| Is all user data encrypted in transit? | n/a (nothing transmitted) | — |
| Do you provide a way for users to request data deletion? | n/a — no data collected; local data removed by uninstall / Clear data | privacy policy §4 |
| Privacy policy URL | `<PRIVACY_POLICY_URL>` | required [S2][S3] |

Resulting label: "No data collected" / "No data shared with third parties".
Keep consistent with the Accessibility declaration answer "does not collect or share" (`accessibility_declaration.md` §3).

Re-check before each release: if any dependency adds network/analytics (e.g., Firebase, crash reporting) or the
INTERNET permission appears in the merged manifest, these answers become false. Check with
`aapt dump permissions app-release.apk` or the merged manifest in Android Studio.

## 5. Other App content items

| Item | Answer |
|---|---|
| Privacy policy | `<PRIVACY_POLICY_URL>` |
| Ads | No |
| App access | All features available without login; note for reviewers: "Enable 'ShortsHunter 감지' in Accessibility settings via onboarding; grant Physical activity." |
| Accessibility API | see `accessibility_declaration.md` |
| Health apps | see §2 |
| Government / financial / news | No |
| Sensitive permissions (ACTIVITY_RECOGNITION) | Runtime permission requested in onboarding step 3 with explanation; no separate Play declaration form known for this permission `<VERIFY in Console at submit time>` |

## Sources (accessed 2026-10-21)

- [S1] Use of the AccessibilityService API — https://support.google.com/googleplay/android-developer/answer/10964491?hl=en
- [S2] User Data policy — https://support.google.com/googleplay/android-developer/answer/10144311?hl=en
- [S3] Data safety section — https://support.google.com/googleplay/android-developer/answer/10787469?hl=en
- [S4] Health apps declaration form — https://support.google.com/googleplay/android-developer/answer/14738291
