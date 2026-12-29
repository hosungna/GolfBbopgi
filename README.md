# 골프 뽑기 — Golf Bbopgi (Android)

A native Kotlin + Jetpack Compose scorecard & settlement app for the Korean 4-player golf draw betting game **뽑기** (colour sticks, Joker, 배판 carryover, OECD badge, 오빠시리즈 penalties, 딩동댕 bonuses).

**Package:** `com.hosungna.golfbbopgi` · **Version:** 1.0.0 (versionCode 1) · **minSdk 24 / targetSdk 36 / compileSdk 36**

Build versions (same proven stack as My Golf Handicap): Android Gradle Plugin 8.7.3, Kotlin 2.0.21, Compose BOM 2024.12.01, material3, material-icons-core 1.7.6, play-services-ads 23.6.0, Gradle 8.10.2 (GitHub Actions `gradle/actions/setup-gradle`).

## Game rules implemented

### Setup screen (defaults ready to tap & play in 5 seconds)
- 4 player names (default `플레이어 1..4` / `Player 1..4`, saved in SharedPreferences so the foursome keeps its names)
- Currency `₩ KRW` / `$ USD` (default `$100 / $10 / $5` — switching swaps any untouched default amounts to `₩100,000 / ₩10,000 / ₩5,000`)
- Starting buy-in / 회비 (은행 시드), base stake per hole / 홀당 금액, penalty & bonus amount (벌금 / 보너스)
- One-line stake preview: winning team (2 players) each get `stake × multiplier`; losing team (2 players) each pay it
- Black Joker score rule: **보기 (+1) default**, 파 (0), 버디 (-1)
- OECD toggle (ON by default)
- 오빠시리즈 preset switches: **오빠삼삼해** (default ON: 오비/OB, 벙커, 트리플+, 3퍼트, 해저드), **오빠이상해** (adds 더블보기+), **나도** (나무, 도로), **딩동댕** bonus (최초 온그린, 니어리스트, 홀인원)

### Play screen (18 holes)
- Top bar: `Hole 1 / 18` (`1홀 / 18홀`), multiplier badge (`배판 ×2!` gold badge when the previous hole tied; `×1` otherwise), Undo, Reset, Settlement, Settings, and a **KO / EN** live language toggle
- 18-hole strip: tap any reached hole to view/edit it (completed holes are emerald, tied holes red, current hole gold)
- **🎲 색깔 뽑기** (Draw Colors): big emerald & gold button; shuffles the exact pool **`[Red, Red, Green, Green, Black Joker]`** and deals 4 unique sticks to the 4 players with a shuffle/pop animation, `HapticFeedbackType.LongPress` haptics and a short vibration
- Team formation:
  - `2 Red + 2 Green` → Red vs Green
  - `2 Red + 1 Green + 1 Black Joker` → Red vs (Green + Joker)
  - `1 Red + 2 Green + 1 Black Joker` → (Red + Joker) vs Green
- 4 player cards (2×2 grid): name, live net balance (`+$30` / `-$20`), stick/team badge, `− / +` score stepper (`-2 이글` … `+4 쿼드+`), Joker note (`실제 +2 → 조커 +1`), gold **OECD** badge once qualified, and penalty/bonus chips
- Lower team total wins; winning 2 players each get `stake × multiplier`, losing 2 pay it
- **Tie → automatic 배판**: no money moves and the next hole doubles (`×2`, `×4`, …, capped at ×1024)
- `다음 홀로 →` records the hole and advances; on hole 18 it opens Settlement
- Undo rolls back the last action (score, draw, penalty/bonus, Next Hole) via a snapshot stack; Reset asks before clearing the round

