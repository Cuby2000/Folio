# Folio for Android

[Download Folio.apk](https://raw.githubusercontent.com/Cuby2000/Folio/v1.0/downloads/Folio.apk) · [ZIP with the installer](https://raw.githubusercontent.com/Cuby2000/Folio/v1.0/downloads/Folio-Android-1.0.zip)

Install Folio.apk on Android 8 or later. This is a self-signed test build. Open Folio and press Play for a short original story. Tap + to choose a file or paste text. The books icon opens the library. Tap a sentence to start there. The arrows move by sentence, the slider seeks through the document and the speed control ranges from 0.6× to 2×. Pause and resume restart the current sentence. Press the phone's power button to listen with the display off.

## Speech and privacy

Voice opens the list of installed offline voices. Voice settings opens Android's speech settings where your engine may offer additional language and voice data. Download high-quality local voices for the language of your book. If you change engines, close Folio and reopen it. Word highlighting depends on engine timing support. Sentence highlighting always works independently of word timing.

Folio sends text to the phone's selected Android speech engine and filters for installed voices marked as offline. Use a trusted speech engine. Folio itself has no internet permission. It stores extracted text and reading positions in private app storage. Library → Remove current deletes the local copy. The original document is unchanged. Speech is synthesized during playback. There is no audio file export.

## Documents

Selectable PDF text, unprotected EPUB, DOCX, ODT, HTML, Markdown and plain text in UTF-8 or BOM-marked UTF-16. Markdown is read as plain text. Text is reflowed and divided into sentences, with long sentences split into shorter units. PDFs with columns, repeated headers, unusual fonts or mixed image and text pages can have missing or out-of-order content. No OCR or DRM support. File imports are limited to 100 MB and 4 million extracted characters, with additional limits on decompressed text.

## Build

Use Android Studio with JDK 17, Android SDK 35 and Gradle 8.9. Open the Folio directory and sync, or run `gradle :app:assembleDebug` from this directory with Gradle installed. The project has no wrapper or signing keys. A locally built APK has a different signature and requires uninstalling the supplied test build first, which erases saved books.

The supplied APK was compiled with Eclipse ECJ, Android SDK 35 build tools and PDFBox Android 2.0.27.0 with Bouncy Castle 1.72. License files are in app/src/main/assets. The standalone tests/ReadingTest.java runs on JDK 17 with app classes, android.jar and PDFBox on the classpath. It covers text segmentation and decoding. Device playback, speech quality and visual behavior require Android testing.
