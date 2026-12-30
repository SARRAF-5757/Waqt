## Project Context

Waqt is a greenfield Native Android application with a C++ core for prayer tracking, built from scratch to replace a legacy React Native app. It features a UI built in Jetpack Compose, a JNI bridge, and core business logic (astronomical calculations, persistence, and date logic) in pure C++23. There is no React Native, Expo, or JavaScript code.

## Stack

**Languages:**
- Kotlin (Jetpack Compose, MVVM)
- C++23 (Core math and logic)
- C (SQLite)

**Frameworks & Tools:**
- Jetpack Compose (Material 3)
- MaterialKolor (seed-based Material 3 color schemes for custom accents)
- JNI (Java Native Interface)
- sqlite3 amalgamation
- CMake & Android NDK

## Architecture

The project strictly follows a 3-layer architecture:

1. **Layer 1 (UI - Kotlin/Compose):** Located in `app/src/main/java/io/github/sarraf5757/waqt/`. Very simple, declarative UI. ViewModels expose `StateFlow`s and reload when `WaqtNativeBridge` emits `preferenceUpdates` / `historyUpdates`. Handles OS integrations: `AlarmManager` (`notifications/NotificationScheduler`), `LocationManager` (`location/LocationHelper`), and all display formatting (`ui/PrayerFormat.kt`).
2. **Layer 2 (Bridge - JNI):** Located in `app/src/main/cpp/bridge/`. Thin adapter only. No business logic. Marshals IDs, timestamps, and flags between Kotlin and C++.
3. **Layer 3 (Core - C++23):** Located in `app/src/main/cpp/core/` and `app/src/main/cpp/storage/`. Platform-agnostic (no `<jni.h>` in core headers). Handles civil dates (`DateKey.hpp`), prayer math (`PrayerCalculator`), SQLite persistence (`Database`), notification schedule computation (`NotificationGenerator`), and domain rules in `WaqtEngine` (Fajr-shifted days, on-time decisions, preference caching, locking).

## Key Design Rules & Concepts

- **Core returns IDs and timestamps, never display text.** Prayers are identified by stable IDs (`Fajr`, `Dhuhr`, `Asr`, `Maghrib`, `Isha`), times are UNIX seconds (0 = unknown), modes are enums serialized to their storage keys. Kotlin formats everything from `res/values/strings.xml` and `DateFormat.getTimeFormat` (respects the device 12/24-hour setting). Notification titles are built in `AlarmReceiver` from the prayer ID and offset.
- **Fajr-Shift Date Logic:** A "day" runs until the *next day's Fajr*, not midnight. `WaqtEngine::logicalDayOf(now)` computes the calendar date of `now`, that date's Fajr, and steps back one day when `now` is before Fajr. There is no global cutoff state. Every date-key-based query (Home, History "today", notifications, stats clamp) goes through this function.
- **Thread safety:** `WaqtEngine` holds one `std::mutex`; every public method locks it. JNI may be called from any thread. The engine caches `PreferenceSettings` and invalidates on write.
- **Configurable Maghrib & Isha End Times:**
  - *Maghrib End Modes:* `TIED_TO_ISHA`, `RED_TWILIGHT` (14°), `WHITE_TWILIGHT` (18°), and `FIXED_MINUTES`. Below 48° a twilight angle the sun never reaches (`AstronomicalMath::calculateHourAngle` returns `nullopt`) falls back to `FIXED_MINUTES`; from 48° the high latitude rule caps it instead.
  - *Isha End Modes:* `ISLAMIC_MIDNIGHT`, `FIRST_THIRD`, `ASTRONOMICAL_MIDNIGHT`, `FAJR_START`. An end that would come before Isha's start (short summer nights) becomes the next Fajr, which every school accepts.
  - *High latitude rule (one seventh of the night):* from 48° north or south, `PrayerCalculator::computeSolarDay` caps Isha at sunset + night/7 and Fajr at sunrise - night/7 whenever the twilight angle would put them later or earlier, and twilight Maghrib ends get the same cap and never run past the next Fajr. Not applied where the sun doesn't rise or set (polar day & night).
  - `WaqtEngine::getOptionPreviews` returns projected timestamps for every selectable option (Maghrib/Isha end modes, Asr start per madhab, Fajr/Isha start per calculation method; zeros without location). Settings shows them next to each choice; Kotlin labels them.
