# eflow

A replacement client for the Topargee H2F-BT / eFlow Bluetooth water meter.
The protocol write-up is in [PROTOCOL.md](PROTOCOL.md).

```sh
python3 -m venv .venv && .venv/bin/pip install -r requirements.txt
.venv/bin/python eflow.py scan
.venv/bin/python eflow.py read                 # or: read 54:B7:E5:A4:82:DF
.venv/bin/python eflow.py refill               # after filling the tank
.venv/bin/python eflow.py set-capacity 200
.venv/bin/python eflow.py -v raw c8            # any read command, raw reply
```

The meter takes only one connection at a time. Force-stop the official eFlow
app first, or the meter won't advertise.

Tests: `.venv/bin/pip install pytest && .venv/bin/python -m pytest -q`
