# Caravan Water (Android)

A small replacement for the eFlow app: it shows how much fresh water is left, has
three home-screen widgets, and lets you reset the meter after a refill.
The protocol is described in [../PROTOCOL.md](../PROTOCOL.md).

## What it does

- **Main screen:** water left, % of tank, litres used since the last refill,
  and meter battery. **Tank refilled** asks you to confirm, then sets the
  meter's used counter to 0.
- **Widgets:** small (2×1), square (2×2) and wide (4×2). Tap the reading to
  refresh it, tap the drop or **Tank refilled** to reset (it asks first).
  Low water (<25%) turns orange; if the last attempt failed the widget turns
  grey and says when it last read the meter.
- **Background updates:**
  - a WorkManager job every hour; Android may run it late while the phone
    sits idle (Doze)
  - a companion-device presence service that refreshes when the phone comes
    back in range of the meter (only if you paired with **Find my meter**)
  - opening the app also refreshes if the reading is over 2 minutes old

The meter takes one connection at a time: force-stop the old eFlow app.

## Build and install

Needs JDK 17+ (21 used here) and the Android SDK (platform 35).

```sh
echo "sdk.dir=$HOME/Android/Sdk" > local.properties
JAVA_HOME=/usr/lib/jvm/java-21-openjdk-amd64 ./gradlew testDebugUnitTest assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

## Layout

- `meter/Eflow.kt`: frames, checksum, decoding (unit tested in `src/test`)
- `meter/MeterClient.kt`: coroutine GATT client; one operation at a time, retried 3×
- `meter/MeterRepository.kt`: process-wide lock, updates the stored state and widgets
- `meter/MeterWork.kt`: hourly job, refresh-now and reset jobs
- `meter/Companion.kt`: presence service (wakes when the meter is in range)
- `widget/Widgets.kt`: the three widgets (RemoteViews)
- `ui/`: the Compose screens and the widget's reset confirm dialog
