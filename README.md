# Kavita Reader

A small Android reader for a single Kavita server. It connects through the server's OPDS link, shows your books as a cover grid, downloads a book when you open it, and reads it offline afterwards.

Formats: EPUB (paginated, via Readium), PDF, CBZ and CBR.

## Screenshots

| Home | Libraries | Series | Settings |
|---|---|---|---|
| <img src="screenshots/home.png" alt="Home" width="220"> | <img src="screenshots/libraries.png" alt="Libraries" width="220"> | <img src="screenshots/series.png" alt="Series" width="220"> | <img src="screenshots/settings.png" alt="Settings" width="220"> |
| **More settings** | **Comic** | **Comic menu** | **Manga, right to left** |
| <img src="screenshots/settings-more.png" alt="More settings" width="220"> | <img src="screenshots/reader-comic.png" alt="Comic" width="220"> | <img src="screenshots/reader-comic-menu.png" alt="Comic menu" width="220"> | <img src="screenshots/reader-manga-rtl.png" alt="Manga, right to left" width="220"> |
| **EPUB** | **EPUB menu** | **EPUB, light page** | **Downloads** |
| <img src="screenshots/reader-epub.png" alt="EPUB" width="220"> | <img src="screenshots/reader-epub-menu.png" alt="EPUB menu" width="220"> | <img src="screenshots/reader-epub-light.png" alt="EPUB, light page" width="220"> | <img src="screenshots/downloads.png" alt="Downloads" width="220"> |
| **Search** | **Landscape, two pages** |   |   |
| <img src="screenshots/search.png" alt="Search" width="220"> | <img src="screenshots/reader-landscape.png" alt="Landscape, two pages" width="220"> |   |   |

Five colour themes, picked in Settings: Ember, Ocean, Forest, Rose and Black.

![Colour themes](screenshots/themes.png)

There is one screenshot per screen in `screenshots/`. Retake one with `scripts/shot.sh <name>` when its screen changes.

## Setting it up

1. **Turn on OPDS in Kavita.** As an admin, open the server settings and enable OPDS.
2. **Copy your OPDS link.** In Kavita, open your user settings and the 3rd-party clients section. The OPDS URL looks like `http://your-server/api/opds/<your-api-key>`.
3. **Install the APK** from the GitHub release or the Actions artifact, and open the app.
4. **Paste the link** on the first screen and connect. Plain `http://` addresses work, so a server on your home network needs no certificate.
5. **Open a book.** It downloads once and then reads offline.

The OPDS link contains your API key. It is stored only on the device. Never commit or share it. To switch servers, use Settings, Change server.

## Using it

- **Home:** all your books as covers, most recently opened first. Type in the search box to find a series by its title, its author or the title of one of its volumes (volumes are searched in series you have opened). Pull down to refresh. Tap the title ("Books" or "Library") to jump between all books and your libraries.
- **Settings:**
  - start on all books or on the libraries list
  - show the book title or the file name at the top of the reader
  - show percentage, page number, both, or nothing at the bottom
  - download comics and PDFs for offline reading, or stream them
  - sync reading progress with Kavita (comics, PDFs and EPUBs)
  - five colour themes: Ember, Ocean, Forest, Rose and a pure Black for OLED screens
  - volume keys turn pages in comics and PDFs
  - two pages side by side in landscape (on by default)
  - Manage downloads, a list of what is saved on the device
  - the EPUB page colours (font and size are in the reader's own menu)
- **Reading:** tap the left edge for the previous page, the right edge for the next page, and the middle to show the menu. The menu has back, settings, and, for comics, manga and PDF, a "Read right to left" switch for that book.
- **Manga:** long-press a library or a series and switch on "Read right to left". Everything inside then reads right to left. A switch on a series or a book overrides the library setting. EPUBs follow their own metadata instead.
- **Downloads:** by default a tap downloads the book and opens it. Tap again while it downloads to cancel. Long-press a downloaded book to remove it from the device.
- **Download a whole series:** the series page has a "Download all" button that fetches every missing volume one after another. Tap it again to stop. It stops too when you leave the series page.
- **Manage downloads:** Settings, Manage downloads lists every saved book with its size and the total. Remove one, or all of them. Your place in each book is kept.
- **Landscape:** turn the phone on its side and comics and PDFs show two pages side by side, the cover on its own, right to left for manga. Turn it back and you keep your place.
- **Streaming:** in Settings, "Comics and PDFs" can be set to stream. The book then opens at once and the app fetches one page at a time from your server, so a 600 MB PDF costs no storage and no wait. You need a connection to read it. Long-press a book to download it anyway. EPUBs are always downloaded.
- **Series page:** cover, author, how many volumes you have read and a Continue button that opens the right one.
- **Next volume:** on the last page of a book, a Next button opens the following volume in the series. The reader menu has it too.
- **Sync:** with sync on, page turns in comics and PDFs are sent to Kavita, and a newer place from another device is picked up when you open the series. EPUBs sync by chapter file: Kavita counts pages as the book's chapter files, so you land at the top of the right one, not on the exact line. A place set in Kavita's own reader opens at the top of its chapter file here, and this app never overwrites Kavita's scroll position within a chapter unless you move to another chapter.
- **Mark as read:** long-press a comic or PDF for Mark as read or unread.
- **Brightness:** a slider in the reader menu dims the screen for that book only.
- **Offline:** downloaded books and covers you have already seen keep working with no connection. The home screen shows a note that it can't reach the server.

## Building

    export JAVA_HOME=/path/to/jdk17 ANDROID_HOME=/path/to/Android/Sdk
    ./gradlew :app:testDebugUnitTest :app:assembleDebug     # app/build/outputs/apk/debug
    ./gradlew :app:assembleRelease                          # app/build/outputs/apk/release

A live test against a real server runs only when `KAVITA_OPDS_URL` is set.

## GitHub Actions

`.github/workflows/build.yml` runs the unit tests and builds a release APK on every push and pull request, and uploads it as the `kreader-apk` artifact. Pushing a tag such as `v0.6.0` also publishes a GitHub release with the APK.

Without secrets the release APK is signed with the debug key. To sign with your own key, add the repository secrets `KEYSTORE_BASE64` (base64 of the keystore), `KEYSTORE_PASSWORD`, `KEY_ALIAS` and `KEY_PASSWORD`.

## Security notes

- The OPDS link contains your Kavita API key. It is stored only in the app's private storage, backups are off, and the app never logs it.
- Plain `http://` is allowed so LAN servers work. Use `https://` if the server is reachable from outside your network, because the key travels in the URL.
- Release signing keys and passwords live in GitHub secrets, never in the repo. Pull request builds are debug-signed.

See `SPEC.md` for the design and `screenshots/` for the UI history by version.
