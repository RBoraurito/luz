# Developing Luz

[Overview](../README.md) · [Reader and caregiver guide](guide.md)

## Build and test

Use a JDK 17 installation with Bash, curl, shasum and zip. The scripts use `JAVA_HOME`, a local Corretto installation if present, or Java on the system path. The Android build uses `ANDROID_HOME` or `.local/sdk`. Install Android SDK Platform 35 and Build Tools 35.0.0 for the APK. The JVM tests and preview work independently of the Android SDK.

| Command | Purpose |
| --- | --- |
| `./scripts/test.sh` | Run command parsing, input validation, passage splitting, daily collection and storage tests. |
| `./scripts/build.sh` | Build, sign and verify the development APK at `build/Luz.apk`. |
| `./scripts/preview.sh` | Serve the local preview and catalog editor on the loopback interface at port 8765. |
| `swift scripts/pdf.swift book.pdf` | Convert a permitted PDF to UTF-8 text on macOS. |

The first run fetches jsoup 1.15.4 from Maven Central. The desktop tools also fetch org.json 20240303. [The dependency script](../scripts/dependencies.sh) checks both SHA-256 digests. Android provides its own JSON implementation.

The build creates a **development-only key** at `.local/luz-debug.jks`. Keep it private and reuse it to update an existing test installation. A new checkout creates a different key. The Gradle project can also be opened in Android Studio. Its signing configuration may differ. Keep the version in `app/build.gradle` and `scripts/build.sh` in sync.

### Desktop and browser tests

The browser preview shares Java logic with the Android app. On macOS the preview script builds a Swift WebKit reader. Other platforms use direct HTTP retrieval, which may fail on pages that require JavaScript. The preview and tablet store their libraries separately.

For browser tests, make `playwright-core` available to Node.js and set `CHROME_PATH` to a compatible Chromium executable. Run the JVM tests first to create the build directory. Run `node tests/panel.cjs` to verify the editor and export a test catalog.

Two additional integration checks use private local snapshots. They are optional and date-sensitive. The test data from December 13, 2026 is excluded from the repository.

- `./scripts/test.sh full` reads `build/test.json` from the panel test and files under `.local/`. These are the Opus Dei feed in `test1.html`, the video feed in `brage.xml`, the Gospel in `reading1.html`, and the two encyclicals in `page3.html` and `test4.html`. Update fixture-specific assertions in `tests/Core.java` when the selected readings change.
- `node tests/preview.cjs` expects the server to be running, the local samples to be present and the Opus Dei collection to be populated. It checks keyboard commands, layout, expiry, a failed download and recovery at the saved passage.

The optional macOS emulator shortcut under `scripts/` expects a local SDK at `.local/sdk` with Platform Tools, Android Emulator and `system-images/android-30/google_apis_playstore/arm64-v8a`. It uses a dedicated Android 11 tablet profile named `LuzTablet` on port 5584. For other computers, use an Android Studio virtual device or a connected tablet.

## Source map

The native code lives under [app/src/main/java/doapp/luz](../app/src/main/java/doapp/luz).

| Files | Responsibility |
| --- | --- |
| `Home.java`, `Voice.java` | Screen navigation, long press, speech recognition, text-to-speech and playback state. |
| `Commands.java` | Spanish phrase normalization, action matching and passage offsets. |
| `Item.java`, `Catalog.java`, `Library.java` | Source validation, stable identifiers and atomic catalog replacement. |
| `Sources.java`, `OpusPage.java` | Bounded downloads, feed parsing, article extraction and Android WebView handling. |
| `Recent.java`, `OpusJob.java`, `SavedStore.java` | Rolling collection, Android scheduling, migration and storage budgets. |
| `Books.java`, `BookVoice.java`, `BookRules.java` | Optional accessibility controls scoped to Google Play Books. |
| [panel](../panel) | Browser-based editor and JSON export. |
| [preview](../preview) | Local Java server, web interface and Swift page reader. |

## Extend the catalog

Version 1 accepts 1–100 items. Each item has a title, a group and exactly one of `url` or `text`. The supported group keys are `obra`, `enciclicas` and `meditaciones`. The app generates the dated Gospel entry separately.

```json
{
  "version": 1,
  "items": [
    {
      "group": "meditaciones",
      "title": "A moment of quiet",
      "text": "Take a moment to sit comfortably and breathe slowly."
    }
  ]
}
```

Use a Spanish text for the installed Spanish voice. The import limit is 4,000,000 bytes per file and 450,000 UTF-16 code units per text. URL entries use the source rules in `Item.checkUrl`. The first YouTube channel using a channel ID supplies up to seven recent videos. Keep [the packaged catalog](../app/src/main/assets/catalog.json) and [the editor defaults](../panel/initial.js) synchronized. The panel test compares them.

## Add a voice command

1. Add a spoken example and the expected action to [Core.java](../tests/Core.java). Check ambiguous phrases and accents.
2. Update `Commands.Action` and `Commands.parse`. Wire the action into `Home.run` and the browser preview where applicable.
3. Update the spoken help, add a touch control where useful and check cancellation during playback.
4. Run the tests, then try the action without looking at the screen. Verify the reader can return home independently.

The parser is deterministic. A future language model could interpret unrecognized phrases with explicit consent. Keep known commands available offline and validate any proposed action against the supported action list.

## Storage and background work

- Android job `3030` refreshes the Dominican collection on an unmetered network. The day boundary uses `America/Santo_Domingo`. An incomplete refresh preserves the previous list. The preview checks hourly while running.
- Job `3031` runs cleanup daily without a network requirement. Startup also triggers maintenance. Android can defer either job to conserve power.
- A saved item has a small `.ref` record and a separate body. Only recoverable `.cache` files are eligible for the 8 MiB budget and calendar-month expiry. Reading or downloading renews access time. Browsing titles does not. The automatic collection has a 4 MiB text budget and skips saved references, including expired ones.
- A local `.txt` original has no recovery URL. Never include these files in automatic eviction. Older saved JSON records receive a full month from migration because they lack an access date. The old copy stays intact if migration fails.
- The reader stores passage offsets and materializes the current passage on demand. Playback checkpoints every five passages and on pause. An abrupt process termination can repeat up to four passages.
- The browser checks saved entries on startup and every 24 hours while open. Its separate storage budget is 1.6 million UTF-16 code units for recoverable texts.

## Device validation

Version 0.3 was tested on an Android 11 emulator. The update from 0.2 preserved three saved readings. The first launch after installation took 1,192 ms. Three subsequent cold launches took 629, 677 and 542 ms. A single memory reading after pausing an article showed 24,573 KiB of proportional set size. These measurements describe the emulator and do not establish a peak memory limit.

On the target tablet, check large text, landscape mode, TalkBack, offline speech, resuming after a restart, and restoring the original launcher. Measure memory during WebView loading and a long encyclical. Check the next day’s refresh under the device’s battery settings before relying on automatic downloads.
