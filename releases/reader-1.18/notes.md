## Folio Reader 1.18

Android 8 or newer on ARM64. Download **Folio-Reader.apk** for the app. The WAV is an optional Spanish voice sample.

**Keep Studio 1.17 installed.** Its GitHub Actions build used a temporary signing key. Reader uses a new package and signing certificate and installs alongside it. Your old installation stays intact. Reader does not automatically see Studio's private storage.

* To bring over your books, positions, notes, translations, saved recordings and offline models, [follow the transfer guide](https://github.com/Cuby2000/Folio/blob/5a471f7/READER.md) **before opening Reader**. The optional [transfer tool](https://github.com/Cuby2000/Folio/blob/5a471f7/tools/copy_studio.py) requires Android platform tools, Python 3 and USB debugging.
* For phone-only transfer, use Settings → Backup and restore in both apps. Studio’s ZIP excludes generated audio and downloaded models. Do not uninstall Studio.

### What's new

* Nocturne dark theme, optional light themes, cover shelves, title and author search, reading filters and ordered playlists.
* Dedicated audiobook screen with saved duration, chapter navigation, 15-second seeking in saved audio, and separate generation controls for Qwen.
* Read Along with a draggable player, word and sentence highlighting, optional letter tracking when character timings exist, and scroll, single-page and animated two-page layouts.
* Improved chapter targeting and citation filtering. Missing artwork uses Folio's illustrated fallback.

The Qwen voice model and word alignment model are optional downloads. Generation speed varies by device. Full Qwen generation and listening quality still need physical device testing.

Signing certificate SHA-256 `86b79fe05d0c6de4143be127c7634a6e704264ebb20d0840391d7f97e7c7fd9f`

### Android 15 preview

The emulator test exercises migration with sample files, navigation, highlight selection, and rotation. Screenshots use the short story included with Folio.

<img src="https://github.com/Cuby2000/Folio/releases/download/reader-preview-50579890447-1/home.png" width="30%" alt="Reader home screen"> <img src="https://github.com/Cuby2000/Folio/releases/download/reader-preview-50579890447-1/player.png" width="30%" alt="Audiobook controls"> <img src="https://github.com/Cuby2000/Folio/releases/download/reader-preview-50579890447-1/expanded.png" width="30%" alt="Read Along">
