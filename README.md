# IPTV Player — Android TV

Version **0.3.0 / versionCode 3** · package `com.david.iptvplayer`.

Native Kotlin / Compose / Media3 app for Android TV. No channel subscriptions or media content are bundled; enter your own authorised Xtream Codes provider.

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
- Provider trailer links; more backdrop-rich layouts, additional layouts and theme refinement. The dashboard is inspired by the approved mock-up, but uses provider artwork rather than the mock-up's example images. Live hero falls back to available channel artwork. Sora/Inter are not bundled.
- More extensive parser/Compose tests, real-device focus, layout, codec and connection testing, image/EPG behaviour on large provider libraries and on different hardware.
- Some playback controls and track selection are dependent on device and stream; a low-resolution preview is requested, not guaranteed by single-variant streams.

## First GitHub upload (new repository)

1. Create an empty public repository, e.g. `IptvPlayer`.
2. Extract the full ZIP. Upload the **contents** of `IptvPlayer-update` into the repository root, not the enclosing folder. Include the hidden `.github/workflows/build.yml` and `.gitignore`. On macOS press Command-Shift-Period in Finder to show hidden files. If GitHub's upload page drops the hidden workflow folder, use Add file > Create new file and enter `.github/workflows/build.yml`, then paste its content.
3. Commit to `main` or `master`. In the Actions tab, check the build job.
4. Configure persistent signing before the first TV installation if you want future updates without uninstalling (see below).
5. When the build succeeds, create a release with a **new** tag, e.g. `v0.3.0`. The workflow builds and attaches `app-debug.apk` to that release. A tag must point to the commit containing the files.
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
