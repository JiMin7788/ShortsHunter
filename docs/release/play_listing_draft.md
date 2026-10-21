# Store listing draft (v1) — Google Play + App Store

Store copy in 5 locales (ko = primary market; en, ja, zh-Hans, zh-Hant). Notes are English. Placeholders: `<...>`.
Not legal advice. Sources at the bottom (accessed 2026-10-21). Terms follow `docs/05_LOCALIZATION.md` §5.
Lengths were checked with Python (`len()` = Unicode code points for Play and App Store name/subtitle; UTF-8 bytes for
App Store keywords); results are listed in `docs/reports/M18_report.md`.

Copy rules for every locale:
- Plain-text mentions of YouTube / Instagram / TikTok only, never their logos, and always the non-affiliation line.
  `<REVIEW: confirm wording against Play's Impersonation / IP policies and App Review 2.3.7 before submitting.>`
- App Store keywords contain no third-party trademarks or app names (App Review Guideline 2.3.7). Play has no keyword
  field; the "keywords" lines are the search terms the Play copy is written around (ASO) and the Play tags.
- The iOS copy describes the iOS version honestly as app-level (D11): it limits whole apps through Screen Time and
  cannot tell Shorts from regular videos.

## 1. Google Play store listing (one section per locale)

### 1.1 Korean (ko-KR) — default listing

- **Title** (≤ 30): `ShortsHunter - 쇼츠 경보기`
- **Short description** (≤ 80): `쇼츠·릴스·TikTok을 보면 사이렌이 울려요. 끄려면 걸으세요! 인터넷 권한 없는 숏폼 절제 앱`
- **Keywords** (ASO / tags): 쇼츠, 릴스, 숏폼, 디지털 웰빙, 사용 시간, 습관, 집중, 걸음, 사이렌
- **Full description** (≤ 4000):

```text
무심코 넘기던 쇼츠, 이제 온 동네가 알게 됩니다.

ShortsHunter는 YouTube 쇼츠, Instagram 릴스, TikTok을 보기 시작하면 바로 알아차리고 경고합니다.
차단 대신 사이렌. 그리고 사이렌을 끄는 유일한 방법은 직접 걸어 다니는 것입니다.

■ 작동 방식
1. 쇼츠·릴스 화면이나 TikTok 감지
2. 진동 + "쇼츠 시청 감지!!" 경고창
3. 3초 안에 나가면 그대로 종료
4. 계속 보면 알람 수준의 사이렌 시작
5. 정해진 걸음 수(기본 100걸음)를 걸으면 사이렌 해제

■ v1 새 기능
- TikTok 지원 (TikTok, TikTok Lite: 앱 전체를 숏폼으로 감지)
- 하루 자유 시간: 하루 최대 120분까지는 짧은 안내만 보여 주고, 다 쓰면 평소처럼 경고와 사이렌
- 통계: 시청 시간, 숏폼 시청 횟수, 참은 횟수, 사이렌, 걸은 걸음, 긴급 해제와 최근 7일 그래프
- 연속 기록: 사이렌·긴급 해제 없이 보낸 날을 이어서 세어 드려요
- 미리 듣기: 사이렌과 진동을 3초 동안 미리 확인
- 진동 끄기 (0~10회)
- 다크 모드, 새 디자인과 앱 아이콘
- 한국어, 영어, 일본어, 중국어(간체·번체)

■ 원하는 대로 설정
- 감지할 앱 선택: YouTube 쇼츠, Instagram 릴스, TikTok
- 진동 횟수, 대기 시간, 사이렌 음량, 해제 걸음 수
- 취침 모드(기본 23:00–07:00): 사이렌 없이 진동과 취침 시간 카드만
- 숏폼을 나가면 사이렌도 멈출지 선택

■ 안전 장치
- 전화가 오거나 통화 중이면 즉시 중지
- 화면이 꺼지면 즉시 중지
- 정말 급할 때를 위한 긴급 해제 (하루 3회, 이후 30분 엄격 모드)
- 사이렌 중에도 경고창 밖의 화면은 그대로 사용할 수 있습니다

■ 개인정보
- 인터넷 권한이 없습니다. 어떤 데이터도 수집·전송하지 않습니다. 계정, 광고, 분석 도구도 없습니다.
- 접근성 서비스는 YouTube·Instagram의 화면 구조를 읽어 쇼츠·릴스인지 판별하는 데에만 쓰고, TikTok을 포함한 다른 앱은 화면에 어떤 앱이 있는지만 확인합니다. 화면 내용은 저장하지 않으며, 다른 앱을 조작하지 않습니다.
- 통계는 휴대폰 안에만 저장됩니다 (숫자만, 최근 90일).

■ 꼭 알아두세요
- 사이렌은 무음 모드에서도 정말 큽니다. 조용한 곳에서는 주의하세요.
- 삼성 등 일부 기기에서는 배터리 최적화를 "제한 없음"으로 바꿔야 안정적으로 동작합니다.
- 걸음 센서나 신체 활동 권한이 없으면 사이렌 대신 짧은 안내만 표시됩니다.
- 이 앱은 YouTube, Google, Instagram, Meta, TikTok, ByteDance와 관련이 없습니다.
```

