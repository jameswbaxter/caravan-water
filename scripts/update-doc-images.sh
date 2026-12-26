#!/usr/bin/env bash
# Re-render the documentation images from the app's own code (Paparazzi, no phone needed)
# and copy them to docs/images/. Every value in them is sample data.
set -euo pipefail
cd "$(dirname "$0")/../android"
./gradlew --console=plain -q recordPaparazziDebug
src=app/src/test/snapshots/images
for name in water waterLow history widgets; do
  out=$(echo "$name" | sed -E 's/([A-Z])/-\L\1/g')
  cp "$src/caravan.water.screenshots_Screenshots_${name}.png" "../docs/images/${out}.png"
done
# The three app screens side by side, for the README and the app specification.
cd ../docs/images
magick water.png water-low.png history.png -bordercolor '#F2F6F7' -border 12 +append screens.png
# The web page in site/ shows the same screens.
for name in water water-low history; do cp "$name.png" ../../site/img/; done
ls -1
