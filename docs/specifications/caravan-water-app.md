---
id: CW-SPEC-caravan-water-app
title: "Caravan Water Android app"
status: current
status_since: 2026-12-23
summary: "What the Caravan Water app shows and does: the main screen, the four home-screen widgets, when it reads the meter, the reset after a refill, the low-water alert, and what it stores."
last_verified: 2026-12-23
relations:
  traces_to:
    - CW-SPEC-eflow-ble-protocol
    - CW-DR-0001
    - CW-DR-0002
    - CW-DR-0003
    - CW-DR-0004
---

# Caravan Water Android app

## Scope

Caravan Water (`caravan.water`) replaces the eFlow app for one caravan with one fresh-water tank and one eFlow meter. It runs on Android 12 (API 31) and later. It speaks the protocol in [CW-SPEC-eflow-ble-protocol](eflow-ble-protocol.md). The source is under [`android/`](../../android/).

It reads water left, tank capacity, volume used and meter battery, resets the used counter after a refill, and shows the water used each day. It does not change the tank capacity or the unit, or talk to more than one meter.

## Behavior

### Pairing

- On first launch the app asks for `BLUETOOTH_CONNECT` and, on Android 13 and later, `POST_NOTIFICATIONS`.
- **Find my meter** opens Android's companion-device dialog, filtered to manufacturer ID 0xACBC. Choosing the meter stores its address and starts presence observing.
- **Enter its address instead** stores a typed address. That meter gets every refresh except the one on arrival ([CW-DR-0001](../decisions/0001-refresh-hourly-and-when-the-meter-comes-in-range.md)).
- **Change meter**, in the main screen's menu, forgets the stored meter and its reading.

### Main screen

- Water left, large, with the unit; the tank capacity and percentage; a tank drawing filled to the percentage.
- Volume used since the last reset, and meter battery (Good, OK or Low).
- A status chip: "Updated 14:05", "Updating…", "Resetting…", or "Not reachable · last read 14:05" with the error below it.
- At 25% or less the number and tank turn orange and a banner says "25% or less left. Time to find water."
- **Tank refilled** opens a confirmation sheet. **Reset** starts the reset ([CW-DR-0002](../decisions/0002-reset-writes-only-the-used-counter.md)).

![The Water tab at 36% and at 19%, and the History tab](../images/screens.png)

### History tab

- A bottom bar switches between **Water** and **History**.
- The headline is the average water used per day over the last 7 days, and how many days the water left lasts at that rate.
- A bar chart shows the last 14 days, one bar per day. Tapping a bar names its day and its litres. The highest day and today carry their value.
- A list below gives the same 14 days as numbers, newest first. A day with no reading says "no reading"; the average leaves it out.
- Daily usage comes from the used counter, not from water left ([CW-DR-0004](../decisions/0004-daily-usage-from-the-used-counter.md)).

### Widgets

| Widget | Default size | Shows | Reset control |
|--------|--------------|-------|---------------|
| Small  | 2×1 | water left, level bar | round drop button |
| Strip  | 4×1, resizes to 3×1 | water left, "of 200 L · 36%", "Updated 14:05", level bar | round drop button |
| Square | 2×2 | label, water left, "of 200 L · 36%", level bar | round drop button |
| Wide   | 4×2 | tank drawing, water left, capacity, used, time | "Tank refilled" button |

- Tapping a widget's reading refreshes at once. Tapping its label opens the app.
- Each reset control opens the reset confirmation as a dialog over the home screen.
- At 25% or less a widget turns orange. After a failed read it turns grey and shows the time of the last good reading with "no signal".
- With no meter paired, a widget says "Open app to pair" and opens the app when tapped.
![All four widgets, one of them below 25%](../images/widgets.png)

- Widgets are RemoteViews layouts, which allow only some view classes. `Space` is not one of them, so the layouts use empty `FrameLayout`s as spacers.

### When the app reads the meter

- Every hour, from WorkManager.
- When the paired meter comes in range, at most once per 15 minutes, or per 2 minutes after a failed attempt.
- When the app opens and the reading is more than 2 minutes old.
- When a widget's reading or the main screen's refresh button is tapped.

Each read connects, enables notifications on `FFF4`, sends `C3`, `C7`, `C2` and `C8` one at a time, and disconnects. One attempt has a 20-second connection timeout and a 5-second timeout per command. A failed attempt is retried twice, 2 seconds apart.

### Low-water alert

One notification, "Low water: 50 L left", fires when a read finds 25% or less, and re-arms when a read finds more ([CW-DR-0003](../decisions/0003-alert-once-at-25-percent.md)). Tapping it opens the app.

### Stored data

- `shared_prefs/meter.xml`: meter address, capacity, used, battery raw value, unit, time of the last reading, and the last error with its time.
- `shared_prefs/alerts.xml`: whether the low-water alert has fired for the current drop.
- `files/readings.csv`: one line per successful read, `epoch-ms,used`, kept for 120 days. The History tab is computed from it.
- Nothing leaves the phone. The app has no internet permission.
