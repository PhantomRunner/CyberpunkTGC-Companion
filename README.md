# Cyberpunk TCG Companion

[Русский](README.ru.md) · [Contributing and builds](CONTRIBUTING.md) · [Licenses and credits](NOTICE.md)

An unofficial Android companion for physical Cyberpunk TCG cards. Plan a Constructed deck before buying a single card, scan your collection by edition and see what you still need for game night. The catalog, editor and text recognition work offline.

**Release status** — The player APK is being kept private pending permission for the artwork and review of the catalog and branding. There is no public player download yet. This repository includes a fictional developer catalog.

## Install and update

Once a player release is available, download the signed APK and its SHA-256 checksum from [GitHub Releases](https://github.com/PhantomRunner/Android-Project-3133810/releases). Use Android 7.0 or later. Compare the SHA-256 of the APK to the published checksum. On Windows run `Get-FileHash .\app-release.apk`. On Linux run `sha256sum -c app-release.apk.sha256`.

Open the APK using your file manager. Allow installs from that source only if you trust it. Install future versions over the existing app to preserve data. Save a backup before updating or changing phones. Uninstalling removes local data. The academic version uses a separate app ID and has no import path into this version.

## Build a deck

- **My Decks** → **New deck**. Add Legends or Main cards in any order. **Owned only** narrows the available choices. You can still plan three copies when you own just one.
- Choose three differently named Legends and 40–50 Main cards. The editor limits regular cards with the same name and subtitle to three across editions.
- After the third Legend, choices are filtered by color and per-color RAM. Each Main card checks its own cost against that color’s limit. If RAM is unknown, check the physical card. Replacing a Legend flags conflicts. **Remove all incompatible cards** removes those copies from this draft only.
- **Save draft** keeps incomplete decks. Review event rules separately. Card-specific exceptions and tournament restrictions can affect legality. Sealed is planned for later.
- **Share** sends a text list. In **Paste deck**, paste the list, review matches and shortages and save a separate deck. Resolve unfamiliar lines before saving. For example, `3 × MS01-006` asks for three copies of that card. Text import never changes the collection.

## Count the copies you need

**Collection** → **All cards** lets you search by title or number, inspect editions and adjust quantities with +/−. Use **Scanner** for live recognition or one photo. Pick a match, confirm the edition and quantity, then scan another card. Manual search works without camera access.

Every saved deck can use the entire collection. **Check together** adds up the needs of selected decks, including Legends. If two decks need two copies each and you own three, each deck works independently and you need one extra copy to assemble both.

## Catalog, backups and privacy

- The player APK includes a snapshot and thumbnails. **Settings** → **Update catalog** checks the [Deckodex API](https://deckodex.com/developers). If validation or download fails, the last working catalog stays in use. **Full image** requests the selected artwork and supports pinch zoom. Deckodex receives network requests for catalog and image retrieval.
- **Settings** → **Save backup** exports a plain JSON file with saved decks and counts per edition. Store it privately. On the other phone use **Restore from file** and review the totals. Confirmation replaces the current collection and saved decks. If an edition is missing, update the catalog first. Save drafts before exporting.
- Scans use the on-device Latin [ML Kit recognizer](https://developers.google.com/ml-kit/terms). The app temporarily stores photos in its private cache. ML Kit can send [usage and diagnostic metrics](https://developers.google.com/ml-kit/android-data-disclosure) to Google. The companion has no account server or automatic cloud sync. Files you explicitly export can be stored with a document provider you choose.
- Change language in **Settings**. English and Russian are included. Card names and rules text use the original catalog language.

## Run the open-source build

Install JDK 21, the Android SDK with platform 36, and Android Studio or the command-line tools. Run `./gradlew testDebugUnitTest lintDebug assembleDebug` (Windows PowerShell — `.\gradlew.bat testDebugUnitTest lintDebug assembleDebug`). The demo APK is in `app/build/outputs/apk/debug/`. No game assets, credentials or signing keys are needed. See [the build guide](CONTRIBUTING.md) for private catalog builds, testing and signing.

The original code is available under [MIT](LICENSE). Game material is subject to separate rights. Read [NOTICE.md](NOTICE.md) before distributing builds.
