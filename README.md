# 골프 뽑기 — Golf Bbopgi (Android)

A pure, ultra-simple **one-screen color-stick draw app** for the Korean 4-player golf game **뽑기**. Tap **뽑기 시작** / **Start Draw**: the draw-stick cup shakes, then **5 shuffled mystery sticks** are dealt face-down and each player in turn taps the stick they want. Once all 4 players have picked, the two teams appear, with a customizable **Joker score** you can change before or after any draw. In a hurry? **한번에 뽑기** / **Quick Draw** deals all 4 for you in one tap.

**Package:** `com.hosungna.golfbbopgi` · **Version:** 1.0.5 (versionCode 6) · **minSdk 24 / targetSdk 36 / compileSdk 36**

Build stack (same proven stack as My Golf Handicap): Android Gradle Plugin 8.7.3, Kotlin 2.0.21, Compose BOM 2024.12.01, material3, material-icons-core 1.7.6, play-services-ads 23.6.0, Gradle 8.10.2 (GitHub Actions `gradle/actions/setup-gradle`).

## What v1.0.5 does (one screen, Masters Emerald & Gold)

- **Pick your own stick (v1.0.5, interactive draw)**:
  - Tap **뽑기 시작** / **Start Draw** (or **다시 뽑기** / **Draw again**): the `DrawCup` shakes for **~0.65s** with light haptic ticks (`DrawCupStage`, `DRAW_CUP_DURATION_MS = 650`), then deals **5 shuffled mystery sticks** — the exact pool `[Red, Red, Green, Green, Black Joker]` in random slot order — as tall wooden/gold face-down backs numbered **1–5**, gently fanned inside the emerald & gold stage card (5 tactile sticks, ~56×112dp each, min 48dp touch targets).
  - **Player-by-player picking**: an emerald/gold prompt banner reads **`{이름} 차례 · 막대를 고르세요`** / **`{Player}'s turn · Pick a stick`**. The current player's card in the 2×2 grid below is highlighted with a gold frame and `막대를 고르세요` / `Pick a stick` hint (waiting players show `대기` / `Waiting`). Tapping a mystery stick plays a subtle haptic pop (`CLOCK_TICK` + short vibrate) and a brief **spring reveal** showing the drawn color — 🔴 Red / 🟢 Green / ⭐ Black Joker ★ — while the stick is recorded onto that player's card and the slot fades to a dimmed taken back marked with the player's initial + ✓. Play advances automatically `0 → 1 → 2 → 3` (`PickSession` in `GameLogic.kt`: `pickSlot` ignores invalid/duplicate taps, so a slot can never be picked twice).
  - **Auto-complete**: after the 4th pick the draw **completes itself** — the 2×2 cards pop in their colors, the team pairing readout appears, and the draw is recorded in the last-10 history (`onDrawComplete` → `recordDraw`). The **1 leftover stick** is shown subtly on the pairing card (`남은 막대: 🟢 초록` / `Leftover: 🟢 GREEN`, derived by `leftoverForSticks`).
  - **한번에 뽑기 / Quick Draw** (small text button right below the primary button when idle/complete) shuffles and auto-picks all 4 after the shake (`autoPickRemaining`). While picking, the same spot becomes **나머지 자동 뽑기 / Auto-pick rest**, which completes the remaining players instantly (lowest free slot in turn order; the last free slot stays as the leftover).
  - **숨기기 / Reset** clears the picks and colors at any time during picking or after a draw and returns cleanly to the resting `DrawCup` prompt. Taken sticks in the row are always masked backs (initial + ✓), never colors.
  - **Rotation & language safe**: the in-progress session is stored as a compact code (`sessionToCode`, e.g. `RGGRJ:2,0`) in `GolfBbopgiApp` via `rememberSaveable`, so rotating the phone or flipping **KO | EN** mid-pick keeps the 5 sticks, the picks, and the prompt label (player names are re-read live).
  - **Reduced motion**: with the system "Remove animations" setting on, `prefersReducedMotion(ctx)` skips the 0.65s shake and the 5 sticks (or the full Quick Draw result) appear immediately.

