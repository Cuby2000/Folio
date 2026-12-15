# Folio for Android

[Download Folio 1.9 for Android](https://raw.githubusercontent.com/Cuby2000/Folio/v1.9/downloads/Folio-1.9.apk) · [Previous version](https://github.com/Cuby2000/Folio/releases/tag/v1.8)

On a 64-bit ARM phone running Android 8 or later, open the APK in Downloads. **Choose Update and keep your current installation.** Versions 1.0 through 1.9 use the same signing certificate and app ID. Allow about 300 MB for the app and unpacked English model, plus the installer, your library and optional downloads. This is a self-signed build.

## One Folio installation (2.0.1 and later)

Distributable builds from this development branch retain `app.folio.preview2` and the existing persistent `folio-preview` signing key. CI increases the Android version code and uploads only a verified, persistently signed `Folio.apk`. Without the `FOLIO_PREVIEW_SIGNING` repository secret, CI runs checks but publishes no installer; it never creates a new per-run application ID. Local test builds use `app.folio.dev` and must not be distributed. Keep the signing key unchanged across updates. The original signed 1.x app (`app.folio`) has a different identity and signing key; this branch cannot replace it. Before removing old copies, export their available backups and important recordings, restore into the chosen Folio installation and verify the data. Older versions may lack backup/restore or omit downloaded models, recordings or other data.

## Smaller narrator downloads and opt-in dialogue

The installer must include core English phoneme/voice assets; CI fetches the upstream Kokoro vocabulary if absent and verifies required assets inside the APK. Previously downloaded model files are reused and repaired. Startup schedules only the English Heart and Spanish Luna narrator model packs; English Kokoro and Spanish Luna/Sol share speaker weights, so extra speakers within those models require no additional model files. Old automatic queued jobs are cancelled once, not user-requested jobs. Imported and downloaded text is screened locally for conversation patterns. English and Spanish books with detected dialogue offer character narration when the user returns to the main window after acquisition or opens the book, with an explicit yes/no choice saved per book. The character menu allows turning the feature on/off. Attribution is heuristic, not guaranteed for ambiguous lines. Device playback needs validation.

## Scan phone downloads

Add a book or My library → Scan phone downloads locates supported local PDFs, EPUB, TXT, Markdown, DOCX, ODT and HTML in the primary shared Downloads directory and subfolders. Select individual files or all filtered results and import in one batch. Subsequent scans skip unchanged documents previously imported by this scanner. The original files are never altered; imports stay local. Android 11+ blocks root Downloads access through the folder picker, so direct scans require optional explicit all-files special access; Folio limits this scanner to Downloads and retains the narrower multi-file/folder picker. The sideload test build requests this permission; Play distribution would require policy review. Device permission and import testing pending.

## Spanish demo opening and speech-process isolation

The English and Spanish demo texts open directly from built-in constants, without requiring an installed voice or native initialization. Native synthesis is lazy and runs in a private, non-exported :speech process; PCM is exchanged through bounded private temporary files. Binder death, engine exceptions and timeouts report a playback error instead of crashing the reader. File preparation is synchronized across processes. Reading-row references and cast plans are reset on book changes. Settings now exposes Diagnostics. The actual device crash trace has not been supplied, so native initialization is a plausible cause, not a confirmed diagnosis. On-device playback and process-death recovery need testing.

## Restored rounded interface with neutral colors

The interface geometry and screen layouts return to build 270, before the editorial redesign: rounded buttons, larger glass cards, the earlier reader controls and list-based catalog browsing. The newer white/gray/black/blue palette, neutral native controls, optional backgrounds and custom themes remain. All catalog, narration, reading layout, download and history features remain in the source. Device appearance still requires testing.

## Neutral system-style color palette

The built-in Liquid glass and Classic themes use white backgrounds, neutral gray secondary surfaces, near-black text and a single accessible blue action accent. The default is intentionally not an illustrated or gradient-heavy theme. Native XML controls, progress bars, library highlights and menus use the same color hierarchy; glass is retained only as a subtle navigation material. Previous automatically inserted open-book wallpaper is cleared once unless explicitly selected in the new gallery. Custom themes, decorative presets, book covers, reading paper and annotations are retained. Color guidance: Apple HIG Color (https://developer.apple.com/design/human-interface-guidelines/color) and Android color for mobile design (https://developer.android.com/design/ui/mobile/guides/styles/color). On-device visual verification remains pending.

## Editorial interface refresh

The default Liquid glass preset now uses restrained paper-and-ink colors, with glass concentrated on navigation instead of every button. Home prioritizes the book cover, reading progress and a single Read action; other actions use grouped icon rows. Discover uses a responsive two/four-column cover grid for popular books, and compact search results. Library and Downloads use lighter dividers, fewer cards and quieter secondary actions. Reading no longer starts with a wall of tools: the same actions remain in the toolbar and Reading tools. Controls retain 48dp targets; existing custom theme data is preserved and an additional Editorial preset is available. Inspired by Apple HIG layout hierarchy and Android Material adaptive layout principles. Actual on-device rendering needs verification.

## Popular books and expanded discovery

Discover opens a Popular books tab, using Gutendex's download-count ranking of public-domain Gutenberg titles. Cached rankings or a small offline featured shelf remain available when offline. Search all books is a separate tab that searches every catalog automatically, including ManyBooks' publicly available OPDS acquisitions and Wolne Lektury's official Polish book API. Downloads use published EPUB/PDF files and preserve source attribution. Neither paid nor borrowing links are followed. Provider availability and direct imports require live device tests; popularity is not a global cross-provider ranking.

## Default voice and playback diagnostics

Settings → Default voice chooses a natural narrator independently of the current book. Matching-language character narration uses it for narrator lines. Downloads prepare phoneme and vocabulary assets before reporting completion. Home distinguishes downloaded files from tested synthesis. Settings → Voice test / playback help attempts real local speech generation and reports engine errors. Device playback still requires validation; the original exception is unknown.

## Three reading layouts and open-book spread

Infinite scroll is the default for books without a saved choice. Existing explicit layout preferences are retained. Aa → Reading layout offers Infinite scroll, Single page, and Open book · two pages. The open-book layout reflows two adjacent pages, including across internal text block boundaries, with a center binding and layered paper edges. A separate finger-controlled hinged-leaf perspective animation turns the right sheet over to the left (or vice versa); narration turns the spread when the spoken position leaves both visible pages without seeking audio. The portrait spread scales text to fit narrow columns; landscape is recommended. Both page views support selection and dictionary tools. Drawing still uses continuous scroll. The leaf simulation uses native 2D perspective and shadows, not a physical 3D cloth solver. Device rendering and gesture testing remain necessary.

## Startup voice queue mobile-data fix

Automatic voice downloads now allow any connected network by default. Existing queued phone-language voice jobs that require an unmetered connection are replaced with connected-network jobs on launch when Wi-Fi-only is not selected; installed packs and partial files are retained. Explicit Wi-Fi-only preferences and cancelled packs are respected. A Downloads action permits mobile data for queued phone-language packs after a data-usage warning. Queue labels distinguish Wi-Fi requirements, retry backoff, and active transfers; idle jobs no longer show moving progress bars. Android may still defer work because of system constraints. Actual cellular transfer needs device testing.

## Default book pages and continuous scroll

Book pages are the default for books without a saved layout preference. Narration changes the displayed page with a native folded-paper animation without seeking or restarting playback. The scroll option loads neighboring text in chunks and maintains a moving window with a preserved visible anchor, no section buttons. Drawing still switches to scrolling. Neural narration follows sentence boundaries; word-range events, when provided by an engine, can also advance the page. Existing explicit reading-layout preferences remain. The reader footer stays outside both weighted reading views to prevent a blank half-screen in glass mode. Device testing is pending.

## Automatic natural voices on startup

Each launch checks installed voice files for the phone's primary language and schedules missing packs in the persistent Downloads queue. Cast packs are requested first, shared models are deduplicated, and completed or ongoing downloads are reused. Failed packs can retry on a later launch; explicitly cancelled packs are not automatically requeued while the cancellation is recorded. Downloads default to Wi-Fi/unmetered networks, and the Downloads center exposes automatic-download and Wi-Fi preferences for new jobs. Existing queued jobs retain their constraints. Known English and Spanish books enable the character cast by default unless the reader has explicitly selected a voice or disabled the cast. Other supported languages get their available natural voices but not automatic character attribution. The home screen displays readiness; no robotic fallback is introduced to character playback. Device testing is pending.

## Two reading layouts

Text & paper and Tools offer Continuous scroll or Book pages, stored per book. Page mode reflows each existing text section into screen-sized pages using the selected font, paper, spacing and margins. Drag horizontally to reveal the next/previous page under a simulated folded-paper edge; short drags snap back. Accessibility scroll actions also turn pages. Page turns save the sentence and character anchor; the existing undo history remains sentence-based. Dictionary selection and narration remain available. Draw-on-page switches back to continuous scrolling to preserve the existing per-sentence ink coordinate model. Original PDF viewing is unchanged. This is a lightweight native 2D fold effect, not a full physical 3D paper simulation. Device rendering and touch behavior need testing.

## Downloads center

Home, reading tools and the online library link directly to Downloads. A live counter shows active and queued WorkManager downloads. The center defaults to Active and offers All and Finished filters, category labels, progress when reported by a provider, cancellation and retry. Character voice packs now use the persistent download queue, including demo requests, rather than a separate download thread. Implicit SDK downloads initiated by a translation operation and transient book-cover thumbnails are not tracked by this screen. No fake byte percentages are displayed. Device testing is required.

## Return to previous reading place

Explicit text navigation stores the previous sentence before moving. Ordinary scrolling and automatic narration do not fill the navigation history. Return to sentence and Tools → Reading history offer up to 30 distinct recent positions per book. Returning removes that checkpoint without creating a new jump. Positions persist across app restarts and backup restore for newly imported books. Original PDF page navigation has a separate return history. Focus mode hides controls until restored. History returns to a sentence or PDF page, not an exact pixel offset.

## Full-screen reading and smoother navigation

Focus hides app controls, section buttons, artwork, counters, highlights and visible ink, and hides Android system bars. Tap the page or press Back to restore controls. Swipe left/right to change sections, or swipe vertically at the end/start of a section. Long-press dictionary selection remains native. The visible sentence and scroll offset are retained when toggling focus; annotations are not deleted. Home/reader, screen dialogs, bottom sheets and section turns use short slide/fade animations. Original PDF rendering is unchanged. Gesture regression tests run in CI; device layout and touch behavior still need verification.

## Automatic all-source discovery and direct free book downloads

The online library no longer requires choosing a source. All integrated providers are queried automatically, with independent pagination and timeout handling. Textos.info (Spanish) and Ebooks libres et gratuits (French) use their official OPDS catalogs, follow advertised search and pagination links, and import only public EPUB/PDF acquisitions. Catalogs without a search feed are limited to filtering their available acquisition pages. OAPEN and DOAB are indexed from their official CC0 KBART feeds at build time; only supported OAPEN and Open Book Publishers public file/record links are included. If a metadata feed is unavailable, other catalogs still work. Unglue.it books now resolve published free EPUB/PDF download links and import in Folio. Open Library searches public scans and routes candidate Archive editions through the existing strict public-domain/availability check. All acquisitions are individual, initiated by the reader. No account-required loans, paywalls or access restrictions are bypassed. Downloads run in the background without opening a separate screen; downloaded cards switch to Read automatically. Provider layout/availability and direct book imports need live device tests.

## Reading checkpoints and definition-first dictionary

Silent scrolling now saves the visible sentence separately from automatic audio-follow scrolling, using the existing per-book checkpoint and progress display. The reader restores the saved sentence when a book reopens. Original PDF viewing already saves its page number. Inline and full Wiktionary lookup extract actual numbered senses by part of speech instead of article navigation, etymology or translation lists. The cache version is bumped so stale table-of-contents entries are fetched again. If a source layout cannot be parsed, the app shows no definition rather than unrelated article text. Offline dictionary entries are retained. The inline definitions area is scrollable. HTML fixture regression tests run in CI; device behavior and diverse language editions still need validation.

## Unified library, first-launch voices and softer rectangular design

Folio queues every available neural model pack matching the phone's primary language once, prioritizing the English/Spanish character cast, and uses unmetered connectivity for automatic downloads. Shared models are downloaded once, and all tasks appear in Downloads. Model packs can consume substantial storage; failed downloads can be retried and cancelled. English/Spanish dialogue attribution remains heuristic and uses a curated cast rather than random pitch-shifted phone voices.

Discover defaults to All sources, progressively merging independent pages from Gutenberg, Wikisource, Europe PMC, Open Library, Standard Ebooks, arXiv, Internet Archive public-domain OCR texts and Unglue.it free EPUB listings. Source filtering is optional. Provider-specific results retain source labels; identical provider IDs are deduplicated, while distinct editions remain separate. Open Library and Unglue.it offer provider links when no direct verified download is available. Internet Archive downloads require a public-domain license marker and unrestricted OCR text. Covers from Gutenberg, Archive and Open Library are cached on demand, with generated fallback artwork. The default public-domain background is Jan Vermeulen's Still Life with an Open Book (Wikimedia Commons, https://commons.wikimedia.org/wiki/File:Still_Life_with_an_Open_Book_by_Jan_Vermeulen.jpg), bundled when available and otherwise downloaded. The theme uses smaller corners and retains custom settings. Live provider APIs and Android device appearance require testing.

## Natural character voices in the library-fixed version

Home and the reader now include **Character voices · Demo**. Choose English or Spanish, edit the example, and use **Download natural voices & play**. This uses the offline Kokoro and Piper models exclusively; no Android TTS fallback. In a book, enable the English or Spanish cast to use dialogue attribution and separate neural speakers. Single-narrator selection disables the cast. The existing offline Gutenberg catalog, cached search, timeout/retry behavior and paper designs are unchanged. Character styles are inferred using local rules, and device audio/download behavior still needs testing.

## Online Library and simpler settings (unreleased)

Home → Settings is reduced to Appearance, App language, Downloads, Offline languages and Backup and restore. Book tools stay in the reader. Library → Online library provides searchable source selection, in-app results, language filtering where supported, and paginated browsing. Gutenberg, Wikisource (22 language options), Europe PMC open-access papers, and arXiv preprints support direct individual download/import where a readable file is available. Standard Ebooks uses its public new-release feed and publicly offered EPUB links; the complete subscriber feed is not bypassed. Open Library returns metadata listings and searches for downloadable editions in Gutenberg; borrowing and access checks remain with the provider. ManyBooks and WeLib do not have verified authorized direct-download integrations. These are not bulk downloads or guarantees that every title is available.

Aa → Font offers 11 offline typeface/style choices: the bundled Source Serif 4 and DM Sans, plus Android-installed serif/sans/monospace families and variants. No font downloads are required; Android system typefaces may vary by device. Preview and select a typeface while reading. Basic paper textures and page colors remain available offline; optional external artwork may require downloads. Reading text layout changes may shift handwritten ink. Live provider responses, EPUB/PDF import and font appearance still require device testing.

## Dictionary integrated into the reader (unreleased)

Press and hold a word in the book text, adjust the native Android selection handles, and choose Dictionary. A readable bottom sheet opens without navigating away from the book, pauses narration and retains the reading position. Definitions use the book's recorded language when supported, with a language selector for corrections. Pronounce, Save word, Full definition and offline dictionary download options are available. The full dictionary and inline sheet share a local-first lookup path: downloaded dictionary, cached entries (including lowercase variants), then Wiktionary. Native selection also supports translation, sentence notes/highlights and copy. This applies to reflowed reader text, not the bitmap-based original PDF viewer. Device selection behavior and remote lookups still need verification.

## Live glass navigation (unreleased)

The earlier glass theme used mostly gradients and solid tints. The new Android-native LiquidSurface material samples only the scrolling sibling behind floating navigation and playback controls, downscales and blurs the sampled pixels, adds a subtle magnified rim and directional specular highlight, and leaves text/icons sharp. Home, Library, Discover, Notes and the reading playback bar overlay their scrolling content; bottom padding keeps the last item reachable. Capture is local, bounded, rate-limited and discarded, never recorded or uploaded. Press animations honor Android's animation setting. The default glass palette is cooler and more translucent, and Home includes a larger current book cover, side-by-side actions and fewer prominent help buttons. Theme Studio retains the option to disable live blur or use Classic.

This approximates Apple's Liquid Glass design principles using Android views, not Apple's proprietary rendering technology. The renderer uses software view sampling and a low-resolution blur; unsupported views fall back to a tinted glass surface. No device screenshots or performance/contrast tests have yet verified the visual result.

## Write and draw directly on books (unreleased)

Tap **Draw on page** while reading, or in **Original PDF**. Choose a pen color, fine/medium/bold width, translucent marker, or stroke eraser; draw with a finger or stylus. Undo and Clear operate on the most recently touched area. Tap Done / scroll to resume normal reading. Reader playback pauses while entering drawing mode, and the text reader hides its regular toolbars for more writing space.

Vector ink saves automatically after each completed stroke, erasure or undo. Reopen the book to see saved marks. Notes → Saved drawings in current book navigates to annotated sentences or PDF pages. Text ink is keyed to the exact sentence and normalized within its displayed bounds; strokes do not span multiple sentence areas and can move relative to individual words if fonts, margins or screen layout change. Original PDF ink uses page-relative coordinates and is independent of text reflow. Original book/PDF files are never modified. ZIP export and additive restore include drawing records, without overwriting existing ink. InkTest covers location isolation, data round-trip, ordered writes, invalid data and deletion. Android UI and stylus interactions still require device testing.

## Integration and reliability review (unreleased)

The Android CI was previously failing during SDK setup because an obsolete setup action requested the retired tools package. The workflow now uses the runner's SDK manager. The standalone notes and translation regression tests passed in run 98; the next build exposed the missing local sherpa.aar. CI now retrieves the documented 1.12.29 native speech dependency from a pinned upstream Hugging Face revision and verifies its published SHA-256 before compiling. Run 106 passed SDK setup, regression tests and dependency retrieval; compilation was still running at the last check. Debug artifacts, if successfully compiled, are separate preview installations, not signed production updates.

Other integration fixes: dictionary cache-first offline lookup and atomic cache writes; active-download filter, retained scroll position and language-resource shortcuts; progress reporting even when transfer percentages skip multiples of five; direct installed-voice selection, phone-language recommendation and playback restoration on explicit cancellation; improved contrast on the Home resume card. Manual ZIP backup now includes existing original PDFs and restores them for newly imported books; archive metadata is bounded. These changes still need full Android and device testing.

Known remaining gaps: portrait atlas is only 128×96 pixels (32×32 per narrator), many speakers use neutral avatars, remote visual downloads and dictionary packs require live testing, full-book translation still uses its existing screen-bound workflow, and dark interface styling, OCR, native ebook pagination and advanced audio features are incomplete.

## Art & textures (unreleased)

Theme Studio → Art & textures (also in More and the reader's Text and paper settings) offers nine curated CC0/public-domain Wikimedia Commons images: Paolo Neo paper, leonardoai vintage paper, ambientCG fabric, ORIGAMEDIGITAL marble, Bango Textures wood, L. Block's book still life, Jan Vermeulen's open book, Jan van der Heyden's library interior and the Met's Still Life with Books attributed to William Notman. Each entry links to its original source and license.

The images are opt-in downloads, not bundled in the APK. WorkManager requests a 640px Commons thumbnail, limits transfer size, downsamples and stores a JPEG for offline reuse. The user may select a reading texture (contrast-limited and tinted), a Home artwork banner or a subtle application background, independently of the active theme. Reset and remove options are available. Built-in procedural paper and gradients remain the fallback. Remote image fetch and Android display tests have not been run; the current development environment could not resolve the image host.

## Theme Studio (unreleased)

Open More → Theme studio, Settings → Theme studio, or the Home shortcut. Ten built-in designs are available: Liquid glass, Classic, Old library, Ocean glass, Rose quartz, Forest, Minimal, Lavender, Sunset and High contrast. Each has a preview. Start from a preset or current design, choose four colors using swatches or hexadecimal values, change corner roundness and glass opacity, toggle shadows, glass gradients, optional Android dialog blur, and compact home tiles. Save up to 40 named custom designs, edit or remove inactive designs, and reset to Liquid glass.

Custom colors are constrained to light backgrounds/surfaces and readable dark accents. The editor previews changes without applying them until explicitly saved/applied. Theme selection persists locally; paper reading styles and user content are independent. Shared surfaces, home tiles, navigation, voice cards, inputs and controls follow the selected theme. This is not a full dark-interface theme system, nor does it replace every hard-coded content/semantic color. The preview approximates the main interface; actual blur depends on Android support. Android compilation and device verification are still pending.

## Glass interface (unreleased)

Folio now defaults to a glass-inspired Android interface: softly tinted translucent surfaces, emerald primary controls, rounded search and book cards, icon-and-label bottom navigation, raised voice portraits and reading/playback controls. Shared dialog surfaces optionally use Android 12+ cross-window background blur where supported. This is an Android-native interpretation, not Apple's proprietary Liquid Glass renderer; gradients remain the fallback, and reading text retains its own paper/sepia/dark backgrounds. More → Interface appearance (also in Settings) switches to solid Classic colors and disables optional glass blur. The preference is saved locally. Existing books, voices and notes are not changed by the appearance switch.

Device testing is required for visual contrast, Android blur support, large font sizes, small screens, and switching appearances. No newly signed APK has been released.

## Folio 2.0 development (unreleased)

This branch moves the app toward a tested, maintainable reading and study platform. Version 2.0 / code 11 is configured; debug builds use the separate `app.folio.preview` application ID, so they do not replace the installed signed app. GitHub Actions is configured to compile the debug APK, run lint and standalone note/translation regression checks. A successful build has not been observed yet.

### Reliability and backups
- Settings → Diagnostics stores the latest uncaught Java exception class and stack frames locally, without exception messages or book contents; users can copy or clear the report.
- Backup and restore imports missing books, active notes and vocabulary from a Folio ZIP. Existing records are not replaced. Only bounded, typed, per-book preferences are restored for newly imported books. Original PDFs, recordings, optional models and deleted records are not restored. Restoration is additive, not a whole-library transaction; completed imports remain if a later item fails.
- Book text is written atomically before committing library metadata. Voice transfers retain checksum-specific partial files, attempt HTTP range resumption, and verify SHA-256 before installing. If the server ignores Range, downloads restart. Other resource types do not yet resume at byte level.
- Wi-Fi-only new downloads and local automatic note backups are optional settings. Check for updates opens the repository release page, not an automatic installer.

### Reading and studying
- Newly imported readable PDFs retain their original pages for a separate PDF viewer, preserving diagrams and visual formatting, with a remembered PDF page. Existing text-only imports need to be imported again. Scanned-only PDF OCR and reflowable EPUB formatting are still pending.
- Reading margins and inter-word justification are adjustable. Existing paper/sepia/dark themes remain.
- Vocabulary practice adds offline flashcards and increasing review intervals for remembered words.
- Study this book provides local keyword-ranked source passages, extractive highlights from the current section and fill-in-the-word recall exercises. It is not a generative AI or semantic search model.

### Validation and next work
Android compilation and instrumentation, device compatibility, actual download resumption, restore and PDF viewer behavior require testing. The stable signed release is unchanged. Remaining roadmap: full reading-engine replacement, OCR, audiobook generation/playback/export improvements, exact bilingual alignment, advanced language practice, optional grounded generative AI, citations, sync/Windows, full localization and encrypted external backup.

## Navigation, feature discovery and reading improvements (source branch)

- Home, Library, Discover, Notes and More share bottom navigation. Home has separate Read/Listen actions, optional shortcuts and a simple large-button layout. The library and discovery destinations display a mini playback panel when audio is active.
- Explore all features / Ask Folio is an offline, searchable catalog of instructions with direct actions, read-aloud guidance, a skippable getting-started tutorial, What's new, and troubleshooting. It also searches saved book titles and notes and offers routes to dictionary, voice and catalog searches. The newly added detailed help text is English.
- Discover offers 26 genre/topic choices, language and catalog filters, popularity or Gutenberg-ID order, and groups records with matching normalized title, author and language while retaining alternate editions. Subject coverage depends on Gutenberg metadata. Publication-date and length ordering are not provided.
- Reader offers white, paper-grain, sepia and dark backgrounds; focus mode; detected chapter headings or fixed reading sections; section numbers and short transition animations. These are sentence-based sections, not typography-dependent physical pages. Long-press a word for definitions, offline translation (models required), sentence note/highlight, phone-voice pronunciation and copy. Language-version comparison displays approximately aligned sections; it does not guarantee sentence-level alignment.
- Library collections, recent titles, vocabulary saving, and recoverable book/note removal are available. Storage reports approximate usage. Automatic private metadata/note snapshots and manual ZIP export of book text, notes and settings are included; ZIP import/automatic restoration and external/cloud backup are not implemented. The ZIP excludes audio and downloaded language resources.
- Source checks and additional NotesTest assertions were added; tests have not been executed in this session. Device UI, accessibility, language-provider behavior, upgrades and release signing remain unverified.

## Optional language resources (source branch)

Home → Language resources recommends the device's main language, with other languages available in a selector. No new narrator, dictionary, handwriting or translation models are queued automatically at launch. Existing installed resources and books are preserved. Users can choose dictionaries, handwriting recognition models, translation language pairs and voice packs independently. Downloads use the persistent download queue.

- Dictionaries: online lookups across the listed Wiktionary editions. Optional native-language offline indexes for English, Spanish, French, German, Russian, Chinese, Polish, Japanese, Dutch, Korean, Portuguese, Italian, Thai, Kurdish, Greek, Turkish, Indonesian, Malay, Vietnamese and Czech using [Kaikki/Wiktextract](https://kaikki.org/) data, subject to the provider's coverage and archive availability. They are streamed into a local SQLite index, and can be very large. Confirmation is required before starting. Definitions from other editions may be incomplete. For languages without a compatible offline pack, use online lookup or cached individual definitions.
- Handwriting: discover compatible text-recognition model identifiers from the installed [ML Kit SDK](https://developers.google.com/ml-kit/vision/digital-ink-recognition/base-models), with the phone's language first. Users must download the model before recognition.
- Translation: list every language supported by the installed ML Kit translator even if no narrator is available. Optional pre-downloads are independent from narrator downloads. Explicit Translate & read / Translate & listen may fetch the needed models.
- App interface: existing localized UI is English, Spanish, Romanian and French; language resources do not imply the entire interface is localized in every language.

Android build, dictionary archive compatibility, actual model catalog availability and offline behavior require testing before release.

## Handwriting, combined search and dictionary (source branch)

Open a note and choose **Write by hand**. Write a short line with your finger or stylus, select English or Spanish, convert it to text, correct the transcription and add it to the existing autosaving note. The original strokes are a temporary input surface and only the accepted text is stored. The [ML Kit Digital Ink Recognition](https://developers.google.com/ml-kit/vision/digital-ink-recognition/android) language models are downloaded once and then recognize strokes offline. Optional model downloads use the existing background download queue.

**Search book & notes** searches the active book and saved note text, quoted text and book titles. It ignores capitalization and accents, distinguishes note results from book passages, and optionally includes notes from all books. Tap a note result to edit it or a book result to jump to that sentence. Existing note records are unchanged.

**Dictionary** is available in Home, reader and note editor. Long-press a word in the reader and choose Dictionary; the word under the finger is prefilled. English and Spanish definitions are obtained from the respective Wiktionary editions via the MediaWiki API, with attribution and a link to the source. The first lookup of a word requires internet; successfully retrieved entries are stored locally for later offline access. Only the lookup word, not the full book or note, is sent to Wiktionary. This is not a complete predownloaded dictionary.

Android compilation and device testing are still required, particularly handwriting accuracy, first model downloads, long-press behavior, Spanish dictionary heading parsing, offline cache and note-search navigation. No new signed APK has been produced.

## Background downloads and launch navigation (source branch)

On a fresh launch, Folio displays Home immediately, while the reading service loads. Home is not a pop-up, and ongoing audiobook playback does not prevent it from appearing. Continue reading returns to the saved position. The Downloads button opens the download queue; book, article and voice downloads also open it.

Folio uses [Android WorkManager](https://developer.android.com/develop/background-work/background-tasks/persistent/how-to/long-running) with persistent unique jobs, network constraints, a foreground data-sync notification and retry backoff. The queue shows status, voice download percentage, cancel, retry and completed books. Leaving the app, turning off the screen or removing it from recent apps does not explicitly cancel these jobs. Android can suspend or reschedule work; a force stop prevents execution until the app is opened again. An interrupted file may be downloaded again from the beginning. Full-text downloads and language-model downloads show indeterminate progress because those providers do not expose byte progress through the current integrations.

In Translate, **Download languages for offline use** queues the selected translation models and available narrator pack. Actual full-book translation is still a separate resumable operation that needs its translation screen open. A downloaded voice can be selected in My voices. Android 13+ asks for notification permission on opening Downloads; the in-app queue remains available without permission.

Device validation still required: queue several items; switch apps; lock screen; swipe away the app; reopen from the launcher or notification; disconnect/reconnect network; cancel and retry; check existing library and audio; test on Android 8, 14, 15 and 16. Android 16 background-job quotas and Android 15 foreground-service time limits apply. No release APK has been generated.

## Accessibility update (source branch; not yet a published APK)

Folio opens a dedicated full-screen Home destination when a reading session is ready (ongoing playback is not interrupted). A current-book card shows reading progress and a large Continue reading button. Task cards group library, discovery, file opening, scientific articles, voice selection, translation, appearance, audiobooks, notes and tools. Narrow screens or larger system fonts switch to a one-column layout. Home and Library remain visible in the reader, as do Translate, Text size, Previous, Play/Pause, Next, Voice and Speed. Back from a browsing screen returns to its origin; opening a book or recording shows the reader. All tools contains direct import, paste, translated-edition search, bookmarks, find text, sleep timer, go to sentence, settings and short help. The new layout follows the [2023 systematic review of mobile app design guidelines for older adults](https://mhealth.jmir.org/2023/1/e43186/) and [Android's accessibility guidance](https://developer.android.com/guide/topics/ui/accessibility/apps), with labeled controls, scalable text and larger touch targets. The voice list uses spacious cards with separate labeled Favorite, Preview and Select voice controls. **Choose a voice** opens the downloaded list when the current narrator is installed. Filter by language, search words without accents, star favorites, and browse or preview individual speakers in large downloaded collections. Previews do not change the selected narrator; **Use** confirms it. Preview text is in the selected language where available. Favorites for multi-speaker collections are stored by pack.

The Spanish Sharvard voices now display **Sol** (male, speaker 0, Folio ID 100) and **Luna** (female, speaker 1, Folio ID 101), as specified in the [upstream model card](https://huggingface.co/rhasspy/piper-voices/blob/main/es/es_ES/sharvard/medium/MODEL_CARD). Existing recording keys and speaker IDs are intentionally unchanged. The twelve original narrators also have bundled, fictional AI-generated thumbnail portraits, mapped to their existing speaker IDs; these are not images of the original speakers. Unknown speaker genders are not guessed.

**Text and paper** offers the bundled Source Serif 4 and DM Sans fonts plus built-in Android serif, sans and monospace, text size and an optional offline paper texture. **Translate & read** opens the translated version in the reader while preserving the source, and **Original text** returns to the source. **Discover** can filter books by language or switch to scientific articles. Europe PMC search and direct full-text XML import use the official open-access API; the text includes author, source and license information. **Other languages** retrieves matching edition titles from Open Library, then searches Folio for downloadable editions by translated title or opens the library's edition page. Standard Ebooks, ManyBooks and arXiv remain browser shortcuts, since availability and access terms vary. External authorized files can be imported with Folio's document picker.

This branch needs an Android build and device testing before release. Existing signed APK downloads below are unchanged.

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
