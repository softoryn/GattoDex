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
cp "$(find "$TMP/m" -name '*.txt' | head -1)" "$DEST/labels.txt"
ls -la "$DEST"
grep -qi "siamese cat" "$DEST/labels.txt" || { echo "labels look wrong"; exit 1; }
