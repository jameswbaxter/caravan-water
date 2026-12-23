---
id: CW-SPEC-eflow-ble-protocol
title: "eFlow water meter Bluetooth protocol"
status: current
status_since: 2026-12-22
summary: "How the Topargee H2F-BT / eFlow water meter is found, connected and read over Bluetooth LE: GATT layout, the 20-byte frame, the command table and how to decode each reply."
last_verified: 2026-12-23
---

# eFlow water meter Bluetooth protocol

## Scope

This page describes the Bluetooth LE protocol of the Topargee H2F-BT in-line water meter, which the eFlow Android app (`src.filter.eFlow`, by Savant Electronics) talks to. The protocol was reverse engineered from eFlow 2.3.36 (versionCode 44) with jadx 1.5.7, and checked against a real H22 meter on 2026-12-22 and 2026-12-23.

The relevant eFlow classes are `CloudParameter` (UUIDs, command strings, checksum), `BluetoothLeService` (writes), `Waterside` (reply decoding) and `BluetoothScan` (discovery).

Both clients in this repository implement it: [`eflow.py`](../../eflow.py) and [`Eflow.kt`](../../android/app/src/main/java/caravan/water/meter/Eflow.kt).

## Behavior

### Discovery

- The meter advertises manufacturer-specific data with company ID **0xACBC** (44220) and an empty payload. eFlow accepts any device that carries it.
- An advertised service UUID of **0xAAAA** marks a configured meter. Any other UUID marks a new one.
- The device name is user-settable (command `C0`). A meter can be given any name, for example "My Caravan".
- The meter accepts one connection at a time and advertises only while nothing is connected to it. A phone that runs eFlow in the background holds the connection, so another client sees nothing until eFlow is force-stopped.

### GATT layout

| Role            | UUID   | Notes                    |
|-----------------|--------|--------------------------|
| Service         | `FFF0` |                          |
| Command (write) | `FFF1` | write with response      |
| Reply (notify)  | `FFF4` | enable CCCD `2902` first |

All four are 16-bit UUIDs on the Bluetooth base UUID, `0000xxxx-0000-1000-8000-00805f9b34fb`.

The meter has no pairing and no authentication. The "0000" password in the meter's manual exists only inside the eFlow app.

### Frame format

Both directions use a 20-byte frame.

```
offset  0     1     2      3     4..18          19
        5A    cmd   rw     len   data, FF pad   xor
```

- `rw` is `00` for a read and `01` for a write. A read request ends after `rw` and is padded with `FF`.
- `len` is the number of data bytes. Writes and most replies carry it.
- The checksum is the XOR of bytes 0 to 18.
- A reply echoes `5A cmd`, then a status byte and `len`, with data from offset 4. Observed status and length pairs: `01 04` for a 4-byte value, `00 02` for the battery, and `04` with `FF` data for an unset date.
- The battery reply's checksum does not match the XOR rule, while its value is consistent. Clients accept replies without checking the checksum.

### Commands

| cmd   | Name in eFlow       | Data at offset 4                                     |
|-------|---------------------|------------------------------------------------------|
| C0    | device name         | ASCII, `len` bytes. A write sets the BLE name.       |
| C1    | customer id         | ASCII                                                |
| C2    | pulse/unit constant | uint32, big-endian (see the table below)             |
| C3    | **tank capacity**   | uint32, big-endian. 999999 means consumption-only mode. |
| C4    | machine code        |                                                      |
| C5    | manufacture date    | BCD `YYYYMMDD`                                       |
| C6    | model / module id   | ASCII, `len` bytes                                   |
| C7    | **volume used**     | uint32, big-endian. Counts up from the last reset.   |
| C8    | battery             | uint16, big-endian. eFlow shows ≥500 as good, ≥445 as OK, lower as low. |
| C9    | MAC address         |                                                      |
| CA    | engineer mode       | `01 02 00 01` starts it (the LED flashes), `01 02 00 00` ends it. |
| CB    | install date        | BCD `YYYYMMDD`. All `FF` when unset.                 |
| D0–D3 | Wi-Fi setup         | Mid-station variant only: lengths, SSID, password, connect. |

Water remaining is `C3 − C7`, in the unit that `C2` implies.

#### C2 pulse constants

| Model | Litres | Gallons |
|-------|--------|---------|
| H12   | 0x2EE  | 0xB16   |
| H22   | 0x0FA  | 0x3B2   |
| H32   | 0x238  | 0x866   |
| H34   | 0x5F6  | 0x1718  |
| H66   | 0x14A  | 0x4E2   |
| H88   | 0x041  | 0x0F6   |

eFlow compares only the last three hex digits of the constant, so 0x1718 (H34, gallons) is a special case.

### Resetting after a refill

eFlow's "save tank settings" sends three writes in this order:

1. `C2` write: the pulse constant for the chosen unit.
2. `C7` write `00000000`: the used counter goes back to zero.
3. `C3` write: the capacity.

Step 2 alone is a refill: the tank size stays, and water remaining equals the capacity again. [CW-DR-0002](../decisions/0002-reset-writes-only-the-used-counter.md) records why the Caravan Water app sends only that write.

### Example session

These frames are from the real H22 meter.

```
-> 5ac300ff…ff99   <- 5ac30104000000c8ff…ffab   capacity 200
-> 5ac700ff…ff9d   <- 5ac7010400000081ff…ffe6   used 129
-> 5ac200ff…ff98   <- 5ac20104000000faff…ff98   0x0FA = H22, litres
-> 5ac800ff…ff92   <- 5ac8000201ffff…ff92       battery 0x01FF = 511
-> 5acb00ff…ff91   <- 5acb04ff…ff95             install date not set
```

### Faults in the eFlow app

These explain why eFlow is slow and crashes. They are properties of eFlow, not of the meter.

- Each `send*()` method in `BluetoothLeService` calls itself again, with no delay and no limit, when `writeCharacteristic` returns false, for example while an earlier write is still in flight. That recursion ends in a `StackOverflowError`.
- eFlow computes the percentage as `(remaining / total) * 100` with integer division, so it shows only 0% or 100%. 0% also raises its "tank empty" warning.
- eFlow matches replies to requests with global boolean flags instead of the echoed command byte, so a notification that arrives out of order corrupts its state.
