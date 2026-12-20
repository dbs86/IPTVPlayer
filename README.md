# IPTV Player — Android TV

Version **0.5.0 / versionCode 5** · package `com.david.iptvplayer`.

Native Kotlin / Compose / Media3 app for Android TV. No channel subscriptions or media content are bundled; enter your own authorised Xtream Codes provider.

## Update from v0.3.0 or v0.4.0

Upload the extracted app folder and README.md to your repository root. Keep your existing signed workflow and secrets. Once the tests and build pass, create a fresh v0.5.0 tag on the updated commit. Check for app-debug.apk under that release. Install over the previous copy using the same key.

- Live TV displays the stadium region of the supplied dashboard PNG. The entire reference file is included as a raw resource. All controls and lists are native. Continue Watching appears after viewing eligible content.
- Keep Midnight, OLED black and Gold. Try Platinum, Sapphire, Champagne, Bordeaux, Jade and Copper in Appearance. Old discontinued selections fall back visually to Midnight. Choose a theme to clear overrides.
- Channel URLs resolve on demand. Catalogue refresh now processes one section at a time. Programme search and poster preparation run in the background.
### TV updates

Install this signed release once using Downloader. Keep the old installation and its saved settings. Use https://github.com/dbs86/IPTVPlayer/releases/download/v0.5.0/app-debug.apk after the tag build succeeds. If Android rejects a signature mismatch, check signing before considering any uninstall.

Future updates use the latest published stable GitHub release on dbs86/IPTVPlayer. Each release must have a new vX.Y.Z tag matching versionName, a higher versionCode and the same signing certificate. Keep app-debug.apk as the asset name. Your existing GitHub workflow still needs a new version tag to publish each build. No extra GitHub token is stored in the app.

The startup check is silent on network errors. It is throttled for 15 minutes after a successful check with no update. Account → Check for updates bypasses that delay and the 24-hour reminder. During playback the prompt waits. Update now downloads the APK to private cache. The app checks the release URL, file size, SHA-256 when supplied, package, version and signer. Android may require permission to install unknown apps specifically for IPTV and asks for installation confirmation. Managed TVs can block sideloading. The full APK downloads each time. Keep Downloader as a fallback.

### Playback and navigation

- The TV banner, launcher and app header share a blue folded play mark.
- The top tabs leave the focus tree while a film, series or guide page is open. Movie details focus the Play button first.
- Live playback takes over a matching preview and releases its resolution limits. Cold starts target 750 ms of buffered media, subject to network, decoder and stream behaviour. Preview still uses one connection.
- Highest supported bitrate is selected by default. Choose Adaptive in playback options if playback stalls. Actual resolution depends on source, bandwidth, codec and hardware. The live overlay shows the current video dimensions when available.
- Press Right in Live TV, or Up after on-demand controls fade. Menu also opens options. Resync reopens a live feed or reloads on-demand playback at the current position. For late sound delay the picture with +25 ms. For early sound use −25 ms. Adjust within ±500 ms. Live adjustments persist per server and channel on this TV, shared across accounts on the same server. Reset clears the correction. A fixed adjustment cannot repair a constantly changing source offset.

### Verify on the TV

Try opening a movie, then a series, and use Back after playback. Compare a cold tune with opening a playing preview. Check sync on a newsreader and then switch channels and return. Use Account → Check for updates. An end-to-end upgrade requires a subsequent signed release with a higher version.

## Status

This is a consolidated source build candidate, **not a compiled APK**. It has been reviewed at source level. The local development environment does not have an Android SDK, Gradle or Kotlin compiler. GitHub Actions will run the JVM unit tests and assemble the APK. Actual remote navigation, streams, EPG, playback formats and image loading must be verified on the target TV and provider before calling the release production-ready.

### Implemented in this candidate

