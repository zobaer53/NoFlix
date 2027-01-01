# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Project

NoFlix (Gradle root project `zeDMovies`, package `com.zobaer53.zedmovies`) is an Android app that browses movies/TV shows from The Movie DB and plays them ad-free in a WebView pointed at a third-party streaming site. Single-module app (`:app`) plus two vendored ad-blocking library modules (`:ad-filter`, `:adblock-client`, originally Edsuns/AdblockAndroid).

## No ads, ever

NoFlix must never show an ad or ad pop-up anywhere in the app: no banners, floating "you won" cards, interstitials, redirects or new windows. This is the app's main promise, so treat any ad seen in a test run or screenshot as a release blocker, even if it has nothing to do with the change being made.

- Filter lists alone are not enough: the player's pages load ad networks from throwaway domains that change between visits, and the lists are still downloading on a first launch.
- So player pages may only load scripts from an allowlist, set as a `Content-Security-Policy` by document-start scripts in `ui/webview/StreamPageStyle.kt`: `STREAM_SCRIPT_POLICY` for the stream site's pages, `PLAYER_FRAME_SCRIPT_POLICY` for the other players it embeds in frames. Never add a CDN, wildcard or ad/analytics host to either (`StreamScriptPolicyTest` pins them). If a player breaks because a script it needs is refused, add that exact host only after checking what it serves.
- When the stream site changes, or anything touches the player, check a TV show page, an episode, a movie and the embedded "Backup" server on a device: scroll and tap for a few minutes, and read the request log over WebView DevTools. Refused scripts show as `csp`; any request to an unfamiliar domain needs an explanation.
- To check the other servers, pick each in the player's server menu and confirm the video advances. Which servers are available differs per title and visit, one that can't play falls back to another (check the label afterwards), and "Backup" replaces the whole player, menu included, so reload the page before picking the next.
- The trailer screen is YouTube's own player and can show YouTube's ads; the policy doesn't apply to it.

## Build & run

```bash
./gradlew :app:assembleDebug        # debug APK
./gradlew :app:installDebug         # install on connected device/emulator
./gradlew :app:assembleRelease      # signed release APK (needs signing keys in local.properties)
./gradlew :app:testDebugUnitTest    # JVM unit tests
./gradlew :app:connectedDebugAndroidTest   # instrumented tests (device required)
./gradlew :ad-filter:connectedDebugAndroidTest --tests 'io.github.edsuns.adfilter.RuleIteratorTest'  # single test class
.maestro/run.sh [--no-build] [flow.yaml ...]   # Maestro UI suite on the connected device (see below)
.maestro/upgrade.sh old.apk [new.apk]          # install-over test: data must survive an update
```

