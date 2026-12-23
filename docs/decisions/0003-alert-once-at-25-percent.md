---
id: CW-DR-0003
title: "Alert once when the tank reaches 25%, and re-arm above it"
status: current
status_since: 2026-12-23
summary: "One notification fires when a read finds 25% or less of the tank left. It does not repeat on later reads, and it re-arms once a read finds more than 25%."
last_verified: 2026-12-23
relations:
  traces_to:
    - CW-DR-0001
---

# Alert once when the tank reaches 25%, and re-arm above it

## Context

The app reads the meter about once an hour ([CW-DR-0001](0001-refresh-hourly-and-when-the-meter-comes-in-range.md)). A low-water warning that fires on every low read repeats every hour until the tank is refilled, and a person learns to dismiss it unread.

"At 25%" must include exactly 25%: 50 L of a 200 L tank is low. A rounded percentage hides that boundary, because 24.5% rounds to 25%.

## Decision

- A reading is low when `remaining × 100 ≤ capacity × 25`, computed on whole litres without rounding (`Reading.isLow`). Consumption-only meters (capacity 999999) are never low.
- After each successful read, `LowWaterAlert.check` takes one of three actions:
  - the reading is low and no alert has fired: post the notification and record that it fired
  - the reading is low and the alert has fired: do nothing
  - the reading is not low and the alert has fired: clear the record and remove the notification
- The notification sits on its own channel, "Low water", so it can be silenced or changed in Android's settings without touching other notifications.
- If notifications are not allowed, the record stays clear, so the alert fires on the first read after they are allowed.

## Consequences

- One notification per drop below 25%. A refill and reset re-arm it.
- The same rule colours the app and the widgets orange, so the notification, the banner and the widgets always agree.
- A drop from 26% to 10% between two hourly reads gives one notification at 10%, not one at 25%. The hourly read rate limits how close to 25% the alert fires.
