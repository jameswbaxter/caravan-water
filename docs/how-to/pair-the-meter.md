---
id: CW-HOW-pair-the-meter
title: "Pair the meter and add the widgets"
status: current
status_since: 2026-12-23
summary: "Pair the eFlow meter with Caravan Water through Android's companion dialog, add a widget, and check that the app reads the meter."
last_verified: 2026-12-23
---

# Pair the meter and add the widgets

## Before you start

- Caravan Water is installed ([build and install the app](build-and-install-the-app.md)).
- The phone is within Bluetooth range of the meter.
- eFlow is closed, and force-stopped if it runs in the background. The meter accepts one connection at a time and does not advertise while eFlow holds it.

## Steps

1. Open **Caravan Water** and allow Bluetooth and notifications when Android asks.
2. Tap **Find my meter**. Android's dialog lists meters by name. Choose yours, for example **My Caravan**.
3. If the dialog finds nothing, tap **Enter its address instead** and type the meter's address, for example `AA:BB:CC:DD:EE:FF`. `python3 eflow.py scan` on a computer near the meter prints it ([read the meter from a computer](read-the-meter-from-a-computer.md)).
4. Long-press the home screen, tap **Widgets**, find **Caravan Water**, and drag a widget onto the home screen. Four sizes are available: small (2×1), strip (4×1), square (2×2) and wide (4×2).

## How to know it worked

- The main screen shows water left and a green "Updated" chip with the time of the reading.
- The widget shows the same number.
- Tapping the widget's reading shows "Updating…" and then a new time.
- `adb shell dumpsys companiondevice | grep caravan.water` lists an association for the meter's address. Only a meter paired in step 2 has one, and only that meter gets a refresh when the phone comes back in range.