### Math (kept 100% zero-sum and transparent)
- **Net balance** = sum over all drawn holes of (+stake×mult for winners, −stake×mult for losers) + all recorded penalty/bonus events. Balances always sum to 0.
- **배판 multiplier**: derived from the completed holes in order — a completed tied hole doubles the next hole's multiplier; a decided hole resets it to ×1. Editing an earlier hole immediately recalculates every later multiplier and balance.
- **OECD badge**: `oecdOn && netBalance >= buyIn` — the player has recovered the full buy-in (net balance after the starting pot ≥ 0). The badge (and the penalty chips) appear and disappear live as the balance moves.
- **오빠시리즈 penalty** (only tappable on an OECD-qualified player's card): the player pays `penaltyAmount`; it is split evenly among the other players who are **not** OECD (>balance < buyIn). If all other 3 are OECD, it is split among the other 3. Remainders (e.g. 5000/3) go +1 to the first recipients in seat order, so the sum is exact.
- **딩동댕 bonus** (tappable on every player's card when the preset is on): the player receives `penaltyAmount` and the other 3 players split the payment evenly.
- **Settlement transfers**: greedy pairing of biggest debtor with biggest creditor → at most 3 "who pays whom" lines.

### Settlement screen (`18홀 정산`)
- Bank summary: each player's net balance, `회비 대비` (vs buy-in), OECD / 비OECD tag
- `송금 정산`: "누가 누구에게 얼마" transfer list
- Hole-by-hole table: score per player coloured by team (Joker shows `⚫` applied score + actual), multiplier `×2`, winner payout, event lines; tap a row to jump back and edit that hole
- `💬 카카오톡 단톡방 공유`: `Intent.ACTION_SEND` plain-text settlement for KakaoTalk / SMS

## Project layout
```
golfbbopgi-repo/
  settings.gradle.kts, build.gradle.kts, gradle.properties
  gradlew, gradlew.bat, gradle/wrapper/*      → Gradle 8.10.2 wrapper
  .github/workflows/build.yml                 → debug APK + unsigned release AAB artifacts
  keystore.properties.example
  privacy_policy.html                         → support email hosungna.cpa@gmail.com
  play_store_listing.md
  tools/logic_test.py                         → Python mirror of the rules + unit tests
  tools/make_icons.py                         → Pillow generator for icon, feature graphic, mipmaps
  app/build.gradle.kts
  app/src/main/AndroidManifest.xml            → AdMob test App ID placeholder (TODO)
  app/src/main/java/com/hosungna/golfbbopgi/
      GameLogic.kt                            → pure rules, settlement, JSON persistence, share text
      MainActivity.kt                         → Compose UI (Setup / Play / Settlement) + banner ad
  app/src/main/res/values/strings.xml         (English default)
  app/src/main/res/values-ko/strings.xml      (Korean)
  app/src/main/res/values/ic_launcher_background.xml (#FF0B4D31)
  app/src/main/res/mipmap-anydpi-v26/ic_launcher.xml, ic_launcher_round.xml
  app/src/main/res/mipmap-{mdpi,hdpi,xhdpi,xxhdpi,xxxhdpi}/ic_launcher.png, ic_launcher_round.png, ic_launcher_foreground.png
```

## AdMob (test placeholders — swap before release)
- App ID in `AndroidManifest.xml`: `ca-app-pub-3940256099942544~3347511713` (`<!-- TODO: replace with Golf Bbopgi AdMob ID -->`)
- Banner unit in `MainActivity.kt` `BannerAdView()`: `ca-app-pub-3940256099942544/6300978111` (`// TODO: replace with Golf Bbopgi AdMob ID`)
- The banner sits in the Scaffold `bottomBar` inside `Modifier.navigationBarsPadding()` so it never sits behind Samsung's 3-button navigation bar.

## Cloud build (GitHub Actions)
1. Create a new **Public** repo `GolfBbopgi` under `hosungna` and push the contents of `golfbbopgi-repo/` to `main`.
2. The `Build Android App` workflow runs `gradle assembleDebug` and `gradle bundleRelease` (Gradle 8.10.2, JDK 17) and uploads `GolfBbopgi-debug-apk` and `GolfBbopgi-release-aab` (unsigned until a keystore is configured).

## Release signing
Copy `keystore.properties.example` to `keystore.properties` (git-ignored) and fill in your upload keystore path, passwords and alias; the release build then signs with that key.

## Privacy policy
`privacy_policy.html` — local-only game data (SharedPreferences), user-initiated Android share sheet for the KakaoTalk share, and Google AdMob ads. Host at a public HTTPS URL (e.g. GitHub Pages) for Play Console.