There is no lint/format config beyond Android defaults. JVM unit tests cover the search filters (`SearchFiltersMapperTest`, `TmdbPagingSourceTest`), episode resume (`StreamRoutesTest`, `StreamWatchProgressTest`, `WatchProgressMergeTest`), the player's brightness and volume steps, drag maths and overlay touch rules (`PlayerLevelsTest`), the player's ad-script allowlists (`StreamScriptPolicyTest`) and the update checker (`GitHubApiTest`, `AppVersionTest`, `UpdateCacheTest`, `AppUpdateRepositoryImplTest`, which serves throttled and stalled APKs from a local `com.sun.net.httpserver.HttpServer` to test cancelling a download); the rest is placeholder (`ExampleUnitTest`, `RuleIteratorTest`, `AdBlockClientTest`). The real regression check is the **Maestro suite** in `.maestro/flows/` (home, see-all paging + pull-to-refresh, search + tabs, details + wish list, playback, trailer, search filters, resume last episode, player menus + subtitle upload, player brightness and volume sliders). Shared steps live in `.maestro/subflows/` (outside `flows/*`, so they don't run on their own). `run.sh` clean-installs the debug APK, runs the flows, and fails on logcat crashes, a non-landscape player, any 64-bit `.so` that isn't 16 KB aligned, fewer than 6 installed filter lists, the ad-script policy never being applied, or the injected element-hiding script never finishing (the last checks rely on debug-only logs: `NoFlixAdBlock: blocked …` and the ad-filter JS `console.log`s). Maestro clears logcat at the start of every flow, so `run.sh` streams logcat to a file for the whole run instead of dumping it at the end; with several devices attached, set `ANDROID_SERIAL` (both scripts pass it to Maestro as `--device`). Start emulators with `-gpu host`: under memory pressure the emulator silently falls back to software rendering and the app then ANRs. Start the API 37 (Android 17) emulator with `-gpu host -feature GuestAngle`: plain `-gpu host` on a Mac only offers OpenGL ES 3.0, Chromium 145 asks for an ES 3.1 context (`EGL_BAD_CONFIG: no ES 3.1 support`) and its GPU process aborts (`FATAL: gl_version_info.cc … VERSION =`) on YouTube and the stream player.

Requirements:
- JDK 17+, Gradle 9.7.1, AGP 9.4.1 with **built-in Kotlin** (no `kotlin-android` plugin; never re-add it or `kotlin-kapt`), Kotlin 2.4.21 pinned through the root `buildscript` classpath, Compose compiler = the `org.jetbrains.kotlin.plugin.compose` plugin at the Kotlin version, KSP for Room and Hilt. All versions live in `gradle/libs.versions.toml`, including `compileSdk` (37), `ndk` and `cmake`.
- compileSdk 37, targetSdk 37, minSdk 26 (Android 8.0). Android 7.x can't download the filter lists or play (missing TLS roots), and with 26 `java.time` (kotlinx-datetime) needs no core library desugaring.
- NDK r28c (`28.2.13676358`) + CMake 3.22.1 for `:adblock-client`'s native library. NDK r28+ is what makes the 64-bit `.so` 16 KB-page aligned. Every native library in the APK must stay 16 KB aligned (AndroidX ones too), or Android 15+ 16 KB devices run the app in compat mode with a warning.
- AGP 9 no longer aligns compile and runtime classpath versions (`android.dependency.useConstraints=false`), so declare the versions you actually ship (for example the Compose BOM) rather than relying on a transitive bump.
- `local.properties` must contain `API_KEY=<TMDB key>` and `STREAM_BASE_URL=https://<host>` (the streaming site's origin); `app/build.gradle` reads them into `BuildConfig.API_KEY`/`BuildConfig.STREAM_BASE_URL` and fails to configure without the file or a valid `STREAM_BASE_URL`. CI writes both from repository secrets of the same names. Optional `RELEASE_STORE_FILE`, `RELEASE_STORE_PASSWORD`, `RELEASE_KEY_ALIAS`, `RELEASE_KEY_PASSWORD` enable release signing; without them the release build is unsigned.
- Release builds run R8 (`optimization { enable = true }`: code + resource shrinking, full mode). Anything reached by name at runtime needs a keep rule: `app/proguard-rules.pro` keeps `ZedMoviesResult` (otherwise full mode strips the generic signature `ResultAdapterFactory` reads and every Retrofit body is null) and `adblock-client/consumer-rules.pro` keeps `MatchResult` (native `FindClass`). Retrace crashes with `build/outputs/mapping/release/mapping.txt`. Check a minified build on a device before shipping.
- `-PappIdSuffix=.test` builds under `com.zobaer53.zedmovies.test`, so a debug or minified release build installs next to a real install without touching its data (Maestro flows then need their `appId` changed; `run.sh` uninstalls the plain id).
- Repositories are only `google()`, `mavenCentral()` and `gradlePluginPortal()`. JCenter, the Aliyun mirror and JitPack are gone (Anko, Mezzanine and Edsuns HttpRequest were removed).

## Releases / CI

`.github/workflows/release.yml` runs on every push to `master` (except pushes that only touch `docs/`, `tools/` or Markdown): it computes the next version (latest `X.Y.Z` git tag with patch +1, or `versionFloor` from `app/build.gradle` if that is higher), passes `-PappVersionCode`/`-PappVersionName` to Gradle (versionCode = `X*10000 + Y*100 + Z`), verifies the APK is signed with the release cert (`CN=zeD, O=NoFlix`) and that it's 16 KB page-size aligned (`zipalign -P 16` + `llvm-objdump` on every 64-bit `.so`), and publishes a GitHub release with `NoFlix.apk` and `NoFlix-mapping.txt` (the R8 mapping for retracing that release's stack traces). To start a new minor/major line, raise `versionFloor` in `app/build.gradle`. Pushing to `master` therefore ships a public release.

To decode a crash from a release, save the stack trace to `trace.txt` and run `retrace` (in `$ANDROID_HOME/cmdline-tools/latest/bin/`) with that release's mapping file. A different release's mapping gives wrong names.

```bash
gh release download X.Y.Z --pattern NoFlix-mapping.txt
retrace NoFlix-mapping.txt trace.txt
```

The in-app update check reads the tag from where `github.com/…/releases/latest` redirects (`ReleaseLinks`, not GitHub's API, whose 60 requests per hour are shared by a whole IP address), so releases must keep the tag = version and the APK named `NoFlix.apk`. If GitHub still limits it, Settings opens the release page in `ui/update/ReleasePageActivity`, and tapping the APK there uses the app's own downloader.

The root `.gitignore` ignores `/app/` (existing files are tracked anyway), so new files under `app/` must be added with `git add -f`.

`docs/` is the GitHub Pages site (https://zobaer53.github.io/NoFlix/) served from `master` `/docs`: a single static `index.html` with SEO meta tags and JSON-LD, plus `sitemap.xml`/`robots.txt`. Keep its FAQ text in sync with the README's FAQ and the `FAQPage` JSON-LD in the same file, and on every release update its "What's new" section, hero version note and `softwareVersion` to match the README's "What's new" table. `generate.py` also writes the site's screenshots and copies `showcase/demo.mp4` to `docs/assets/` (Pages only serves `docs/`).

Launcher icon, README logo and banner, social preview and website images are generated by `tools/branding/generate.py` (cairosvg + Pillow; see its docstring). README media lives in `showcase/`: screenshots and `demo.mp4`/`demo.gif` captured on the Pixel 6a (dark theme, status-bar demo mode), proof clips for fixed issues in `showcase/fixes/`, superseded images in `showcase/archive/`. Keep media out of the repo root. The icon shapes are duplicated in `tools/branding/render.py` and `app/src/main/res/drawable/zed_movies_round_*.xml`, so change both together.

Do not name the streaming website in commit messages, release notes, or identifiers/file names — use neutral names like `STREAM_BASE_URL` / `StreamPageStyle.kt`. Its URL and name must not appear anywhere in the repo either (code, tests, comments, docs): the URL lives only in `local.properties`, and `STREAM_SITE_NAME` (the host's first label, used for its mirrors' hosts and its localStorage keys/events) is derived from it in `StreamRoutes.kt`. Write tests with `$STREAM_BASE_URL`/`$STREAM_SITE_NAME`.

## Architecture

Follows Google's recommended layered architecture (data → domain → ui) with Hilt DI, all inside `:app`:

- **data/** — Retrofit (kotlinx-serialization) TMDB services in `data/network`, Room DB in `data/database`, Preferences DataStore in `data/datastore`. Repositories (`data/repository/*Impl`) combine them:
  - Lists use Paging 3 `RemoteMediator`s (`data/paging`) that cache TMDB pages into Room with remote-key tables; search and filtered discover (Search tab filters, `doc/search-filters-plan.md`) use `TmdbPagingSource` (network only).
  - Details use `networkBoundResource` (`data/network/common/NetworkBoundResource.kt`): emit cached Room data, fetch, save, re-emit from Room.
  - Retrofit calls return `ZedMoviesResult<T>` (success/failure/loading) via a custom `ResultAdapterFactory`/`ResultCall` instead of throwing.
  - Each layer has its own model types (`Network*` → `*Entity` → `data/model` → `domain/model/*Model`), with mappers in `data/mapper`, `data/database/mapper`, and `ui/smallcomponent/mapper`.
- **domain/** — repository interfaces and one-method use cases consumed by ViewModels.
- **di/** — Hilt modules binding repositories, DB, DataStore and network (API key comes from `BuildConfig.API_KEY` via `NetworkModule`).
- **navigation/** (top-level package, not under `ui/`) — `ZedMoviesNavHost`, `TopLevelDestination` (bottom-bar tabs, rendered by `ui/component/ZedMoviesBottomBar.kt`) and the destination base interface.
- **ui/** — Jetpack Compose. `zedMoviesActivity` → `zedMoviesApp` (state in `ZedMoviesAppState`) → `ZedMoviesNavHost`. Each feature (`home`, `list`, `search`, `details`, `wishlist`) has `Screen`, `ViewModel`, `UiState`, `Event`, and a `navigation/*Destination.kt`. Shared design system lives in `ui/designsystem` (theme accessed via `zedMoviesTheme.colors/spacing/typography`); reusable widgets in `ui/smallcomponent`.

Naming quirk: many classes/functions use a lowercase `zedMovies` prefix (`zedMoviesActivity`, `zedMoviesApplication`, `zedMoviesApi`, `zedMoviesTheme`) while their files are `ZedMovies*.kt`. The manifest references the lowercase names.

### Playback (WebView) path

Playback is separate from the Compose nav graph:

1. The "Play" button (`ui/smallcomponent/Rating.kt`) starts `ui/webview/WebViewActivity` with extras `movieName`, `movieYear`, `type`, `tmdbId`.
2. With a `tmdbId`, `buildStreamUrl()` (`ui/webview/StreamRoutes.kt`) builds the bare player `STREAM_BASE_URL/embed/<id>` (movies), `/embed/<id>/<season>/<episode>` (a TV show with a last watched episode) or the show page `/tv/<id>` (other TV). Bare `/embed/<id>` is always a movie on the site, even for a TV id. The site is a client-rendered SPA keyed by TMDB id, so it can't be scraped. If `tmdbId <= 0`, `WebViewActivity` finishes immediately.
3. `VideoWebView` (`ui/webview/WebView.kt`) hosts an Android `WebView` in Compose: installs AdGuard filter subscriptions on first run, wires `AdFilter` into `MyWebClient` (`ContentBlockingWebViewClient.kt`) for request blocking and cosmetic scripts (it also drops top-level navigations to any other domain: the site's ad scripts redirect the page on taps, which is why the first tap on the site often does nothing), handles HTML5 full-screen via `onShowCustomView`, opens the system file picker for the player's subtitle upload (`onShowFileChooser`; any MIME type, since Android doesn't know `.srt`), and locks orientation: landscape on player pages and full-screen video, portrait everywhere else. The same condition shows the on-screen brightness (start edge) and volume (end edge) sliders, `PlayerLevelOverlay` + `PlayerLevelSlider` + `PlayerLevelController` (pure steps, drag maths and touch rules in `PlayerLevels.kt`). A slider is a capsule with +/− buttons and a track; dragging is relative (touching never makes the level jump) and works from anywhere on the capsule, and the height adapts so the player's title and seek bar stay clear: the overlay is a plain `FrameLayout` added to the window's `decorView` by a `DisposableEffect` in `VideoWebView` (outside `key(webViewGeneration)`, so it survives a renderer restart) and `onShowCustomView` inserts the full-screen view just below it, so the sliders sit above both the page and full-screen video; touches that miss them pass through to the player. Brightness only sets this window's `screenBrightness` (the system setting is never written, the override is cleared on the show page and when the activity ends) and volume is `STREAM_MUSIC` (`volumeControlStream` is set on the activity); the sliders never appear on the `/tv/<id>` show page. Covered by Maestro flow `10_player_levels`.
   The player only shows the title it was opened for: `streamPageAccess()` allows its `/embed/…` player and `/tv/<id>` show page, turns the site's own watch page (`/watch/…`, which wraps the player in the site's layout: its page-enter animation leaves a `transform` on a parent, so the full-screen `position: fixed` player frame sized to the whole page, and the video and controls ended up below the screen, black or shifted down, #5) into the bare player, and blocks everything else (site home, browse tabs, search, other titles). Users must never be able to browse the site. It's checked in `shouldOverrideUrlLoading` (full loads) and on every URL change (the site's in-page routes), where a blocked page steps back. The site moves an anime's show page (One Piece, …) from `/tv/<tmdbId>` to its own anime routes (`/anime/<id>`, `/embed/anime/<id>/…`, `/watch/anime/<id>/…`) under an id of its own: the player accepts that id (`streamAnimeId()`) only when the title's show page is moved there within 10 s of opening, and turns `/watch/anime/<id>[?episode=N]` into the bare `/embed/anime/<id>[?episode=N]` player (the watch page collapses its player to no height in landscape). When the site keeps sending the page to a blocked route (more than 3 blocks in 15 s), the player closes with a message instead of stepping back or reloading forever (that loop was the v3.1.0 "page keeps refreshing" report).
4. `StreamPageStyle.kt` injects CSS/JS into the site: a document-start script (sets the site's welcome-popup flag before its scripts run) and an idempotent page script that hides site chrome (header, floating bottom dock, footer, the show page's "More like this" tab). The document-start script also hooks the top frame's `history.pushState`/`replaceState` so the show page's Watch/episode links open `/embed/…` instead of `/watch/…`; the page script hooks them too and uses a `MutationObserver`, because the site is an SPA. Selectors depend on the live site's DOM and break when it changes.

### Resuming TV episodes

`WebViewActivity` (Hilt, `PlaybackViewModel`) records the episode of every `/embed/<id>/<s>/<e>` URL the WebView visits (`doUpdateVisitedHistory`, which also sees the site's in-page auto-advance) in Room table `last_watched_episodes` (DB v4, AutoMigration 3→4), and Play opens that episode next time. The site resumes the position itself from its own localStorage (`STREAM_WATCH_PROGRESS_KEY`, kept 45 days / 30 entries) and shows "Start from beginning". The document-start script also posts that localStorage value to the app through `WebViewCompat.addWebMessageListener` (`NoFlixBridge`, stream origin only); `parseStreamWatchProgress()` reads it and `WatchProgressMerge.kt` merges it (imports history from before the feature, and stores the position for the details screen's "Continue S2 · E3" / "Resume at … · … min left"). Never build episode numbers yourself: past a season's end the site shows a broken player instead of a 404. Back on an episode page goes to the show page (`goBack()` when that is the previous entry, otherwise a fresh load followed by `clearHistory()`), not back through earlier auto-advanced episodes.

`WebViewActivity` declares `configChanges` for orientation/screen size in the manifest so rotation doesn't recreate it and reload the page.

### Trailers

The details screen shows a "Trailer" chip next to Play when TMDB has a YouTube trailer. The details request appends `videos` with `include_video_language=<content language>,en,null` (without it TMDB returns no videos for non-English content languages). `data/mapper/VideoMapper.kt` picks the key (trailers before teasers, content language before English, official first), and it's cached in Room as `trailer_key` (DB v3, AutoMigration 2→3). `ui/trailer/TrailerActivity` plays it with `com.pierfrancescosoffritti.androidyoutubeplayer:core`, which wraps YouTube's IFrame embed in a WebView and sets the origin YouTube requires (a bare embed WebView gets "Error 153"). It's a separate activity with `configChanges`, so it rotates without reloading while the main activity stays portrait; YouTube's full-screen button switches to landscape and hides the bars. Videos that can't be embedded open in the YouTube app or browser instead. On the API 37 emulator, playback needs `-feature GuestAngle` (see Build & run).

### Crash reports

`CrashRecorder` (`crash/`) is installed first in `zedMoviesApplication.onCreate`: uncaught exceptions are written to `filesDir/crash/last_crash.txt`, and on API 30+ Android's exit records add native crashes, ANRs, initialization failures and low-memory kills of a visible app (read when the report is next asked for). `CrashRedactor` removes URLs, addresses and the app's server hosts before anything is saved. The next launch offers to e-mail it (`ui/crash/CrashPrompt.kt`), and Settings > Report a bug includes one from the last 7 days. Release stack traces are obfuscated: run `retrace` with that version's `NoFlix-mapping.txt` (see Releases / CI). A native tombstone is attached as base64 protobuf. To test on a debug build (with the app open): `adb shell am broadcast -n com.zobaer53.zedmovies/.crash.CrashTestReceiver` (add `--es type native` or `--es type anr`; for the ANR, tap the app and choose "Close app"), then relaunch.

### Ad-blocking modules

- `:ad-filter` (`io.github.edsuns.adfilter`) — Kotlin API (`AdFilter.create/get`, `FilterViewModel`); downloads and installs filter lists with WorkManager (`DownloadWorker`, `InstallationWorker`) and injects element-hiding/scriptlet JS that `script/JsAssets.kt` reads from `src/main/assets/adfilter/` at runtime. `scriptlets.min.js` is generated from `scriptlets_src/` with `gulp`; `extended-css.min.js` is vendored from AdGuard ExtendedCss. The workers open the filter store with `BinaryDataStore.of(context)`; never create `AdFilter` from a worker: its init blocks on a WorkManager query queued behind that worker, deadlocks while holding the singleton lock, and the next `WebViewActivity` launch ANRs. Lists are tens of MB (processed up to ~27 MB), so they never go through the Java heap: downloads stream to the file, `Checksum.of(InputStream)` streams, and `AdBlockClient`'s `File` overloads read and write in native code (small heaps, e.g. 48 MB on old devices, ran out of memory).
- `:adblock-client` (`io.github.edsuns.adblockclient`) — JNI wrapper (`src/main/cpp/adblockclient-lib.cpp`) around Brave's C++ ad-block engine in `src/main/cpp/third-party/`. Native bugs here crash the app with SIGSEGV (e.g. strings passed to `parse()` must be NUL-terminated).

Both library modules share the app's catalog versions (compileSdk 37, minSdk 26, Java 17) and have their own namespaces (AGP 9 requires unique package names). The vendored brave/ad-block C++ engine is deprecated upstream (successor: adblock-rust).

### System bars

`zedMoviesActivity` calls `enableEdgeToEdge()`, so bars are always transparent. `ui/SystemBarsAppearance.kt` only picks light or dark bar icons from a color's luminance (`appState.setSystemBarsColor(color)`, e.g. transparent with white icons on the details backdrop). Screens must apply window insets themselves.