### 1.2 English (en-US)

- **Title** (≤ 30): `ShortsHunter - Shorts Siren`
- **Short description** (≤ 80): `Watching Shorts, Reels or TikTok sets off a siren. Walk to stop it. No internet.`
- **Keywords** (ASO / tags): shorts, reels, short-form video, digital wellbeing, screen time, habit, focus, steps, siren
- **Full description** (≤ 4000):

```text
Mindlessly scrolling Shorts? Now everyone around you will know.

ShortsHunter notices when you start watching YouTube Shorts, Instagram Reels or TikTok and calls you out.
Not a block — a siren. And the only way to turn the siren off is to get up and walk.

■ How it works
1. Shorts or Reels on screen, or TikTok open
2. Vibration + a "Caught you watching Shorts!" warning card
3. Leave within 3 seconds and that's it
4. Keep watching and an alarm-level siren starts
5. Walk a set number of steps (100 by default) to stop it

■ New in v1
- TikTok support (TikTok, TikTok Lite: the whole app counts as short-form)
- Daily free time: up to 120 minutes a day with just a short info card, then the usual warning and siren
- Stats: watch time, short-form sessions, times resisted, sirens, steps walked and emergency unlocks, with a 7-day chart
- Streaks: we count the days in a row without a siren or emergency unlock
- Preview: hear the siren and feel the vibration for 3 seconds
- Vibration can be turned off (0–10 pulses)
- Dark mode, a new design and app icon
- English, Korean, Japanese, Simplified and Traditional Chinese

■ Make it yours
- Choose what to detect: YouTube Shorts, Instagram Reels, TikTok
- Vibration, wait time, siren volume, steps to unlock
- Sleep mode (default 23:00–07:00): just a vibration and a bedtime card, no siren
- Choose whether the siren stops when you leave short-form videos

■ Safety first
- Stops at once when a call comes in or you're on a call
- Stops at once when the screen turns off
- Emergency unlock for real emergencies (3 a day, then 30 minutes of strict mode)
- Even during a siren, everything outside the warning card keeps working

■ Privacy
- No internet permission. No data is collected or sent anywhere. No account, no ads, no analytics.
- The accessibility service reads the screen structure of YouTube and Instagram only to recognize Shorts and Reels; for other apps, including TikTok, only which apps are on screen is used. Screen content is never stored, and the app never operates other apps.
- Stats stay on your phone (numbers only, last 90 days).

■ Good to know
- The siren is really loud, even in silent mode. Be careful in quiet places.
- On some phones (e.g. Samsung), set battery optimization to "Unrestricted" for reliable detection.
- Without a step sensor or the Physical activity permission, no siren starts — you only get a short hint.
- ShortsHunter is not affiliated with YouTube, Google, Instagram, Meta, TikTok or ByteDance.
```

### 1.3 Japanese (ja-JP)

- **Title** (≤ 30): `ShortsHunter - ショート動画サイレン`
- **Short description** (≤ 80): `ショート・リール・TikTok を見るとサイレンが鳴ります。止めるには歩くしかありません。通信なしで安心。`
- **Keywords** (ASO / tags): ショート動画, ショート, リール, デジタルウェルビーイング, スクリーンタイム, 習慣, 集中, 歩数, サイレン
- **Full description** (≤ 4000):

