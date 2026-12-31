# Folio Reader 1.18

## Reader 1.45 import progress

- Background imports show the current file, extraction stage, and page progress in Folio again. Choose **Continue in background** to leave the screen, and reopen **Import progress** from Home. Closing the screen does not cancel the job.
- On Android 13 and later, Folio requests notification permission when an import starts. If notifications are disabled, the progress screen explains how to open Android notification settings. Existing active imports from the preceding version are also shown when Folio reopens.
- Import results and errors are displayed in Folio even when notifications are unavailable. Image-based PDFs continue using the existing offline OCR setting and page checkpoints.

Folio Reader runs on ARM64 devices with Android 8 or later. It appears alongside Studio 1.17. Keep Studio installed. Its CI signing key was ephemeral, so Android cannot update that package in place.

## Bring your library over

Choose one method before starting to use Reader.

* On the phone, export a ZIP in Studio under Settings → Backup and restore. Restore it in Reader using the same menu. The 1.17 backup includes books, original PDFs when retained, reading positions, bookmarks, notes and vocabulary. It excludes generated audio and downloaded models.
* For a full local transfer from Studio 1.17, install Reader **without launching it**. Use a trusted computer with Python 3 and [Android platform tools](https://developer.android.com/tools/releases/platform-tools). Finish downloads and generation, pause narration and close Studio. Force stop Studio in Android Settings. Connect the phone using USB debugging and authorize only that computer. Run `python3 tools/copy_studio.py`. This requires both debuggable previews and enough space for a second copy of your library, generated audio and models. The script copies app files, offline models and Folio preferences directly between the two app sandboxes with Android's developer tools. It skips running or populated destinations, verifies file contents and leaves Studio intact. If it fails, keep Studio and check the error before launching Reader. Disable USB debugging afterward. System permissions, scheduled jobs and temporary caches do not transfer.

## Listen and read

Tap Continue Listening for the audio player, the book title for text, or the round button to start playback. Tap Read Along to switch without pausing. Drag the handle up for progress and again for highlighting and voice controls. Long-press either 15-second button in Read Along to step by sentence. Time jumps use saved audio, so missing audio contributes no time. The seek bar uses sentences until a full recording is available.

Generate Audio offers single-narrator and character Qwen modes. Pausing playback leaves generation running. The separate offline alignment model can be installed from Reading tools → Qwen audiobook. Word highlighting requires timing data. Follow letters uses individually timed characters and otherwise keeps the word highlighted. Existing word timing files continue to work.

## Signing subsequent previews

The application ID is `app.folio.preview.studio.reader`. Increment versionCode and retain the package, storage paths, recording keys and signer. The workflow builds a draft with a temporary debug certificate. Download the APK from the draft, sign it with Android Build Tools, and verify the fingerprint before replacing the draft asset and publishing.

```sh
apksigner sign --ks /secure/path/reader.p12 --ks-key-alias reader --out Folio-Reader-signed.apk Folio-Reader.apk
apksigner verify --verbose --print-certs Folio-Reader-signed.apk
```

The Reader signing certificate SHA-256 is `86b79fe05d0c6de4143be127c7634a6e704264ebb20d0840391d7f97e7c7fd9f`. Store the signing key and password privately outside the repository. Losing the key prevents in-place updates.

The included shelf uses the three existing offline titles from Folio's Project Gutenberg catalog. Their thumbnail sources are [Frederick Douglass](https://www.gutenberg.org/cache/epub/23/pg23.cover.medium.jpg), [Sherlock Holmes](https://www.gutenberg.org/cache/epub/1661/pg1661.cover.medium.jpg) and [As a Man Thinketh](https://www.gutenberg.org/cache/epub/4507/pg4507.cover.medium.jpg).

### Publishing the signed 1.18 build

The release workflow uses the CI artifact from the matching source revision as its base. The small Zstandard delta in `releases/reader-1.18` is the difference between that APK and its locally signed copy. It contains no private key or password. Use the full signed APK from GitHub Releases for installation. Reproducing the delta requires the exact original CI artifact and a matching signed file.

For subsequent releases, sign locally, verify the certificate above and use the corresponding new draft. A direct upload of the signed APK is sufficient. If using a delta, create it with `zstd --patch-from=base/Folio-Reader.apk Folio-Reader.apk -o signed-apk.zst` and save `sha256sum Folio-Reader.apk` in the release directory. Update the workflow's release directory, run IDs, source revision, version, draft tag and release notes together. The workflow checks both test conclusions, signed APK hash, certificate and package before publishing.

## Reader 1.20 update

Qwen is an optional download and runs locally after installation. Manual backup now includes generated audio and timing files (stop generation and playback first); optional alignment/dictionary packs remain separate. Automatic notes-only backups stay small. The renderer remembers an interrupted job and resumes it on supported service restarts or when the app opens; Android force-stop and processing time limits still apply. For reliable word highlighting, install the optional model. Sentence highlighting is used if timing data is unavailable; no invented character timing is used.

To sign any successful later CI build and smoke test with the existing Reader key, run:

`bash tools/sign_reader.sh BUILD_RUN SMOKE_RUN /secure/reader.p12 --publish`

The script verifies both runs refer to the same revision, verifies the existing certificate and package, and will not publish a mismatched signer. The key is not stored in the repository. Never uninstall Reader to bypass a signature mismatch.

## Reader 1.29 stability candidate

Based on the Qwen-enabled Reader 1.28 revision 8844cdf (successful Android build and smoke test). Validate and repair structurally incomplete cached audio segments instead of treating empty, truncated, or malformed files as complete. Protect intact audio and reject out-of-range filenames. Report successful generation only when all sentences are saved. Four JVM suites passed locally: invalid audio recovery, recording concurrency, saved-audio timeline, and Qwen job resumption. Android build, emulator smoke test, full Qwen synthesis and persistent Reader signing remain pending for 1.29. This is a targeted port, not a full merge of the divergent background-jobs branch. Preserve the Reader app ID and certificate; do not publish a temporary CI signature as an update.

### Reader 1.30 candidate
- Searchable, contrast-aware main language setup with native names, supported speech
  languages, and popular languages first. The updated prompt is offered once on upgrade
  without erasing previously stored reading progress or recordings.
- Full available language packs can be requested in onboarding or Offline languages.
  Missing models are deduplicated; the large dictionary and extra voice models are
  optional downloads. Qwen is available as an optional shared multilingual model download.
- Settings and reading tools are grouped by purpose; voice library is directly
  accessible from Home. The antique bookshelf is optional, grows vertically,
  and keeps edition grouping and the existing list view.
- Translation runs as a foreground service task with notification progress and
  pause, including when the translation dialog is closed. Same-language-pair
  translation resumes from the existing checkpoint if interrupted. It does not
  automatically restart after Android kills the process.
- Recorded status excludes structurally invalid audio parts. No change to existing
  Qwen generation, recording format or signing process.

Not included in this candidate: all English/Spanish resources baked into the APK,
all-voice-engine background synthesis/compression, or a new bundled artwork set.

### Reader 1.31 candidate
- Generate Audio now uses the selected voice (Ultra Natural, ordinary neural narrator,
  character cast, or an installed offline Android device voice). The same foreground
  job, checkpoint, notification and progress controls apply to all four. The device
  voice job uses a separate TTS session; generated sentences are played from disk,
  with live device narration used at ungenerated boundaries if generation stops.
- All voice engines can use the existing Ogg/Opus format on Android 10+ with an
  encoder that supports it. The original sample rate and frame count are preserved;
  PCM is retained on unsupported devices or failures. Live speech first saves PCM
  and schedules bounded asynchronous compression rather than delaying playback.
  Generate/Optimize also compresses earlier raw segments without changing their
  recording keys, book positions, or word-timing files.
- Android TTS range callbacks are saved as genuine word timing when provided.
  Untimed speech falls back to sentence highlighting; no approximate letter timings
  are invented. Qwen's separate optional alignment model remains available.
- Offline ambience detection now has conservative environmental cues for English,
  Spanish, French, German, Italian, Portuguese, Russian, Chinese, Japanese, Korean,
  Romanian, and Arabic. Existing cached cue sheets are rebuilt on opening a book.
  The 13 sound loops, user toggle and separate timeline format are preserved.

Outstanding: full preinstalled EN/ES packs, artwork, demo render background
integration, alignment for unsupported engines with no extra model, ambience for
remaining voice-catalog languages, and automatic restart of interrupted translation.
Actual device synthesis speed and quality need on-device measurement.

## Reader 1.32

- Ultra Natural Voices is the display name for the existing high-quality voice engine. Existing internal recording/model IDs remain unchanged.
- Five reading textures and four original-source library images are included as small offline JPEGs. See [Visual artwork credits](VISUAL_CREDITS.md). No gallery downloads are needed for these assets.
- Antique shelves show recording completion and saved audio size for each book family.
- Translation continues as a foreground data-sync job when the translation screen closes or the app is backgrounded. A notification allows pausing. A force-stopped or killed process is not automatically restarted for translation.

## Reader 1.33

- The Kokoro library exposes 49 upstream v1.0 voices across seven languages (eight regional/language groups). The existing model and speaker IDs remain stable; download the shared model once to unlock all. Native Mandarin uses the supplied lexicons and normalization rules. Japanese speaker IDs are reserved because the Android frontend cannot yet reliably read kanji.
- Every exposed Kokoro voice has a real, bundled comparison MP3 synthesized with the pinned Android runtime version; the first preview requires no network/model installation. Undownloaded Piper voices fetch the upstream speaker-specific audio sample when available, not the full model. Preview MP3s are saved atomically in a bounded persistent device cache, across dialog/app restarts. Installed voice previews still synthesize the current text/settings.

### Reader 1.34: streamlined first launch
- One language chooser and Continue. English and Spanish skip the resources prompt; other languages get a separate confirmation with a dictionary, English ↔ selected-language translation, and up to two normal offline voices. Choosing Not now skips optional downloads. Shared models are downloaded just once; full libraries remain in Offline languages. The simplified onboarding is shown once on upgrade without changing books or saved audio.
- Native dictionaries are preferred. In 20 additional languages, the currently available Kaikki English-Wiktionary language-specific subsets provide offline bilingual entries; English definitions can be translated locally if the translation model is already installed, with the original definition retained for attribution. These subset endpoints are deprecated upstream and may cease to be available; the app fails and offers retry rather than fetching the huge aggregate file. Languages without a supported dictionary, translator or second voice are disclosed instead of claiming full availability.
- Added JVM tests for the starter voice and dictionary-source rules, and emulator smoke assertions for the new conditional prompt and English direct entry.

### Reader 1.35: illustrated import menu and persistent synthesized previews
- Add to library has five distinctive native illustrations (file folder, clipboard, open book, phone scan, stack of files), matching the current Folio colors in light and dark mode; all existing import actions remain unchanged.
- Generated audio is now cached before first playback, separately from books. Installed Kokoro, Piper, Supertonic, Pocket Spanish, Android offline TTS, Qwen character previews, and individual character-demo segments share a persistent validated PCM cache. Keys include the exact spoken passage, speaker, speed, engine/model revision, and applicable delivery settings. Replaying an unchanged sample reads disk immediately, without loading or running the synthesizer. Stock downloadable previews keep the existing MP3 cache.
- Cache entries are atomically saved, checked for corruption, and limited to 120 MB of least-recently-used generated audio (separate from the existing 80 MB stock MP3 cache). A completed normal-engine clip may be saved even if the user switches away while it finishes. Canceled Qwen synthesis is not cached. A cache-write error does not block playback and displays a storage warning. Books and recording editions are untouched.

### 1.36 — saved three-engine voice comparisons
- The voice demo has independent Supertonic, Kokoro and Qwen selections (only compatible engines for each language), persistent custom text, mood and model-specific character assignments. The first play generates missing segments; replays read the same audio from disk. Explicit **Regenerate all models** stages and saves each compatible model's version, then replaces only that language's demo audio. Cancellation or generation failure leaves the previous comparison intact. Individual library previews, book recordings and reading positions are separate.
- Individual named Qwen voices now appear in the Explore/Downloaded voice library with a sample-language selector and saved preview playback. A model must be prepared once to generate a sample that isn't cached. Character voice assignments in Ultra Natural mode can mix engines; suggestions match supported language and gender, not acoustic voice cloning.
- The demo's isolated cache is new in this version, so old demo audio may need to be generated once. Demo generation is still device-dependent; preparing Qwen can need at least 1.8 GB storage. Other voices are subject to the normal bounded preview cache.

### 1.37 — model-first voice library and global voice sound
- Explore and Downloaded open with model categories (Qwen, Kokoro, Supertonic, Pocket TTS and Piper). Model and language filters combine with voice searches, and individual models have their own grouped language/region lists. Phone voices have the same language filter. Qwen preparation, book narration modes and individual previews are together. Native comparison sample text covers each Piper catalog language.
- Voice smoothing and voice expression are global rather than Spanish-only. Both controls are accessible in the library and model demo. The existing Spanish preferences are read as defaults on upgrade. Future generated book/audio samples apply shared bounded filtering and expression contours for all offline engines, with native pacing or Qwen directions where supported. Android device voices with a nonzero setting synthesize and filter PCM before playback to preserve accurate word timing; this can add initial buffering.
- Pregenerated downloadable samples are decoded and processed locally without requiring model installation; their expression is a gentle audio envelope, not new emotional synthesis. Processed samples persist in the existing bounded preview cache, and settings are part of cache/recording identity. Changing settings creates a fresh rendition for new synthesis, not a destructive overwrite of saved books; previous style samples and recordings remain accessible subject to preview storage limits.

### 1.38 — visible Grid / Bookshelf / List layout
- The three-way layout selector is directly visible in My Library and on Home, following the user's bookshelf concept. Grid displays real saved covers, Bookshelf draws individually titled leather-bound spines and wood shelves, and List retains detailed library cards. The remembered layout is shared between screens; existing antiqueShelf selections migrate without changing existing list users' default.
- Real books fill responsive rows with varying, deterministic spine widths and heights. Empty slots stay empty; adding books automatically creates more shelf rows. Long-press opens book actions, and grid/list include visible play and options controls. Search, favorites, sorting, collections, recording status and language editions continue working.
- Home shows a manageable preview of the library and a View all button for larger collections. The complete My Library screen displays all matching books. No book contents, audio, or metadata are altered.
