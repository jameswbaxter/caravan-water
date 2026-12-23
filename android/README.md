# Caravan Water: Android app

The Kotlin source of the app. The documentation lives in [`../docs`](../docs):

- [What the app does](../docs/specifications/caravan-water-app.md)
- [Build and install it](../docs/how-to/build-and-install-the-app.md)
- [Pair the meter and add the widgets](../docs/how-to/pair-the-meter.md)
- [The meter's protocol](../docs/specifications/eflow-ble-protocol.md)

## Where things are

| Path under `app/src/main/java/caravan/water/` | What it holds |
|---|---|
| `meter/Eflow.kt` | frames, checksum and reply decoding (unit tested in `app/src/test`) |
| `meter/MeterClient.kt` | coroutine GATT client: one operation at a time, 3 attempts |
| `meter/MeterRepository.kt` | process-wide lock; updates stored state, widgets and the alert |
| `meter/MeterStore.kt` | last reading and error, in SharedPreferences |
| `meter/MeterWork.kt` | the hourly job, refresh-now and reset jobs |
| `meter/Companion.kt` | presence service: refresh when the meter comes in range |
| `meter/LowWaterAlert.kt` | the once-per-drop 25% notification |
| `widget/Widgets.kt` | the four widgets (RemoteViews) |
| `meter/Usage.kt` | the reading log and the daily-usage maths (unit tested) |
| `ui/` | Compose screens (Water, History), and the reset dialog the widgets open |

```sh
echo "sdk.dir=$HOME/Android/Sdk" > local.properties
JAVA_HOME=$(ls -d ~/.jdks/jdk-21*) ./gradlew testDebugUnitTest assembleDebug
```