```text
なんとなく見続けてしまうショート動画、これからはまわりにバレバレです。

ShortsHunter は、YouTube ショート、Instagram リール、TikTok を見始めるとすぐに気づいて警告します。
ブロックではなく、サイレン。そしてサイレンを止める方法はただ一つ、実際に歩くことです。

■ しくみ
1. ショートやリールの画面、または TikTok を検出
2. バイブレーション + 「ショート視聴、見つけました！」の警告カード
3. 3秒以内に離れれば、それで終わり
4. 見続けると、アラーム並みのサイレンが鳴り始めます
5. 決められた歩数（デフォルトは100歩）を歩くとサイレンが止まります

■ v1 の新機能
- TikTok に対応（TikTok、TikTok Lite：アプリ全体をショート動画として検出）
- 1日のフリータイム：1日最大120分までは短いお知らせだけ。使い切ると、いつもどおり警告とサイレン
- 統計：視聴時間、ショート動画の視聴回数、我慢できた回数、サイレン回数、歩いた歩数、緊急解除回数と過去7日間のグラフ
- 連続記録：サイレンも緊急解除もなかった日を連続で数えます
- プレビュー：サイレンとバイブレーションを3秒間試せます
- バイブレーションはオフにもできます（0〜10回）
- ダークモード、新しいデザインとアプリアイコン
- 日本語、英語、韓国語、中国語（簡体字・繁体字）

■ 自分好みに設定
- 検出する対象を選択：YouTube ショート、Instagram リール、TikTok
- バイブレーションの回数、待ち時間、サイレンの音量、解除に必要な歩数
- おやすみモード（デフォルト 23:00〜7:00）：サイレンなしで、バイブレーションと就寝時間のカードだけ
- ショート動画を離れたらサイレンも止めるかどうかを選択

■ 安全のために
- 電話がかかってきたときや通話中は、すぐに停止
- 画面が消えたら、すぐに停止
- 本当に困ったときのための緊急解除（1日3回まで。その後30分間は厳格モード）
- サイレン中も、警告カードの外の画面はふつうに使えます

■ プライバシー
- インターネット権限はありません。データの収集や送信は一切ありません。アカウント、広告、分析ツールもありません。
- ユーザー補助サービスは、YouTube と Instagram の画面構造を読み取ってショートやリールかどうかを判定するためだけに使い、TikTok を含むその他のアプリについては、画面にどのアプリが表示されているかだけを確認します。画面の内容は保存せず、他のアプリを操作することもありません。
- 統計はスマートフォンの中だけに保存されます（数値のみ、過去90日間）。

■ ご注意
- サイレンはマナーモードでも本当に大きな音で鳴ります。静かな場所では注意してください。
- Samsung など一部のスマートフォンでは、電池の最適化を「制限なし」にすると安定して動作します。
- 歩数センサーや身体活動の権限がない場合、サイレンは鳴らず、短いヒントが表示されるだけです。
- ShortsHunter は YouTube、Google、Instagram、Meta、TikTok、ByteDance とは関係ありません。
```

### 1.4 Chinese, Simplified (zh-CN)

- **Title** (≤ 30): `ShortsHunter - 短视频警报`
- **Short description** (≤ 80): `看 Shorts、Reels 或 TikTok（抖音）就会响起警报，走路才能关掉。无联网权限，安心使用。`
- **Keywords** (ASO / tags): 短视频, Shorts, Reels, 数字健康, 屏幕使用时间, 自律, 专注, 计步, 警报
- **Full description** (≤ 4000):

```text
总是不知不觉刷短视频？现在身边的人都会知道。

当你开始观看 YouTube Shorts、Instagram Reels 或 TikTok（抖音）时，ShortsHunter 会立刻发现并发出警告。
不是屏蔽，而是警报。而关掉警报的唯一方法，就是站起来走路。

■ 运作方式
1. 检测到 Shorts 或 Reels 页面，或打开了 TikTok（抖音）
2. 振动 + “抓到你在看 Shorts 了！”警告卡片
3. 3 秒内离开，就到此为止
4. 继续观看，就会响起闹钟级别的警报
5. 走完指定的步数（默认 100 步），警报才会停止

■ v1 新功能
- 支持 TikTok（抖音）：TikTok、TikTok Lite 整个应用都算作短视频
- 每日自由时间：每天最多 120 分钟只显示简短提示，用完后照常警告和警报
- 统计：观看时长、短视频观看次数、忍住了的次数、警报次数、已走步数、紧急解锁次数，以及最近 7 天的图表
- 连续天数：记录连续多少天没有警报也没有紧急解锁
- 试听：先体验 3 秒的警报和振动
- 可以关闭振动（0–10 次）
- 深色模式、全新设计和应用图标
- 简体中文、繁体中文、英语、韩语、日语

■ 按你的方式设置
- 选择检测对象：YouTube Shorts、Instagram Reels、TikTok（抖音）
- 振动次数、等待时间、警报音量、解锁所需步数
- 睡眠模式（默认 23:00–07:00）：不响警报，只有振动和就寝时间卡片
- 选择离开短视频时是否同时停止警报

■ 安全第一
- 来电或通话中立即停止
- 屏幕关闭时立即停止
- 真正紧急时可以紧急解锁（每天 3 次，之后 30 分钟为严格模式）
- 即使在警报期间，警告卡片以外的屏幕也能照常使用

■ 隐私
- 没有联网权限。不会收集或发送任何数据。没有账号、广告或分析工具。
- 无障碍服务只用于读取 YouTube 和 Instagram 的屏幕结构，以判断是否为 Shorts 或 Reels；对于包括 TikTok（抖音）在内的其他应用，只确认屏幕上有哪些应用。屏幕内容绝不会被存储，本应用也绝不会操作其他应用。
- 统计数据只保存在你的手机上（只有数字，最近 90 天）。

■ 注意事项
- 即使在静音模式下，警报也真的很响。在安静的场合请注意。
- 在三星等部分手机上，请把电池优化设为“无限制”，以确保稳定检测。
- 如果没有计步传感器或身体活动权限，就不会响起警报，只会显示简短提示。
- ShortsHunter 与 YouTube、Google、Instagram、Meta、TikTok、ByteDance 均无关联。
```

