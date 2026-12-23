#!/usr/bin/env python3
"""Minimal client for the Topargee H2F-BT / eFlow Bluetooth water meter.

Protocol reverse engineered from the eFlow Android app (src.filter.eFlow
v2.3.36). See docs/specifications/eflow-ble-protocol.md for details.

Usage:
  eflow.py scan                   list nearby eFlow meters
  eflow.py read [ADDR]            read capacity / used / remaining / battery
  eflow.py refill [ADDR]          reset the "used" counter to 0 (tank refilled)
  eflow.py set-capacity N [ADDR]  set tank capacity to N litres (or gallons)
  eflow.py raw CMDHEX [ADDR]      send a raw read, e.g. "c3", print the reply
"""
from __future__ import annotations

import argparse
import asyncio
import sys
from dataclasses import dataclass

from bleak import BleakClient, BleakScanner
from bleak.exc import BleakError

MANUFACTURER_ID = 0xACBC  # 44220, what the app filters scan results on
SERVICE_UUID = "0000fff0-0000-1000-8000-00805f9b34fb"
WRITE_UUID = "0000fff1-0000-1000-8000-00805f9b34fb"
NOTIFY_UUID = "0000fff4-0000-1000-8000-00805f9b34fb"

HEADER = 0x5A
FRAME_LEN = 20

# Command bytes (second byte of a frame)
CMD_NAME = 0xC0
CMD_CUSTOMER_ID = 0xC1
CMD_PULSE_UNIT = 0xC2   # pulses-per-unit constant; also encodes litres vs gallons
CMD_CAPACITY = 0xC3     # tank capacity (999999 = consumption-only mode)
CMD_MACHINE = 0xC4
CMD_MAKE_DATE = 0xC5
CMD_MODEL = 0xC6
CMD_USED = 0xC7         # volume used since last reset
CMD_BATTERY = 0xC8
CMD_MAC = 0xC9
CMD_ENGINEER = 0xCA
CMD_REG_DATE = 0xCB

READ, WRITE = 0x00, 0x01

# Pulse constants per model. The app treats these as litres, anything else as gallons.
LITRE_CONSTANTS = {0x2EE: "H12", 0x0FA: "H22", 0x238: "H32", 0x5F6: "H34", 0x14A: "H66", 0x041: "H88"}
GALLON_CONSTANTS = {0xB16: "H12", 0x3B2: "H22", 0x866: "H32", 0x1718: "H34", 0x4E2: "H66", 0x0F6: "H88"}

CONSUMPTION_ONLY = 999999


def checksum(body: bytes) -> int:
    c = 0
    for b in body:
        c ^= b
    return c


def frame(cmd: int, rw: int = READ, data: bytes | None = None) -> bytes:
    """Build a 20-byte frame: 5A cmd rw [len data...] FF-padded, XOR checksum last."""
    body = bytearray([HEADER, cmd, rw])
    if data is not None:
        body.append(len(data))
        body += data
    if len(body) > FRAME_LEN - 1:
        raise ValueError("payload too long")
    body += b"\xff" * (FRAME_LEN - 1 - len(body))
    return bytes(body) + bytes([checksum(body)])


def u32(resp: bytes) -> int:
    return int.from_bytes(resp[4:8], "big")


def bcd_date(resp: bytes) -> str | None:
    """Dates are BCD YYYYMMDD in bytes 4..7; an unset date reads back as FF padding."""
    raw = resp[4:8]
    if raw == b"\xff" * 4:
        return None
    h = raw.hex()
    return f"{h[0:4]}-{h[4:6]}-{h[6:8]}"


def decode_unit(pulse: int) -> tuple[str, str]:
    """Return (unit, model) for a C2 pulse constant, mirroring the app's lookup."""
    # The app compares the last 3 hex digits, so 0x5F6 and 0x1718 are told apart that way.
    low = pulse & 0xFFF
    if low in LITRE_CONSTANTS and pulse != 0x1718:
        return "L", LITRE_CONSTANTS[low]
    return "gal", GALLON_CONSTANTS.get(pulse, f"?({pulse:#x})")


@dataclass
class Reading:
    capacity: int
    used: int
    unit: str
    model: str
    battery_raw: int
    reg_date: str | None

    @property
    def consumption_only(self) -> bool:
        return self.capacity == CONSUMPTION_ONLY

    @property
    def remaining(self) -> int | None:
        return None if self.consumption_only else self.capacity - self.used

    @property
    def percent(self) -> float | None:
        if self.consumption_only or self.capacity == 0:
            return None
        return 100.0 * self.remaining / self.capacity

    @property
    def battery(self) -> str:
        # Thresholds from the app (Waterside.java): >=500 full, >=445 ok, else low.
        if self.battery_raw >= 500:
            return "good"
        if self.battery_raw >= 445:
            return "ok"
        return "LOW"


