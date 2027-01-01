# Server 2, downloads, crash reports and Indonesian

Branch `feature/server2-downloads-crash-report`. Four parts, built in parallel and merged here:

1. **Server 2**: a second streaming source the user can switch to when a title won't play.
2. **Downloads**: download a movie or an episode from Server 2's download API.
3. **Crash reports**: the next launch after a crash offers to email the crash log.
4. **Indonesian** (`values-in`), plus translations of every new string into all app languages.

Nothing here names either site. Both origins live only in `local.properties`:

| Key | What | BuildConfig |
|---|---|---|
| `ALT_STREAM_BASE_URL` | Server 2's origin (`https://<host>`) | `ALT_STREAM_BASE_URL` |
| `ALT_DOWNLOAD_API_URL` | Server 2's download API origin | `ALT_DOWNLOAD_API_URL` |

Both are optional. Left out (CI has no secret for them yet), they are `""`: Server 2 and
downloads are hidden and the app behaves exactly as before. Code, tests, comments, strings and
commit messages use "Server 2" / `AltStream…` / `$ALT_STREAM_BASE_URL`, never a site name or host.
The name of Server 2 (the first label of its host, `ALT_STREAM_SITE_NAME`) is derived at runtime
like `STREAM_SITE_NAME`, only to strip it from text the download API returns.

## What Server 2 is (checked 2027-01-01)

- A client-rendered SvelteKit app keyed by **TMDB id**:
  - movie: `/watch/movie/<tmdbId>`
  - episode: `/watch/tv/<tmdbId>/<season>/<episode>`
  The watch page *is* the player (its own HLS player, no third-party frame); it autoplays.
  The player has Back, Episodes (TV), Servers, Subtitles, Settings, Cast, PiP and Full-screen
  buttons. Its Back button goes to the site's title page.
- Everything else (home, `/movie/<slug>`, `/series/<slug>`, search, lists, person, chat,
  comments, login) must never be shown: the player only ever shows the title it was opened for.
- Scripts: its own origin, one analytics script on another host, and Google's Cast SDK. With a
  CSP of `script-src 'self' 'unsafe-inline' 'unsafe-eval' blob:` plus the existing services
  (Cloudflare check, Cast) the video still plays; the analytics script is refused. Taps opened
  no pop-ups, new windows or other pages in a desktop test, but the device check below still
  applies (**No ads, ever**).
- Video and data come from the site's API and media hosts (fetch/XHR/media), which the policy
  does not limit.
- There is no show page: for a TV show with no last watched episode, start at S1 E1 and let the
  player's Episodes menu pick others. S1 E1 is the only episode built by the app.

## 1. Server 2 (player)

### Routes (`ui/webview/AltStreamRoutes.kt`, JVM-testable like `StreamRoutes.kt`)
- `ALT_STREAM_BASE_URL`, `ALT_STREAM_SITE_NAME`, `isAltStreamConfigured`.
- `buildAltStreamUrl(tmdbId, type, resume: StreamEpisode?)`: movie URL, the resume episode, or
  S1 E1.
- `altStreamPageAccess(url, tmdbId)`: `Allowed` only for `/watch/movie/<tmdbId>` and
  `/watch/tv/<tmdbId>/<s>/<e>` (any s/e, same id) on Server 2's exact host (and `www.`);
  everything else `Blocked`.
- `parseStreamEpisode` also recognises Server 2 episode URLs, so last watched episodes are
  recorded from either server.

### Which server plays (a `StreamServer` enum: `Primary`, `Alt`)
- `WebViewActivity` gets an optional `server` extra; without it, the saved preference.
- `VideoWebView` takes the server; every site rule (page access, site-URL checks, the page
  script, the document-start script, allowed origins, bridge origins) goes through it. The
  primary server's behaviour must not change.
- On Server 2 a blocked navigation **from the player** (its Back button leads to the title page)
  closes the player, like the system Back. The loop guard stays.
- Server 2's page CSS hides: its Back button only if closing on it turns out unreliable, and
  anything in the player that leads off the title (login, chat, comments, share, a download
  button that opens site pages). The app's brightness and volume sliders still apply.

### Scripts (`StreamPageStyle.kt`)
- `ALT_STREAM_ALLOWED_ORIGIN_RULES` (its origin and `www.`) and
  `ALT_STREAM_SCRIPT_POLICY = scriptPolicy(those origins)`: no new third-party host.
  `StreamScriptPolicyTest` pins it like the others.
- `ALT_STREAM_DOCUMENT_START_SCRIPT`: locks scripts at start; top frame records video progress
  under a NoFlix-owned localStorage key in the **same JSON list format** the primary site uses
  (`mediaType, id, season, episode, timestamp, duration, completed, updatedAt`) and posts it,
  and the `playback_active` message, through `NoFlixBridge` (bridge origins include Server 2).
  Details-screen "Continue"/"Resume at" then works for both servers.