### 1.5 Chinese, Traditional (zh-TW, also used for zh-HK)

- **Title** (≤ 30): `ShortsHunter - 短影音警報`
- **Short description** (≤ 80): `看 Shorts、Reels 或 TikTok 就會響起警報，走路才能關掉。沒有網際網路權限，安心使用。`
- **Keywords** (ASO / tags): 短影音, Shorts, Reels, 數位健康, 螢幕使用時間, 自律, 專注, 計步, 警報
- **Full description** (≤ 4000):

```text
總是不知不覺滑短影音？現在身邊的人都會知道。

當你開始觀看 YouTube Shorts、Instagram Reels 或 TikTok 時，ShortsHunter 會立刻發現並發出警告。
不是封鎖，而是警報。而關掉警報的唯一方法，就是站起來走路。

■ 運作方式
1. 偵測到 Shorts 或 Reels 畫面，或開啟了 TikTok
2. 震動 + 「抓到你在看 Shorts 了！」警告卡片
3. 3 秒內離開，就到此為止
4. 繼續觀看，就會響起鬧鐘等級的警報
5. 走完設定的步數（預設 100 步），警報才會停止

■ v1 新功能
- 支援 TikTok（TikTok、TikTok Lite：整個應用程式都算作短影音）
- 每日自由時間：每天最多 120 分鐘只顯示簡短提示，用完後照常警告和警報
- 統計：觀看時間、短影音觀看次數、忍住了的次數、警報次數、已走步數、緊急解鎖次數，以及最近 7 天的圖表
- 連續天數：記錄連續幾天沒有警報也沒有緊急解鎖
- 試聽：先體驗 3 秒的警報和震動
- 可以關閉震動（0–10 次）
- 深色模式、全新設計和應用程式圖示
- 繁體中文、簡體中文、英文、韓文、日文

■ 依你的方式設定
- 選擇偵測對象：YouTube Shorts、Instagram Reels、TikTok
- 震動次數、等待時間、警報音量、解鎖所需步數
- 睡眠模式（預設 23:00–07:00）：不響警報，只有震動和就寢時間卡片
- 選擇離開短影音時是否同時停止警報

■ 安全第一
- 來電或通話中立即停止
- 螢幕關閉時立即停止
- 真正緊急時可以緊急解鎖（每天 3 次，之後 30 分鐘為嚴格模式）
- 即使在警報期間，警告卡片以外的畫面也能照常使用

■ 隱私權
- 沒有網際網路權限。不會收集或傳送任何資料。沒有帳戶、廣告或分析工具。
- 無障礙服務只用於讀取 YouTube 和 Instagram 的畫面結構，以判斷是否為 Shorts 或 Reels；至於包括 TikTok 在內的其他應用程式，只確認畫面上有哪些應用程式。畫面內容絕不會被儲存，本應用程式也絕不會操作其他應用程式。
- 統計資料只儲存在你的手機上（只有數字，最近 90 天）。

■ 注意事項
- 即使在靜音模式下，警報也真的很大聲。在安靜的場合請小心。
- 在三星等部分手機上，請把電池最佳化設為「無限制」，以確保穩定偵測。
- 如果沒有計步感應器或體能活動權限，就不會響起警報，只會顯示簡短提示。
- ShortsHunter 與 YouTube、Google、Instagram、Meta、TikTok、ByteDance 均無關聯。
```

Listing notes (all locales):
- Screenshots per locale (app language switched in Settings): onboarding disclosure, warning overlay, siren + step
  counter, Home, Stats, Settings. Do not include third-party app UI that shows other people's content.
- Privacy policy URL: `<PRIVACY_POLICY_URL>` — host all five `privacy_policy_*.md` (e.g. GitHub Pages; not PDF) and
  link the matching language where the console allows it. [S2]
- Contact email: `<CONTACT_EMAIL>`.

## 2. App Store listing (iOS, one block per locale)