- Xtream login, URL normalisation, account status, saved login and encrypted password (Android Keystore AES-GCM). Previous plaintext password is migrated on a successful restore. HTTP provider transport is still unencrypted when a provider uses HTTP.
- Live dashboard and three-column browser, category counts, persistent favourites and last 20 watched, channel and programme search, delayed muted preview with an HLS-to-TS fallback, short EPG, XMLTV windowing, TV guide grid and full-screen channel zapping.
- Movies and TV Shows: category filters, global search, recently added, poster grid, continue watching, My List, movie details and series seasons/episode lists. Movie/series metadata is shown when returned by the provider; not all panels return the same information.
- Playback: Media3 HLS and progressive content, retry/fallback for live, Media3 VOD controls, position persistence, automatic next episode in selected season, last channel, channel number entry, track selection, fit/zoom and sleep timer.
- Themes, custom colours, built-in font choices, text sizing, list width, channel name lines, corner style, preview on/off and reset, persisted between sessions.
- Disk catalogue cache scoped to the provider account; refresh in background, partial failure keeps cached sections. User data is cleared at logout.
- Category hiding in Account; not a parental PIN system.
- GitHub Actions with optional persistent signing. Local source contains no signing key or credentials.

### Follow-up items

- M3U URL/file providers, multiple simultaneous provider profiles.
- PIN-lock protected categories; hiding is not parental protection.
- Provider trailer links; more backdrop-rich layouts, additional layouts and theme refinement. The dashboard is inspired by the approved mock-up, but uses provider artwork rather than the mock-up's example images. Live TV uses the supplied stadium reference. Sora/Inter are not bundled.
- More extensive parser/Compose tests, real-device focus, layout, codec and connection testing, image/EPG behaviour on large provider libraries and on different hardware.
- Some playback controls and track selection are dependent on device and stream; a low-resolution preview is requested, not guaranteed by single-variant streams.

## First GitHub upload (new repository)

1. Create an empty public repository, e.g. `IptvPlayer`.
2. Extract the full ZIP. Upload the **contents** of `IptvPlayer-update` into the repository root, not the enclosing folder. Include the hidden `.github/workflows/build.yml` and `.gitignore`. On macOS press Command-Shift-Period in Finder to show hidden files. If GitHub's upload page drops the hidden workflow folder, use Add file > Create new file and enter `.github/workflows/build.yml`, then paste its content.
3. Commit to `main` or `master`. In the Actions tab, check the build job.
4. Configure persistent signing before the first TV installation if you want future updates without uninstalling (see below).
5. When the build succeeds, create a release with a **new** tag, e.g. `v0.5.0`. The workflow builds and attaches `app-debug.apk` to that release. A tag must point to the commit containing the files.
6. Use Downloader on your TV with:

   `https://github.com/<owner>/<repo>/releases/latest/download/app-debug.apk`

If installing an earlier version signed with a different key, uninstall it first. This loses its login and local preferences. A persistent key avoids this on future updates.

## Fixed signing (recommended before installing)

Generate your own signing key on your computer using a JDK's `keytool`. Do not upload it to GitHub's repository, chat, or email. Keep a securely backed-up copy; if you lose it or change it, Android cannot install future updates over the old app.

Example (macOS Terminal, with Java installed):

```bash
keytool -genkeypair -keystore iptv-signing.jks -storetype PKCS12 -alias iptv -keyalg RSA -keysize 3072 -validity 10000
base64 -i iptv-signing.jks | tr -d '\n' | pbcopy
```

Choose a strong password when prompted. PKCS12 generally uses the same password for the key and store. In the **new repository** go to Settings > Secrets and variables > Actions > New repository secret. Create these four secrets:

| Name | Value |
| --- | --- |
| IPTV_KEYSTORE_BASE64 | Base64 content copied by the command above |
| IPTV_KEYSTORE_PASSWORD | Your keystore password |
| IPTV_KEY_ALIAS | iptv (or your selected alias) |
| IPTV_KEY_PASSWORD | Your key password |

Clear the clipboard after adding the Base64 secret. Keep the private keystore and password safe. GitHub Actions decodes the keystore into its temporary runner directory, uses it only during the build, and deletes it after. If all four secrets are omitted, Actions uses the runner's throwaway debug key; if only some are set, the job fails instead of silently changing keys. Keep all four secrets across releases.

## Remote controls

