<div align="center">

<img src="assets/myonic-logo.svg" width="112" height="112" alt="Myonic Logo" />

# Myonic

**A fast, 100% offline strength-training & progression diary for Android**  
Built with **Kotlin**, **Jetpack Compose**, and **Material 3** — no servers, no accounts, no ads, no subscriptions.

[Русский](README.md) · **English**

[![Platform](https://img.shields.io/badge/Android-12%2B%20(API%2031)-3DDC84?logo=android&logoColor=white)](https://developer.android.com)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.3.20-7F52FF?logo=kotlin&logoColor=white)](https://kotlinlang.org)
[![Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203-16C7C7?logo=jetpackcompose&logoColor=white)](https://developer.android.com/compose)
[![Offline](https://img.shields.io/badge/Offline-100%25%20%7C%20No%20INTERNET-06474A)](#privacy--offline-first)
[![License: GPL-3.0](https://img.shields.io/badge/License-GPL--3.0-blue.svg)](LICENSE)

</div>

---

## Why Myonic?

Most workout trackers bury basic logging behind paywalls, social feeds, cloud sign-ins, and sluggish screens. **Myonic** is focused on getting out of your way in the gym: open, log your set, rest, progress.

> Originally started as a `.NET MAUI` app ([Myonic-MAUI](https://github.com/AbdulazizMirzakamilov/Myonic-MAUI)), Myonic has been rewritten natively for Android to deliver smooth animations, instant startup, and a clean Material 3 design.

---

## Highlights

### Floating Material 3 Experience
- **Floating bottom dock** (`FloatingBottomDock`) with a spring-animated **active workout mini-pill** (`ActiveWorkoutMiniPill`) docked right above it showing live workout duration and rest countdown.
- **Light, Dark, System, and pure AMOLED black** themes, optional **Material You** dynamic colors, and full `edge-to-edge` layout.
- Smooth, tactile **step sliders** (`LabeledStepSlider`) where range scrubbing beats chip rows (weight step `0.5–5 kg`, default rest, 1RM reps, program target RPE & rest, cycle week preview).

### Schedule & Calendar
- **Swipeable week & month views** (`HorizontalPager`) with instant return to *Today*.
- Independent dot indicators per day: completed, planned, and missed.
- No phantom missed workouts in the past — scheduling never backfills before a program's creation date.
- Reschedule, cancel, or start free/programmed workouts from the FAB with conflict handling when another session is already active.

### Active Workout Logging
- Large `−/+` steppers with configurable weight step (`0.5–5 kg`) and *"Last time"* hints.
- Built-in **rest timer** (`−15s / +15s / pause / skip`) with haptics — or **disable rest completely** in Settings.
- Automatic keyboard relocation so the bottom-most exercise never hides behind the IME.
- **Personal records (PRs)** strictly track actual max weight lifted (no auto-saved estimated 1RM PRs).
- **Workout summary**: plan-vs-actual breakdown and optional prompt to advance to the next Texas Method cycle week.

### Programs, Cycles & Exercise Library
- **26 built-in exercises** with search, muscle group filters, personal notes, and weight progression charts.
- Collapsible program cards, editable weekdays, and **long-press drag-and-drop reordering** with haptic feedback.
- Built-in **Texas Method** (12 weeks + optional 3-week peaking block) with weekday selection, auto-calculated weights, and live cycle week preview slider.

### Progress, Goals & 1RM Calculator
- Interactive Compose `Canvas` charts: weekly volume, workout frequency, body weight trend, and muscle group distribution.
- Searchable **workout history**, **PR Hall of Fame**, auto-synced **Goals**, and **Body Measurements**.
- Dedicated **bench press 1RM calculator** using **7 standard formulas** (Epley, Brzycki, Lander, Lombardi, Mayhew, O'Conner, Wathan) with an integer-rounded average.

---

## Privacy & Offline-First

- **Zero `INTERNET` permission** — the app cannot send any data over the network.
- **100% local storage:** Room (SQLite, WAL mode, Foreign Keys ON) + DataStore Preferences.
- **Full backup ownership:**
  - External **JSON** export/import via Android Storage Access Framework.
  - Local **JSON** backups and **SQLite `.db3`** snapshots (`VACUUM INTO`) with integrity verification, in-app restore (with `.prerestore` rollback), and sharing via `FileProvider`.
- **Local reminders** via `AlarmManager` + `BootCompletedReceiver` (workout, missed-session, and weigh-in alerts aware of already logged activity).

---

## Tech Stack

| Layer | Technology |
| --- | --- |
| Platform | Android 12+ (`minSdk = 31`, `compileSdk = 36.1`, `targetSdk = 36`) |
| Language & UI | Kotlin `2.3.20`, Jetpack Compose (BOM `2026.06.01`), Material 3 |
| Architecture | MVVM / UDF (`ViewModel` + `StateFlow` + `SharedFlow`), `ui / domain / data / core` |
| DI | Hilt `2.61` + KSP `2.3.15` |
| Database | Room `2.8.5` (SQLite, WAL, `exportSchema = true`, migrations) |
| Preferences | Jetpack DataStore Preferences `1.2.0` |
| Navigation | Navigation Compose `2.9.6` |
| Async & JSON | Kotlinx Coroutines `1.10.2`, Kotlinx Serialization JSON `1.10.0` |
| Build | Gradle `9.6.0`, AGP `9.1.0` |

> **Note:** The app UI is currently available in **Russian** only. Contributions and localization PRs are welcome!

---

## Building from Source

Open the project in **Android Studio** (JDK 17+) or build via CLI.

### Linux / macOS
```bash
./gradlew testDebugUnitTest assembleDebug
```

### Windows (PowerShell)
If a different JDK is on `PATH`, point `JAVA_HOME` explicitly to Android Studio's JBR (OpenJDK 21):

```powershell
$env:JAVA_HOME = 'C:\Program Files\Android\Android Studio\jbr'
$env:ANDROID_HOME = 'C:\Users\Admin\AppData\Local\Android\Sdk'
.\gradlew.bat testDebugUnitTest assembleDebug
```

Debug APK output: `app/build/outputs/apk/debug/app-debug.apk`.

Install onto a connected device via ADB:

```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

---

## Project Layout

```text
app/src/main/java/com/myonic/app/
├── core/        # Formatting, dates, haptics, local notifications
├── data/        # Room (entities, DAOs, migrations), DataStore, repositories, JSON/SQLite backup
├── di/          # Hilt modules (DatabaseModule, etc.)
├── domain/      # Domain models, 1RM calculator, Texas Method engine, plan/fact analysis, validators
└── ui/          # Material 3 theme, navigation, floating dock, shared components, screens
```

---

## License

Licensed under the **GNU General Public License v3.0 (GPL-3.0)** — see [LICENSE](LICENSE) for full terms.

<div align="center">
<sub>Built for fast, focused, distraction-free lifting.</sub>
</div>
