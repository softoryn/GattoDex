#!/usr/bin/env bash
# Downloads the on-device ImageNet MobileNet (quantized, ~4 MB) used for cat recognition.
set -euo pipefail
DEST="$(cd "$(dirname "$0")/.." && pwd)/app/src/main/assets"
TMP="$(mktemp -d)"
URL="https://storage.googleapis.com/download.tensorflow.org/models/tflite/mobilenet_v1_1.0_224_quant_and_labels.zip"
curl -fsSL --retry 3 "$URL" -o "$TMP/model.zip"
unzip -o -q "$TMP/model.zip" -d "$TMP/m"
mkdir -p "$DEST"
cp "$(find "$TMP/m" -name '*.tflite' | head -1)" "$DEST/cat_model.tflite"
find "$TMP/m" -type f -exec ls -la {} \;
# the label list is the largest .txt in the archive (others are notes/licenses)
cp "$(find "$TMP/m" -name '*.txt' -type f -printf '%s %p\n' | sort -rn | head -1 | cut -d' ' -f2-)" "$DEST/labels.txt"
wc -l "$DEST/labels.txt"
ls -la "$DEST"
grep -qi "siamese cat" "$DEST/labels.txt" || { echo "labels look wrong"; exit 1; }