- Home: D-pad Left/Right selects a tab; Down enters its content; OK opens the focused button/card.
- Live dashboard: Browse Channels opens the browser. Back returns to the dashboard. Live category rail selects as it receives focus. Right from a channel reaches its favourite control.
- Search: OK activates the text field; keyboard Search requests focus on results; Back leaves editing; Up/Down exits editing.
- Live player: Up/Down or Channel +/- change channel, Left switches to previous channel, Right or Menu opens options, OK shows/hides info. Type channel number on a remote with number buttons.
- VOD player: Media3 controls and Menu playback options. OK opens movie/show details, then Play/Resume or an episode. Use Back to exit full-screen playback.
- Account: refresh the catalogue, hide/unhide categories, log out.

Live preview uses a provider connection. Turn preview off in Appearance if you share a single-connection subscription with other devices. The app removes preview before opening full-screen playback; actual connection release timing depends on provider behaviour.

## Build and versioning

Kotlin 2.0.21, JDK 17, AGP 8.7.3, Gradle 8.9, compileSdk 35, targetSdk 34, minSdk 23. Compose BOM 2024.10.01, Hilt 2.52/KSP, Media3 1.4.1, OkHttp 4.12.0, Coil 2.7 and DataStore Preferences.

Workflow: on `main`, `master`, `v*` tags and manual dispatch. Runs:

```bash
gradle :app:testDebugUnitTest :app:assembleDebug --stacktrace
```

The APK is uploaded as the `iptv-player-debug` artifact and for version tags as a release attachment. No wrapper JAR is necessary. Increase versionCode and versionName for every update; use a new release tag every time.

## First TV verification

1. Login to a permitted Xtream account and restart the app to verify saved credentials.
2. Browse each section, try all remote directions, keyboard search, Back, empty categories and focus after exiting playback.
3. Check live preview/one connection, HLS and TS, zapping, channel digits, full guide, programme searches and recent channels.
4. Play and pause a film, exit and resume; try an episode and next episode; change audio/subtitles if available.
5. Change appearance, restart, hide/unhide categories, check My List and log out. Confirm playback stops when leaving the app.
6. Send any GitHub compile error exactly as shown (especially the first Kotlin error) before installing.

Never commit provider credentials or a signing key. Source authored independently; no reference-repository code was imported.


## Files in the cumulative 0.5.0 update

- `README.md`
- `app/build.gradle.kts`
- `app/src/main/AndroidManifest.xml`
- `app/src/main/java/com/david/iptvplayer/data/Updates.kt`
- `app/src/main/java/com/david/iptvplayer/data/XtreamRepository.kt`
- `app/src/main/java/com/david/iptvplayer/data/model/CatalogueModels.kt`
- `app/src/main/java/com/david/iptvplayer/ui/AppearanceScreen.kt`
- `app/src/main/java/com/david/iptvplayer/ui/Cinema.kt`
- `app/src/main/java/com/david/iptvplayer/ui/GuideScreen.kt`
- `app/src/main/java/com/david/iptvplayer/ui/IptvRoot.kt`
- `app/src/main/java/com/david/iptvplayer/ui/IptvViewModel.kt`
- `app/src/main/java/com/david/iptvplayer/ui/LibraryScreen.kt`
- `app/src/main/java/com/david/iptvplayer/ui/LiveEngine.kt`
- `app/src/main/java/com/david/iptvplayer/ui/LiveScreen.kt`
- `app/src/main/java/com/david/iptvplayer/ui/LoginScreen.kt`
- `app/src/main/java/com/david/iptvplayer/ui/PlaybackScreen.kt`
- `app/src/main/java/com/david/iptvplayer/ui/TvComponents.kt`
- `app/src/main/java/com/david/iptvplayer/ui/UpdatePrompt.kt`
- `app/src/main/java/com/david/iptvplayer/ui/VideoTiming.kt`
- `app/src/main/java/com/david/iptvplayer/ui/theme/Theme.kt`
- `app/src/main/res/drawable/ic_launcher.xml`
- `app/src/main/res/drawable/play_mark.xml`
- `app/src/main/res/drawable/tv_banner.xml`
- `app/src/main/res/raw/dashboard.png`
- `app/src/main/res/xml/update_paths.xml`
- `app/src/test/java/com/david/iptvplayer/data/ChannelQueueTest.kt`
- `app/src/test/java/com/david/iptvplayer/data/UpdateVersionTest.kt`
