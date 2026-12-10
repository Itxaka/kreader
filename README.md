# Kavita Reader

A small Android reader for a single Kavita server. It connects through the server's OPDS link, shows your books as a cover grid, downloads a book when you open it, and reads it offline afterwards.

Formats: EPUB (paginated, via Readium), PDF, CBZ and CBR.

## Using it

1. Install the APK, open the app, and paste your Kavita OPDS link (Kavita: user settings, API key, OPDS URL).
2. Pick a book. It downloads once, then opens.
3. In the reader, tap the left edge to go back a page, the right edge to go forward, and the middle to show the menu.
4. Long-press a library or series in the grid to mark it right to left (manga). The reader menu has a per-book switch too.

The OPDS link contains your API key. It is stored only on the device. Do not commit it.

## Building

    export JAVA_HOME=/path/to/jdk17 ANDROID_HOME=/path/to/Android/Sdk
    ./gradlew :app:testDebugUnitTest :app:assembleDebug     # app/build/outputs/apk/debug
    ./gradlew :app:assembleRelease                          # app/build/outputs/apk/release

A live test against a real server runs only when `KAVITA_OPDS_URL` is set.

## GitHub Actions

`.github/workflows/build.yml` runs the unit tests and builds a release APK on every push and pull request, and uploads it as the `kreader-apk` artifact. Pushing a tag such as `v0.5` also publishes a GitHub release with the APK.

Without secrets the release APK is signed with the debug key. To sign with your own key, add the repository secrets `KEYSTORE_BASE64` (base64 of the keystore), `KEYSTORE_PASSWORD`, `KEY_ALIAS` and `KEY_PASSWORD`.

See `SPEC.md` for the design and `screenshots/` for the UI history by version.
