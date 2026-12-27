<p align="center">
  <img src=".github/readme/en/hero.webp" alt="Cyberpunk TCG Companion: home screen, card catalog and deck on three phones">
</p>

<p align="center">
  <b>Your card collection and decks for the physical Cyberpunk TCG, on your phone.</b><br>
  Android 7.0 and later · English and Russian · No account · Works offline
</p>

<p align="center"><b>English</b> · <a href="README.ru.md">Русский</a></p>

## What is it?

You have a pile of cards and an idea for a deck. Which cards do you already own? Which ones are missing? Is the deck legal?

Companion answers these questions. Scan your cards with the camera, build a deck, and see how many copies you still need. It helps you prepare for a game at the table. It is not a video game and does not play for you.

> [!NOTE]
> **There is no public download yet.** We first need permission to use the card artwork. Every screenshot here shows the demo version with invented cards. Their pictures were drawn for this page, so the demo itself shows placeholders.

## What can it do?

<table>
<tr>
<td align="center" width="33%"><img src=".github/readme/en/scan.webp" width="240" alt="Scanner screen"><br><b>Scan a whole stack</b><br>Hold the phone still and slide cards away one by one. A sound tells you when to go on.</td>
<td align="center" width="33%"><img src=".github/readme/en/cards.webp" width="240" alt="Card catalog"><br><b>Keep your collection</b><br>Find a card by name or number. Count every edition separately.</td>
<td align="center" width="33%"><img src=".github/readme/en/deck.webp" width="240" alt="Deck screen"><br><b>Build a deck</b><br>Start with any card, even one you don't own. The app checks the deck size, colors and RAM.</td>
</tr>
<tr>
<td align="center"><img src=".github/readme/en/home.webp" width="240" alt="Home screen"><br><b>See everything at once</b><br>Your card count and latest decks are on the home screen.</td>
<td align="center"><img src=".github/readme/en/details.webp" width="240" alt="Card details"><br><b>Look closer</b><br>Open a card to see its details, editions and artwork.</td>
<td align="center"><img src=".github/readme/en/decks.webp" width="240" alt="List of decks"><br><b>Plan several decks</b><br>Check which cards you need to assemble them all at the same time.</td>
</tr>
</table>

**Also inside:** follow your progress in every set, keep a shopping list, see the cost curve of a deck, share a deck as text, save a backup file, choose a light or dark theme, and undo a card you removed by mistake.

## How do I start?

1. **Add your cards.** Tap **Scan**, or find them in **Cards** and tap **+**.
2. **Create a deck.** Choose three Legends, then 40–50 main cards.
3. **Check what is missing.** The deck shows how many copies you still need.

You can also start with step 2 and an empty collection.

## Questions

**Do I need the internet?** No. The catalog, decks and scanner work without it. The app goes online to update the catalog, open full artwork and look for a new version.

**Where is my data?** On your phone. There is no account and no cloud copy. Save a backup in **Settings** before you change phones.

**Are my photos sent anywhere?** No. Cards are recognized on the phone. Google's ML Kit, which reads the text, may send Google technical statistics without your photos.

**Is it official?** No. This is a fan project. The game's publishers do not endorse it.

## Install