- **Draw-stick cup animation (`DrawCupAnimation.kt`, v1.0.4, now 0.65s)**: a Canvas-drawn Masters Emerald & Gold 뽑기 통 wobbles ±14° (decaying), jitters side to side, and its 5 sticks (2 red `#C83E37`, 2 green `#2E9A59`, 1 black Joker `#1C1C1E` with a tiny gold star `#D8B86A`) pop up/down and fan out, with light `TextHandleMove` haptic ticks. Pure Compose `Canvas` + `Animatable` — zero images, zero Lottie, zero new dependencies.

- **KO | EN live language switch**: every label is read via `LocalStrings` (`LocalizedStrings(localized.resources).get(...)`) from a `Configuration` that sets both `Locale` and `LocaleList`, with `LocalContext`, `LocalConfiguration` and `LocalStrings` all provided and the content wrapped in `key(lang)` — no Compose `stringResource()` cache is involved. `app/build.gradle.kts` also sets `bundle { language { enableSplit = false } }`, so Google Play keeps both `values/` (English) and `values-ko/` (Korean) in the base module on every phone.

- **Top bar**: `골프 뽑기` / `Golf Bbopgi` title, compact `KO | EN` toggle pill, and a small History icon that opens a modal sheet with the last 10 draws and a Clear button.
- **4 player cards (2×2)**: default names `플레이어 1..4` / `Player 1..4`; tap a card to edit the name; names auto-save to SharedPreferences so the regular foursome never retypes them. Once drawn, each card lights up in its stick color:
  - 🔴 빨강 / RED — `#C63D2F` crimson card accent
  - 🟢 초록 / GREEN — `#1E8449` vivid green card accent
  - ⚫ 조커 / JOKER — `#1C1C1C` charcoal card, gold ⭐ JOKER badge (`#D8B86A`) and the active Joker score pill (e.g. `보기 +1`, `양파 +5`)
- **Team pairing readout** (right under the grid after a draw): e.g. `🔴 민수 · 철수   VS   🟢 영희 · ⚫ 호성 (+1)` — with +5 selected, `(양파 +5)` / `(Double Par +5)`, plus the subtle leftover line. While picking it shows `1 / 4 선택됨` / `1 of 4 picked`; before drawing, a quiet prompt: `아래 [뽑기 시작] 버튼을 눌러 막대를 뽑아보세요` / `Tap Start Draw to pick your stick`.
- **Joker score selector** (always visible, change anytime before or after a draw): 7 chips in 2 rows — row 1 `버디 -1` | `파 0` | `보기 +1` (default) | `더블 +2`; row 2 `트리플 +3` | `쿼드 +4` | `양파 +5` (EN: Birdie -1, Par 0, Bogey +1, Double +2 / Triple +3, Quad +4, Max +5) — changing it updates the Joker badge instantly and is saved as the default for next time.
- **Big Draw button** (`뽑기 시작` / `Start Draw`, then `다시 뽑기` / `Draw again`; disabled while the cup shakes or players are picking): emerald `#0B4D31` with brushed-gold border `#D8B86A`.
- **숨기기 / Reset** one-tap button clears the picks and colors before the next draw.
- **Plumbing kept intact**: real AdMob App ID `ca-app-pub-2947983745736162~9782530676` in `AndroidManifest.xml`, real banner unit `ca-app-pub-2947983745736162/2242263648` in `BannerAdView()` with `navigationBarsPadding()`; `statusBarsPadding()` on the top bar; emerald draw-stick launcher icons untouched.

## Game rules implemented (GameLogic.kt)

- **Deck**: the exact 5-stick pool `[Red, Red, Green, Green, Black Joker]` is shuffled into 5 slots (`shuffledDeck`, `Random.Default`).
- **Interactive pick (v1.0.5)**: `PickSession(deck, picks)` — players 0..3 tap a still-face-down slot in turn (`pickSlot`; duplicate, out-of-range, or post-complete taps are ignored so all 4 picks are unique sticks). After 4 picks `sticksFromSession` returns the 4 sticks per player, `sorted(final + leftover) == pool`, and exactly 1 stick is left over (`PickSession.leftover` / `leftoverForSticks`).
- **Auto-pick / Quick Draw**: `autoPickRemaining` fills the remaining players with the lowest free slots in turn order; a fresh deck deals slots 0–3 and leaves slot 4.
- **Session code**: `sessionToCode` / `sessionFromCode` (`"RGGRJ"` or `"RGGRJ:2,0"`) persist an in-progress pick across rotation / process death; invalid codes parse to null.
- **Teams (always 2 vs 2)**:
  - `2 Red + 2 Green` → Red vs Green
  - `2 Red + 1 Green + Joker` → Red vs (Green + Joker)
  - `1 Red + 2 Green + Joker` → (Red + Joker) vs Green
  - The Joker always joins the team with a single stick; its score on the readout is the active Joker score, e.g. `(+1)`.