App-level by design (D11): the user picks apps in Apple's Screen Time picker; the whole app counts. Requires iOS 17.4+
and the Family Controls (Distribution) entitlement (`CLAUDE_CODE_TODO.md` "iOS (Mac required)").

### 2.1 Korean (ko)

- **Name** (≤ 30): `ShortsHunter - 숏폼 사이렌`
- **Subtitle** (≤ 30): `걸어야 꺼지는 숏폼 사이렌`
- **Keywords** (≤ 100 bytes): `숏폼,스크린타임,디지털디톡스,습관,집중,사용시간,걸음,사이렌,중독`
- **Description**:

```text
ShortsHunter는 걸어야만 꺼지는 사이렌으로 숏폼 앱 사용을 줄여 주는 앱입니다.

iOS에서는 앱이 다른 앱의 화면을 볼 수 없습니다. 그래서 iPhone용 ShortsHunter는 Apple의 스크린 타임으로 앱 단위로 동작해요. 직접 고른 앱(예: YouTube, Instagram, TikTok) 전체가 대상이 되며, 쇼츠와 일반 영상을 구분하지는 못합니다.

■ 작동 방식
1. 앱을 고르고 하루 자유 시간(0~120분)을 정하세요
2. 자유 시간이 끝나기 1분 전에 경고 알림이 와요 (자유 시간이 2분 이상일 때)
3. 다 쓰면 고른 앱이 사이렌 화면으로 차단되고 사이렌 알림이 울려요
4. 걷기 화면을 열고 정해진 걸음 수(기본 100걸음)를 걸으세요. 다 걸을 때까지 사이렌이 울려요
5. 잠시(기본 10분) 동안 차단이 풀리고, 그 뒤 다시 차단돼요

■ 그 밖의 기능
- 하루 3회 긴급 해제 (이후 30분 엄격 모드)
- 취침 시간에는 차단 없이 알림만
- 통계와 연속 기록: 사이렌·긴급 해제 없이 보낸 날
- 다크 모드, 5개 언어

■ 개인정보
계정, 광고, 분석 도구, 네트워크 통신이 없습니다. 스크린 타임은 고른 앱을 불투명한 토큰으로만 알려 주기 때문에, 앱 이름이나 무엇을 보는지는 알 수 없어요. 통계는 iPhone 안에만 저장됩니다.

■ 꼭 알아두세요
- iOS 17.4 이상, 본인 iPhone에 대한 스크린 타임 권한이 필요해요.
- 하루 자유 시간을 바꾸면 다음 날부터 적용돼요. 스크린 타임은 자유 시간을 얼마나 썼는지 알려 주지 않거든요. 단, 하루가 시작된 뒤로 앱이 계속 차단돼 있고 아직 쓰지 않았다면 바로 적용돼요.
- 동작 및 피트니스 접근을 끄면 걸음을 셀 수 없어서, 접근을 허용하거나 긴급 해제를 쓸 때까지 차단이 유지돼요(자유 시간이 있다면 다음 날에도 풀려요).
- 걷기 화면의 사이렌은 무음 모드에서도 크게 울려요. 조용한 곳에서는 주의하세요.
- 이 앱은 YouTube, Google, Instagram, Meta, TikTok, ByteDance와 관련이 없습니다.
```

### 2.2 English (en-US)

- **Name** (≤ 30): `ShortsHunter - Shorts Siren`
- **Subtitle** (≤ 30): `Walk off your scrolling habit`
- **Keywords** (≤ 100 bytes): `short video,screen time,focus,habit,detox,doomscroll,limit,steps,walk,siren,wellbeing`
- **Description**:

```text
ShortsHunter helps you cut back on short-form video apps with a siren you have to walk off.

iOS doesn't let apps see what's on another app's screen, so on iPhone ShortsHunter works at the app level with Apple's Screen Time. You choose the apps (for example YouTube, Instagram or TikTok) and the whole app counts — it can't tell Shorts apart from regular videos.

■ How it works
1. Pick the apps and set your daily free time (0–120 minutes)
2. One minute before your free time runs out, you get a warning notification (free time of 2 minutes or more)
3. When it's used up, a siren card shields the apps and a siren notification sounds
4. Open the walking screen and walk a set number of steps (100 by default) — the siren plays until you're done
5. The apps unlock for a while (10 minutes by default), then the shield comes back

■ Also included
- 3 emergency unlocks a day (then 30 minutes of strict mode)
- Bedtime: just a notification, no shield
- Stats and streaks: days without a siren or emergency unlock
- Dark mode, 5 languages

■ Privacy
No account, no ads, no analytics, no network. Screen Time gives the app only opaque tokens for the apps you pick, so it can't see app names or what you watch. Stats stay on your iPhone.

■ Good to know
- Requires iOS 17.4 or later and Screen Time permission for your own iPhone.
- Changes to your daily free time start the next day, because Screen Time can't tell how much free time is already used. If the apps have been locked since the day started and you haven't used them yet, a change applies right away.
- If Motion & Fitness access is off, steps can't be counted, so the shield stays until you allow access or use an emergency unlock (or until a new day, if you have free time).
- On the walking screen the siren is loud, even in silent mode. Be careful in quiet places.
- Not affiliated with YouTube, Google, Instagram, Meta, TikTok or ByteDance.
```

