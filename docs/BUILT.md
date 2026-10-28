# GPulse: what is built so far

GPulse is an Android app that replaces Garmin Connect for a Garmin Venu 4. It talks to the watch directly over
Bluetooth Low Energy and needs no Garmin sign-in inside the app. (The watch itself still holds the Garmin login it was
set up with; see "Web requests for the watch" below.) It is written in Kotlin with Jetpack Compose (Material 3),
Hilt, DataStore, WorkManager and a foreground service. The interface is in English and every number comes from the
watch or from the user's own exports; there is no dummy data.

Source: `D:\Project\garmin_connect\pulse`. The decompiled original app used as the protocol reference is in
`D:\Project\garmin_connect\decompiled`.

## Modules

| Module | Role |
| --- | --- |
| `app` | Application class, navigation, main activity, background sync worker, live-link service, notification listener, boot receiver |
| `core:model` | Plain data types (daily summary, workouts, watch menu rows, preferences, phone notification) |
| `core:data` | Repositories, FIT-backed metrics, imports and exports, DataStore preferences |
| `core:watch` | Everything about the watch: BLE transport, GFDI protocol, FIT parsing, settings menu, notifications |
| `core:designsystem` | Theme, shared components (cards, rings, settings rows), formatting helpers |
| `feature:home`, `calendar`, `training`, `metrics`, `device`, `settings` | The screens |

## Connection to the watch

- Multi-link BLE transport with COBS framing and CRC16, registering on the Garmin GFDI service. When the standard
  characteristic pair is already owned it switches to the owner pair (status "already in use").
- Full handshake: device information, configuration (all capabilities advertised), compressed message types,
  current-time requests, supported file types.
- File sync: reads the watch's file directory, downloads only files not yet stored, and keeps the raw FIT files on the
  phone. Each sync reports how many files were new and how many were already saved.
- An always-on "live link" (foreground service, connected-device type) keeps one connection open so notifications and
  the settings menu are instant. It restarts after a reboot or an app update and when Android starts the notification
  listener. Reconnection follows the original's rules (see below).
- The app tells the watch it is in the foreground after connecting, which is what makes the watch subscribe to
  notifications.
- Optional phone alerts when the watch disconnects and reconnects (switch in Settings, App tab).
- Reconnection follows the original's BleConnection/SingleShotConnection rules: a bonded watch the phone is not
  connected to is left to the system (autoConnect, 90 s per attempt); a watch the phone already holds a link to, or one
  that is not bonded, is connected directly (30 s). Three direct timeouts in a row switch to autoConnect. Service
  discovery waits 15 s, any connect status other than success fails the attempt, and a link is closed by disconnecting,
  waiting 1.5 s while Bluetooth is on, refreshing the GATT cache and then closing. Every ended attempt is followed by a
  new one after 450 ms plus up to 250 ms of jitter, with no growing pause. The one addition is a guard that pauses 30 s
  after eight attempts in a row that fail within two seconds. A lost pairing key (KEY_MISSING) ends the link, and while
  the watch is not bonded nothing is tried until a bond change is reported. The live link waits for the connection lock
  when a sync or menu session holds it.
- Bluetooth switched off: the link is ended at once (the system does not always report it) and nothing is tried until
  Bluetooth is back on, then it connects within about a second. A receiver also restarts the service when the watch
  connects to the phone while the service is not running.
