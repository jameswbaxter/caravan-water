---
id: CW-DR-0002
title: "Reset writes only the used counter, and always asks first"
status: current
status_since: 2026-12-23
summary: "\"Tank refilled\" sends one write, C7 = 0, after a confirmation. It does not rewrite the unit or the tank capacity the way eFlow's settings screen does."
last_verified: 2026-12-23
relations:
  traces_to:
    - CW-SPEC-eflow-ble-protocol
---

# Reset writes only the used counter, and always asks first

## Context

After a refill, water remaining must return to the size of the tank. The meter computes nothing itself: it reports a capacity (`C3`) and a volume used since the last reset (`C7`), and a client subtracts one from the other ([CW-SPEC-eflow-ble-protocol](../specifications/eflow-ble-protocol.md)).

eFlow's "save tank settings" sends three writes: the pulse constant (`C2`), the used counter set to 0 (`C7`) and the capacity (`C3`). Rewriting `C2` with the wrong constant changes how the meter converts pulses to volume, and rewriting `C3` with the wrong value changes the tank size.

A reset cannot be undone. The meter keeps no history, so the used volume it forgets is gone.

## Decision

- "Tank refilled", in the app and on every widget, sends exactly one write: `C7` with data `00000000`. It then reads the meter again and stores that reading.
- The app shows a confirmation first, naming the target ("Reset to 200 L?") and the volume it forgets. A widget's reset button opens the same confirmation as a dialog over the home screen.
- The reset runs as a WorkManager job (`MeterWork.resetNow`, policy `REPLACE`), so it finishes when the confirmation closes or the app leaves the screen.
- A failed reset is not retried in the background. The error shows in the app and on the widgets, and the person resets again.

## Consequences

- A refill never changes the tank size or the unit. Changing those still needs eFlow, or a `C2` or `C3` write from [`eflow.py`](../../eflow.py) (`set-capacity`).
- Resetting is safe to repeat: a second `C7 = 0` has the same result as the first.
- A reset that fails out of range leaves the meter unchanged, which is safer than a reset that applies later without the person knowing.
