# Pulse

Pulse is an Android companion app for your own Garmin watch data: a read-only dashboard of what Garmin Connect holds, with a Home that you can rearrange, health and workout screens, a calendar, and analysis of each workout. It is an independent project, not made or endorsed by Garmin.

It reads your Garmin Connect account through Garmin's [Personal API](https://developer.garmin.com/gc-developer-program/personal/personal-api), so it needs no Bluetooth link to the watch: the watch syncs to Garmin Connect as usual, and Pulse shows what is there. Kotlin, Jetpack Compose, Material 3, Hilt, multi-module. Android 12 and newer.

## What it does

- Home: a hero card with the day's step ring, floors, calories and switchable 14-day charts, tiles for each health feature, the week's workouts and recent workouts. Blocks can be reordered or hidden.
- Health: steps and activity, sleep, heart rate, stress, breathing, HRV, weight, hydration, nutrition and fitness age, each with a day-by-day chart and detail. Only data types your account returns get a screen.
- Workouts: records, per-workout figures, heart-rate zones, running dynamics and a good / OK / needs-work reading of each stat.
- Calendar: month view by steps, workouts or stress.
- Appearance: GConnect, Pulse and Material You palettes, light and dark, metric or imperial.
- Data: save everything fetched as a zip and load it back from Settings.

## Build

```
./gradlew :app:assembleDebug
```

APK: `app/build/outputs/apk/debug/app-debug.apk`. Needs JDK 17 and the Android SDK (`sdk.dir` in `local.properties`). The release workflow in `.github/workflows/release-apk.yml` builds a signed release APK from the repository secrets listed there.

## Setup in the app

1. Create a Personal API key in Garmin Connect (Settings, Personal API) and paste it into the app. Garmin shows the key once.
2. Choose the expiry you picked at Garmin. Garmin does not report it, so the app stores the day itself and reminds you 14 days, 3 days and on the day before the key stops working. A key Garmin refuses also raises a reminder and a banner on Home.
3. The app fetches your data and shows which kinds had something for your account. Switch on the health features and workout types you want; screens appear only for those.

The key is kept encrypted with a key from the Android Keystore. The bearer token Garmin issues for it lasts about a day and is requested again when needed.

## When data refreshes

- When the app comes to the front, if the last successful fetch is more than 10 minutes old.
- In the background about every 6 hours (WorkManager, only with a network connection), so the app opens with current data.
- On demand: the refresh button on Home and in Settings, after changing the feature selection, and after replacing the key.

Each refresh fetches only what changed since the last successful one, with a few days of overlap, and up to a year on the first run. How current the numbers are depends on how recently the watch synced to Garmin Connect: Pulse shows what Garmin Connect holds and cannot ask the watch to sync.

## Modules

| Module | Purpose |
|---|---|
| `:app` | Activity, navigation, background refresh and key-expiry reminders |
| `:core:model` | Domain models, no Android dependencies |
| `:core:garmin` | Personal API client, key-to-token exchange, endpoint wrappers and response parsers (plain JVM, unit tested) |
| `:core:data` | Encrypted key store, on-disk cache of Garmin's responses, refresh logic, preferences |
| `:core:designsystem` | Theme (GConnect, Pulse, Material You palettes), charts, settings components |
| `:feature:setup` | First-run setup, key replacement, feature selection |
| `:feature:home` | Today's totals, week at a glance, recent workouts |
| `:feature:metrics` | Health tab: steps and activity, sleep, heart rate, stress, breathing, HRV, weight, hydration, nutrition, fitness age |
| `:feature:training` | Workouts, records, workout detail |
| `:feature:calendar` | Month view by steps, workouts or stress |
| `:feature:settings` | Garmin connection, appearance, language, units |
| `build-logic` | Convention plugins (`pulse.android.*`) |

Features never depend on each other. Navigation lives in `:app`.

## Data

Garmin's responses are stored as they came, one file per data set under the app's files directory, and parsed when read, so a parser fix needs no new download. Parsers are checked against sample responses: set `GARMIN_SAMPLES` to a folder of saved responses to include them in `:core:garmin:test`.

What the Personal API returns for an account varies. Sleep, HRV, hydration and food logs came back empty for the account the shapes were checked against, so their parsers follow Garmin's documented field names and have not seen data. Activities carry no GPS track in the list endpoint, so workouts show no map.

## Not done

Translations beyond English (the language switch changes dates and number formats only), activity file download for routes, push of workouts to the watch (the Personal API is read-only).
