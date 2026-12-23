---
id: CW-HOW-read-the-meter-from-a-computer
title: "Read the meter from a computer"
status: current
status_since: 2026-12-23
summary: "Use eflow.py on a Linux computer with Bluetooth LE to find the meter, read it, reset it after a refill, set the tank capacity, or send a raw command."
last_verified: 2026-12-23
---

# Read the meter from a computer

## Before you start

- Python 3.10 or later and a Bluetooth LE adapter. `eflow.py` uses [bleak](https://github.com/hbldh/bleak), which runs on Linux (BlueZ), macOS and Windows.
- The computer is within range of the meter, and no phone is connected to it.

## Steps

1. Install bleak in a virtual environment:

   ```sh
   python3 -m venv .venv
   .venv/bin/pip install -r requirements.txt
   ```

   If `python3 -m venv` fails because `ensurepip` is not available, create the environment with `python3 -m venv --without-pip .venv`, then install pip with `curl -sL https://bootstrap.pypa.io/get-pip.py | .venv/bin/python`.

2. Find the meter:

   ```sh
   .venv/bin/python eflow.py scan
   ```

3. Read it:

   ```sh
   .venv/bin/python eflow.py read AA:BB:CC:DD:EE:FF
   ```

4. Optional commands, each of which changes the meter:

   ```sh
   .venv/bin/python eflow.py refill AA:BB:CC:DD:EE:FF          # used counter to 0
   .venv/bin/python eflow.py set-capacity 200 AA:BB:CC:DD:EE:FF
   ```

5. To see the frames, add `-v`. To send any read command, use `raw` with its command byte:

   ```sh
   .venv/bin/python eflow.py -v raw c8 AA:BB:CC:DD:EE:FF
   ```

## How to know it worked

- `scan` prints a line with the address, signal strength and name, for example `AA:BB:CC:DD:EE:FF  rssi= -74  name='My Caravan'  configured`.
- `read` prints the meter's model, water remaining with capacity and percentage, volume used, and battery.
- If `scan` finds nothing, a phone holds the meter. Force-stop eFlow and close Caravan Water, then scan again.
- If `read` times out at the edge of range, it retries the connection up to 3 times. Moving closer to the meter fixes repeated timeouts.
