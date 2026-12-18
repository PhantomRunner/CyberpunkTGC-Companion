# Cyberpunk TCG Companion

[Русский](README.ru.md) · [Contributing and builds](CONTRIBUTING.md) · [Licenses and credits](NOTICE.md)

An unofficial Android companion for physical Cyberpunk TCG cards. Plan a Constructed deck before buying a single card, scan your collection by edition and see what you still need for game night. The catalog, editor and text recognition work offline.

**Release status** — The player APK is being kept private pending permission for the artwork and review of the catalog and branding. There is no public player download yet. This repository includes a fictional developer catalog. See [permission requests and the release checklist](ARTWORK.md).

## Install and update

Once a player release is available, download the signed APK and its SHA-256 checksum from [GitHub Releases](https://github.com/PhantomRunner/Android-Project-3133810/releases). Use Android 7.0 or later. Compare the SHA-256 of the APK to the published checksum. On Windows run `Get-FileHash .\app-release.apk`. On Linux run `sha256sum -c app-release.apk.sha256`.

Open the APK using your file manager. Allow installs from that source only if you trust it. Install future versions over the existing app to preserve data. Save a backup before updating or changing phones. Uninstalling removes local data. The academic version uses a separate app ID and has no import path into this version.

## Build a deck

- **My Decks** → **New deck**. Add Legends or Main cards in any order. **Owned only** narrows the available choices. You can still plan three copies when you own just one.
- Choose three differently named Legends and 40–50 Main cards. The editor limits regular cards with the same name and subtitle to three across editions, including the sideboard.
- Leave the sideboard empty or put seven cards in it. A draft can have one to six. Use **Move 1 to sideboard** for a single copy. When the sideboard is full, select another card to exchange. Clearing conflicts can apply to one section or both.
- After the third Legend, choices are filtered by color and per-color RAM. Each Main card checks its own cost against that color’s limit. If RAM is unknown, check the physical card. Replacing a Legend flags conflicts. **Remove all incompatible cards** removes those copies from this draft only.
- **Save draft** keeps incomplete decks. Review event rules separately. Card-specific exceptions and tournament restrictions can affect legality. Sealed is planned for later.
- **Share** sends a text list. In **Paste deck**, paste the list, review matches and shortages and save a separate deck. Resolve unfamiliar lines before saving. Lists use a `#` title, section headings and full names. Counts in headings are recomputed. The older ID format still imports. Text import never changes the collection.

```text
# Practice list

// Legends (1)
1 Relay Guide: Off Shift

// Units (2)
2 Mirrored Lens

// Sideboard (1)
1 Mirrored Lens
```

## Count the copies you need

In **Collection** → **All cards**, search by name or collector number. `141` shows the exact number before variants like `B141`. Type `b141` to narrow the results. The stash shows individual printings. The deck builder combines them.

### Scan a stack

1. Open **Scan**. Select the stash, a new deck, an existing deck or its sideboard. For an individual stash entry there is also a single-photo mode. You can search manually without a camera.
2. Keep the phone still and slide the top card away after the beep. A different tone flags an uncertain card. Set it aside and keep scanning. The camera needs to see motion between identical copies.
3. In **Review stack**, check the quantities. Resolve each unknown card using the picture, manual search or a retake. You can leave the edition undecided and choose it later in the stash. Assigning an edition transfers copies without increasing your total.
4. Deck scans leave the stash unchanged by default. **Add missing** covers the shortage across the entire deck up to the number scanned. **Add all scanned** includes copies over the deck limit. Review excluded cards before confirming. One confirmation saves the stack and any current edits to the target deck.

Back keeps the stack for later. When you return, the current deck takes priority. If the editor lost unsaved work and the saved deck is unchanged, choose **Use earlier draft** to include the snapshot taken at the start of scanning. Discarding it removes its temporary images. Android may clear cached photos when storage is low. Stored card counts survive independently of these photos.

Every saved deck can use the entire collection. **Check together** adds up the needs of selected decks, including Legends and sideboards. If two decks need two copies each and you own three, each deck works independently and you need one extra copy to assemble both.

## Catalog, backups and privacy

- The player APK includes a snapshot and thumbnails. **Settings** → **Card catalog** → **Update catalog** checks the [Deckodex API](https://deckodex.com/developers). If validation or download fails, the last working catalog stays in use. **Full image** requests the selected artwork and supports pinch zoom. Deckodex receives network requests for catalog and image retrieval.
- **Settings** → **Backup** → **Save backup** exports a plain JSON file with saved decks, sideboards and counts with or without an edition. Version 1 backups still import. Restoring discards pending scans. Store it privately. On the other phone use **Restore from file** and review the totals. Confirmation replaces the current collection and saved decks. If an edition is missing, update the catalog first. Save drafts before exporting.
- Scans use the on-device Latin [ML Kit recognizer](https://developers.google.com/ml-kit/terms). The app temporarily stores photos in its private cache. ML Kit can send [usage and diagnostic metrics](https://developers.google.com/ml-kit/android-data-disclosure) to Google. The companion has no account server or automatic cloud sync. Files you explicitly export can be stored with a document provider you choose.
- Change language in **Settings**. English and Russian are included. Card names and rules text use the original catalog language.

## Run the open-source build

Install JDK 21, the Android SDK with platform 36, and Android Studio or the command-line tools. Run `./gradlew testDebugUnitTest lintDebug assembleDebug` (Windows PowerShell — `.\gradlew.bat testDebugUnitTest lintDebug assembleDebug`). The demo APK is in `app/build/outputs/apk/debug/`. No game assets, credentials or signing keys are needed. See [the build guide](CONTRIBUTING.md) for private catalog builds, testing and signing.

The original code is available under [MIT](LICENSE). Game material is subject to separate rights. Read [NOTICE.md](NOTICE.md) before distributing builds.