- **Default Maghrib end mode is `RED_TWILIGHT`** (14°), capped by the high latitude rule from 48°.
- **One-hand mode** (`oneHandMode` preference): Home and History bottom-align their content and float their controls (day/period navigation, filters) in a `ui/components/ControlPanel` just above the navigation bar. Content scrolls behind the panel, and the screen pads its scroll area by the panel's measured height plus `CONTROL_PANEL_GAP` so the last card can scroll clear. In normal mode History pins the same panel at the top. The flag is read in `MainActivity` and passed through `AppNavigation` to the screens; the layouts are documented at the top of `HomeScreen.kt` and `StreakScreen.kt`.
- **Custom font** (`fontFile` preference): the user picks any `.ttf`/`.otf` from Settings → Appearance. `ui/theme/CustomFont.kt` copies it into `filesDir/fonts/<timestamp>-<name>`, validates it with `Typeface.Builder`, deletes older imports, and stores only the file name in the preference (empty = system font). `WaqtTheme` loads it once per path and applies it to every Material type role via `typographyWithFont`; a missing or broken file silently falls back to the system font. The core never sees font data.
- **Backup & restore:** Settings exports prayer history (`NativeModels.HistoryBackupPayload`) and settings (`backup/SettingsBackupPayload`) as separate JSON files through the system file picker. `backup/SettingsBackup` lists which preferences go in the settings file (not location or the custom font, which are per device) and checks every restored value against the known keys and slider ranges; a new user setting needs a line in `fromPreferences` and `validValue`. Both restores ask for confirmation, and a file with nothing valid in it is rejected.
- **App icon** (`legacyIcon` preference): the Waqt logo (`images/waqt-logo.svg`, converted to `drawable/logo_waqt.xml` and the launcher foreground `drawable/ic_launcher_foreground.xml`, with stroke weights matching the legacy logo) is the default; the old logo stays selectable in Settings → Appearance. The launcher icon is two `<activity-alias>` entries of `MainActivity`; `launcher/AppIcon.apply` keeps exactly one enabled and runs from `MainActivity.onStop`, because switching while a screen is showing can close the app. Every place that opens another app's screen (file pickers, browser links, exact-alarm settings) sets `AppIcon.openingOtherScreen` first so `onStop` skips the switch; `onStart` clears it. Home and About draw `ui/components/WaqtLogo`; the splash always shows the Waqt logo (`drawable/splash_logo.xml`).
- **Notifications:** C++ computes the next 10 logical days of start and end-warning intents (`NotificationGenerator`), skipping completed prayers on the same logical day. Kotlin's `NotificationScheduler.refresh` runs off the main thread, schedules up to 50 exact alarms, and is re-triggered by `WaqtNativeBridge.scheduleUpdates`, by `MainActivity.onStart`, after boot, and after every alarm fires (rolling horizon). Do not call it from ViewModels.
- **Preference Extension Pattern (Full-Stack Checklist):** The SQLite `preferences` table is a generic Key-Value store. Adding a setting touches all 3 layers:
  1. *Layer 3 (Core):* add the key to `PrefKey` and a typed field to `PreferenceSettings` in `core/Models.hpp`; add its default and parsing in `Database::getPreferences()` (`storage/Database.cpp`, `Defaults` namespace). Enum-like settings get an enum plus `parseX`/`xKey` functions in `PrayerCalculator`.
  2. *Layer 2 (Bridge):* update the `PreferenceSettings` constructor signature in `JNI_OnLoad` and the `NewObject` call in `nativeGetPreferences` (`bridge/jni_bindings.cpp`), and the `NativeModels.PreferenceSettings` data class.
  3. *Layer 1 (UI):* add a setter in `SettingsViewModel` (via `WaqtNativeBridge.updatePreference(key, value)`), add the key to `WaqtNativeBridge.SCHEDULE_KEYS` if it changes prayer times, and wire a control in `SettingsScreen.kt`. If it belongs in the settings backup, add it to `backup/SettingsBackup`.
