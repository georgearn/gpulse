# Pulse

Android companion app for a sports watch. Kotlin, Jetpack Compose, Material 3, Hilt, multi-module.

## Build

```
set JAVA_HOME=C:\Program Files\Eclipse Adoptium\jdk-17.0.20.8-hotspot
gradlew.bat :app:assembleDebug
```

APK: `app/build/outputs/apk/debug/app-debug.apk`. Needs the Android SDK path in `local.properties` (`sdk.dir`).

## Modules

| Module | Purpose |
|---|---|
| `:app` | Activity, navigation graph, bottom bar, locale and theme wiring |
| `:core:model` | Plain Kotlin domain models, no Android dependencies |
| `:core:common` | Dispatcher qualifiers |
| `:core:designsystem` | Material 3 theme (light, dark, optional wallpaper colors), shared components, charts |
| `:core:data` | Repository interfaces and implementations (see below) |
| `:feature:home` | Home, hero card, metric tiles, Customize home |
| `:feature:calendar` | Month calendar and day detail |
| `:feature:training` | Workouts, Performance, Records, Workout detail, Log workout |
| `:feature:metrics` | Daily trends |
| `:feature:device` | Pairing wizard, courses and workouts for the watch |
| `:feature:settings` | App and Watch settings, backup |
| `build-logic` | Convention plugins (`pulse.android.*`) |

Features never depend on each other. Navigation lives in `:app`.

## What is real and what is simulated

Real: theme and language choice, home layout choice, manual workouts (stored in `files/manual_workouts.json`), backup and restore (zip), files queued for the watch (copied to `files/watch_outbox`).

Simulated with sample data behind the repository interfaces: daily metrics, synced workouts, performance, records, trends, pairing. The watch sync (BLE) is not implemented yet. Replace the `Fake*` classes in `core/data/.../fake` with real implementations.

## Not done

Bluetooth sync with the watch, FIT file parsing, import of a Garmin account export, notification mirroring, Health Connect, firmware updates, translations beyond English (language switch works, strings are English only).