### 2.3 Japanese (ja)

- **Name** (≤ 30): `ShortsHunter - ショート動画サイレン`
- **Subtitle** (≤ 30): `歩かないと止まらないサイレン`
- **Keywords** (≤ 100 bytes): `ショート動画,スクリーンタイム,集中,習慣,デトックス,依存,歩数,サイレン`
- **Description**:

```text
ShortsHunter は、歩かないと止まらないサイレンで、ショート動画アプリの使いすぎを減らすアプリです。

iOS では、アプリが他のアプリの画面を見ることはできません。そのため iPhone 版の ShortsHunter は、Apple のスクリーンタイムを使ってアプリ単位で動作します。選んだアプリ（YouTube、Instagram、TikTok など）全体が対象になり、ショートと通常の動画を区別することはできません。

■ しくみ
1. アプリを選び、1日のフリータイム（0〜120分）を決めます
2. フリータイムが終わる1分前に、警告の通知が届きます（フリータイムが2分以上の場合）
3. 使い切ると、選んだアプリがサイレンカードでブロックされ、サイレンの通知が鳴ります
4. 歩行画面を開いて、決められた歩数（デフォルトは100歩）を歩きます。歩き終えるまでサイレンが鳴り続けます
5. しばらく（デフォルトは10分間）ブロックが解除され、そのあと再びブロックされます

■ そのほかの機能
- 1日3回までの緊急解除（その後30分間は厳格モード）
- 就寝時間中はブロックせず、通知だけ
- 統計と連続記録：サイレンも緊急解除もなかった日
- ダークモード、5つの言語

■ プライバシー
アカウント、広告、分析ツール、通信は一切ありません。スクリーンタイムからは選んだアプリが不透明なトークンとしてしか伝わらないため、アプリ名や何を見ているかはわかりません。統計は iPhone の中だけに保存されます。

■ ご注意
- iOS 17.4 以降と、ご自身の iPhone に対するスクリーンタイムの許可が必要です。
- 1日のフリータイムの変更は翌日から適用されます。スクリーンタイムでは、フリータイムをどれだけ使ったか分からないためです。ただし、1日の始まりからアプリがブロックされたままで、まだ使っていなければ、すぐに適用されます。
- モーションとフィットネスへのアクセスがオフだと歩数を数えられないため、アクセスを許可するか緊急解除を使うまでブロックが続きます（フリータイムを設定している場合は翌日にも解除されます）。
- 歩行画面のサイレンはサイレントモードでも大きな音で鳴ります。静かな場所では注意してください。
- ShortsHunter は YouTube、Google、Instagram、Meta、TikTok、ByteDance とは関係ありません。
```

### 2.4 Chinese, Simplified (zh-Hans)

- **Name** (≤ 30): `ShortsHunter - 短视频警报`
- **Subtitle** (≤ 30): `走路才能关掉的短视频警报`
- **Keywords** (≤ 100 bytes): `短视频,屏幕使用时间,专注,自律,防沉迷,习惯,计步,警报,数字健康`
- **Description**:

