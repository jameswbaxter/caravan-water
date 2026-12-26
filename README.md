# Caravan Water

A replacement for the slow, crash-prone **eFlow** app that reads the Topargee H2F-BT
Bluetooth water meter in a caravan's fresh-water line.

- **An Android app** with a main screen, a daily-usage history, four home-screen widgets,
  hourly background refresh, a refresh when you come back in range, a one-tap
  "tank refilled" reset and a low-water notification at 25%.
- **A Python client**, `eflow.py`, to read or reset the meter from a computer.
- **The meter's Bluetooth protocol**, reverse engineered from eFlow 2.3.36 and checked
  against a real meter.

![Water left at 36% and at 19%, and the History tab](docs/images/screens.png)

<img src="docs/images/widgets.png" alt="The four home-screen widgets" width="300">

```
$ python3 eflow.py read
meter:     AA:BB:CC:DD:EE:FF (model H22)
remaining: 71 L of 200 (36%)
used:      129 L
battery:   good (raw 511)
```

## Quick start

| I want to… | Read |
|---|---|
| build the app and put it on my phone | [Build and install the app](docs/how-to/build-and-install-the-app.md) |
| connect the app to my meter and add widgets | [Pair the meter and add the widgets](docs/how-to/pair-the-meter.md) |
| read or reset the meter from a laptop | [Read the meter from a computer](docs/how-to/read-the-meter-from-a-computer.md) |
| talk to the meter from my own code | [eFlow water meter Bluetooth protocol](docs/specifications/eflow-ble-protocol.md) |
| know exactly what the app does | [Caravan Water Android app](docs/specifications/caravan-water-app.md) |
| know why it works the way it does | [Decision records](docs/decisions/README.md) |

## Repository layout

```
android/          Kotlin app (Compose UI, RemoteViews widgets, WorkManager, GATT client)
eflow.py          Python client (bleak)
test_eflow.py     Python tests, built from frames captured off a real meter
scripts/          update-doc-images.sh: re-render docs/images from the app's code
docs/             All documentation, checked by headwater
  specifications/   what the protocol and the app do
  decisions/        why: CW-DR-0001…
  images/           screenshots, rendered from sample data by Paparazzi
  how-to/           step-by-step tasks
.headwater/       headwater taxonomy, overlay, lock and identifier claims
```

## Web page

`site/` is the page at <https://jameswbaxter.github.io/caravan-water/>, plain HTML and CSS. A push to
`main` publishes it (`.github/workflows/pages.yml`). `site.css` is shared with the
[Caravan Heat](https://github.com/jameswbaxter/caravan-heat) page, so change both copies together.

## Documentation is checked

The pages under `docs/` follow a taxonomy that [headwater](https://headwater.tools/)
checks the way tests check code: each page sits on a shelf that sets its kind, carries
front matter (`id`, `status`, `summary`, `last_verified`), has the sections its kind
requires, and declares the pages it depends on. CI runs the same check, so a broken
link, a missing section or a stale index fails the build.

```sh
headwater check --strict      # every rule, 0 findings expected
headwater generate            # rewrite the shelf indexes after adding a page
headwater new how_to          # scaffold a new page of a kind
```

The taxonomy is `headwater/standard` 5.10.1 (vendored in `.headwater/packages/`) plus
this repository's overlay, `.headwater/overlay.yml`, which adds the `how_to` shelf and
the `CW-` identifier prefix.

## Images

The screenshots are not taken from a phone. Paparazzi renders the app's own Compose
screens and widget layouts on the JVM with sample data, so they hold no real meter,
location or person, and they change only when the UI does:

```sh
scripts/update-doc-images.sh
```

## Tests

```sh
python3 -m pytest -q                                   # Python client
cd android && ./gradlew testDebugUnitTest              # app protocol and alert logic
```

CI (`.github/workflows/ci.yml`) runs both, the headwater check, and builds a debug APK
that it keeps as a downloadable artifact.

## Not affiliated

This is an independent, personal project. It is not made by or affiliated with
Topargee or Savant Electronics, and it contains none of the eFlow app's code.
