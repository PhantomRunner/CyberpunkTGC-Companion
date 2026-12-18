# Working on the companion

## Reproduce the build

Use JDK 21, Android SDK Platform 36 and Build Tools 35.0.0. Set `ANDROID_HOME` or create an untracked `local.properties` with `sdk.dir`. Use the checked-in Gradle wrapper. The first run downloads dependencies from the configured repositories. In PowerShell replace `./gradlew` with `.\gradlew.bat`.

```sh
./gradlew testDebugUnitTest lintDebug assembleDebug assembleDebugAndroidTest
./gradlew connectedDebugAndroidTest
```

The second command requires an Android emulator or test device. The default application ID ends in `.demo`. Its 42 invented cards, 44 editions and placeholder artwork are stored separately from any commercial catalog. For a scanner target print **Relay Guide** with **Off Shift** on a second line or use **Patch Panel**. Each has two editions. Try this text in **Paste deck**.

```text
Practice

Legends (1)
1 × Relay Guide — Off Shift

Main (3)
3 × Patch Panel
```

The demo can save this incomplete draft. Its API update control is disabled so the sample IDs never enter the real catalog. CI compiles and tests the demo, checks that release inputs are required and never publishes an APK.

## Build with a private catalog

Use only data and images you are allowed to process. The API does not grant a general redistribution license. See [NOTICE.md](NOTICE.md). Install Python 3.10+ and ffmpeg with WebP support on your PATH.

```sh
python tools/prepare_catalog.py
./gradlew -PcatalogAssetsDir=local-assets/private assembleDebug
./gradlew -PcatalogAssetsDir=local-assets/private connectedDebugAndroidTest
```

The helper requests one [Cyberpunk snapshot](https://deckodex.com/developers), deduplicates artwork URLs and prepares local WebP thumbnails. Use `--snapshot path/to/response.json` to reuse a response. Retry after a failed download to fetch missing thumbnails. For a clean refresh use an empty private output directory. Review data completeness, edition labels and thumbnails before signing. Keep the whole `local-assets` tree private.

The preview ID ends in `.preview`. It can coexist with the demo, academic build and signed version. The app maps the parent card number to a playable card and each printing ID to a collectible edition. New downloads must retain known IDs and associations. Unknown RAM remains unknown. The source does not always specify foil finishes or every rule exception.

## Sign a private release

A release requires the game snapshot, all its thumbnails and a private keystore. Keep the same application ID, increase the version code and sign with the same key on every update. Never commit signing material, private catalogs, APKs, database dumps or user backups. The [Android signing guide](https://developer.android.com/studio/publish/app-signing) explains key custody.

For Windows users without a key, run the first command **once**. Use only the second command on subsequent builds. If you already have a key, use the environment-based method below.

```powershell
.\tools\build-release.ps1 -InitializeKey
.\tools\build-release.ps1
```

The helper creates a PKCS12 keystore under `local-assets/signing`. Its password is protected with Windows DPAPI for the current Windows user. Copying that encrypted file alone is insufficient to recover the key on a different computer. Before publishing, keep an independent encrypted backup of the signing key with a recovery password you control. Do not lose or replace the original. The optional `-Candidate` flag builds the lower version code used for the first upgrade test.

On any platform, set `TCG_KEYSTORE` to the absolute keystore path and supply `TCG_STORE_PASSWORD` through a private environment. Optional `TCG_ALIAS` defaults to `companion` and `TCG_KEY_PASSWORD` defaults to the store password. Do not put secret values in Gradle arguments or shared logs.

```sh
./gradlew -PcatalogAssetsDir=local-assets/private assembleRelease
apksigner verify --verbose --print-certs app/build/outputs/apk/release/app-release.apk
```

The Windows helper also writes `app-release.apk.sha256`. No command here uploads anything.

## Before any public release

- Verify that you hold rights to publish the coursework, app name, branding, icons, catalog, bundled thumbnails and downloaded art. Confirm required credits and redistribution terms. Hold the APK until permission for the illustrations is confirmed.
- Check the release runtime licenses, the signing certificate fingerprint, the checksum and the [current requirements for direct Android installs](https://developer.android.com/developer-verification/guides/faq).
- Use a clean device in airplane mode, test the collection and deck editor, then compare multiple saved decks. Scan real cards in both modes and with camera access denied. Test on a small screen and with larger text in both languages.
- Interrupt a catalog update, load a full image and reopen the app offline. Confirm that existing counts and saved decks survive. Test an upgrade over a signed earlier build and restoring an exported file on a different phone. Confirm that a corrupt file leaves data untouched.
- Publish only the validated APK and checksum through GitHub Releases after release approval. A repository push or tag must never publish an APK automatically.

## Contributions

Use fictional fixtures for tests and screenshots in pull requests. Include regression coverage for changes to rules or data. Keep English and Russian strings synchronized. For problems with recognition, report the Android version, mode and expected printed number. Do not attach private photos, keys or player backups.