```text
ShortsHunter 用一个必须走路才能关掉的警报，帮你少用短视频应用。

iOS 不允许应用查看其他应用的屏幕，因此 iPhone 版 ShortsHunter 通过 Apple 的屏幕使用时间以应用为单位运行。你选择的应用（例如 YouTube、Instagram、TikTok（抖音））整个都会被计入，无法区分 Shorts 和普通视频。

■ 运作方式
1. 选择应用并设置每日自由时间（0–120 分钟）
2. 自由时间结束前 1 分钟，你会收到警告通知（自由时间为 2 分钟或以上时）
3. 用完后，所选应用会被警报卡片屏蔽，并响起警报通知
4. 打开步行页面，走完指定的步数（默认 100 步），走完之前警报会一直响
5. 解锁一段时间（默认 10 分钟）后，会再次屏蔽

■ 其他功能
- 每天 3 次紧急解锁（之后 30 分钟为严格模式）
- 就寝时间只发通知，不屏蔽
- 统计和连续天数：没有警报也没有紧急解锁的日子
- 深色模式、5 种语言

■ 隐私
没有账号、广告、分析工具或网络连接。屏幕使用时间只会以不透明令牌的形式告诉本应用你选择了哪些应用，所以它看不到应用名称，也看不到你在看什么。统计数据只保存在你的 iPhone 上。

■ 注意事项
- 需要 iOS 17.4 或更高版本，以及针对你自己 iPhone 的屏幕使用时间权限。
- 每日自由时间的更改从第二天起生效，因为屏幕使用时间无法告知自由时间已用了多少。如果应用从当天开始就一直被屏蔽且你还没用过，更改会立即生效。
- 如果关闭了运动与健身访问权限，就无法计步，屏蔽会一直保持，直到你允许访问或使用紧急解锁（如设有自由时间，第二天也会解除）。
- 在步行页面中，即使开启静音模式，警报也会很响。在安静的场合请注意。
- ShortsHunter 与 YouTube、Google、Instagram、Meta、TikTok、ByteDance 均无关联。
```

### 2.5 Chinese, Traditional (zh-Hant)

- **Name** (≤ 30): `ShortsHunter - 短影音警報`
- **Subtitle** (≤ 30): `走路才能關掉的短影音警報`
- **Keywords** (≤ 100 bytes): `短影音,螢幕使用時間,專注,自律,防沉迷,習慣,計步,警報,數位健康`
- **Description**:

```text
ShortsHunter 用一個必須走路才能關掉的警報，幫你少用短影音 App。

iOS 不允許 App 查看其他 App 的畫面，因此 iPhone 版 ShortsHunter 透過 Apple 的螢幕使用時間以 App 為單位運作。你選擇的 App（例如 YouTube、Instagram、TikTok）整個都會被計入，無法區分 Shorts 和一般影片。

■ 運作方式
1. 選擇 App 並設定每日自由時間（0–120 分鐘）
2. 自由時間結束前 1 分鐘，你會收到警告通知（自由時間為 2 分鐘或以上時）
3. 用完後，所選 App 會被警報卡片封鎖，並響起警報通知
4. 開啟步行畫面，走完設定的步數（預設 100 步），走完之前警報會一直響
5. 解鎖一段時間（預設 10 分鐘）後，會再次封鎖

■ 其他功能
- 每天 3 次緊急解鎖（之後 30 分鐘為嚴格模式）
- 就寢時間只發通知，不封鎖
- 統計和連續天數：沒有警報也沒有緊急解鎖的日子
- 深色模式、5 種語言

■ 隱私權
沒有帳戶、廣告、分析工具或網路連線。螢幕使用時間只會以不透明權杖的形式告訴本 App 你選擇了哪些 App，所以它看不到 App 名稱，也看不到你在看什麼。統計資料只儲存在你的 iPhone 上。

■ 注意事項
- 需要 iOS 17.4 或以上版本，以及針對你自己 iPhone 的螢幕使用時間權限。
- 每日自由時間的變更從隔天起生效，因為螢幕使用時間無法得知自由時間已用了多少。如果 App 從當天開始就一直被封鎖且你還沒用過，變更會立即生效。
- 如果關閉了動作與健身取用權限，就無法計算步數，封鎖會一直維持，直到你允許取用或使用緊急解鎖（如設有自由時間，隔天也會解除）。
- 在步行畫面中，即使開啟靜音模式，警報也會很大聲。在安靜的場合請小心。
- ShortsHunter 與 YouTube、Google、Instagram、Meta、TikTok、ByteDance 均無關聯。
```

App Store notes:
- App Privacy ("nutrition label"): **Data Not Collected** — matches `ios/Resources/PrivacyInfo.xcprivacy`
  (`NSPrivacyCollectedDataTypes` empty, `NSPrivacyTracking` false). Required-reason API: UserDefaults `1C8F.1`.
- Age rating: 4+ expected (no objectionable content) `<CONFIRM in App Store Connect>`; not in the Kids category.
- Review notes: "Screen Time (Family Controls, individual authorization) is used only to apply daily free time and a
  shield to apps the user picks; no data leaves the device. Walking N steps (Core Motion) lifts the shield."
- China mainland storefront: Apple requires an ICP filing number for new apps `<REVIEW before enabling the China
  storefront>`.

## 3. Category

- Recommended: **Productivity** (Play: 생산성; App Store: Productivity). Alternative: Lifestyle.
- Avoid Health & Fitness: steps are only an unlock mechanism, not a fitness feature. The Play **Health apps
  declaration** must be completed anyway (every app on any track, incl. closed testing): answer "no health features"
  `<REVIEW: decide whether step counting for unlock counts as an activity feature; draft answer: none of the listed health features>`. [S4]
