<div align="center">

<img src="assets/myonic-logo.svg" width="116" height="116" alt="Myonic Logo" />

# Myonic

**A clean, fast strength training diary for Android**

Built with Kotlin, Jetpack Compose, and Material 3.  
No ads, no subscriptions, no accounts, no cloud.

[Русский](README.md) · **English**

<br />

[![Latest Release](https://img.shields.io/github/v/release/AbdulazizMirzakamilov/Myonic?style=flat-square&color=16C7C7&label=release)](https://github.com/AbdulazizMirzakamilov/Myonic/releases/latest)
[![Android](https://img.shields.io/badge/Android-12%2B-3DDC84?style=flat-square&logo=android&logoColor=white)](https://github.com/AbdulazizMirzakamilov/Myonic/releases/latest)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.3-7F52FF?style=flat-square&logo=kotlin&logoColor=white)](https://kotlinlang.org)
[![License](https://img.shields.io/badge/License-GPL--3.0-0D6266?style=flat-square)](LICENSE)

[**Download Latest Release**](https://github.com/AbdulazizMirzakamilov/Myonic/releases/latest) · [Report a Bug](https://github.com/AbdulazizMirzakamilov/Myonic/issues) · [Telegram](https://t.me/amirzakamilov)

</div>

---

## About

**Myonic** is built to stay out of your way in the gym: open, log your set, rest, move on. No clutter, social feeds, or paywalls.

> Previously built with `.NET MAUI` ([Myonic-MAUI](https://github.com/AbdulazizMirzakamilov/Myonic-MAUI)). This version is rewritten natively for Android for 120 Hz smoothness, speed, and a modern Material 3 experience.

## Features

| Area | Highlights |
| --- | --- |
| **Schedule & Widget** | Swipeable weekly and monthly calendar with status indicators, rescheduling, and cancellation. A home screen widget shows your next scheduled workout, week streak, and a quick start button. |
| **Active Workout** | Large weight and rep steppers, last-session hints, RPE slider, rest timer with alerts, and editing of logged sets. |
| **Programs & QR Sharing** | Built-in and custom exercises, drag-and-drop program builder, duplication, and sharing via file or **QR code** (camera or gallery screenshot, completely offline). Built-in **Texas Method** (12 or 15 weeks). |
| **Progress & Profile** | Athlete dashboard with weekly rhythm and streak, history, volume and body weight charts, actual max-weight PRs, goals, body measurements, a 7-formula bench press 1RM calculator, and workout share cards (PNG or text). |
| **Reminders & Themes** | Upcoming workout, missed workout, and weigh-in reminders. Light, dark, and AMOLED themes, **Material You** enabled by default, and instant English/Russian switching without restart. |
| **Privacy & Backups** | All workout data stays locally on your phone. Export and restore full backups as JSON or SQLite files. |

## Screenshots

<div align="center">
<table>
  <tr>
    <td align="center" valign="top"><a href="assets/screenshots/01_schedule.png"><img src="assets/screenshots/01_schedule.png" width="195" alt="Schedule" /></a></td>
    <td align="center" valign="top"><a href="assets/screenshots/02_workout.png"><img src="assets/screenshots/02_workout.png" width="195" alt="Active Workout" /></a></td>
    <td align="center" valign="top"><a href="assets/screenshots/03_programs.png"><img src="assets/screenshots/03_programs.png" width="195" alt="Programs" /></a></td>
    <td align="center" valign="top"><a href="assets/screenshots/04_texas_method.png"><img src="assets/screenshots/04_texas_method.png" width="195" alt="Texas Method" /></a></td>
  </tr>
  <tr>
    <td align="center"><sub>Schedule</sub></td>
    <td align="center"><sub>Workout</sub></td>
    <td align="center"><sub>Programs</sub></td>
    <td align="center"><sub>Texas Method</sub></td>
  </tr>
</table>
<table>
  <tr>
    <td align="center" valign="top"><a href="assets/screenshots/05_progress.png"><img src="assets/screenshots/05_progress.png" width="210" alt="Progress" /></a></td>
    <td align="center" valign="top"><a href="assets/screenshots/06_profile.png"><img src="assets/screenshots/06_profile.png" width="210" alt="Profile" /></a></td>
    <td align="center" valign="top"><a href="assets/screenshots/07_settings.png"><img src="assets/screenshots/07_settings.png" width="210" alt="Settings" /></a></td>
  </tr>
  <tr>
    <td align="center"><sub>Progress</sub></td>
    <td align="center"><sub>Profile</sub></td>
    <td align="center"><sub>Settings</sub></td>
  </tr>
</table>
</div>

## Download & Updates

Grab the latest APK from [Releases](https://github.com/AbdulazizMirzakamilov/Myonic/releases/latest) and install it on Android 12+.

Updates can be checked right inside the app: release notes automatically match your selected language, and downloads are verified with SHA-256. Auto-check can be turned off in Settings. Internet access is used solely to check for and download updates from GitHub Releases.

## Build from Source

Open the project in **Android Studio** (JDK 17+) or run Gradle from the terminal:

```bash
# Linux / macOS
./gradlew testDebugUnitTest assembleDebug
```

```powershell
# Windows (PowerShell)
$env:JAVA_HOME = 'C:\Program Files\Android\Android Studio\jbr'
$env:ANDROID_HOME = 'C:\Users\Admin\AppData\Local\Android\Sdk'
.\gradlew.bat testDebugUnitTest assembleDebug
```

## Tech Stack

- Kotlin `2.3.20`, Jetpack Compose (BOM `2026.06.01`), Material 3
- Hilt `2.61`, Room `2.8.5`, DataStore, Navigation Compose
- CameraX `1.4.2`, ZXing `3.5.3` (offline QR codes), AppWidget (Material You)
- Architecture: MVVM / UDF (`core`, `domain`, `data`, `ui`)

## Credits

The built-in **Texas Method** template (12/15-week adaptation and plateau rules) is based on a free program by coach [**Limar freedom**](https://t.me/fr33domchannel) (Telegram channel).

## License

The app's source code is licensed under the **GNU General Public License v3.0 (GPL-3.0)**. See [LICENSE](LICENSE) for details.

<div align="center">
<sub>Built for fast, focused, distraction-free lifting.</sub>
</div>
