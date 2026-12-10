# Kavita Reader: build spec (v1)

Android app that reads from one home Kavita server through its OPDS feed. Consumer-only, Kindle-simple, usable by a child. No library management, no multi-server, no Kavita concepts leaking into the UI.

This file is written to be handed to a coding agent as the starting brief (drop it in the repo root next to `CLAUDE.md`).

## 1. Scope

In:
- One OPDS source at a time (replacing it wipes the cache after a confirm).
- Cover-grid browsing, tap to download, read offline.
- EPUB, PDF, CBZ, CBR.
- Local reading progress and "last opened" ordering.

Also in: a filter box on the grid (title and author, local, over the cached catalogue). Downloads can be cancelled and retried.

Out (v1): multiple servers, server-side search, collections/reading lists/want-to-read, ratings, metadata editing, annotations, user accounts, progress sync back to Kavita (see §8).

## 2. Stack

- Kotlin, Jetpack Compose (Material 3), single activity, Navigation Compose. minSdk 26, target latest.
- OkHttp for HTTP; Coil for covers (shared OkHttp client).
- OPDS 1.2 Atom parsed with `XmlPullParser`. No OPDS library needed, the surface is tiny.
- Settings in DataStore Preferences. Book index (downloads, progress, last opened) in Room.
- Readers:
  - EPUB: Readium Kotlin Toolkit 3.x (`readium-shared`, `readium-streamer`, `readium-navigator`), `EpubNavigatorFragment` hosted in Compose. Gives pagination, font family and font size via its preferences API. Requires core library desugaring only below API 26, so not needed here.
  - EPUB must read like a Kindle: paginated pages (no scrolling), automatic two-page spread on wide screens and landscape, RTL and vertical-text books. All are Readium preferences (`columnCount`/spread, `readingProgression`, `verticalText`), so set them from the book's metadata and screen size instead of exposing them as settings.
  - PDF: platform `PdfRenderer`, one page per screen, pinch zoom. No dependency.
  - CBZ: `java.util.zip.ZipFile`, images sorted with a natural-order comparator.
  - CBR: `me.zhanghai.android.libarchive` (handles RAR4 and RAR5). `junrar` is RAR4-only, so do not use it alone.
- `android:usesCleartextTraffic="true"`: home servers are usually plain `http://192.168.x.x:5000`. Without this every request fails silently on modern Android.

## 3. Kavita OPDS facts

Read from Kavita's `OPDSController` (an older commit, so verify each against the real server at milestone 1 and fix this section).

- The user-facing URL is `http(s)://host[:port][/basepath]/api/opds/{apiKey}`. Setup takes this one string. The key is in the path, no other auth. A base path (`/kavita`) can exist, so never rebuild URLs from host + known suffix: resolve every `href` from the feed relative to the server origin.
- Routes used:
  - `/{key}/libraries`: navigation feed, one entry per library.
  - `/{key}/libraries/{libraryId}?pageNumber=N`: series in a library, 20 per page. Follow `rel="next"` until absent.
  - `/{key}/series/{seriesId}`: the files of a series as acquisition entries (volumes/chapters).
  - `/{key}/on-deck`, `/{key}/recently-added`: paginated series feeds.
  - `/{key}/series/{s}/volume/{v}/chapter/{c}/download/{filename}`: the file itself.
  - `/{key}/image?seriesId&volumeId&chapterId&pageNumber`: OPDS-PSE page image. **Every call saves reading progress on the server for that page.** There is no opt-out flag.
- Series entry: `subsection` link to the series feed, plus `image` and `thumbnail` links (`/api/image/series-cover?seriesId=…`). Newer servers may need the key on image URLs; use the href as given and, if covers 401, append `apiKey` or send `x-api-key`.
- File entry: `image`/`thumbnail` (`/api/image/chapter-cover?chapterId=…`), an acquisition link whose `title` is the file name and whose `type` is derived from the file, and a PSE stream link with the page count.
- Titles carry noise: a progress glyph prefix (⭘ ◔ ◑ ◕ ⬤) and, on series, a format suffix in parentheses. Strip both for display. A series feed can also start with a "Continue From …" alias entry that duplicates a real one: drop it by matching the acquisition href.
- Detect format from the acquisition link's file name extension first, mime type second.

## 4. Data model

```
Series   { id, libraryId, title, coverUrl, feedUrl }
Book     { id (chapterId), seriesId, title, fileName, format, coverUrl,
           downloadUrl, pseUrlTemplate?, pageCount?,
           localPath?, progress (0..1), position (format-specific string),
           lastOpenedAt? }
Library  { id, title, feedUrl }
```

