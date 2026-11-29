# CleanScore (Android)

Offline-first tabletop scorekeeper: Kotlin · Jetpack Compose (Material 3) · Room · Play Billing v7.
Package: `com.cleanscore.app` · minSdk 26 · compile/target SDK 35.

## Build

Open `cleanscore-android/` in Android Studio (Ladybug or newer) or run:

```
./gradlew :app:assembleDebug        # debug APK (Pro override toggle available in Settings)
./gradlew :app:testDebugUnitTest    # pure-Kotlin domain tests
```

## Privacy / anti-bloat

* `INTERNET`, `ACCESS_NETWORK_STATE`, `ACCESS_WIFI_STATE` and `AD_ID` are stripped with `tools:node="remove"`.
  Play Billing talks to the Play Store over IPC and only merges `com.android.vending.BILLING`.
* No analytics, crash reporting, ads or accounts. Exports go through a local `FileProvider` (`cache/exports/`).
* Sound effects are synthesised into `cacheDir/sfx/*.wav` on first launch, so no audio assets ship.

## Layout

| Area | Files |
| --- | --- |
| Data (Room) | `data/Entities.kt`, `data/Daos.kt` (incl. rivalry/stats SQL), `data/AppDatabase.kt`, `data/Repository.kt`, `data/SettingsStore.kt` |
| Billing | `billing/ProManager.kt` (one-time `cleanscore_pro_unlock`, acknowledge, restore, cached entitlement, debug override) |
| Domain | `domain/Expression.kt` (keypad math), `domain/GameLogic.kt` (ranking, win conditions, swings, streaks, presets) |
| Theme & motion | `ui/theme/Color.kt`, `Theme.kt` (6 themes + Material You), `Motion.kt` (tactilePress, rolling numbers, crown pop, haptics) |
| Audio | `audio/SoundManager.kt` (SoundPool + WAV generator) |
| Screens | `ui/home/*` (games, Rivalry & Stats), `ui/setup/NewGameSheet.kt`, `ui/game/*` (round sheet, keypad, secret bids, flipboard, two-pane standings), `ui/tools/TableToolsSheet.kt`, `ui/victory/VictorySummaryScreen.kt`, `ui/settings/SettingsScreen.kt`, `ui/pro/ProUpgradeSheet.kt` |
| Export | `export/Exporter.kt` (PNG podium via GraphicsLayer capture, round-by-round CSV) |

## Before publishing

* Create the in-app product `cleanscore_pro_unlock` (one-time, non-consumable) in Play Console.
* Add a release signing config.
* Replace the placeholder `applicationId` if needed.