- **Joker score options**: `-1` 버디/Birdie, `0` 파/Par, `1` 보기/Bogey (default), `2` 더블/Double, `3` 트리플/Triple, `4` 쿼드/Quad, `5` 양파/Double Par +5 (readout and history show `양파 +5`; EN chip/pill `Max +5`). Saved v1.0.1 values `-1..2` stay valid; anything else is clamped to `-1..5`.
- **History**: newest first, capped at 10 draws (`HISTORY_MAX`), recorded once when the draw completes. Each record stores the 4 sticks, the resolved player names at draw time, the Joker score then, and the timestamp. Stored as JSON in SharedPreferences (`history_v1`); the current draw is `current_v1`; settings are `settings_v2` (migrates names/lang/jokerScore from the v1.0.0 `settings_v1` once).

## Project layout
```
golfbbopgi-repo/
  settings.gradle.kts, build.gradle.kts, gradle.properties
  gradlew, gradlew.bat, gradle/wrapper/*      → Gradle 8.10.2 wrapper
  .github/workflows/build.yml                 → debug APK + unsigned release AAB artifacts
  keystore.properties.example
  privacy_policy.html                         → support email hosungna.cpa@gmail.com
  play_store_listing.md
  tools/logic_test.py                         → Python mirror of the draw/pairing/history logic + unit tests
  tools/make_icons.py                         → Pillow generator for icon, feature graphic, mipmaps
  app/build.gradle.kts                        → versionCode 6, versionName "1.0.5", bundle language enableSplit = false
  app/src/main/AndroidManifest.xml            → real AdMob App ID + VIBRATE permission
  app/src/main/java/com/hosungna/golfbbopgi/
      GameLogic.kt                            → draw deck, PickSession interactive pick, team pairing, joker labels, JSON persistence
      MainActivity.kt                         → one-screen Compose UI (pick row, 2×2 cards, Quick Draw) + banner ad
      DrawCupAnimation.kt                     → v1.0.4/v1.0.5 Canvas 뽑기 통 animation, 650ms (DrawCup, DrawCupStage, prefersReducedMotion)
  app/src/main/res/values/strings.xml         (English default)
  app/src/main/res/values-ko/strings.xml      (Korean)
  app/src/main/res/values/ic_launcher_background.xml (#FF0B4D31)
  app/src/main/res/mipmap-anydpi-v26/ic_launcher.xml, ic_launcher_round.xml
  app/src/main/res/mipmap-{mdpi,hdpi,xhdpi,xxhdpi,xxxhdpi}/ic_launcher.png, ic_launcher_round.png, ic_launcher_foreground.png
```

## AdMob (real units — do not overwrite with test IDs)
- App ID in `AndroidManifest.xml`: `ca-app-pub-2947983745736162~9782530676`
- Banner unit in `MainActivity.kt` `BannerAdView()`: `ca-app-pub-2947983745736162/2242263648` ("Bottom Banner")
- The banner sits in the Scaffold `bottomBar` inside `Modifier.navigationBarsPadding()` so it never sits behind the navigation bar.

## Cloud build (GitHub Actions)
1. Push the contents of `golfbbopgi-repo/` to the `GolfBbopgi` repo `main` branch.
2. The `Build Android App` workflow runs `gradle assembleDebug` and `gradle bundleRelease` (Gradle 8.10.2, JDK 17) and uploads `GolfBbopgi-debug-apk` and `GolfBbopgi-release-aab`.

## Release signing
Copy `keystore.properties.example` to `keystore.properties` (git-ignored) and fill in your upload keystore path, passwords and alias; the release build then signs with that key.