- A dead Bluetooth binder (the phone's Bluetooth service restarted under an open link) is treated as a lost link, and
  a sync that hits it reconnects and retries. Every Bluetooth call in the link wrapper is guarded.
- All writes of one GFDI message are atomic. Before this, two replies sent at the same time interleaved their Bluetooth
  pieces and the watch rejected them with length and CRC errors (statuses 5 and 4).
- The watch can ask for a sync (GFDI message 5037); the app acknowledges it and syncs over the live link.
- The always-on link runs whenever auto sync or notification forwarding is on, so the 3-minute foreground sync and the
  15-minute background sync reuse one connection instead of opening and closing one each time (which made the watch show
  the phone dropping every few minutes).
- Companion device registration was tried and removed. The original registers the watch with Android's companion device
  manager once, during first pairing; for a watch paired long ago Android's picker lists nothing and asking the user to
  go through it was wrong. Reliability comes from the always-on link, the Bluetooth state receiver and the watch-connect
  receiver instead.
- Before reading the file directory the app sends the directory filter message (5007, no filter), as the original does.
  Files that another app has already synced and the watch has deleted cannot be recovered from the watch.

## Data from the watch (real, not estimated)

Parsed from FIT monitoring and activity files:

- Steps, distance, active calories, floors, resting-calorie rate, heart-rate samples, resting heart rate (the watch's own
  measured value from the monitoring_hr_data message, with an estimate from the lowest heart-rate samples as fallback).
- Sleep, HRV and the readiness score are deliberately not part of the app: their files are not downloaded and the
  readiness card and tiles were removed.
- Fitness age: the original does not calculate it and does not send it to the watch. The watch works it out itself and
  raises an alert when it changes (limited UI service, Smart field 86; alert type 13 = fitness age, 14 = VO2 max, with a
  number); the original only shows a notification and fetches the figures from Garmin's servers. This app keeps the
  number from those alerts when it looks like a real age (14 to 95) or VO2 value (10 to 90) and logs anything else
  ("Watch alert: type, data") so its meaning can be confirmed. Until the first alert arrives, fitness age and VO2 max
  come from imports. The watch's "Metrics" files are downloaded and, with one sample of each other unknown file type,
  described in the log ("Metrics file", "Unused file type") so their fields can be mapped when they appear.
- Stress and body battery, respiration, pulse ox.
- Intensity minutes (moderate plus twice the vigorous minutes, summed since Monday, against a 150-minute goal).
- Activities: summary, laps, per-record series, GPS route, training effect, with the route drawn on the workout screen.
  The detail figures (best pace, average and max cadence, stride length, vertical ratio, vertical oscillation, ground
  contact time, average and max power, descent, lap count) are read straight from the watch's activity file. Each
  session field was matched against the same run's row in Garmin's Activities.csv across 13 runs before it was used:
  cadence is field 18 (plus the fractional part in field 92) and field 19 times two, power 20 and 21, descent 23, laps
  26, vertical oscillation 89 and vertical ratio 132 (both over 100), ground contact time 91 (over 10), stride length
  134 (over 10,000), best pace from the maximum speed in field 125. The CSV still fills in anything the file lacks.
  Not read yet: body battery drop (needs the battery series over the run), normalized power, the files' time-in-zone
  and physiological-metrics messages, and floors (no field in the daily monitoring files carries them).

Daily goals (steps, floors) follow the adaptive goals Garmin set, taken from the user's exports.

## Imports (one file only)

One bundled text file is imported from Settings, App tab. Sections are introduced by `#### name` lines:
`activities`, `resting_hr`, `fitness_age`, `vo2max`, `steps`, `floors`, `weight`, `stress`. Imported history fills the
calendar, trends, records and performance cards when the watch no longer has those days. Backup and restore of manual
workouts and preferences is a zip export and import.

## Screens

- **Home:** daily movement card (steps, distance, floors as three icons beside nested rings), metric tiles the user can
  choose and reorder (steps, distance, floors, calories, resting heart rate, stress, body battery, fitness age,
  respiration, pulse ox, weight, hydration, VO2 max, intensity minutes), training load for the week, last workout.
  Weight and water are entered by hand.
- **Calendar:** month view with steps against the goal that applied on that day, stress, and workouts.
- **Training:** workout list with filters, workout detail with charts, zones, laps and route, a log-workout screen
  (Run, Walk, Ride, Strength, Cardio, Hike, Swim, Yoga, HIIT, Rowing, Elliptical, Other), personal records (distance
  records appear when the user has done those distances), and a performance tab with training status, fitness age,
  lactate threshold, VO2 max and race predictions (Riegel-style, tuned against Garmin's figures).
- **Metrics:** seven-day trends for steps, floors, heart rate, stress and body battery.
- **Settings, App tab:** notifications (forward to watch, choose apps with a select-all/deselect-all button,
  notification access, connection alerts), weather location (typed city or the watch's position), appearance (theme,
  wallpaper colours, language, units), backup and import.
- **Settings, Watch tab:** watch card with the watch's own picture, sync now, automatic sync, add or switch watch,
  courses and workouts on the watch.

## The watch's own settings menu

The same menu as on the watch, read and changed live over the realtime-settings protobuf service
(`GDIRealtimeSettings`, field 42 of the Smart envelope):

- Pages, toggles, actions with confirmations, sliders, single and multiple selection, time and time-of-day pickers,
  float and integer pickers, integer input, text input, battery rows.
- Reorderable lists (Edit apps, Controls, Glances, pinned activities): move up and down, remove with the watch's
  confirmation, add from the Available list. Moves send only the new position; adds and removes send only the delete
  flag, exactly as the original does.
- Find my watch (GDI FindMyWatch, Smart field 12) with a start and stop button.
- ECG app status and enable request (GDI SaMD ECG service, Smart field 39). The status query works; the enable request
  is sent with an empty ID because the original takes that ID from Garmin's servers. The watch accepted it.
- Rows that only make sense with a Garmin account or the phone's cloud (Garmin Pay, text responses setup, preferred
  tracker, help, accessories, Connect IQ store) are hidden; device-only rows show as "On the watch".
- Page layouts are cached and requests are pipelined, so pages open quickly.

## Phone notifications on the watch

- A notification listener forwards notifications through the watch's ANCS-like notification service
  (events 5033, control 5034, data 5035, subscription 5036).
- Per-app choice in Settings, App tab; ongoing items, group summaries, progress bars and short-lived confirmations
  (such as "Deleted, Undo") are skipped. Messaging-style notifications use the newest message's sender and text.
- Actions follow the original's layout: the full action list is sent (attribute 0x7f: position, flags for input,
  positive, negative, and title, honouring the watch's limits), including reply actions that take typed text when the
  watch can type. The watch's choice (command 0x80, with optional typed text) fires the action on the phone, filling
  the reply field of the notification. The conversation id (the notification's shortcut id) is sent too. The
  nine-byte announcement carries the feature flags for media and Android actions. Not yet exercised with a real reply
  from the watch.
- Quick-reply lists: the watch's request for its canned replies is answered with a fixed English set.
- App identity: store-build variants (Telegram web build, WhatsApp Business) are announced under the store package name
  so the watch shows the right built-in icon.
- Pictures: each notification announces whether it has media (the nine-byte notification source with feature flags);
  the watch's media request is answered and the image is served in 320-byte chunks over the data-transfer service
  (Smart fields 49 and 7). Only real photos are sent (big picture, picture icon, or the image attached to the newest
  message); avatars and logos are left out because the watch draws every picture below the text and makes it tappable.
  Telegram keeps received photos in its private storage, so a photo is only found when the app has the photo
  permission and Telegram saved it to the gallery.

## What the original's permissions are used for (built the same way)

Each was read from the original's code first; none is requested without a feature behind it.

- **Find my phone** (no permission to ask for): the watch sends GFDI message 5039 (seconds to keep going) or 5040
  (cancel). The phone acknowledges, then plays the alarm sound at full alarm volume, vibrates one second on and 0.6 off,
  blinks the flashlight and shows a notification whose tap stops it; everything ends after the time or on cancel.
- **Text replies** (SEND_SMS, asked from Settings, App tab): the watch's request to send a text (SMS service, Smart field
  16: receiver number, message) is answered like the original: the text goes out through the phone's SMS service,
  split into parts when long, and the answer is success, or a generic error when the number or text is missing.
- **Calendar** (READ_CALENDAR, asked from Settings, App tab): the watch's calendar events request (Smart field 1: start
  and end in seconds since 1970, which details to include, text length limits, a maximum number of events) is answered
  with the status OK and the events read from Android's calendar instances, earliest first and trimmed to the limits.
