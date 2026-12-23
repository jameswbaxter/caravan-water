---
id: CW-DR-0004
title: "Daily usage comes from rises in the used counter, logged on the phone"
status: current
status_since: 2026-12-23
summary: "The History tab adds up the rises of the meter's used counter between the app's own reads, per local day. A counter that falls was reset, and only its new value counts. The meter keeps no history, so the phone logs each read."
last_verified: 2026-12-23
relations:
  traces_to:
    - CW-SPEC-eflow-ble-protocol
    - CW-DR-0001
    - CW-DR-0002
---

# Daily usage comes from rises in the used counter, logged on the phone

## Context

The meter reports two totals and no history: the tank capacity (`C3`) and the volume used since the last reset (`C7`) ([CW-SPEC-eflow-ble-protocol](../specifications/eflow-ble-protocol.md)). Daily usage therefore has to be built from readings the phone takes itself, about one an hour ([CW-DR-0001](0001-refresh-hourly-and-when-the-meter-comes-in-range.md)).

Two readings can be compared by water left or by the used counter. Water left rises by up to the whole tank at a refill, so a difference of water left mixes water drawn with water added. The used counter only rises while water is drawn, and falls to 0 only when "Tank refilled" resets it ([CW-DR-0002](0002-reset-writes-only-the-used-counter.md)).

## Decision

- Each successful read appends one line, the time and the used counter, to `files/readings.csv` on the phone. Lines older than 120 days are dropped.
- Between two consecutive reads, the water used is the rise of the counter. When the counter fell, a reset happened in between, and the water used is the new counter value: what the meter has counted since the reset.
- Each amount counts on the local date of the later read. Water used overnight, while the phone was out of range, lands on the morning's first read.
- A day with no read shows "no reading", not 0 L, and the 7-day average leaves it out.

## Consequences

- History starts on the day this version is installed. eFlow's records are not imported.
- Water drawn between a reset and the last read before it is lost. At hourly reads that is at most one hour's use.
- A day split across a gap in readings is approximate: usage is placed on the day of the read that measured it.
- Nothing leaves the phone. Uninstalling the app or clearing its data deletes the history.