- Tags: digital wellbeing, focus, habit.

## 4. Content rating notes (IARC questionnaire)

- Category: Utility/Productivity (not a game).
- No violence, sexual content, profanity, gambling, controlled substances.
- No user-generated content, no user-to-user interaction, no location sharing, no purchases, no ads.
- Expected result: all ages `<CONFIRM after questionnaire>`.
- Target audience (App content > Target audience): 18+ recommended (or 13+), **not** designed for children —
  avoids Families policy obligations. A loud siren is unsuitable for kids. `<DECIDE>`
- Ads declaration: **No ads.**

## 5. Data safety form answers (Play) [S3]

"Collect" = transmitting data off the device; data processed only on-device need not be declared. The form must still
be completed and a privacy policy link provided even when nothing is collected. [S3]

| Question | Answer | Basis |
|---|---|---|
| Does your app collect or share any of the required user data types? | **No** | No INTERNET permission. Merged manifest: VIBRATE, ACTIVITY_RECOGNITION, plus androidx.core's app-internal `com.shortshunter.app.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION` (declared and used by the library with `protectionLevel="signature"` so only this app can send to its own non-exported runtime receivers; not a user permission, shown to nobody, grants no data access). No SDKs/analytics (P1) |
| Is all user data encrypted in transit? | n/a (nothing transmitted) | — |
| Do you provide a way for users to request data deletion? | n/a — no data collected; local data removed by uninstall / Clear data | privacy policy §5 |
| Privacy policy URL | `<PRIVACY_POLICY_URL>` | required [S2][S3] |

Resulting label: "No data collected" / "No data shared with third parties".

Why the v1 statistics do not change this answer:
- Stats/streaks (daily counters for 90 days), the emergency-unlock log (30 days) and the settings are written only to
  app-private storage (DataStore files `stats`, `emergency_log`, `settings`) and are **never transmitted**: the app has
  no INTERNET permission and no network code, so no data can leave the device. Under Play's definition this is
  on-device processing, not collection. [S3]
- The stats hold only numbers per local date (sessions, resisted, sirens, steps walked, emergency unlocks, watch
  time) — no package names, no screen content (D10).
- App data is excluded from Android backup and device transfer (`allowBackup="false"`, `data_extraction_rules.xml`
  excludes every domain), so it does not even reach the user's own cloud backup.
- TikTok detection and the "left" signal use only the package names (and PiP flag) of the windows on screen,
  transiently (D9, FIX2); screen structure of YouTube/Instagram is discarded after each check (P2).

Keep consistent with the Accessibility declaration answer "does not collect or share" (`accessibility_declaration.md` §3).
Re-check before each release: if any dependency adds network/analytics (e.g. Firebase, crash reporting) or the
INTERNET permission appears in the merged manifest, these answers become false. Check with
`aapt dump permissions app-release.apk` or the merged manifest in Android Studio. Expected list: `VIBRATE`,
`ACTIVITY_RECOGNITION` and `com.shortshunter.app.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION` (androidx.core,
signature-level, declared and used by the app itself). Anything else, above all `INTERNET`, invalidates these answers.

## 6. Other App content items (Play)

| Item | Answer |
|---|---|
| Privacy policy | `<PRIVACY_POLICY_URL>` |
| Ads | No |
| App access | All features available without login; note for reviewers: "Enable 'ShortsHunter Detection' (ko: 'ShortsHunter 감지') in Accessibility settings via onboarding; grant Physical activity." |
| Accessibility API | see `accessibility_declaration.md` |
| Health apps | see §3 |
| Government / financial / news | No |
| Sensitive permissions (ACTIVITY_RECOGNITION) | Runtime permission requested in onboarding step 3 with explanation; no separate Play declaration form known for this permission `<VERIFY in Console at submit time>` |

## Sources (accessed 2026-10-21)

- [S1] Use of the AccessibilityService API — https://support.google.com/googleplay/android-developer/answer/10964491?hl=en
- [S2] User Data policy — https://support.google.com/googleplay/android-developer/answer/10144311?hl=en
- [S3] Data safety section — https://support.google.com/googleplay/android-developer/answer/10787469?hl=en
- [S4] Health apps declaration form — https://support.google.com/googleplay/android-developer/answer/14738291
- [S5] App Store Review Guidelines (2.3.7 metadata, 5.1 privacy) — https://developer.apple.com/app-store/review/guidelines/
- [S6] App Store product page (name 30, subtitle 30, keywords 100) — https://developer.apple.com/app-store/product-page/
