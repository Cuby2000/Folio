# Folio for Android

[Download Folio 1.3 for Android](https://raw.githubusercontent.com/Cuby2000/Folio/v1.3/downloads/Folio-1.3.apk) · [Previous version](https://github.com/Cuby2000/Folio/releases/tag/v1.2)

On a 64-bit ARM phone running Android 8 or later, open the APK in Downloads. **Choose Update and keep your current installation.** Versions 1.0 through 1.3 use the same signing certificate and app ID. Allow about 300 MB for the app and unpacked English model, plus the installer, your library and optional downloads. This is a self-signed build.

## Saved audio

Folio 1.3 automatically keeps the sentences it generates while reading, including the next sentence it prepares ahead. **Audio** shows separate recordings for each book, voice and speed, along with duration, size and sentence count. A partial recording plays or exports only the saved sentences in book order. Open the source book to change voices or generate missing sentences.

* **Make full audiobook** fills in missing sentences without playing the book aloud. Keep the Audio screen open for this operation. You can stop, leave and resume later. Finished sentences are kept.
* **Play** replays saved sound without running a speech model. The text follows along if the source book is still in your library.
* **Export** lets you choose a location for a mono WAV file up to 4 GB. Exports are unencrypted and independent of the app.
* **Delete** asks for confirmation and removes only the selected recording. Removing the source text from Library leaves saved recordings intact. Playing the source again can create new audio.

There is no automatic eviction. Allow roughly 160–175 MB per hour per version for Natural voices. A low-space check stops new saves before storage fills up. Normal updates preserve recordings. Clearing app data or uninstalling erases internal recordings, so export important audio first. Earlier versions did not store audio and cannot supply previous recordings. Android phone voices must return audio through the speech API to be saved.

## Listening tools

Open **Tools** to find a word or phrase in the book, jump to a sentence, add or revisit bookmarks, or set a sleep timer for 5–90 minutes or the end of the sentence. Long-press a sentence to jump to its bookmark controls. Choose repeat playback, keep the display awake, change text size and typeface, increase line spacing or darken the reading page.

## Library and playback

Open **Library** to search by title, browse recently opened books, sort alphabetically or star favorites. Tap a title to read or press its play button to listen from the saved sentence. Use the menu on a book to rename it or remove its local copy. The original file is untouched. **Open file** and **Paste text** add documents.

Folio stores imported text privately on the phone. It saves the current sentence, completion status, voice and speed separately for each book. Settings from older versions are used as defaults. Normal in-place updates retain the library, positions, preferences, favorites and downloaded voices. Uninstalling or clearing storage erases this local data. There is no cloud backup.

Start playback before leaving Folio. A media playback service keeps reading when you go Home, lock the screen or dismiss the task from Recents. The media notification has playback controls. Paused sessions can stay available for up to 20 minutes. A force stop, system task manager Stop, device restart or installing an update interrupts playback. If Samsung stops background audio, check Settings → Apps → Folio → Battery and ensure background use is allowed.

Tap a sentence to start there. The arrows move by sentence, the slider seeks through the document and speed ranges from 0.6× to 2×. Resume starts at the beginning of the saved sentence.

## Speech and privacy

Tap **Voice** at the bottom right, choose a language and preview voices using the play buttons. Confirm with **Use** or **Download & use**. These voices read the original text. They do not translate it.

| Language | Narrators | Download |
| --- | --- | --- |
| American English | Heart, Bella, Michael, Fenrir | Included |
| British English | Emma, Isabella, George, Daniel | Included |
| Spanish (Spain) | Luna and Sol | One shared 22 MB pack |
| Spanish (Spain) | Dave | 19 MB |
| Romanian (Romania) | Mihai | 19 MB |

The English voices use [Kokoro](https://huggingface.co/hexgrad/Kokoro-82M). The Spanish and Romanian voices use [Piper models](https://github.com/k2-fsa/sherpa-onnx/releases/tag/tts-models) with [sherpa-onnx](https://github.com/k2-fsa/sherpa-onnx/tree/v1.12.29). Luna and Sol are display names for the female and male Sharvard speakers. See the [credits](app/src/main/assets/Voice-Credits.txt) and [model cards](app/src/main/assets/piper).

All previews are included. The app uses its internet permission for optional voice downloads from this repository on GitHub. It checks the expected length and SHA-256 digest before installing a pack. Folio does not upload book text or listening history. After download, synthesis runs offline with sentence highlighting. The first use unpacks the speech model. Generation may take a few seconds and consume extra battery. Folio prepares the next sentence during playback.

For additional languages, search **Phone voices**. Folio passes text to your selected Android speech engine for these voices. Use a trusted speech engine. The list is filtered to installed voices marked as offline. Word highlighting depends on engine timing support.

## Documents

Selectable PDF text, unprotected EPUB, DOCX, ODT, HTML, Markdown and plain text in UTF-8 or BOM-marked UTF-16. Markdown is read as plain text. Text is reflowed and divided into sentences, with long sentences split into shorter units. PDFs with columns, repeated headers, unusual fonts or mixed image and text pages can have missing or out-of-order content. No OCR or DRM support. File imports are limited to 100 MB and 4 million extracted characters, with additional limits on decompressed text.

## Build

Run `python3 tools/voices.py` first with Python 3, curl and xz installed. This downloads and verifies the pinned speech runtime and model archive, selects eight voice embeddings and prepares the compressed Android assets. See [voice credits](app/src/main/assets/Voice-Credits.txt) for component licenses and upstream sources.

Use Android Studio with JDK 17, Android SDK 35 and Gradle 8.9. Open the Folio directory and sync, or run `gradle :app:assembleDebug` from this directory with Gradle installed. The project has no wrapper or signing keys. A locally built APK has a different signature and requires uninstalling the supplied test build first, which erases saved books.

The supplied APK was compiled with Eclipse ECJ, Android SDK 35 build tools and PDFBox Android 2.0.27.0 with Bouncy Castle 1.72. License files are in app/src/main/assets. The standalone tests/ReadingTest.java runs on JDK 17 with app classes, android.jar and PDFBox on the classpath. It covers text segmentation and decoding. tests/NeuralTest.java extracts the APK assets and exercises each voice using the matching sherpa-onnx Linux JNI runtime. tests/PacksTest.java checks interrupted downloads, model hashes, and audio from all four Piper voices. The test takes a directory containing the English espeak-ng-data directory with es_dict and ro_dict added, plus the three numbered token files from assets/piper. tests/RecordingTest.java checks persistent audio, interrupted generation, ordering, deletion, PCM conversion and export. Pass a temporary WAV output path as its argument. Device playback, upgrades and visual behavior still require Android testing.
