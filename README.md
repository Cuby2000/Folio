# Folio for Android

[Reader 1.18 installation, Studio 1.17 transfer and update signing](READER.md) · [Releases](https://github.com/Cuby2000/Folio/releases)

## Legacy Folio

## Audiobook preview for ARM64 Android 8 and later

Choose the APK attached to the [prerelease](https://github.com/Cuby2000/Folio/releases) matching the desired revision. The 1.10 preview contains the reader, library, handwriting, dictionaries, PDF support, translations, chapters and the offline voice engines. It uses `app.folio.preview` with its own storage. Original Folio (`app.folio`) and Folio Dev (`app.folio.dev`) can remain installed. A previous preview may use a different debug signing key. **Keep your existing installation if Android refuses to update it.** Uninstalling erases private app data. The preview cannot import another app's private storage automatically.

Open **Character voices · Demo → Test now · Spanish**. At default settings, the Spanish script plays locally rendered clips made by the same synthesis pipeline. Edit the text to synthesize live. Select Lola for Mara or compare the previous delivery (Pocket for Mara, 12-step Supertonic and the old pitch processing for Spanish). The comparison shares the current text normalization and playback code. English is synthesized live. Both demos have independent controls for environmental ambience, initially off.

## Spanish voice choices

* [Supertonic 3](https://huggingface.co/Supertone/supertonic-3) provides ten consistent voices in one bundled quantized model. Six synthesis steps worked well on a short Spanish date and name probe. The desktop tests also found that speech tags could produce stray syllables, so the demo uses written laughter. Whispering and shouting are approximations. No pitch resampling is applied to the new delivery.
* [Pocket Spanish](https://huggingface.co/Duf-1/pocket-tts-sherpa-onnx) provides Lola. Her Spanish output was fast in syllables per second but more expensive to synthesize and less reliable at the beginning of the test passage. It remains selectable offline. Existing Piper and Kokoro downloads remain supported. Sherpa 1.13.8 retains the phoneme frontend for those packs.
* [Chatterbox](https://huggingface.co/ResembleAI/chatterbox) has separate Spain and Latin American variants and an exaggeration control. [Qwen3-TTS CustomVoice](https://huggingface.co/Qwen/Qwen3-TTS-12Hz-0.6B-CustomVoice) offers Spanish with natural-language instructions. Neither has a validated drop-in path through this APK's Sherpa Android bindings. Both require additional model storage and runtime work. They have not been benchmarked on a phone here.

A local rule system weighs nearby narration and speaker cues, with limited handling of negation and irony. It can miss implied feelings. The streaming player queues up to three future clips and advances sentence positions from the playback head. Selected neighboring prose sentences use joint generation with a measured pause boundary. Ambiguous boundaries fall back to separate synthesis. For slow phones, prepare a saved recording before playback.

Run `python3 tools/voices.py` and `gradle -PfolioPreview :app:assembleDebug` with JDK 17, Gradle 8.9 and Android SDK 35. For offline quality probes, install `sherpa-onnx==1.13.8`, `soundfile` and `numpy`, then run `python3 tests/narration_probe.py` in a scratch directory using the script's absolute path. It writes WAV files, real-time factors and Linux peak RSS. Pass `--demo` to regenerate the bundled Spanish clips after changing the script or voice settings. Check pronunciation and timing before committing them.

## Optional contextual background sound (source update)

Open **Settings → Background sounds**. Contextual ambience is disabled by default and only downloads or plays if enabled. Classical music has been removed. The volume control keeps ambience below narration. Folio recognizes English and Spanish setting and mood cues in the current and five preceding sentences. If no matching cue remains, the corresponding layer fades to silence. It stops on pause, audio-focus loss, and playback end. The setting applies across books.

The catalog contains seven environmental recordings (rain, fire, café chatter, forest, ocean, wind and a nighttime pond). Fixed Wikimedia Commons audio files download on demand and are cached for offline use. This does not add audio files to the APK or upload book text. Background layers do not modify exported recordings. Individual tracks are public domain, CC0, or CC BY 3.0, with original creators, source pages, license links and playback modifications listed under **Recording credits & licenses** and in `SoundScenes.java`. Scene selection is heuristic, not a semantic AI model, so ambiguous passages may be missed or misclassified.

Standalone scene tests: `javac -d /tmp/folio-sound app/src/main/java/app/folio/SoundScenes.java tests/SoundScenesTest.java && java -cp /tmp/folio-sound app.folio.SoundScenesTest`. Download, Android audio mixing, and fades require device testing.

## Discover and settings in Folio 1.9

Folio opens directly in the reader. To import a folder or multiple documents, tap the **sliders → Import documents**. The **+** menu still lets you open a single file, paste text or discover books.

Open **Library → Discover books** to browse the featured book, included titles and more recommendations. Swipe the categories sideways for self-help, memoirs, stories and ideas. Search by title or author, then tap **Download** on the edition you want. A progress panel shows which book is being saved. Tap **Open** once it’s ready or stay on the page to save another book. **My downloads** shows catalog books saved to this device, including books acquired in earlier versions.

Settings, prompts, book menus, selection lists and playback controls use Folio’s own styling. Android handles system surfaces such as the document picker, keyboard, permissions and notification layout.

## Notes and highlights in Folio 1.8

**Hold a sentence** to pause narration and write a note on that passage. Choose gold, mint or lilac. You can also tap a color to highlight without typing. A colored mark stays beside the sentence during playback. Hold it again to edit the same note. For a thought about the entire book, tap **Notes → Book note**.

- Open **Notes** beside the book title or in the sliders menu. Switch between **This book** and **All books**. The newest edits appear first. Search titles, quotes and your own words.
- Tap a result and choose **Go to text** to return to its passage. Saved audio uses the source book’s sentence numbers, even for partial recordings. A translation has its own notes.
- **Export** writes the current scope and search results as a UTF-8 text file with titles, locations and quotations. Clear the search and select **All books** to export everything.
- **Delete** asks for confirmation. Removing a book keeps your notes in **All books**. You can still read, edit and export them. Jumping back requires the original library entry.

Notes save on the phone after a short typing pause and when you leave the editor. Wait for **Saved on device** to confirm a write. If a save fails, retry before closing. Each note has its own versioned record. Folio queues writes in order, syncs a temporary file and replaces the previous copy atomically. Updates keep the app’s private data. Uninstalling or clearing storage deletes it. Export important notes for a separate readable copy.

The interaction draws on [Google Play Books notes](https://support.google.com/googleplay/answer/3165868?hl=en). The combination of position and quote follows ideas from [Readium locators](https://readium.org/architecture/models/locators/) and [W3C annotation selectors](https://www.w3.org/TR/annotation-model/#text-quote-selector). The implementation follows Android guidance on [persistent storage](https://developer.android.com/topic/libraries/architecture/saving-states) and [atomic file writes](https://developer.android.com/reference/android/util/AtomicFile). The Java storage tests in `tests/NotesTest.java` exercise ordered updates, reopening, failure recovery, audio mapping, export and deletion.

## Language and document setup in Folio 1.7

On first launch, Folio follows the phone’s main language. The interface supports English, Spanish, Romanian and French, with English as the fallback. Tap the sliders in the reader and choose **App language** to override the setting or return to **Follow phone**. On Android 13 and later the choice is shared with Android’s app language settings. This changes interface labels. Books, catalog titles and the original sample story keep their own text. Use **Translate** to create a translated copy.

**Automatic offline voice** starts enabled. Folio checks for a matching narrator when opened or after a language change. It downloads one pack if missing, including over mobile data. English uses Kokoro (87 MB), Spanish uses the Spain pack (22 MB), Romanian uses Mihai (19 MB) and French uses Siwis (64 MB). Other phone languages can use the wider voice catalog when available. Books with a saved voice keep that choice. In the sliders menu, tap the voice status to retry after a failure, or turn automatic downloads off for future selections.

Use **Settings → Import documents → Choose folder** to search a folder and its subfolders, or **Select files** to pick several documents at once. Android limits access to the root of Downloads on recent devices. In that case, long-press a file in the picker to begin a multiple selection. Folio only reads what you select. It does not prompt or scan at startup.

Folio imports readable PDF, EPUB, DOCX, ODT, plain text, Markdown and HTML files privately on the device. Existing files stay where they are. Repeat batch imports skip the same document ID and size while the library copy exists. A replacement of exactly the same size can be opened separately with **Open file**. Hidden files, locked documents, image-only scans and oversized files may be skipped or fail. The import summary reports saved, repeated and failed items.

## Discover books in Folio 1.6

Open **Library → Discover books** or **+ → Discover books**. Browse 55 picks across self-help, memoirs, stories and ideas. Three complete books are included for offline reading. Listening requires a previously downloaded voice or an installed Android voice.

- [As a Man Thinketh](https://www.gutenberg.org/ebooks/4507) by James Allen
- [Narrative of the Life of Frederick Douglass, an American Slave](https://www.gutenberg.org/ebooks/23) by Frederick Douglass
- [The Adventures of Sherlock Holmes](https://www.gutenberg.org/ebooks/1661) by Arthur Conan Doyle

Enter a title or author and tap **Search**. Discover searches a bundled [Project Gutenberg catalog](https://www.gutenberg.org/ebooks/offline_catalogs.html) with 78,518 text entries and sends the query to [Gutendex](https://gutendex.com/) and [English Wikisource](https://en.wikisource.org/). The local library search stays private until you choose Discover. Gutenberg and Gutendex share edition IDs, so duplicates appear once. Wikisource searches by title. Results arrive independently and may include index pages or editions without downloadable text. Tap an availability warning to search again.

Tap Download to save an edition to your library, then Open to read it. For Gutenberg editions, Folio requests the same text from www.gutenberg.org and gutenberg.pglaf.org in parallel. Both can use mobile data. The first complete response with matching book number and text markers wins. Wikisource uses its own [EPUB export service](https://ws-export.wmcloud.org/). If the download fails, tap **Retry** or pick another edition. Saved copies work offline and can be translated, narrated and removed like imported files. Removing a starter book from the library leaves its bundled copy available in Discover.

WeLib disallows automated search and downloads in its [site guidance](https://welib.org/robots.txt). **Discover → Sources** offers a browser shortcut and **Open file** for manual imports. Check copyright in your location before downloading or sharing. The three bundled Project Gutenberg texts retain the complete original files and licenses in compressed form. The reader skips their distribution notices during narration.

The index and starter books are already in the repository. To rebuild them, run `python3 tools/books.py /tmp/folio-books` with a fresh cache. The catalog changes over time. `tests/BooksTest.java` checks featured IDs, complete starter texts, malformed downloads, search, fallback and failure. The optional live test takes a directory with Gutendex and Wikisource sample JSON files named gut and ws3 and uses a desktop org.json implementation.

## New in Folio 1.5

The reader pairs Source Serif 4 with DM Sans and uses a hand-drawn landscape generated from each book’s ID. The same cover follows a book between the library and reader. Use the headphones for saved audio, sliders for reading tools, books for the library and + to import. Hold an icon for its label.

The redesign draws on [visual hierarchy research](https://www.nngroup.com/articles/visual-hierarchy-ux-definition/), [Android accessibility guidance](https://developer.android.com/guide/topics/ui/accessibility/apps) and [design guidance on repetitive generated layouts](https://github.com/anthropics/skills/blob/main/skills/frontend-design/SKILL.md). The focus is the current sentence and the primary play button. Voice rows share a single list with dividers, so sizes and sources are easy to compare.

## Translate a book

1. Open the source document. Tap **Translate** under its title or **Settings → Translate & listen**.
2. Select the book’s language and the language you want to hear. English, Spanish and Romanian have dedicated narrators. Other destinations appear when Google ML Kit supports the language and Folio has a matching downloadable pack or installed offline phone voice.
3. Tap **Translate & listen** to save a separate library copy and start narration when translation finishes. **Save translated text** skips the voice download. Keep the translation screen open. **Pause** saves completed sentences. Choose the same languages on the same book to resume. Selecting a completed version opens it again.
4. Listening saves generated audio. To render the entire translation, open that version and select **Audio → Make full audiobook**.
5. In **Audio**, find the book and language. **Delete audio** in the group header clears that language’s recordings for just that book after confirmation. **Delete** on a single row removes one recording. Neither option deletes translated text, other books, other languages or exported WAV files. To remove the translated text separately, use that copy’s **Library → ⋮ → Remove from library**.

**Translation and privacy.** [Google ML Kit](https://developers.google.com/ml-kit/language/translation/android) translates extracted text on the device. First use may download about 30 MB per non-English language from Google. Downloaded language models work offline. ML Kit may send diagnostic and usage information to Google. Folio does not upload your book for translation. Machine translation may lose context, particularly when translating between two non-English languages through English. Spanish narration uses voices from Spain. The translator offers general Spanish.

## Saved audio

Folio automatically keeps the sentences it generates while reading, including the next sentence it prepares ahead. **Audio** shows separate recordings for each book, voice and speed, along with duration, size and sentence count. A partial recording plays or exports only the saved sentences in book order. Open the source book to change voices or generate missing sentences.

* **Make full audiobook** fills in missing sentences without playing the book aloud. Keep the Audio screen open for this operation. You can stop, leave and resume later. Finished sentences are kept.
* **Play** replays saved sound without running a speech model. The text follows along if the source book is still in your library.
* **Export** lets you choose a location for a mono WAV file up to 4 GB. Exports are unencrypted and independent of the app.
* **Delete** asks for confirmation and removes only the selected recording. Removing the source text from Library leaves saved recordings intact. Playing the source again can create new audio.

There is no automatic eviction. Allow roughly 160–175 MB per hour per version for Natural voices. A low-space check stops new saves before storage fills up. Normal updates preserve recordings. Clearing app data or uninstalling erases internal recordings, so export important audio first. Versions before 1.3 did not store audio and cannot supply previous recordings. Android phone voices must return audio through the speech API to be saved.

## Listening tools

Open **Settings** to find a word or phrase in the book, jump to a sentence, add or revisit bookmarks, or set a sleep timer for 5–90 minutes or the end of the sentence. Hold a sentence and tap Bookmarks below the note editor to bookmark it. Choose repeat playback, keep the display awake, change text size and typeface, increase line spacing or darken the reading page.

## Library and playback

Open **Library** to search by title, browse recently opened books, sort alphabetically or star favorites. Tap a title to read or press its play button to listen from the saved sentence. Use the menu on a book to rename it or remove its local copy. The original file is untouched. **Open file** and **Paste text** add documents.

Folio stores imported text privately on the phone. It saves the current sentence, completion status, voice and speed separately for each book. Settings from older versions are used as defaults. Normal in-place updates retain the library, positions, preferences, favorites and downloaded voices. Uninstalling or clearing storage erases this local data. There is no cloud backup.

Start playback before leaving Folio. A media playback service keeps reading when you go Home, lock the screen or dismiss the task from Recents. The media notification has playback controls. Paused sessions can stay available for up to 20 minutes. A force stop, system task manager Stop, device restart or installing an update interrupts playback. If Samsung stops background audio, check Settings → Apps → Folio → Battery and ensure background use is allowed.

Tap a sentence to start there. The arrows move by sentence, the slider seeks through the document and speed ranges from 0.6× to 2×. Resume starts at the beginning of the saved sentence.

## Chapter navigation

Open **Chapters** to see the current section and jump to another heading. In books with nested headings, **Outline** groups chapters under books or units and sections under chapters. Use **+** and **−** to open and close a branch. Tap its title to read from there. Search also finds headings inside closed branches. Turn off **Outline** for a flat list. Folio remembers this choice separately for each book.

The on-device index uses the existing text and sentence positions. It recognizes common Bible book names and chapter/verse references, numbered textbook sections such as 2.3.1, and Markdown headings. New EPUB and HTML file imports also use heading tags. PDFs with embedded bookmarks keep their chapter hierarchy and jump to the matching text on the destination page. When a text anchor is unavailable, the link opens the original PDF at the bookmark. Folio builds a local reader cache the first time it opens a book with the updated app. Results depend on the headings and line breaks preserved during extraction. Navigation never rewrites the text or reorders playback.

## Speech and privacy

Tap **Voice → Explore** and search by language, region or name. Tap the down arrow once to download a pack. Collections open a speaker list after download. Tap **Play** to hear a prerecorded sample in the voice library or character picker. Hold **Play** to preview live speech with your settings. **Use** confirms a voice. The editable character test continues to read the entered text.

The preview APK includes 90 Qwen recordings (nine voices in each of ten languages), 20 Supertonic recordings, Lola, 49 Kokoro samples and four original Piper samples. These work offline before model preparation. Additional Piper voices may need an initial sample download. Phone voices use Android's installed engine. Folio caches generated previews for reuse.

Folio 1.5 adds 111 [Piper packs on Hugging Face](https://huggingface.co/csukuangfj/models?search=vits-piper) with 1,687 speaker selections across 36 languages. These are model slots, including styles and speakers within shared datasets. Quality, pronunciation and speaker distinctness vary. Try LibriTTS for US English, VCTK for UK English or search for Spain to find the additional Spanish narrators. Hold a row to see the source files. Check the individual model’s terms before sharing recordings. [Catalog.java](app/src/main/java/app/folio/Catalog.java) records model names, sizes, speaker counts and hashes. The APK includes pronunciation data and phoneme tables for these packs. Model weights download only when requested.

The original packs are hosted on GitHub. Changing the voice reads the current text. Use Translate to change the language of the text.

| Language | Narrators | Download |
| --- | --- | --- |
| American English | Heart, Bella, Michael, Fenrir | Shared 87 MB English pack |
| British English | Emma, Isabella, George, Daniel | Shared 87 MB English pack |
| Spanish (Spain) | Luna and Sol | One shared 22 MB pack |
| Spanish (Spain) | Dave | 19 MB |
| Romanian (Romania) | Mihai | 19 MB |

The English voices use [Kokoro](https://huggingface.co/hexgrad/Kokoro-82M). The Spanish and Romanian voices use [Piper models](https://github.com/k2-fsa/sherpa-onnx/releases/tag/tts-models) with [sherpa-onnx](https://github.com/k2-fsa/sherpa-onnx/tree/v1.12.29). Luna and Sol are display names for the female and male Sharvard speakers. See the [credits](app/src/main/assets/Voice-Credits.txt) and [model cards](app/src/main/assets/piper).

The original English voices share one download on fresh installations. The app reuses the unpacked English model from older versions when available. In addition to translation model downloads, Folio uses its internet permission for optional voice downloads from GitHub or Hugging Face and their download servers. It checks the expected length and SHA-256 digest before installing a pack. If a download fails, the picker shows the error and offers Retry. Folio does not upload book text or listening history. After download, synthesis runs offline with sentence highlighting. The first use unpacks the speech model. Generation may take a few seconds and consume extra battery. Folio prepares the next sentence during playback.

For additional languages, search **Phone voices**. Folio passes text to your selected Android speech engine for these voices. Use a trusted speech engine. The list is filtered to installed voices marked as offline. Word highlighting depends on engine timing support.

## Documents

Selectable PDF text, unprotected EPUB, DOCX, ODT, HTML, Markdown and plain text in UTF-8 or BOM-marked UTF-16. Markdown is read as plain text. Text is reflowed and divided into sentences, with long sentences split into shorter units. PDFs with columns, repeated headers, unusual fonts or mixed image and text pages can have missing or out-of-order content. Local PDF imports have no fixed byte cap. Folio checks free space while streaming to disk and reserves 32 MB. Device storage, available memory, the file provider and Android PDF support can still limit imports. Other files are limited to 100 MiB. Backup restoration retains its 32 GiB total archive limit. Narration supports up to 16 million extracted characters for PDFs and four million for other formats. When extraction stops early, Folio keeps the complete original and shows the last processed page in Tools. Additional limits apply to decompressed text. Folio respects PDF extraction permissions and does not support DRM.

Open **Tools → Original PDF → Select text** to recognize the displayed page locally, even for an existing import. Tap an underlined word or hold and drag over several words, then tap **Copy**. **Page text** opens a selectable transcript with **Copy all**. The recognition result is held only for the current page. **Done** returns to scrolling and drawing. This works independently of the import switch.

**+ Add → Detailed PDF scan** runs the slower, offline scan on the first import. It includes image text and two-column ordering. For an existing import, **Tools → Rescan saved PDF** retries small headings and decorated initials using magnified regions. Installed dictionaries can flag doubtful readings. Text corrections require matching evidence from the page image, and historical spelling is preserved. The rescan opens a separate reading copy and keeps existing notes and recordings.

To include scanned pages in narration, enable **+ Add → Read text in PDF images** before importing. This switch starts off and remembers your choice for future imports. Folio uses the bundled [ML Kit Latin text recognizer](https://developers.google.com/ml-kit/vision/text-recognition/v2/android) offline on pages containing images. It keeps selectable text and appends additional recognized lines at the end of each page. Recognition can miss handwriting, small print and low-resolution text, or repeat slightly different versions of selectable text. Large scans may take time and need extra temporary storage. Existing library copies and recordings stay unchanged.

## Build

Run `python3 tools/voices.py` first with Python 3 and curl installed. This downloads and verifies the pinned speech runtime and model archive, selects eight voice embeddings and prepares the compressed Android assets. See [voice credits](app/src/main/assets/Voice-Credits.txt) for component licenses and upstream sources.

Use Android Studio with JDK 17, Android SDK 35 and Gradle 8.9. Open the Folio directory and sync, or run `gradle :app:assembleDebug` from this directory with Gradle installed. The project has no wrapper or signing keys. A locally built APK has a different signature and requires uninstalling the supplied test build first, which erases saved books.

The supplied APK was compiled with Android Gradle Plugin 8.7.3, JDK 17, Android SDK 35 build tools and PDFBox Android 2.0.27.0 with Bouncy Castle 1.72. License files are in app/src/main/assets. The standalone tests/ReadingTest.java runs on JDK 17 with app classes, android.jar and PDFBox on the classpath. It covers text segmentation and decoding. tests/NeuralTest.java uses downloads/voices/english.xz and extracts the APK assets and exercises each voice using the matching sherpa-onnx Linux JNI runtime. tests/CatalogTest.java checks speaker IDs, two sample downloads, synthesis and corrupt replacement rejection. Pass the dictionary root, then a folder containing the LibriTTS high model as sample.onnx and Siwis medium as french.onnx. tests/PacksTest.java checks interrupted downloads, model hashes, and audio from all four Piper voices. The test takes a directory containing the English espeak-ng-data directory with es_dict and ro_dict added, plus the three numbered token files from assets/piper. tests/RecordingTest.java checks persistent audio, interrupted generation, ordering, deletion, PCM conversion and export. Pass a temporary WAV output path as its argument. tests/TranslationTest.java uses fixed test translations to check resume, truncated journal recovery, voice selection and selective deletion. Live ML Kit translation, device playback, upgrades and visual behavior still require Android testing.

## Qwen narration modes

Open any Spanish book and tap **Qwen · Audiobook** to choose Single narrator (one expressive voice) or Character voices (automatic cast). Both modes use the same installed Qwen model, support full background generation, compressed audio and optional word alignment, and keep their recordings separate. Previous character-mode recordings retain their existing identity.
