# MSP Metro Transit App and Widget

A lightweight Android app and home-screen widget for real-time Metro Transit (Minneapolis–St. Paul) departures, built on the public [NexTrip v2 API](https://svc.metrotransit.org/swagger/index.html). The API needs no key.

## Features
- **Saved stops**: browse line → direction → stop, or type the stop number shown on the sign. You can rename or delete saved stops.
- **Live times**: a `●` marks a time from live GPS tracking. Times without it are scheduled. Open screens refresh every 30 s, and you can pull down to refresh.
- **Service alerts** appear on a stop's detail screen.
- **Widget**: each widget shows one saved stop, with its next departures as clock times. Tap `↻` to refresh. The widget also refreshes in the background about every 15 minutes, which is the shortest interval Android allows. Tap the title to open the app. To switch a widget to another stop, long-press it and choose reconfigure.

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
- `.../ui`: Compose screens (favorites, add stop, departures)
- `.../widget`: Glance widget, its config screen, the refresh action, and the WorkManager job
