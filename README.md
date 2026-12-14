# Folio for Android

[Download Folio 1.1 for Android](https://raw.githubusercontent.com/Cuby2000/Folio/v1.1/downloads/Folio-1.1.apk) · [Previous version](https://github.com/Cuby2000/Folio/releases/tag/v1.0)

Install the APK on a 64-bit ARM phone running Android 8 or later. On Samsung, open My Files → Downloads, tap Folio-1.1.apk and choose Update if you already have version 1.0. Keep the previous installation to retain your books and positions. The installer includes all eight voices. Allow about 300 MB for the installed app and its unpacked model, plus room for the installer and your books.

This is a self-signed test build. Open Folio and press Play for a short original story. Tap + to choose a file or paste text. The books icon opens the library. Tap a sentence to start there. The arrows move by sentence, the slider seeks through the document and the speed control ranges from 0.6× to 2×. Pause and resume restart the current sentence. Press the phone's power button to listen with the display off.

## Speech and privacy

Tap **Voice** at the bottom right. In **Natural**, tap the play buttons to compare eight English narrators reading the same sentence. Tap **Use** to save your choice. Heart is the initial choice on English-language devices.

| Accent | Female voices | Male voices |
| --- | --- | --- |
| American | Heart, Bella | Michael, Fenrir |
| British | Emma, Isabella | George, Daniel |

[Kokoro](https://huggingface.co/hexgrad/Kokoro-82M) runs on the phone with [sherpa-onnx](https://github.com/k2-fsa/sherpa-onnx/tree/v1.12.29). Natural voices follow the text by sentence. The first launch unpacks the model. Speech starts after the first sentence is generated. Folio prepares the next sentence during playback. On slower phones or at fast speeds there may be gaps. Neural narration can use more battery.

For other languages, choose **Phone voices**. Search by language or region and preview the current sentence. Phone voices can highlight words if the speech engine reports timing data. Android voice settings may offer additional languages. If you switch Android speech engines, restart Folio.

Folio has no internet permission. Natural voices run entirely inside the app. Phone voices send text to your selected Android speech engine and are filtered for installed voices marked as offline. Use a trusted speech engine. It stores extracted text and reading positions in private app storage. Library → Remove current deletes the local copy. The original document is unchanged. Speech is synthesized during playback. There is no audio file export.

## Documents

Selectable PDF text, unprotected EPUB, DOCX, ODT, HTML, Markdown and plain text in UTF-8 or BOM-marked UTF-16. Markdown is read as plain text. Text is reflowed and divided into sentences, with long sentences split into shorter units. PDFs with columns, repeated headers, unusual fonts or mixed image and text pages can have missing or out-of-order content. No OCR or DRM support. File imports are limited to 100 MB and 4 million extracted characters, with additional limits on decompressed text.

## Build

Run `python3 tools/voices.py` first with Python 3, curl and xz installed. This downloads and verifies the pinned speech runtime and model archive, selects eight voice embeddings and prepares the compressed Android assets. See [voice credits](app/src/main/assets/Voice-Credits.txt) for component licenses and upstream sources.

Use Android Studio with JDK 17, Android SDK 35 and Gradle 8.9. Open the Folio directory and sync, or run `gradle :app:assembleDebug` from this directory with Gradle installed. The project has no wrapper or signing keys. A locally built APK has a different signature and requires uninstalling the supplied test build first, which erases saved books.

The supplied APK was compiled with Eclipse ECJ, Android SDK 35 build tools and PDFBox Android 2.0.27.0 with Bouncy Castle 1.72. License files are in app/src/main/assets. The standalone tests/ReadingTest.java runs on JDK 17 with app classes, android.jar and PDFBox on the classpath. It covers text segmentation and decoding. tests/NeuralTest.java extracts the APK assets and exercises each voice using the matching sherpa-onnx Linux JNI runtime. Device playback, speech quality and visual behavior still require Android testing.
