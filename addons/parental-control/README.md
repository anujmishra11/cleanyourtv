# Parental Control

A lightweight, 100% offline screen-time limiter and PIN lock add-on for Android TV (`com.gathin.parentalcontrol`), with a CleanYourTV module card. Disabled by default until a parent selects apps, sets a shared time budget, and chooses a PIN.

![Parental Control on a TV](screenshot.jpg)

## Features

- **Disabled by Default:** Installing the add-on changes nothing until a parent enables Parental Mode.
- **Simple 4-Step Setup:**
  1. Toggle **Parental Mode** ON.
  2. **Pick Protected Apps** from installed TV apps (Netflix, YouTube, SmartTube, Disney+, etc.; system services excluded).
  3. **Pick Shared Screen Time:** `15 min`, `30 min`, `45 min`, `1 hr`, `1h 30m`, `2 hrs` … up to `8 hrs`.
  4. **Set Parent PIN:** 4-digit (simple) or 6-digit (advanced) D-pad PIN protecting settings and locked apps.
- **Subtle Corner Timer & Warnings:**
  - Opening a protected app shows a non-focusable top-right pill (`⏱ 02h 15m left`) for 5 seconds.
  - Warns at **5 minutes** and **1 minute** remaining.
  - At `00:00`, turns off the TV (`GLOBAL_ACTION_LOCK_SCREEN`) or returns Home (`GLOBAL_ACTION_HOME`, configurable under Advanced).
- **Reboot & Power-Off Safe:** Remaining time (`0` when expired) persists across manual TV power-on; protected apps stay locked behind the Parent PIN until a parent adds time (`+15m`, `+30m`, `+1h`, `+2h`).

## Setup

Build from this folder with JDK 17 and Android SDK 34:

```sh
cd addons/parental-control && ./gradlew --no-daemon assembleRelease
```

Install via ADB and grant the overlay permission:

```sh
adb install -r app/build/outputs/apk/release/app-release.apk
adb shell appops set com.gathin.parentalcontrol SYSTEM_ALERT_WINDOW allow
```

Open **Parental Control**, tap the Accessibility prompt to enable **Parental Control Guard** in TV Accessibility Settings, then pick apps, time, and PIN.

## Permissions

- `SYSTEM_ALERT_WINDOW` (Display over other apps): draws the 5-second top-right timer pill, 5-minute / 1-minute warnings, and the PIN lock gate.
- `BIND_ACCESSIBILITY_SERVICE`: service binding restriction for `ParentalGuardService` to detect foreground app switches and perform `GLOBAL_ACTION_LOCK_SCREEN` / `GLOBAL_ACTION_HOME` when time expires.
- No `INTERNET` permission, no analytics, no network calls.

## Tested on

Hisense SmartTV 4K FFM (Android TV 10), verified with D-pad navigation on a physical TV.

## Maintainer

[@anujmishra11](https://github.com/anujmishra11)