class EFlow:
    def __init__(self, address: str, timeout: float = 5.0, verbose: bool = False):
        self.address = address
        self.timeout = timeout
        self.verbose = verbose
        self._client: BleakClient | None = None
        self._queue: asyncio.Queue[bytes] = asyncio.Queue()

    async def __aenter__(self, attempts: int = 3):
        # At the edge of range, BlueZ service discovery sometimes times out; a retry usually works.
        for attempt in range(1, attempts + 1):
            self._client = BleakClient(self.address, timeout=20.0)
            try:
                await self._client.connect()
                await self._client.start_notify(NOTIFY_UUID, self._on_notify)
                return self
            except (TimeoutError, asyncio.TimeoutError, OSError, BleakError) as exc:
                if self._client.is_connected:
                    await self._client.disconnect()
                if attempt == attempts:
                    raise
                if self.verbose:
                    print(f"  connect attempt {attempt} failed ({exc!r}), retrying", file=sys.stderr)
                await asyncio.sleep(2)

    async def __aexit__(self, *exc):
        if self._client and self._client.is_connected:
            await self._client.disconnect()

    def _on_notify(self, _sender, data: bytearray):
        if self.verbose:
            print(f"  <- {bytes(data).hex()}", file=sys.stderr)
        self._queue.put_nowait(bytes(data))

    async def request(self, cmd: int, rw: int = READ, data: bytes | None = None) -> bytes:
        while not self._queue.empty():
            self._queue.get_nowait()
        out = frame(cmd, rw, data)
        if self.verbose:
            print(f"  -> {out.hex()}", file=sys.stderr)
        await self._client.write_gatt_char(WRITE_UUID, out, response=True)
        loop = asyncio.get_running_loop()
        deadline = loop.time() + self.timeout
        while True:
            left = deadline - loop.time()
            if left <= 0:
                raise TimeoutError(f"no reply to command {cmd:#04x}")
            try:
                resp = await asyncio.wait_for(self._queue.get(), left)
            except asyncio.TimeoutError:
                raise TimeoutError(f"no reply to command {cmd:#04x}") from None
            if len(resp) >= 2 and resp[0] == HEADER and resp[1] == cmd:
                if self.verbose and len(resp) == FRAME_LEN and checksum(resp[:-1]) != resp[-1]:
                    print("  (reply checksum mismatch)", file=sys.stderr)
                return resp

    async def read(self) -> Reading:
        capacity = u32(await self.request(CMD_CAPACITY))
        used = u32(await self.request(CMD_USED))
        unit, model = decode_unit(u32(await self.request(CMD_PULSE_UNIT)))
        battery = int.from_bytes((await self.request(CMD_BATTERY))[4:6], "big")
        try:
            reg = bcd_date(await self.request(CMD_REG_DATE))
        except TimeoutError:
            reg = None
        return Reading(capacity, used, unit, model, battery, reg)

    async def refill(self) -> None:
        """Reset the used counter to zero, as the app does when you save tank settings."""
        await self.request(CMD_USED, WRITE, (0).to_bytes(4, "big"))

    async def set_capacity(self, n: int) -> None:
        if not 0 < n < CONSUMPTION_ONLY:
            raise ValueError("capacity must be 1..999998")
        await self.request(CMD_CAPACITY, WRITE, n.to_bytes(4, "big"))


async def scan(seconds: float = 10.0) -> list[tuple[str, str | None, int, bool]]:
    found = await BleakScanner.discover(timeout=seconds, return_adv=True)
    out = []
    for addr, (_dev, adv) in found.items():
        if MANUFACTURER_ID in adv.manufacturer_data:
            configured = any(u.lower().startswith("0000aaaa") for u in adv.service_uuids)
            out.append((addr, adv.local_name, adv.rssi, configured))
    return sorted(out, key=lambda x: -x[2])


async def pick_address(addr: str | None) -> str:
    if addr:
        return addr
    meters = await scan()
    if not meters:
        sys.exit("No eFlow meter found. Is the official app still connected to it?")
    return meters[0][0]


async def main() -> None:
    p = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    p.add_argument("-v", "--verbose", action="store_true", help="print raw frames")
    sub = p.add_subparsers(dest="cmd", required=True)
    sub.add_parser("scan")
    for name in ("read", "refill"):
        sub.add_parser(name).add_argument("address", nargs="?")
    sc = sub.add_parser("set-capacity")
    sc.add_argument("capacity", type=int)
    sc.add_argument("address", nargs="?")
    raw = sub.add_parser("raw")
    raw.add_argument("command", help="command byte in hex, e.g. c3")
    raw.add_argument("address", nargs="?")
    a = p.parse_args()

    if a.cmd == "scan":
        meters = await scan()
        if not meters:
            print("No eFlow meters found (manufacturer ID 0xACBC).")
        for addr, name, rssi, configured in meters:
            print(f"{addr}  rssi={rssi:4d}  name={name!r}  {'configured' if configured else 'new'}")
        return

    addr = await pick_address(a.address)
    async with EFlow(addr, verbose=a.verbose) as m:
        if a.cmd == "read":
            r = await m.read()
            print(f"meter:     {addr} (model {r.model})")
            if r.consumption_only:
                print(f"used:      {r.used} {r.unit} (consumption-only mode, no tank size set)")
            else:
                print(f"remaining: {r.remaining} {r.unit} of {r.capacity} ({r.percent:.0f}%)")
                print(f"used:      {r.used} {r.unit}")
            print(f"battery:   {r.battery} (raw {r.battery_raw})")
            if r.reg_date:
                print(f"installed: {r.reg_date}")
        elif a.cmd == "refill":
            await m.refill()
            print("used counter reset to 0")
        elif a.cmd == "set-capacity":
            await m.set_capacity(a.capacity)
            print(f"capacity set to {a.capacity}")
        elif a.cmd == "raw":
            print((await m.request(int(a.command, 16))).hex())


if __name__ == "__main__":
    asyncio.run(main())
