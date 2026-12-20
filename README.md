# Folio for Android

## Audiobook preview for ARM64 Android 8 and later

Choose the APK attached to the [prerelease](https://github.com/Cuby2000/Folio/releases) matching the desired revision. The 1.10 preview contains the reader, library, handwriting, dictionaries, PDF support, translations, chapters and the offline voice engines. It uses `app.folio.preview` with its own storage. Original Folio (`app.folio`) and Folio Dev (`app.folio.dev`) can remain installed. A previous preview may use a different debug signing key. **Keep your existing installation if Android refuses to update it.** Uninstalling erases private app data. The preview cannot import another app's private storage automatically.

Open **Character voices · Demo → Test now · Spanish**. At default settings, the Spanish script plays locally rendered clips made by the same synthesis pipeline. Edit the text to synthesize live. Select Lola for Mara or compare the previous delivery (Pocket for Mara, 12-step Supertonic and the old pitch processing for Spanish). The comparison shares the current text normalization and playback code. English is synthesized live. Both demos have independent controls for ambience and music, initially off.

## Spanish voice choices

* [Supertonic 3](https://huggingface.co/Supertone/supertonic-3) provides ten consistent voices in one bundled quantized model. Six synthesis steps worked well on a short Spanish date and name probe. The desktop tests also found that speech tags could produce stray syllables, so the demo uses written laughter. Whispering and shouting are approximations. No pitch resampling is applied to the new delivery.
* [Pocket Spanish](https://huggingface.co/Duf-1/pocket-tts-sherpa-onnx) provides Lola. Her Spanish output was fast in syllables per second but more expensive to synthesize and less reliable at the beginning of the test passage. It remains selectable offline. Existing Piper and Kokoro downloads remain supported. Sherpa 1.13.8 retains the phoneme frontend for those packs.
* [Chatterbox](https://huggingface.co/ResembleAI/chatterbox) has separate Spain and Latin American variants and an exaggeration control. [Qwen3-TTS CustomVoice](https://huggingface.co/Qwen/Qwen3-TTS-12Hz-0.6B-CustomVoice) offers Spanish with natural-language instructions. Neither has a validated drop-in path through this APK's Sherpa Android bindings. Both require additional model storage and runtime work. They have not been benchmarked on a phone here.

A local rule system weighs nearby narration and speaker cues, with limited handling of negation and irony. It can miss implied feelings. The streaming player queues up to three future clips and advances sentence positions from the playback head. Selected neighboring prose sentences use joint generation with a measured pause boundary. Ambiguous boundaries fall back to separate synthesis. For slow phones, prepare a saved recording before playback.

Run `python3 tools/voices.py` and `gradle -PfolioPreview :app:assembleDebug` with JDK 17, Gradle 8.9 and Android SDK 35. For offline quality probes, install `sherpa-onnx==1.13.8`, `soundfile` and `numpy`, then run `python3 tests/narration_probe.py` in a scratch directory using the script's absolute path. It writes WAV files, real-time factors and Linux peak RSS. Pass `--demo` to regenerate the bundled Spanish clips after changing the script or voice settings. Check pronunciation and timing before committing them.

## Optional contextual background sound (source update)

Open **Settings → Background sound & music**. Contextual ambience and classical music are independently disabled by default; neither downloads or plays unless enabled while narration is playing. Two separate volume controls keep background layers below the spoken voice. Folio recognizes English and Spanish setting and mood cues in the current and five preceding sentences. If no matching cue remains, the corresponding layer fades to silence. It stops on pause, audio-focus loss, and playback end. The setting applies across books.

The catalog contains seven environmental recordings (rain, fire, café chatter, forest, ocean, wind and a nighttime pond) and five classical recordings (Satie, Bach and Chopin). Fixed Wikimedia Commons audio files download on demand and are cached for offline use. This does not add audio files to the APK or upload book text. Background layers do not modify exported recordings. Individual tracks are public domain, CC0, or CC BY 3.0, with original creators, source pages, license links and playback modifications listed under **Recording credits & licenses** and in `SoundScenes.java`. Scene selection is heuristic, not a semantic AI model, so ambiguous passages may be missed or misclassified.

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

## Speech and privacy

Tap **Voice → Explore** and search by language, region or name. Tap the down arrow once to download a pack. Collections open a speaker list after download. In **Downloaded**, tap a collection to change speakers, play to preview the current sentence and **Use** to confirm. The original twelve voices also have short samples available before download.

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

Selectable PDF text, unprotected EPUB, DOCX, ODT, HTML, Markdown and plain text in UTF-8 or BOM-marked UTF-16. Markdown is read as plain text. Text is reflowed and divided into sentences, with long sentences split into shorter units. PDFs with columns, repeated headers, unusual fonts or mixed image and text pages can have missing or out-of-order content. No OCR or DRM support. File imports are limited to 100 MB and 4 million extracted characters, with additional limits on decompressed text.

## Build

Run `python3 tools/voices.py` first with Python 3 and curl installed. This downloads and verifies the pinned speech runtime and model archive, selects eight voice embeddings and prepares the compressed Android assets. See [voice credits](app/src/main/assets/Voice-Credits.txt) for component licenses and upstream sources.

Use Android Studio with JDK 17, Android SDK 35 and Gradle 8.9. Open the Folio directory and sync, or run `gradle :app:assembleDebug` from this directory with Gradle installed. The project has no wrapper or signing keys. A locally built APK has a different signature and requires uninstalling the supplied test build first, which erases saved books.

The supplied APK was compiled with Android Gradle Plugin 8.7.3, JDK 17, Android SDK 35 build tools and PDFBox Android 2.0.27.0 with Bouncy Castle 1.72. License files are in app/src/main/assets. The standalone tests/ReadingTest.java runs on JDK 17 with app classes, android.jar and PDFBox on the classpath. It covers text segmentation and decoding. tests/NeuralTest.java uses downloads/voices/english.xz and extracts the APK assets and exercises each voice using the matching sherpa-onnx Linux JNI runtime. tests/CatalogTest.java checks speaker IDs, two sample downloads, synthesis and corrupt replacement rejection. Pass the dictionary root, then a folder containing the LibriTTS high model as sample.onnx and Siwis medium as french.onnx. tests/PacksTest.java checks interrupted downloads, model hashes, and audio from all four Piper voices. The test takes a directory containing the English espeak-ng-data directory with es_dict and ro_dict added, plus the three numbered token files from assets/piper. tests/RecordingTest.java checks persistent audio, interrupted generation, ordering, deletion, PCM conversion and export. Pass a temporary WAV output path as its argument. tests/TranslationTest.java uses fixed test translations to check resume, truncated journal recovery, voice selection and selective deletion. Live ML Kit translation, device playback, upgrades and visual behavior still require Android testing.

## Background tasks and All voices (source update)

Home and the reader have a labeled All voices entry; character demo remains separate. Manual voice downloads, cast packs, automatic narrator downloads, and optional ambience use the persistent Downloads queue. Book, dictionary, artwork, handwriting and translation-model downloads continue to use WorkManager.

Full-book translation and audiobook generation use a started foreground service with progress, pause, and completion notifications and a partial wake lock. Leaving the screen or swiping the task from Recents does not itself cancel processing. Home shows the active processing task. One processing job at a time is supported; playback and book switching remain guarded during that job. After leaving a translation screen, the result is saved in the library instead of interrupting the reader with automatic playback. Android may interrupt tasks due to system quotas, process death, reboot or force-stop; saved sentences can be resumed by selecting the same translation or audiobook again. Downloads can be retried from Downloads. This source update does not automatically restart interrupted generation following process death or reboot.

Device validation required: start each job, back out, lock screen, remove the task from Recents, relaunch and inspect progress, pause using notification and Home, resume without duplicating completed sentences, test no notification permission, airplane mode/retry, and Android 15 foreground-service time limits. Verify completed translations and recordings, voice list accessibility, unchanged library data and voice selection. No build or device tests have been verified for this revision.

## Language-first onboarding (source update)

A dedicated launcher presents a searchable dark language list before the reader, with native language names, common languages first, phone language marked, and voice counts derived from the actual Folio voice catalog. There are no unsupported Android locale-only entries or empty rows. The next step offers a full/available language pack for languages other than English and Spanish. It queues every distinct supported model for that language (shared models only once), the offline dictionary where available, and the English translation pair where supported. Voice download size is estimated separately; dictionaries may require several GB. Pack installation is opt-in and respects Wi-Fi-only selection. English/Spanish included voices remain available. The selected reading language is separate from the interface language; built-in interface localization remains English, Spanish, Romanian and French. Settings → Main reading language allows changing the selection without clearing library data. Existing users of this source branch will see this setup once on the next launcher entry. Some languages do not have offline dictionaries or translation models, so their packs explicitly identify missing resources instead of promising them. The newer Qwen source was not accessible for this change.

Validation required: first launch, second launch, rotation, Back, search (including Arabic and CJK text), large font sizes, dark contrast, accessibility announcements, Wi-Fi and cellular constraints, install/skip, and reopening with a preexisting library. No new APK or device test is verified.

## One-tap audiobook generation

Tap **Generate audiobook** in the reader or on Home for the current book. The service renders silently from the start, skipping existing sentence files of the current narrator/cast and speed edition; it shows percent and an approximate remaining time after enough new sentences have been saved. Tap the progress button or notification to pause, then tap Generate audiobook again to resume. Use Saved audio to replay a finished recording offline. Missing voice models must finish downloading before rendering starts; tap again after installation. One translation or render can run at once, and playback/book switching remain unavailable during a render. Android may interrupt long jobs or force-stop; partial saved audio is retained. Source-only; verify compilation, generation/resumption, notification actions, saved audio playback and phone lock/Recents behavior on a device.

## Compressed audiobooks, live highlighting and optional ambience (source update)

Narration is encoded per sentence as Ogg Opus (40 kbps mono target) on Android 10+ using the platform codec. Original PCM remains supported for old recordings, Android 8/9 and any encode/decode failure. Existing PCM is compressed when Generate audiobook is run again; no voice regeneration is necessary. An encoded segment is decoded and duration-checked before replacement. The original sample rate and count are preserved. Saved audio reports actual storage bytes; WAV export remains decoded PCM. At 40 kbps the payload target is approximately 18 MB/hour before per-sentence container and timing overhead (not a measured app result).

A separate versioned .timing file stores original sample count, per-word character offsets, sample-clock offsets, and a scene ID for each sentence. Word timing is estimated for the accessible neural engines, not forced alignment. Playback uses the actual audio head and preserves sentence indices. Stored scene IDs implicitly start at the sentence boundary and end/change at the next differing cue; background loops are cached once and never mixed into narration. Context rules recognize English/Spanish setting cues with recent context for dialogue; unknown contexts are silent. Ten ambient sources: rain, fire, café chatter, forest birds, ocean, wind, pond, running water, train ride, street sounds. Classical music has been removed. The three new public-domain recordings are credited in SoundScenes.java. Ambient audio is opt-in and downloaded only when needed; no matching file means voice-only playback.

Generate audiobook starts rendering; Listen now can read saved segments using a separate playback executor while the synthesis executor continues. Playback waits if it catches up, and pause playback does not pause generation. The in-app character demo uses the same cache, timing and ambience layers and offers Generate test audio in background, progress, size, word preview, and replay. Demo audio is kept separate from books.

Validation outstanding: Android compilation, real Opus encode/decode quality and file sizes, foreground-service notification transitions, pause/resume while rendering, audio buffer underruns, archived word timing accuracy, actual loop downloads, and demo behavior. Added source-level regression tests for timing metadata and updated scene/storage tests; not executed in this session because the build environment could not access the repository or Android SDK. The newer Qwen implementation is not present in this branch; these changes must be integrated with it before a release.

## Organized reading tools

The reader menu has three quick shortcuts (chapters, search, bookmarks) and five compact groups: Reading & display; Listen & audio; Notes & study; Language & editions; Navigation. Each group has a short description, an icon, and a Back to tools action. Original PDF, drawings, translation and generation controls are conditional on the current book/audio edition. Narrator and character settings apply to the open book. Global downloads, demo, vocabulary, default voice, interface language and offline resource management live on Home / grouped Settings instead. Existing book-specific settings remain available; the voice demo no longer opens a menu that mixes testing with changing the current book. Qwen audiobook and the newer reading-language selector seen in screenshots are not in the accessible December 18 base; retain them under Listen & audio and Language & editions, respectively, when integrating with the newer source. No APK or Android device test verified for this revision.

## Optional antique bookshelf library style

Library → Bookshelf switches from the existing list to a native, scrollable wooden bookshelf with rounded, leather-colored book spines and gold serif titles. The style is remembered across launches. Each real library entry (including the existing sample book) uses its actual title, stable colors/decorative details and a responsive width, usually four books per portrait phone row and up to six on wider screens. Additional rows appear as entries are added; partial rows remain empty where no book exists. Search, favorites, sorting and collection filters still apply. Tap a spine to read, or long-press for the full title and actions (listen, favorite, rename, collections, remove). In bookshelf mode, import, online library, download scanner and saved-audiobook actions remain under Manage to free screen space. Long titles auto-size and may ellipsize; the full title remains available via accessibility/long press. The illustration was used as visual direction, not a static background or copied asset. Android compilation, layout verification and device testing remain outstanding; no new APK verified for this branch.

## Built-in art and textures

The nine original Wikimedia visual resources are now required APK assets, not phone downloads. app/visual-assets.gradle prepares optimized JPEGs during the build (five textures at up to 512 px and four artworks at up to 900 px), using the existing credited Commons files, or optional offline build inputs at app/visual-cache/<id>.jpg. The task fails instead of silently shipping missing images. Gradle's generated asset directory is included in main assets for both debug and release builds. The gallery uses local images directly, retains source credits and reset, and removes bulk download, progress, per-image download and remove-download buttons. On launch, obsolete visual WorkManager jobs are canceled and excluded from download counts; other work and user data are unchanged. Existing downloaded visual files are retained as a compatibility fallback. This change requires a successful online build (or a complete local build cache) to actually package the images; the original files were verified on Commons but could not be downloaded in this environment. No APK was built or verified here. Test on a fresh install in airplane mode, and on upgrade with artwork jobs queued, verifying all nine previews, reading paper/background selection, and unchanged book/voice downloads.

## Simplified voice selection and default English / Spanish resources

The old mixed Character voices popup now delegates to the three-choice current-book voice mode selector (one narrator, English cast, Spanish cast), with the current mode marked. Testing and demo books remain on Home → Voice demo; voice downloads and language resources remain in Settings. The intended Qwen display label is **Ultra Natural Voices** (LanguagePack.ULTRA_NATURAL_LABEL). The Qwen engine and its UI are absent from this branch: integrate the label into its actual voice library category, current-book selection, progress and demo when merging the newer source; do not rename Supertonic or Pocket Spanish to imply they are Qwen.

The English and Spanish full packs now automatically queue on first reader launch after setup or upgrade, using the catalog's distinct downloadable models, both offline dictionaries and the English/Spanish ML Kit translator. Default full-pack jobs use Wi-Fi/unmetered network to avoid unexpected mobile data charges. The 32 English/Spanish Piper catalog files alone total 2.39 GB, excluding Kokoro, other engines and dictionaries. These resources are not all embedded in the APK: ML Kit requires its supported model-download path; large removable resources need separate app data rather than immutable APK assets. Existing included voice assets are retained. Settings → Languages & learning → Offline languages offers pack install and removal. Removal cancels related queued jobs and removes language-specific downloaded voice files, dictionary and the non-English translation model where present; shared and built-in voice resources remain, and deleting a translation model can affect other language pairs. Books, audio and notes are not deleted. The pack is not automatically scheduled again after removal; manual reinstallation remains available. These changes have not been built or tested, and are not a verified predownloaded offline distribution. Test fresh install, upgrade, full pack preparation, cancellation, low storage, removal and manual reinstallation, plus integration with the newer Qwen branch.

## Voice library redesign

The voice library now opens with the current book language selected when supported. All / Offline / Phone tabs, a language selector, search, and one Voice settings button replace the previous tall header. Standard offline voice models are grouped by language, with the book language first; compact rows show a readable name, model/region, offline readiness or size, selection indicator and preview/download action. Spanish smoothing/expression and language-pack storage management are tucked into Voice settings. The bottom Use button supports two-line labels. Theme-aware colors avoid dark-on-dark text. WorkManager changes only refresh the list on voice job state transitions and preserve scroll position.

Ultra Natural Voices must be a separate screen, not a card among standard voice rows. The new VoicePicker.advanced(Runnable openAdvanced) integration point exposes a dedicated Ultra Natural Voices entry when the actual engine destination is supplied; selecting it closes the standard browser and opens the advanced screen. The accessible branch has no Qwen engine or its UI, so this entry is intentionally hidden without a working destination. When merging the newer source, connect the existing Qwen screen to this callback and preserve its existing model and settings: supported language selection, single narrator/multiple voices, preview, background generation, preparation progress and storage/removal; keep all those controls on that screen rather than standard list rows. Preserve the newer engine's existing model-delete behavior and use the established Ultra Natural Voices name for user-facing labels. No APK or Android UI test has been verified for this change.

## Settings redesign

The approved settings concept is implemented as a native grouped sheet with Everyday, Library & audio, and Advanced sections, theme-aware contrast, icons, subtitles, scrolling content and a fixed Close button. Appearance, app and reading language, default voice and offline languages are direct actions. Downloads, storage overview and removable language packs, voice help/demo and vocabulary are reachable below. Advanced includes backup, diagnostics and a reduce-motion preference respected by FolioMotion, common sheets/screens and GlassUI press animation. The existing storage overview and language-pack removal screens are reused, not a new general-purpose file deletion interface. The newer Qwen implementation remains absent from this branch. Android build, screenshot comparison and device validation are outstanding.

## Stability pass — December 20, 2026

Fixed the stale PCM filename check after compressed writes (generation previously could stop after one Opus segment). Rendering now checks the current saved format, ignores/repairs empty interrupted segments, validates segment presence before reporting completion, and updates progress incrementally rather than repeatedly scanning the entire book. Existing saved narration remains reusable; running Generate again can update stored ambience cues and compress older PCM without speech regeneration. Playback can seek during rendering, and stops ambience when buffering; background-sound controls are reachable during generation. The demo avoids refreshing highlight spans every audio clock tick. Service start/stop, timeouts and delayed callbacks have additional guards; narration settings and model removal cannot interrupt an active generation. Downloaded-model removal waits for native model disposal, with serialized file preparation and cancellation checks. Wi-Fi-only queued downloads can explicitly be allowed to use mobile data, with confirmation and no change to future download preferences. Storage overview separates books, audiobooks, demos, sounds and dictionaries.

Regression suite: `bash tests/run-stability.sh`. Four standalone JVM suites passed locally using copies of the relevant Java sources: compressed recording storage (fake codec, not a real Android Opus test), speech timing metadata, contextual sounds including explicit stop cues and negation, and translation journal cancellation/truncation/resumption. The Android SDK and repository checkout are unavailable in the execution environment, so full Gradle compilation and real device tests are NOT verified. This remains the older development branch: integrate the newer Qwen engine, build the APK, verify nine packaged visuals, verify actual language resource downloads/removal and test on Android before release. Word timing remains estimated, context detection is bilingual heuristic rather than an LLM, and interrupted generation resumes manually from saved data. One render/translation at a time; switching books during rendering remains blocked. Full English/Spanish resources are queued after setup, not truly preinstalled in the APK. No existing user files were accessed or removed during this development pass.
