# PDF import recovery

This source change keeps the existing book IDs, library storage, preferences and audio untouched. It uses disk-backed PDFBox extraction, retries a failed page without sorting, and on Android 15+ falls back to native PdfRenderer text extraction after verifying extraction permission. A failed import must never silently skip an unreadable text page. Image-only PDFs still require OCR, which is not included. Files that PDFBox cannot open at all still return a failure; the permission check is intentionally not bypassed.

Manual Android regression checks (not yet run): import an ordinary PDF, a 338-page mixed image/text Portuguese PDF with malformed bookmarks, a generic-MIME PDF with no extension, a password-protected PDF, an image-only PDF, and the same PDF via multi-select; check text ordering and page coverage, no partial library entry after failure, clear error details, and existing books/notes/audio preserved. Test Android 14 and 15+ separately. Use a locally owned or generated fixture, not a copyrighted book checked into this repository.

The existing CI workflow produces a separate debug-signed preview APK, not an update to the production signed app. Do not uninstall the production app to test.