When the first version is out, download the APK from [Releases](https://github.com/PhantomRunner/CyberpunkTGC-Companion/releases) and open it on your phone. After that the app updates itself.

<details>
<summary><b>Check the file and set up updates</b></summary>

Once a player release is available, download the signed APK and its SHA-256 checksum from [GitHub Releases](https://github.com/PhantomRunner/CyberpunkTGC-Companion/releases). Use Android 7.0 or later. Compare the SHA-256 of the APK to the published checksum. On Windows run `Get-FileHash .\app-release.apk`. On Linux run `sha256sum -c app-release.apk.sha256`.

Open the APK using your file manager. Allow installs from that source only if you trust it. After that the app updates itself. Save a backup before updating or changing phones. Uninstalling removes local data. The academic version uses a separate app ID and has no import path into this version.

Once a day on Wi-Fi the app looks up the latest release in this repository, downloads the APK and checks its size, checksum, signature and build number. A dot on **Settings** means an update is ready. **Settings** → **App updates** has a manual check, which works on any network, and the switch for automatic updates.

- On Android 12+ the update installs by itself once every app screen is closed. Android first asks you to allow installs from this app: tap **Install** for the first update and confirm.
- On Android 7–11 you confirm every install.
- Versions before 1.2.0 have no updater. Install 1.2.0 over them by hand once.

</details>

## Full guide

<details>
<summary><b>Decks: rules, sideboard and sharing</b></summary>

- **My Decks** → **New deck**. Add Legends or Main cards in any order. **Owned only** narrows the available choices. You can still plan three copies when you own just one.
- Choose three differently named Legends and 40–50 Main cards. The editor limits regular cards with the same name and subtitle to three across editions, including the sideboard.
- Leave the sideboard empty or put seven cards in it. A draft can have one to six. Use **Move 1 to sideboard** for a single copy. When the sideboard is full, select another card to exchange. Clearing conflicts can apply to one section or both.
- After the third Legend, choices are filtered by color and per-color RAM. Each Main card checks its own cost against that color’s limit. If RAM is unknown, check the physical card. Replacing a Legend flags conflicts. **Remove all incompatible cards** removes those copies from this draft only.
- **Save draft** keeps incomplete decks. Review event rules separately. Card-specific exceptions and tournament restrictions can affect legality. Sealed is planned for later.
- **Show deck statistics** in the editor draws the cost curve, average cost, colors and card types of the Main deck. It follows your edits right away. Legends and the sideboard are left out.
- **Add missing to shopping list** in the editor or in **Check together** saves the copies you lack. **My Decks** → **Shopping list** shows what is left to buy, lets you change the numbers and shares the list as text. Cards leave the list by themselves once you add them to your collection. Adding the same deck twice does not double it.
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

</details>

<details>
<summary><b>Collection and scanning a stack</b></summary>

In **Collection** → **All cards**, search by name or collector number. `141` shows the exact number before variants like `B141`. Type `b141` to narrow the results. The stash shows individual printings. The deck builder combines them.

Tap **Set** to see how much of each set you have and to show only one of them. **Missing** leaves the cards you still need. A card counts once you own any of its editions from that set. Copies without an edition do not count until you choose one.

1. Open **Scan**. Select the stash, a new deck, an existing deck or its sideboard. For an individual stash entry there is also a single-photo mode. You can search manually without a camera.
2. Keep the phone still and slide the top card away after the beep. A different tone flags an uncertain card. Set it aside and keep scanning. The camera needs to see motion between identical copies.
3. In **Review stack**, check the quantities. Resolve each unknown card using the picture, manual search or a retake. You can leave the edition undecided and choose it later in the stash. Assigning an edition transfers copies without increasing your total.
4. Deck scans leave the stash unchanged by default. **Add missing** covers the shortage across the entire deck up to the number scanned. **Add all scanned** includes copies over the deck limit. Review excluded cards before confirming. One confirmation saves the stack and any current edits to the target deck.

Back keeps the stack for later. When you return, the current deck takes priority. If the editor lost unsaved work and the saved deck is unchanged, choose **Use earlier draft** to include the snapshot taken at the start of scanning. Discarding it removes its temporary images. Android may clear cached photos when storage is low. Stored card counts survive independently of these photos.

Every saved deck can use the entire collection. **Check together** adds up the needs of selected decks, including Legends and sideboards. If two decks need two copies each and you own three, each deck works independently and you need one extra copy to assemble both.

</details>

<details>
<summary><b>Catalog, backups and privacy</b></summary>

- The player APK includes a snapshot and thumbnails. **Settings** → **Card catalog** → **Update catalog** checks the [Deckodex API](https://deckodex.com/developers). If validation or download fails, the last working catalog stays in use. **Full image** requests the selected artwork and supports pinch zoom. Deckodex receives network requests for catalog and image retrieval.
- **Settings** → **Backup** → **Save backup** exports a plain JSON file with saved decks, sideboards, the shopping list and counts with or without an edition. Version 1 backups still import. Restoring discards pending scans. Store it privately. On the other phone use **Restore from file** and review the totals. Confirmation replaces the current collection, saved decks and shopping list. If an edition is missing, update the catalog first. Save drafts before exporting.
- Scans use the on-device Latin [ML Kit recognizer](https://developers.google.com/ml-kit/terms). The app temporarily stores photos in its private cache. ML Kit can send [usage and diagnostic metrics](https://developers.google.com/ml-kit/android-data-disclosure) to Google. Update checks connect to GitHub and send nothing about your collection or decks. The companion has no account server or automatic cloud sync. Files you explicitly export can be stored with a document provider you choose.
- Change language in **Settings**. English and Russian are included. Card names and rules text use the original catalog language.

</details>

## For developers

<details>
<summary><b>Build the demo and publish an update</b></summary>

Install JDK 21, the Android SDK with platform 36, and Android Studio or the command-line tools. Run `./gradlew testDebugUnitTest lintDebug assembleDebug` (Windows PowerShell — `.\gradlew.bat testDebugUnitTest lintDebug assembleDebug`). The demo APK is in `app/build/outputs/apk/debug/`. No game assets, credentials or signing keys are needed.

### Publish an update

1. Raise `versionCode` and `versionName` in `app/build.gradle.kts`. Sign with the same key as before. Otherwise installed apps refuse the file.
2. Build with `.\tools\build-release.ps1`.
3. Create a GitHub release with a tag such as `v1.2.0` that matches `versionName`. Attach one APK and its `.sha256`. Installed apps ignore drafts, pre-releases and tags such as `v1.2.0-rc.1`.

Publishing reaches every installed app, so finish the [release checklist](ARTWORK.md) first.

</details>

The original code is available under [MIT](LICENSE). Game material has separate rights: read [NOTICE.md](NOTICE.md) and the [permission and release checklist](ARTWORK.md) before you distribute builds.
