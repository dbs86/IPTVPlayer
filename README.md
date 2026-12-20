# IPTV Player (Android TV) — v0.6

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

## v0.5 additions

- **Fixed signing key.** Add four GitHub secrets (KEYSTORE_BASE64, KEYSTORE_PASSWORD, KEY_ALIAS,
  KEY_PASSWORD) and every build is signed the same way, so new versions install over the old one with
  no uninstall. Without the secrets the build still works with a throwaway key.
- **Catalogue cache.** Channel, movie and show lists are saved on the device and reused for 12 hours,
  so the app opens fast. Account > Refresh lists downloads everything again.
- **Resume and Continue Watching.** Movies and episodes remember where you stopped. Opening a movie
  with progress asks Resume or Start from the beginning. Movies and TV Shows have a Continue watching
  pill; shows open on the season and episode you were last watching.
- **My List.** Hold OK on a poster (or press Menu) to add a movie or show. Shown with a star and in the
  My List pill. Shows also have a button on their page.
- **Hide and lock categories.** Account > Manage categories. Hide any category for good, or set a PIN
  and lock categories behind it (for example adult). Locked ones show a padlock and ask for the PIN.
- **Player extras.** Menu key (Right on live TV) opens Options: picture size (Fit / Zoom / Stretch),
  sleep timer, audio language and subtitles. Live TV: Left = last channel, number keys = jump to a
  channel number.
- **Premium looks.** 13 new themes with gradient backdrops and glow, plus Glass or Solid panels,
  Sharp / Rounded / Soft corners and a gradient on/off switch in the Appearance tab.
- **Login is encrypted** with the Android Keystore (an older saved login is upgraded automatically).

## v0.6 additions

- **TV Guide tab.** A grid with channels down the side and time across the top (36 hours), built from
  the provider's XMLTV guide. Only channels that have guide data appear. All rows scroll together;
  OK on a programme or channel name watches that channel. Filter by All, Favourites or category.
- **Movie and show pages.** Movies now open a page with backdrop, plot, cast, director, genre, year,
  duration, Play / Resume / Start over, My List and Trailer (opens in a YouTube app if the TV has one).
  Show pages gained the backdrop, cast, genre and trailer.
- **Banner and Continue watching row** on top of the All view in Movies and TV Shows.
- **M3U playlists.** Sign in with "M3U playlist" instead of Xtream. Entries with /movie/ become movies,
  names like "Show S01E02" become shows, the rest are live channels. If the playlist header has a
  url-tvg address it is used for the guide.
- **Hold OK on a live channel** to favourite it.
- **Instant launch.** Saved lists open straight away; out-of-date ones refresh quietly in the background.
- **Live TV preview switch** in Appearance (off frees your provider connection).
- **Back up / restore settings** in Account: look, favourites, My List, hidden categories, PIN and watch
  progress, as one file. Needs a file picker on the TV; some boxes don't have one.

## Known gaps (next steps)

- Live TV preview is a muted low-res stream that starts after a short pause on a channel
- Fonts are the system default (the design uses Sora and Inter); send font files to use them
- Guide covers the next ~36 hours and only channels with an EPG id; programme descriptions aren't kept
- M3U: movies and shows get no backdrop, plot or cast (playlists don't carry them)

## Notes

Design reference: [StreamVault-IPTV](https://github.com/Davidona/StreamVault-IPTV). It is
source-available / non-commercial, so this project is written from scratch and copies none of its code.
Only use playlists and streams you're authorised to access.
