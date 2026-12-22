# eFlow / Topargee H2F-BT water meter: BLE protocol

Reverse engineered from the eFlow Android app (`src.filter.eFlow` v2.3.36,
versionCode 44, by Savant Electronics), decompiled with jadx 1.5.7. Checked
against a real H22 meter on 2026-12-22.

Source classes: `CloudParameter` (UUIDs, command strings, checksum),
`BluetoothLeService` (writes), `Waterside` (reply decoding), `BluetoothScan`
(discovery).

## Discovery

- Manufacturer-specific data with company ID **0xACBC** (44220). The app
  accepts any device carrying it. The payload is empty.
- Advertised service UUID **0xAAAA** means a configured meter. Any other
  UUID means a new one.
- The device name is user-settable (command `C0`), e.g. "Road Owl".
- The meter only advertises while nothing is connected to it. Fully stop
  the official app (force-stop) or it holds the link.

## GATT

| Role              | UUID     | Notes                                  |
|-------------------|----------|----------------------------------------|
| Service           | `FFF0`   |                                        |
| Command (write)   | `FFF1`   | write-with-response                    |
| Reply (notify)    | `FFF4`   | enable CCCD `2902` first               |

(All are 16-bit UUIDs on the Bluetooth base: `0000xxxx-0000-1000-8000-00805f9b34fb`.)

There is no pairing or authentication. The "0000" password in the manual is
app-side only.

## Frame format (both directions, 20 bytes)

```
offset  0     1     2      3     4..18         19
        5A    cmd   rw     len   data, FF pad  xor
```

- `rw`: `00` read, `01` write. Read requests stop after `rw` and pad with `FF`.
- `len`: number of data bytes (writes and most replies).
- Checksum: XOR of bytes 0..18.
- A reply echoes `5A cmd`, then a status/rw byte and `len`, with data from
  offset 4. Seen: `01 04` for 4-byte values, `00 02` for battery, `04` with
  FF data for an unset date. The battery reply's checksum did not match
  plain XOR. Don't reject replies on checksum.

## Commands

| cmd | name (app)        | data (offset 4)                              |
|-----|-------------------|----------------------------------------------|
| C0  | device name       | ASCII, `len` bytes (write sets the BLE name) |
| C1  | customer id       | ASCII                                        |
| C2  | pulse/unit const  | uint32 BE (see table)                        |
| C3  | **tank capacity** | uint32 BE; 999999 = consumption-only mode    |
| C4  | machine code      |                                              |
| C5  | manufacture date  | BCD `YYYYMMDD`                               |
| C6  | model / module id | ASCII, `len` bytes                           |
| C7  | **volume used**   | uint32 BE, counts up since last reset        |
| C8  | battery           | uint16 BE; app: ≥500 good, ≥445 ok, else low |
| C9  | MAC               |                                              |
| CA  | engineer mode     | `01 02 00 01` start (LED flash), `.. 00 00` end |
| CB  | install/reg date  | BCD `YYYYMMDD`                               |
| D0–D3 | Wi-Fi set-up (mid-station variant only): SSID/password lengths, SSID, password, connect |

Remaining = `C3 − C7`, in the unit implied by `C2`.

### C2 pulse constants

| model | litres  | gallons  |
|-------|---------|----------|
| H12   | 0x2EE   | 0xB16    |
| H22   | 0x0FA   | 0x3B2    |
| H32   | 0x238   | 0x866    |
| H34   | 0x5F6   | 0x1718   |
| H66   | 0x14A   | 0x4E2    |
| H88   | 0x041   | 0x0F6    |

### What the app's "save tank settings" does

1. `C2` write: the pulse constant for the chosen unit
2. `C7` write `00000000`: reset the used counter (i.e. "tank refilled")
3. `C3` write: the capacity

## Example session (real meter)

```
-> 5ac300ff…ff99   <- 5ac30104000000c8ff…ffab   capacity 200
-> 5ac700ff…ff9d   <- 5ac7010400000081ff…ffe6   used 129
-> 5ac200ff…ff98   <- 5ac20104000000faff…ff98   0x0FA = H22, litres
-> 5ac800ff…ff92   <- 5ac8000201ffff…ff92       battery 0x01FF = 511
-> 5acb00ff…ff91   <- 5acb04ff…ff95             install date not set
```

## Why the official app misbehaves

- Every `send*()` in `BluetoothLeService` calls itself again, with no delay,
  when `writeCharacteristic` returns false (e.g. while a previous write is
  in flight). That is unbounded recursion and ends in a StackOverflowError.
- It shows the percentage as `(remaining / total) * 100` using **integer
  division**, so it can only show 0% or 100%. 0% also pops the "tank empty"
  warning.
- Replies are matched to requests by global boolean flags, not by the echoed
  command byte, so any out-of-order notification corrupts the state machine.