- **Location**: in the original it serves the Bluetooth scan on Android 11 and older and the phone-position option of
  the old weather message (5014). This watch gets weather through the web relay with its own position, so no location
  permission is asked for.
- The other ordinary permissions of the original (network and Wi-Fi state, vibration, wake lock, exact alarms, the app
  list, the companion-device group) are declared. Contacts, call log, phone state and answering calls, camera,
  microphone and Health Connect are not asked for; nothing here uses them yet.

## Web requests for the watch (weather, GPS satellite data)

The watch has no internet of its own. It asks the phone to fetch web addresses for it, through the Connect IQ HTTP
service of the Smart envelope (field 2, raw resource request 5, response 6). The app does what the original does:

- It makes the request exactly as the watch wrote it, headers included. The watch's own `Authorization` header carries
  the Garmin login it was set up with, so the app needs no sign-in of its own, and it never reads, stores or logs that
  token (only host and path are logged).
- Only `https` addresses on `garmin.com` are relayed.
- The answer goes back with the server's response headers (the watch needs `Content-Encoding: gzip` to read
  compressed bodies). Small answers go in the response; when the watch sets "use data transfer" the body is offered
  through the shared data-transfer store and the watch pulls it in chunks. Long answers are sent as several protobuf
  pieces, one reply at a time, each waiting for the watch's acknowledgement.
