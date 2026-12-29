# 골프 뽑기 — Golf Bbopgi (Android)

A pure, ultra-simple **one-screen color-stick draw app** for the Korean 4-player golf game **뽑기**. Tap one big Draw button: 4 sticks come out of the classic pool (Red, Red, Green, Green, Black Joker) and the two teams appear immediately, with a customizable **Joker score** you can change before or after any draw.

**Package:** `com.hosungna.golfbbopgi` · **Version:** 1.0.4 (versionCode 5) · **minSdk 24 / targetSdk 36 / compileSdk 36**

Build stack (same proven stack as My Golf Handicap): Android Gradle Plugin 8.7.3, Kotlin 2.0.21, Compose BOM 2024.12.01, material3, material-icons-core 1.7.6, play-services-ads 23.6.0, Gradle 8.10.2 (GitHub Actions `gradle/actions/setup-gradle`).

## What v1.0.4 does (one screen, Masters Emerald & Gold)

- **Draw-stick cup animation (v1.0.4, `DrawCupAnimation.kt`)**: tapping `뽑기` / `다시 뽑기` swaps the 4 player cards for a Canvas-drawn Masters Emerald & Gold 뽑기 통 for ~0.8s — the cup wobbles ±14° (decaying), jitters side to side, and the 5 sticks peeking out the top (2 red `#C83E37`, 2 green `#2E9A59`, 1 black Joker `#1C1C1E` with a tiny gold star `#D8B86A`) pop up/down and fan out, with light `TextHandleMove` haptic ticks, then an `AnimatedContent` spring reveal lands the 4 player cards. The Draw button is disabled while it runs (no double-draws). Respects the system "Remove animations" setting (animator duration scale 0 → instant reveal). Before the first draw / after Reset, the pairing card shows the calm resting cup next to the prompt. Pure Compose `Canvas` + `Animatable` — zero images, zero Lottie, zero new dependencies.

- **KO | EN live language switch fixed**: every label is now read via `LocalStrings` (`LocalizedStrings(localized.resources).get(...)`) from a `Configuration` that sets both `Locale` and `LocaleList`, with `LocalContext`, `LocalConfiguration` and `LocalStrings` all provided and the content wrapped in `key(lang)` — no Compose `stringResource()` cache is involved. `app/build.gradle.kts` also sets `bundle { language { enableSplit = false } }`, so Google Play keeps both `values/` (English) and `values-ko/` (Korean) in the base module on every phone instead of shipping Korean only to Korean-locale devices.

- **Top bar**: `골프 뽑기` / `Golf Bbopgi` title, compact `KO | EN` toggle pill, and a small History icon that opens a modal sheet with the last 10 draws and a Clear button.
- **4 player cards (2×2)**: default names `플레이어 1..4` / `Player 1..4`; tap a card to edit the name; names auto-save to SharedPreferences so the regular foursome never retypes them. Once drawn, each card lights up in its stick color:
  - 🔴 빨강 / RED — `#C63D2F` crimson card accent
  - 🟢 초록 / GREEN — `#1E8449` vivid green card accent
  - ⚫ 조커 / JOKER — `#1C1C1C` charcoal card, gold ⭐ JOKER badge (`#D8B86A`) and the active Joker score pill (e.g. `보기 +1`, `양파 +5`)
- **Team pairing readout** (right under the grid after a draw): e.g. `🔴 민수 · 철수   VS   🟢 영희 · ⚫ 호성 (+1)` — with +5 selected, `(양파 +5)` / `(Double Par +5)`. Before drawing, a quiet prompt: `아래 [뽑기] 버튼을 눌러 색깔을 뽑아보세요` / `Tap Draw to pick teams`.
- **Joker score selector** (always visible, change anytime before or after a draw): 7 chips in 2 rows — row 1 `버디 -1` | `파 0` | `보기 +1` (default) | `더블 +2`; row 2 `트리플 +3` | `쿼드 +4` | `양파 +5` (EN: Birdie -1, Par 0, Bogey +1, Double +2 / Triple +3, Quad +4, Max +5) — changing it updates the Joker badge instantly and is saved as the default for next time.
- **Big Draw button** (`뽑기` / `Draw`, then `다시 뽑기` / `Draw again`): emerald `#0B4D31` with brushed-gold border `#D8B86A`; ~0.8s shaking draw-cup animation in place of the player cards, then the 4 cards reveal with a scale pop (`HapticFeedbackType.LongPress` + `Vibrator` haptics at start and reveal).
- **숨기기 / Reset** one-tap button clears the colors before the next draw.
- **Plumbing kept intact**: real AdMob App ID `ca-app-pub-2947983745736162~9782530676` in `AndroidManifest.xml`, real banner unit `ca-app-pub-2947983745736162/2242263648` in `BannerAdView()` with `navigationBarsPadding()`; `statusBarsPadding()` on the top bar; emerald draw-stick launcher icons untouched.

## Game rules implemented (GameLogic.kt)

- **Draw**: shuffle the exact 5-stick pool `[Red, Red, Green, Green, Black Joker]` (`Random.Default`) and deal 4 unique sticks to players 0..3. Exactly one stick is left out each draw.
- **Teams (always 2 vs 2)**:
  - `2 Red + 2 Green` → Red vs Green
  - `2 Red + 1 Green + Joker` → Red vs (Green + Joker)
  - `1 Red + 2 Green + Joker` → (Red + Joker) vs Green
  - The Joker always joins the team with a single stick; its score on the readout is the active Joker score, e.g. `(+1)`.
- **Joker score options**: `-1` 버디/Birdie, `0` 파/Par, `1` 보기/Bogey (default), `2` 더블/Double, `3` 트리플/Triple, `4` 쿼드/Quad, `5` 양파/Double Par +5 (readout and history show `양파 +5`; EN chip/pill `Max +5`). Saved v1.0.1 values `-1..2` stay valid; anything else is clamped to `-1..5`.
- **History**: newest first, capped at 10 draws (`HISTORY_MAX`). Each record stores the 4 sticks, the resolved player names at draw time, the Joker score then, and the timestamp. Stored as JSON in SharedPreferences (`history_v1`); the current draw is `current_v1`; settings are `settings_v2` (migrates names/lang/jokerScore from the v1.0.0 `settings_v1` once).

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
  app/build.gradle.kts                        → versionCode 5, versionName "1.0.4", bundle language enableSplit = false
  app/src/main/AndroidManifest.xml            → real AdMob App ID + VIBRATE permission
  app/src/main/java/com/hosungna/golfbbopgi/
      GameLogic.kt                            → draw, team pairing, joker labels, JSON persistence
      MainActivity.kt                         → one-screen Compose UI + banner ad
      DrawCupAnimation.kt                     → v1.0.4 Canvas 뽑기 통 animation (DrawCup, DrawCupStage, prefersReducedMotion)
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
