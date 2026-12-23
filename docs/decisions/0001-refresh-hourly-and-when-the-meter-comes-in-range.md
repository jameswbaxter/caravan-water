---
id: CW-DR-0001
title: "Refresh hourly in the background, and when the meter comes in range"
status: current
status_since: 2026-12-23
summary: "The app reads the meter from an hourly WorkManager job and from a companion-device presence callback, limited to one read per 15 minutes, instead of keeping a connection open or reading only when the app is open."
last_verified: 2026-12-23
relations:
  traces_to:
    - CW-SPEC-eflow-ble-protocol
---

# Refresh hourly in the background, and when the meter comes in range

## Context

Widgets are useful only if their reading is recent. Android redraws a widget only when its app pushes new content, and the meter has no way to push a reading to the phone: a client must connect, ask and disconnect.

Constraints:

- The meter accepts one connection at a time ([CW-SPEC-eflow-ble-protocol](../specifications/eflow-ble-protocol.md)). A client that stays connected locks out every other phone and the eFlow app.
- The meter runs on its own battery, so every connection costs it some charge.
- Android restricts background Bluetooth scanning. Connecting to a device whose address is already known is not restricted, and needs only `BLUETOOTH_CONNECT`.
- WorkManager's shortest periodic interval is 15 minutes. In Doze, Android defers periodic work to maintenance windows.
- The phone often sits at the edge of the meter's range. There the companion-device service reports the meter appearing and disappearing about every 20 seconds.

The alternatives were: keep a connection open in a foreground service, read only when the app opens, or poll on a schedule.

## Decision

- An hourly periodic WorkManager job (`MeterWork.scheduleHourly`, unique name `hourly-refresh`, policy `KEEP`) connects to the stored address, reads `C3`, `C7`, `C2` and `C8`, stores the reading, redraws the widgets and disconnects.
- The meter is paired through `CompanionDeviceManager`, and the app observes its presence. `MeterPresenceService.onDeviceAppeared` starts a refresh when the meter comes in range, but only if the last attempt is more than 15 minutes old, or more than 2 minutes old after a failed attempt.
- Opening the app refreshes when the reading is more than 2 minutes old. Tapping a widget refreshes at once.
- Every path goes through `MeterRepository`, which holds a process-wide lock, so two reads never overlap.

## Consequences

- A widget shows a reading that is at most about an hour old while the phone is near the caravan. In Doze the hourly job can run late, so the age is not exact.
- Away from the caravan, reads fail. The widget keeps the last reading, turns grey and shows its time, and the next successful read clears that state.
- The meter is connected for a few seconds an hour, so other clients, including eFlow, can still reach it.
- Presence observing needs the companion pairing flow. A meter added by typing its address gets hourly refreshes but no arrival refresh.
- The 15-minute limit prevents the edge-of-range flicker from reconnecting every 20 seconds. Without it the app would hold the meter almost continuously and run down its battery.