Series and libraries are cached in Room so the home screen renders instantly and works offline. Refresh in the background on app start and on pull-to-refresh.

## 5. Screens

### Setup (first run only)
One text field: "Paste the OPDS link from Kavita". Validate by fetching the root feed. Errors in plain words ("Can't reach the server. Are you on the home Wi-Fi?"). Nothing else on the screen.

### Home
Controlled by one setting, `homeView`:
- `ALL` (default): one cover grid of every series from every library. Order: last opened first (newest first), then the rest by title.
- `LIBRARIES`: Kavita-style list of libraries, tap one to get its cover grid. If the server has a single library, skip the list and show its grid.

Grid item: cover, title below, nothing else except a small "downloaded" mark and a thin progress bar when started. A gear icon in the top bar is the only chrome.

### Series
- Series with exactly one file: tapping the series cover opens that book directly. The user never sees this screen.
- Otherwise: the same cover grid, one item per file, in feed order.

### Opening a book
Tap a cover. If not downloaded: progress ring over the cover, download to app storage, then open. If downloaded: open immediately. No detail page, no confirm dialogs.

Long-press a downloaded book: "Remove download". That is the only management action.

### Reader (all formats)
- Tap right third: next page. Tap left third: previous page. Swipe does the same.
- Tap top strip (or centre): toggle an overlay with a back arrow, the title (or file name, per setting) and a settings button. Auto-hides.
- Bottom line: percentage and/or page number, per setting.
- Position saved on every page turn and restored on open. Immersive full screen. Screen stays on while reading.
- Comics and PDF: fit to width/height automatically, pinch to zoom, double-tap to reset.

### Settings (one screen, reachable from home and from the reader overlay)
- Font (EPUB): 3 or 4 choices.
- Font size (EPUB): slider.
- Top label: book title or file name.
- Progress display: percentage, page, both, none.
- Home view: all books or libraries.
- Server: shows the host, "Change server".

## 6. Offline and storage

- Files live under `filesDir/books/{bookId}.{ext}`. Downloads go to a `.part` file and are renamed on completion.
- With no network: home shows the cached catalogue, downloaded books open, others are dimmed and tapping them says "Not downloaded".
- A download shows a progress ring with a cancel action. On failure the `.part` file is deleted and a tap retries.
- No automatic eviction in v1.

## 7. Milestones

Each one ends with the app building and the check passing on a device or emulator against a real Kavita server.

1. **Skeleton + feed.** Project, setup screen, OPDS client and parser, unit tests for the parser using feeds captured from the real server (`curl` the root, libraries, one library, one series and commit them as fixtures). Check: parser tests green, §3 corrected.
2. **Browse.** Room cache, home in both modes, series screen, covers. Check: every series on the server appears with its cover, across pagination.
3. **Download + comics.** Downloader, CBZ and CBR reader with tap zones, overlay and progress. Check: open a CBZ and a RAR5 CBR in airplane mode, kill the app, reopen on the same page.
4. **PDF.**
5. **EPUB.** Readium integration, font and size settings applied live.
6. **Polish.** Empty and error states, change server, icon, release build.

## 8. Decisions taken, and open questions

- **Home grid is series-level, not file-level.** Kavita's OPDS only lists files per series, so a flat list of every file would need one request per series. Single-file series open directly, which gives the Kindle feel for normal books.
- **CBR is downloaded and unpacked on device**, not prefetched through page streaming. Prefetching every page through the PSE image route would mark the book as read on the server.
- **Progress is local only in v1.** Options for later: for comics, a single PSE image request for the current page pushes progress for free; for EPUB/PDF the OPDS key also works as `x-api-key` on Kavita's REST API. Open question: does progress need to show up in the Kavita web UI at all?
- **Per-child profiles** are whatever key is pasted: each Kavita user has their own OPDS link, so each tablet gets its owner's libraries and age restrictions with no extra work.

## Status (v0.5)

- EPUB reads through Readium 3.1.2: paginated, spreads on wide screens, reading direction and vertical text from book metadata. Font (serif, sans, OpenDyslexic, monospace) and text size are set in Settings and apply live. Publisher styles are off so the font choice wins.
- EPUB has no manual right-to-left switch: forcing it mirrors the text itself. Comics, manga and PDF keep the per-library, per-series and per-book switch.
- Release builds are not minified (Readium and libarchive use reflection/JNI).
- Built against compileSdk 37.2 with AGP 9, Gradle 9 and Kotlin 2.5. AGP 9 has built-in Kotlin, so there is no kotlin-android plugin.
- CI: `.github/workflows/build.yml` runs unit tests, builds the release APK, uploads it, and publishes a GitHub release on `v*` tags. Signing uses repo secrets when present, else the debug key.