- This delivers the watch's weather (Garmin's current, daily and hourly forecast), its GPS satellite data (the file the
  watch needs to find GPS quickly before a run), the app library, LiveTrack settings, contacts and images. Weather
  and the run GPS lock were confirmed working on the watch.

OpenWeather is also wired as a fallback source: the app can send weather as FIT `weather_conditions` records (messages
5011 and 5012), answering the watch's weather request (5014) and pushing when the link comes up and every 30 minutes. It
needs the key in `local.properties` as `openweather.key=...` (not in version control). The place comes from Settings,
App tab, Weather location: a typed city (looked up with OpenWeather's geocoding) or, when empty, the position the watch
reports. With the Garmin relay working, the watch uses Garmin's own weather; the OpenWeather path was accepted by the
watch (status 0) but never showed on its widget, so treat it as a fallback only.

## Look and feel

- Material 3 with a dark teal palette, optional wallpaper colours, English strings, per-app locale.
- App name GPulse. The launcher icon is the ring-and-dot rotated into a G; the system start screen and status-bar
  notification icon use the same G.

## Known limits and open items

- Not available without Garmin's servers: Garmin Pay, text-reply setup, Connect IQ store, music provider setup,
  training readiness, recovery time, HRV and sleep (the watch lists no sleep or HRV files right now). These were
  deliberately left out or dropped.
- ECG recordings are made on the watch; the app does not yet read ECG files. ECG readings from a feature Garmin has not
  cleared in the user's region are not validated for medical use.
- Notification replies sent from the watch (typed or chosen) are built to the original's layout but not yet tried
  with a real reply. The original's per-app status exchange (installed apps and blocked or allowed) is not built.
- The configuration message still advertises every capability, which is more than the app supports; narrowing it to the
  original's list is an open item.
- The weather and satellite requests depend on the Garmin login stored on the watch staying valid. If it expires, the
  relay would pass back Garmin's refusal (the log shows the status code).
- Time shown on the sync card follows the app language.

## Development notes

- Build: `.\gradlew.bat :app:assembleDebug` from the `pulse` folder, run through the terminal tool; install over
  wireless adb with `adb install -r app\build\outputs\apk\debug\app-debug.apk`.
- Logs: tag `PulseWatch` (`adb logcat -s PulseWatch:V`); the phone's buffer is small, so redirect to a file.
- The watch-protocol definitions were extracted from the original app's compiled descriptors; scratch tools live in the
  session scratchpad, not in the repository.
