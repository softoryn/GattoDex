# GattoDex 🐱

A Pokédex for cats. Native Android (Kotlin + Jetpack Compose), dark UI, fully offline.

- 📸 **Catch** a cat with the camera or **upload** a photo
- 🧠 **Auto-identifies** the cat on-device (TensorFlow Lite MobileNet) — domestic breeds *and* wild species like lions, tigers, lynx, snow leopards
- ✏️ **Fix the type** if the AI gets it wrong (35 dex entries, searchable)
- 🎲 **Name generator**: Medieval ⚔️, Meme 🐸, Funny 🤪, Evil 😈, Holy 😇
- 📖 Sorted like a Pokédex with numbered entries, silhouettes for uncaught cats, and completion progress

## Download
Grab the latest APK from **[Releases](../../releases/latest)**.

## Performance notes
- No runtime permissions: camera via system camera app, gallery via the Android photo picker
- Images decoded already downscaled (never loads full-res bitmaps), stored as compact JPEGs
- Model memory-mapped from the APK, warmed up in the background; inference ~20–40 ms
- R8 minify + resource shrinking, arm64/armv7 native libs only

## Build locally
```bash
./scripts/fetch_model.sh
./gradlew assembleRelease
```
