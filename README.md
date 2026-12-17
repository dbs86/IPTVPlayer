# IPTV Player (Android TV) — v0.1

A small Android TV app for Xtream Codes subscriptions with three sections:
**Live TV**, **Movies** and **TV Shows** (plus an Account tab with expiry and logout).

Kotlin · Jetpack Compose · Hilt · Media3 (ExoPlayer) · OkHttp · DataStore · Coil

> This v0.1 was written without being able to compile it, so expect a few small
> compile errors on first sync. Paste them back and they're quick to fix.

## Run it

1. Open the `IptvPlayer` folder in **Android Studio** (Ladybug or newer) and let Gradle sync.
   JDK 17 is required (Android Studio's bundled JDK is fine).
2. Create an **Android TV** emulator (Device Manager → Television), or enable developer
   options + ADB debugging on your real Android TV and `adb connect <tv-ip>`.
3. Run the `app` configuration.
4. Sign in with your Xtream server URL (e.g. `http://host:port`), username and password.

## Get it onto your TV via GitHub

1. Push this project to a GitHub repo (public, so the TV can download without logging in).
2. Every push builds an APK (Actions tab > Build APK > Artifacts).
3. To publish a download link, tag a release: `git tag v0.2.0 && git push origin v0.2.0`.
   The APK is attached to the release as `app-debug.apk`.
4. On the TV, install **Downloader**, allow it to install unknown apps, and open
   `https://github.com/<you>/<repo>/releases/latest/download/app-debug.apk`.

Debug builds from GitHub are signed with a new throwaway key each time, so Android refuses to
update over an older install. Uninstall the app on the TV before installing a newer build.
A fixed signing key (stored as a GitHub secret) removes that limit; that's a later step.

## How it works

| Area | What it does |
|---|---|
| `data/XtreamApi` | Calls `player_api.php` (auth, categories, streams, series info). Parsing is lenient because panels return inconsistent types. |
| `data/XtreamRepository` | Maps to models, caches in memory, builds stream URLs (`/live/…`, `/movie/…`, `/series/…`). |
| `data/SessionStore` | Remembers the login (DataStore, **not encrypted yet**). |
| `ui/browse` | Shared category-rail + list/grid for Live, Movies, TV Shows. |
| `ui/series` | Series page: seasons and episodes. |
| `ui/player` | Media3 player. Live: Up / Down or Channel +/- zaps channels. Episodes auto-play the next one. |

Live streams try `.m3u8` first and fall back to `.ts` if that fails.

## Look

The UI follows the design canvas: dark ink background, one blue accent, white focus rings.
Colours live in `ui/theme/Theme.kt` (`Palette`), shared pieces in `ui/common/Components.kt`.

## Live TV extras (v0.3)

- Preview video in the pane when you rest on a channel
- Favourites and Recently watched sit under All in the category list
- Two search boxes: channels, and programmes (finds what is on now or later and plays that channel)
- On Now / Next with a progress bar under the highlighted channel
- Movies and TV Shows have a search box right after All

## Appearance tab (v0.4)

Themes (Midnight, OLED black, Charcoal, Ocean, Sunset, Forest, Violet, Daylight), individual accent,
background, panel and text colours, font, text size, how many lines Live TV names may use, and the
channel list width. Changes apply to the whole app instantly and are remembered. Fonts are the ones
built into Android; custom font files can be added later.

Search boxes no longer open the keyboard when you move onto them: press OK to type, Search on the
keyboard to jump to the results, Back to stop typing.

## Known gaps (next steps)

- Live TV preview is a muted low-res stream that starts after a short pause on a channel. It uses one
  of your provider connections, so it can clash with another device watching on the same line
- Movies and TV Shows are a pill + poster grid; the hero banner and rows from the design need extra
  data calls (backdrops, plots) and aren't built yet
- Fonts are the system default (the design uses Sora and Inter)
- Favourites are added from the Favourite button in the Live TV pane (Right from a channel, then OK);
  there is no long-press shortcut yet
- Programme search needs the provider's XMLTV guide (`xmltv.php`). It downloads in the background and
  only covers the next ~36 hours; channels without an EPG id can't be searched by programme
- No full TV guide grid, only On Now / Next for the highlighted channel
- Catalogue is cached in memory only, so it reloads on each launch (Room cache next)
- Credentials are stored unencrypted in app-private storage
- No resume position for movies/episodes
- M3U playlist support not added yet

## Notes

Design reference: [StreamVault-IPTV](https://github.com/Davidona/StreamVault-IPTV). It is
source-available / non-commercial, so this project is written from scratch and copies none of its code.
Only use playlists and streams you're authorised to access.
