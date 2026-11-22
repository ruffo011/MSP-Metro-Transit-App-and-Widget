# MSP Metro Transit App and Widget

A lightweight Android app for real-time Metro Transit (Minneapolis–St. Paul) departures, built on the public [NexTrip v2 API](https://svc.metrotransit.org/swagger/index.html). The API needs no key.

## Features
- **Browse**: pick line → direction → stop (every stop, from the Schedule API, since NexTrip only lists timepoints), or type the stop number shown on the sign, to see departures without saving anything. Tap ♡ to save the stop.
- **Saved**: your saved stops, each showing its next 3 departures. You can pull down to refresh, and rename or delete a stop from its ⋮ menu.
- **Live times**: a `●` marks a time from live GPS tracking. Times without it are scheduled. Open screens refresh every 30 s.
- **Service alerts** appear on a stop's detail screen.
- **Trip tracking**: tap any departure to follow that specific bus or train.
  - An ongoing notification shows its current time with a countdown, and how far it has moved since you started tracking.
  - When the time shifts by your chosen amount (1+ min either way, 2+ min, or earlier only), a separate alert buzzes. You also get an alert if the trip disappears from the feed early, which may mean it was cancelled.
  - On Android 16+, a status bar chip shows the time until it arrives or its arrival time (choose in the track dialog or switch from the notification).
  - Tracking checks every 30 s and stops by itself once the trip departs. You can also stop it from the notification or the in-app banner.
  - NexTrip doesn't report the original schedule once a trip goes live, so changes are measured from the time shown when you started tracking.

## Build
Requires Android Studio, which provides the JDK and the Android SDK.

From Android Studio, open this folder and click Run.

From the command line on Windows (PowerShell):

```powershell
$env:JAVA_HOME = "C:\Program Files\Android\Android Studio\jbr"
.\gradlew.bat assembleDebug
adb install -r app\build\outputs\apk\debug\app-debug.apk
```

If Gradle can't find the SDK, create `local.properties` with `sdk.dir=C:\\Users\\<you>\\AppData\\Local\\Android\\Sdk`.

## Layout
- `app/src/main/java/com/peter/metrotransit/data`: NexTrip client, models, and the DataStore-backed favorites store
- `.../ui`: Compose screens (Saved, Browse, departures), the track dialog and the tracking banner
- `.../tracking`: the foreground service that polls a tracked trip, its notifications, and the pure `evaluate()` change logic (unit tested in `app/src/test`)

Run the unit tests with `.\gradlew.bat testDebugUnitTest`.