- **C++ Core Independence:** Core logic stays in C++ without platform-specific headers to allow potential future iOS reusability.
- **Kotlin Simplicity (the maintainer is a C++ developer new to Kotlin):** Write the Android layer as plain, step-by-step code. See `docs/KOTLIN-FOR-CPP-DEVS.md` for the map and cheat sheet. Concretely:
  - Use `if (x == null)` / `for` / `try-catch` instead of `?.let`, `map`/`filter`/`mapIndexed` chains, `forEachIndexed`, `runCatching`, `also`, `apply`, `run`, `with`, `takeIf`, labeled returns (`return@launch`), and destructuring (`val (a, b) = ...`).
  - Name every lambda parameter; never rely on `it`.
  - Read Compose state with `.value` (`remember { mutableStateOf(x) }`, `flow.collectAsState().value`), not `by` delegation. The only `by` in the codebase is `by viewModels()` in `MainActivity`.
  - Prefer plain functions over extension functions and over `ColumnScope.() -> Unit` receiver lambdas unless the API forces them.
  - Keep flows simple: `collect { }` on a `MutableSharedFlow`/`StateFlow`; no `combine`/`stateIn`/`merge`. Cancel a previous load with a stored `Job` (see `StreakViewModel.reload`).
  - No DI frameworks or interfaces for testability; ViewModels use the `WaqtNativeBridge` object directly and are created with the default factory.
  - Comment the first use of any unavoidable Kotlin-ism in a file in one line (e.g. what `object` or `use { }` means).
- **Material 3 conventions:** use `MaterialTheme.typography` roles and `MaterialTheme.shapes` instead of hard-coded sizes and corner radii. Every tap that changes state plays a haptic via `LocalHapticFeedback` (`ToggleOn`/`ToggleOff` for checks, `Confirm` for selections, `LongPress` for destructive confirms, `SegmentTick` for navigation and segmented buttons, `Reject` for failures). Sliders commit on `onValueChangeFinished`, never on every drag event.
- **Comments & Documentation:**
  - *File Headers:* Every file starts with a concise 1-line description of its role.
  - *Function & Component Docstrings:* Every non-trivial function, composable, and struct gets a concise 1-2 line `/** ... */` comment. Avoid verbose templates.
  - *Inline Comments:* Sparingly, for non-obvious domain logic, formulas, fallbacks, or OS interop details.
- **Data Persistence:** SQLite via the C++ `Database` wrapper. No JSON files or SharedPreferences for core history logic (the only SharedPreferences use is the alarm count in `NotificationScheduler`).

## Testing

- **C++ core (run on your Mac, no device needed):**
  ```
  cmake -S app/src/main/cpp/tests -B /tmp/waqt-tests
  cmake --build /tmp/waqt-tests
  ctest --test-dir /tmp/waqt-tests --output-on-failure
  ```
  `tests/core_tests.cpp` is a dependency-free runner (plain checks, exit code). Add a test for every core bug fix.
- **Android:** `./gradlew :app:assembleDebug` then install on a phone. `./gradlew :app:testDebugUnitTest` runs the history and settings backup tests.

## Boundaries

**Always:**
- Run the C++ tests and `assembleDebug` before committing changes.
- Follow the 3-layer architecture (UI -> Bridge -> Core).
- Adhere to the documentation standards (1-line file headers, concise docblocks).
- Implement new mathematical or date logic in the C++ core, not Kotlin.
- Put user-visible text in `strings.xml`, never in C++ or inline in composables.

**Ask first:**
- Adding new dependencies (especially in the C++ core). MaterialKolor is already approved.
- Changing the JNI boundary surface area or any cached constructor signature in `JNI_OnLoad`.
- Changing project configuration files or modifying `app/src/main/cpp/CMakeLists.txt`.

**Never:**
- Commit secrets, API keys, or .env files.
- Put business logic or complex state management in the JNI bridge.
- Reference or port code from old JavaScript libraries.
