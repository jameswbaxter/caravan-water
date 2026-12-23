"""Tests built from the eFlow app's own command strings and frames captured from a real H22 meter."""
import eflow as e

# Replies captured from AA:BB:CC:DD:EE:FF ("My Caravan") on 2026-12-22.
CAPACITY = bytes.fromhex("5ac30104000000c8ffffffffffffffffffffffab")
USED = bytes.fromhex("5ac7010400000081ffffffffffffffffffffffe6")
PULSE = bytes.fromhex("5ac20104000000faffffffffffffffffffffff98")
BATTERY = bytes.fromhex("5ac8000201ffffffffffffffffffffffffffff92")
REG_DATE_UNSET = bytes.fromhex("5acb04ffffffffffffffffffffffffffffffff95")


def app_frame(s: str) -> bytes:
    """What CloudParameter.hexStringToByteArray(s + getchecksum(s)) sends."""
    b = bytes.fromhex(s)
    c = 0
    for x in b:
        c ^= x
    return b + bytes([c])


def test_read_frames_match_app():
    assert e.frame(e.CMD_CAPACITY) == app_frame("5ac300ffffffffffffffffffffffffffffffff")
    assert e.frame(e.CMD_USED) == app_frame("5ac700ffffffffffffffffffffffffffffffff")
    assert e.frame(e.CMD_BATTERY) == app_frame("5ac800ffffffffffffffffffffffffffffffff")


def test_write_frames_match_app():
    assert e.frame(e.CMD_USED, e.WRITE, bytes(4)) == app_frame("5ac7010400000000ffffffffffffffffffffff")
    assert e.frame(e.CMD_CAPACITY, e.WRITE, (200).to_bytes(4, "big")) == app_frame(
        "5ac30104000000c8ffffffffffffffffffffff"
    )


def test_decode_captured_replies():
    assert e.u32(CAPACITY) == 200
    assert e.u32(USED) == 129
    assert e.decode_unit(e.u32(PULSE)) == ("L", "H22")
    assert int.from_bytes(BATTERY[4:6], "big") == 511
    assert e.bcd_date(REG_DATE_UNSET) is None
    assert e.bcd_date(bytes.fromhex("5acb0104" "20261222") + b"\xff" * 12) == "2026-12-22"


def test_reading_maths():
    r = e.Reading(capacity=200, used=129, unit="L", model="H22", battery_raw=511, reg_date=None)
    assert r.remaining == 71
    assert round(r.percent) == 36  # the official app shows 0% here: it uses integer division
    assert r.battery == "good"
    assert e.Reading(e.CONSUMPTION_ONLY, 50, "L", "H22", 400, None).remaining is None


def test_unit_table_disambiguates_h34():
    assert e.decode_unit(0x5F6) == ("L", "H34")
    assert e.decode_unit(0x1718) == ("gal", "H34")
    assert e.decode_unit(0xB16) == ("gal", "H12")
