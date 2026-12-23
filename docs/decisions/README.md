<!-- headwater:generated shelf_index. `headwater generate` writes this file, and `headwater generate --check` holds it. Edit the corpus, not this file. -->

# Decision records

The documents on this shelf, in the reading order this corpus derives.

- [Refresh hourly in the background, and when the meter comes in range](0001-refresh-hourly-and-when-the-meter-comes-in-range.md) — The app reads the meter from an hourly WorkManager job and from a companion-device presence callback, limited to one read per 15 minutes, instead of keeping a connection open or reading only when the app is open.
- [Reset writes only the used counter, and always asks first](0002-reset-writes-only-the-used-counter.md) — "Tank refilled" sends one write, C7 = 0, after a confirmation. It does not rewrite the unit or the tank capacity the way eFlow's settings screen does.
- [Alert once when the tank reaches 25%, and re-arm above it](0003-alert-once-at-25-percent.md) — One notification fires when a read finds 25% or less of the tank left. It does not repeat on later reads, and it re-arms once a read finds more than 25%.
- [Daily usage comes from rises in the used counter, logged on the phone](0004-daily-usage-from-the-used-counter.md) — The History tab adds up the rises of the meter's used counter between the app's own reads, per local day. A counter that falls was reset, and only its new value counts. The meter keeps no history, so the phone logs each read.
