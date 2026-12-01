# GattoDex 🐱

A Pokédex for cats. Native Android (Kotlin + Jetpack Compose), dark UI, fully offline.

- 📸 **Catch** a cat with the camera or **upload** a photo
- 🧠 **Auto-identifies every dex entry on-device**: all 40 wild cat species + 71 domestic breeds & coat types
  (MobileCLIP image encoder + a classifier head built from descriptions of each cat, fine-tuned on labeled photos)
- 🚫 Knows when it's *not* a cat (dogs, people, other animals, objects → Mystery Cat)
- ✏️ **Fix the type** if the AI gets it wrong — top-3 suggestions are one tap away, plus searchable list
- 🎲 **Name generator**: Medieval ⚔️, Meme 🐸, Funny 🤪, Evil 😈, Holy 😇
- 🎲 **Every catch rolls unique attributes**: rarity tier (Common → Mythic, plus 1-in-256 ✨Cosmic), 6 stats + Power Level, personality (91), 2–4 quirks (187), a rare weapon/power (85, ~1 in 5 cats), element type, title, hidden talent, catchphrase, voice, arch-nemesis, favorite thing and special move
- ⭐ **Favorites**: star any cat — favorites are pinned at the top and still appear at their dex number
- 🗂️ **My Cats** tab with every cat you've caught, sorted by dex number
- 💾 **Backup & restore** (Settings): one .zip with all cats + photos; restoring merges and never deletes
- 🐈‍⬛ Locked slots show a realistic black silhouette — 18 real cat poses with breed-shaped ears, tails, build and fur, unique for every dex number; catch it to reveal your own photo (generator: `tools/cats.py`)
- 📖 Sorted like a Pokédex with numbered entries, silhouettes for uncaught cats, and completion progress

## Download
Grab the latest APK from **[Releases](../../releases/latest)**.

## Performance notes
- No camera/storage permissions: camera via system camera app, gallery via the Android photo picker
- Built-in updater: checks GitHub Releases on launch and shows an Update button only when a newer version exists
- Images decoded already downscaled (never loads full-res bitmaps), stored as compact JPEGs
- Model memory-mapped from the APK, warmed up in the background; inference ~20–40 ms
- R8 minify + resource shrinking, arm64/armv7 native libs only

## How the model is made
`ml/catalog.py` lists every cat. On push, GitHub Actions runs `ml/train.py`, which builds the
classifier, fine-tunes it on the Oxford-IIIT Pets photos, exports a single TFLite file, checks
it against PyTorch and publishes it (plus `report.json` with accuracy) as a `model-*` release.
The model is only retrained when the ML files change. `python3 ml/gen_dex.py` regenerates the app's dex.

## Build locally
```bash
curl -fsSL -o app/src/main/res/font/outfit.ttf "https://github.com/google/fonts/raw/main/ofl/outfit/Outfit%5Bwght%5D.ttf"
gh release download <model-tag> -p gattodex_model.tflite -p labels.txt -D app/src/main/assets
./gradlew assembleRelease
```

## Updates & your data
Your cats (names, types, photos) are stored privately on the phone and are kept across updates.
Every release is signed with the same key, so the in-app **Update** button installs over the
existing app without losing anything. Uninstalling the app deletes its data.

## Credits
Font: [Outfit](https://github.com/Outfitio/Outfit-Fonts) by Rodrigo Fuenzalida, SIL Open Font License 1.1.