- `ALT_STREAM_PAGE_SCRIPT`: idempotent, hides the chrome listed above, keeps the player full
  screen.
- `PLAYER_FRAME_DOCUMENT_START_SCRIPT` still locks every other frame.

### Choosing the server
- **Settings > Playback > Server**: Server 1 (default) / Server 2, with "Try Server 2 if a title
  won't play". Saved in Preferences DataStore. Hidden when Server 2 isn't configured.
- **Player error screen**: a "Try Server 2" (or "Try Server 1") button that restarts the player
  on the other server for this playback only.
- **Stall prompt**: on a player page, when no `playback_active` message arrived 25 s after the
  page loaded, a small banner "Not playing? Try Server 2" with a button (dismissable, once per
  playback). Same switch as the error screen.

## 2. Downloads (Server 2's download API)

- API: `GET $ALT_DOWNLOAD_API_URL/movie/<tmdbId>` and `/tv/<tmdbId>/<season>/<episode>` return
  `{"links":[{"source","name","quality","url","size","filename"?, "provider"}]}` (public, CORS
  `*`). Links are direct file URLs (mkv/mp4), often tens of GB.
- Not every link works: some answer 403 ("download quota exceeded") and some sit behind a
  Cloudflare browser check (HTML), which DownloadManager can't pass. So each link is **probed**
  (plain `GET`, as DownloadManager sends it; only status and headers are read, ~8 s timeout, a few at a time) and only those answering
  200/206 with a non-HTML body are offered.
- Shown per option: quality (2160p/1080p/…), size, and a few tags parsed from the name (HDR,
  DV, HEVC/x265, AVC, REMUX, WEB-DL, BluRay, audio such as Atmos/DTS). Never the raw `name`,
  `source` or `provider`, and Server 2's name is stripped case-insensitively from anything shown.
  Sorted by quality, then smallest first.
- Saving: `DownloadManager` into `Downloads/NoFlix/` as `Title (Year).<ext>` or
  `Show S01E02.<ext>` (sanitised), visible notification with progress and completion.
  API 26–28 need `WRITE_EXTERNAL_STORAGE` (`maxSdkVersion="28"`, asked at runtime there).
- UI: a **Download** chip next to Play/Trailer on the details screen (only when configured).
  Movie: a bottom sheet lists the checked options ("Checking links…", "No download available
  right now", retry). TV: pick a season and episode first (TMDB season/episode counts), then
  the same list. A toast confirms the download started.
- Downloads never open Server 2's pages, so they can't show ads.

## 3. Crash reports

- `CrashRecorder` installed first thing in `zedMoviesApplication.onCreate`: an uncaught
  exception handler that writes the stack trace (+ thread, time, app version, device) to
  `filesDir/crash/last_crash.txt`, then calls the previous handler.
- On API 30+ also read `ActivityManager.getHistoricalProcessExitReasons`: native crashes, ANRs
  and low-memory kills the handler can't see, from the exit record (reason, status, importance,
  memory, description) plus the trimmed trace for ANRs; native tombstones are binary protobuf
  and aren't attached. Only exits newer than the last one reported.
- URLs are redacted from anything saved (`https://…` becomes `<url>`), which also keeps the
  streaming hosts out of emails.
- Next launch: a dialog "NoFlix closed unexpectedly last time. Send a crash report?" with
  Send / Not now. Send opens the email app with the usual bug-report subject and template, the
  trimmed trace in the body, and the full log attached (FileProvider + `ACTION_SEND` with a
  `mailto:` selector). Either button marks that crash as seen.
- Settings > Report a bug includes the last crash (if in the last 7 days).
- Tests: report formatting, redaction, trimming, "already seen" logic.

## 4. Languages

- Indonesian: `res/values-in/strings.xml` with every translatable string, `AppLanguage.Indonesian`
  (`tmdbLanguage = "id-ID"`), its native name string; check the generated locale config picks it
  up and switching to it works on a device.
- Every new string (parts 1–3) translated into es, fr, hi, zh-rCN and in.

## Checks before calling it done

- `./gradlew :app:testDebugUnitTest :app:assembleDebug` pass with and without the `ALT_*` keys.
- `grep -ri` the repo for either site's name or host: nothing.
- On the Galaxy A05s (and an emulator): a movie and an episode on Server 1 and Server 2, switching
  servers from Settings, the error screen and the stall prompt, the player's Episodes menu and
  auto-advance on Server 2, its Back button, taps and scrolling for a few minutes with the request
  log read over WebView DevTools (no unexplained domains, no ads), a movie and an episode
  download started and visible in the notification, a forced crash reported on the next launch,
  and the app in Indonesian.
- Nothing is pushed or released.
