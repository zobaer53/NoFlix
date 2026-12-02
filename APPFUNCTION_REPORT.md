# AppFunction field test: NoFlix search

Branch `feature/appfunction-search`, tested 2026-11-05 on a Pixel 6a running Android 17 (API 37), with `androidx.appfunctions` 1.0.0-rc01.

> **Update 2026-11-30:** this is the record of the first version. The app now uses 1.0.0 stable (identical code to rc01), and `search` has an optional `year`, returns the TMDB id, rating and a short plot, reads page 1 in one request instead of through `PagingDataPresenter`, and reports TMDB failures as `AppFunctionAppUnknownException`. Several limits below are fixed. The current state is in [`doc/appfunctions.md`](doc/appfunctions.md).

## 1. Result

**Yes, it works end to end, with one important caveat.** NoFlix now exposes `search(query)` as an AppFunction. Android indexes it, and calling it from outside the app (`adb shell cmd app_function execute-app-function`) returns real TMDB results in 0.5–1.4 s warm and about 2 s cold. The app's UI never opens. Blank, missing, wrongly typed and unknown-function calls fail with clear error codes. The minified (R8) release build works too.

Caveat: I could not test it with a real AI agent. On the phone, only privileged apps hold the permission needed to call AppFunctions (the Google app and Pixel restore; see section 9), and Google says Gemini's AppFunctions support is in a private preview for trusted testers. "Called the way an agent would" here means through the same system service an agent uses, driven from the adb shell. The docs recommend exactly that for testing.

## 2. Setup

Every step I had to do:

1. **Version catalog** (`gradle/libs.versions.toml`): `appfunctions = "1.0.0-rc01"` plus the two libraries `androidx.appfunctions:appfunctions` and `androidx.appfunctions:appfunctions-compiler`.
2. **App build file** (`app/build.gradle`): `implementation libs.androidx.appfunctions` and `ksp libs.androidx.appfunctions.compiler`. KSP was already set up for Room and Hilt, so no new plugin was needed. No KSP options were needed either.
3. **Service class** (`app/.../appfunctions/SearchAppFunctionService.kt`): an abstract `AppFunctionService` annotated with `@AppFunctionServiceEntryPoint` and `@AndroidEntryPoint`, containing the `@AppFunctionDeclaration` function and an `@AppFunctionSerializable` result class. KSP generates the concrete `SearchAppFunctionService` and the schema `assets/search_app_function_service.xml`.
4. **Hilt module** (`app/.../di/AppFunctionsModule.kt`): binds `MovieRepository`/`TvShowRepository` in `ServiceComponent`. The existing bindings are ViewModel-only (see Problems).
5. **Manifest**: a `<service>` with `android:permission="android.permission.BIND_APP_FUNCTION_SERVICE"`, `exported="true"`, the `android.app.appfunctions.AppFunctionService` intent filter, and two `<property>` tags (`android.app.appfunctions.schema` = `app_functions_schema.xsd`, `android.app.appfunctions.v2` = `search_app_function_service.xml`). Plus an app-level `<property android.app.appfunctions.app_metadata>` pointing at the XML in step 6.
6. **App metadata** (`res/xml/app_metadata.xml`): `AppFunctionAppMetadata` with `appfn:instructions` (LLM-facing) and `appfn:displayDescription` (user-facing; one new string in `strings.xml`).

Requirements:
- **compileSdk 36+.** The app already uses 37.
- **OS:** Android 16 (API 36)+ to actually serve functions. The function is `@RequiresApi(36)`.
- **minSdk:** unchanged at 26. The library's own minSdk is 24, so no `overrideLibrary` was needed.
- **No R8 keep rules needed.** The minified release build worked as is.

## 3. Code

The core part (`SearchAppFunctionService.kt`):

```kotlin
@RequiresApi(36)
@AndroidEntryPoint
@AppFunctionServiceEntryPoint(serviceName = "SearchAppFunctionService", appFunctionXmlFileName = "search_app_function_service")
abstract class BaseSearchAppFunctionService : AppFunctionService() {
    @Inject internal lateinit var searchMovies: SearchMoviesUseCase
    @Inject internal lateinit var searchTvShows: SearchTvShowsUseCase

    /** Searches The Movie Database for movies and TV shows by title, ... (KDoc becomes the agent-facing description) */
    @AppFunctionDeclaration(isDescribedByKDoc = true)
    suspend fun search(query: String): List<SearchResult> = coroutineScope {
        if (query.isBlank()) throw AppFunctionInvalidArgumentException("query must not be blank")
        val movies = async { searchMovies(query.trim()).firstPage() }
        val tvShows = async { searchTvShows(query.trim()).firstPage() }
        movies.await().take(5).map { SearchResult(it.title, "movie", it.releaseDate?.year) } +
            tvShows.await().take(5).map { SearchResult(it.name, "tv", it.firstAirDate?.year) }
    }
}

@AppFunctionSerializable(isDescribedByKDoc = true)
data class SearchResult(/** ... */ val title: String, /** "movie" or "tv" */ val type: String, /** ... */ val year: Int?)
```

The function reuses the same use cases the Search tab uses (`SearchMoviesUseCase`, `SearchTvShowsUseCase`). They return `Flow<PagingData<…>>`, so a small private helper, `firstPage()` (13 lines in the same file), uses Paging's public `PagingDataPresenter` to load page 1 and returns its items. Nothing in the existing search code changed.

## 4. Output

Every call used the system command an agent's request goes through:

```
adb shell "cmd app_function execute-app-function --package com.zobaer53.zedmovies.appfn \
  --function 'com.zobaer53.zedmovies.appfunctions.BaseSearchAppFunctionService#search' \
  --parameters '<JSON>' [--brief-yaml]"
```

(`.appfn` is a test install next to the real app; see Problems.) The outputs below are copied from the saved command output with no edits. The times are wall clock around the `adb` call, measured over wireless adb.

### Registration check: `adb shell cmd app_function list-app-functions --package com.zobaer53.zedmovies.appfn` (excerpt: selected fields of the function's static metadata, values unchanged, re-indented; the full output is about 200 lines)

```
{
  "functionId": [
    "com.zobaer53.zedmovies.appfunctions.BaseSearchAppFunctionService#search"
  ],
  "serviceName": [
    "com.zobaer53.zedmovies.appfunctions.SearchAppFunctionService"
  ],
  "description": [
    "Searches The Movie Database for movies and TV shows by title, the same search as the app's\nSearch tab. Returns up to 5 movies followed by up to 5 TV shows, most relevant first."
  ],
  "parameters": [
    {
      "description": [
        "Title or part of a title to look for, for example \"dune\" or \"breaking bad\"."
      ],
      "isRequired": [
        true
      ],
      "name": [
        "query"
      ],
      "dataTypeMetadata": [
        {
          "type": [
            8
          ],
          "isNullable": [
            false
          ]
        }
      ]
    }
  ],
  "enabledByDefault": [
    true
  ],
  "scope": [
    "global"
  ]
}
```

### Query 1: `{"query": "dune"}`, default JSON output (first call ever, the app had never been opened)

```
{
  "androidAppfunctionsReturnValue": [
    {
      "type": [
        "movie"
      ],
      "year": [
        2021
      ],
      "title": [
        "Dune"
      ]
    },
    {
      "type": [
        "movie"
      ],
      "year": [
        2024
      ],
      "title": [
        "Dune: Part Two"
      ]
    },
    {
      "type": [
        "movie"
      ],
      "year": [
        1984
      ],
      "title": [
        "Dune"
      ]
    },
    {
      "type": [
        "movie"
      ],
      "year": [
        2026
      ],
      "title": [
        "Dune: Part Three"
      ]
    },
    {
      "type": [
        "movie"
      ],
      "year": [
        2020
      ],
      "title": [
        "Dune"
      ]
    },
    {
      "type": [
        "tv"
      ],
      "year": [
        2024
      ],
      "title": [
        "Dune: Prophecy"
      ]
    },
    {
      "type": [
        "tv"
      ],
      "year": [
        2000
      ],
      "title": [
        "Frank Herbert's Dune"
      ]
    },
    {
      "type": [
        "tv"
      ],
      "year": [
        1980
      ],
      "title": [
        "Le temps d'une paix"
      ]
    },
    {
      "type": [
        "tv"
      ],
      "year": [
        2003
      ],
      "title": [
        "Frank Herbert's Children of Dune"
      ]
    },
    {
      "type": [
        "tv"
      ],
      "year": [
        2000
      ],
      "title": [
        "Fly Tales"
      ]
    }
  ]
}
```

Same query again with `--brief-yaml`: **1.41 s**

```
androidAppfunctionsReturnValue:
  - type: movie
    year: 2021
    title: Dune
  - type: movie
    year: 2024
    title: "Dune: Part Two"
  - type: movie
    year: 1984
    title: Dune
  - type: movie
    year: 2026
    title: "Dune: Part Three"
  - type: movie
    year: 2020
    title: Dune
  - type: tv
    year: 2024
    title: "Dune: Prophecy"
  - type: tv
    year: 2000
    title: "Frank Herbert's Dune"
  - type: tv
    year: 1980
    title: "Le temps d'une paix"
  - type: tv
    year: 2003
    title: "Frank Herbert's Children of Dune"
  - type: tv
    year: 2000
    title: Fly Tales
```

### Query 2: `{"query": "breaking bad"}`, 0.60 s

```
androidAppfunctionsReturnValue:
  - type: movie
    year: 2019
    title: "El Camino: A Breaking Bad Movie"
  - type: movie
    year: 2024
    title: ISMO – Breaking Bad English
  - type: movie
    title: Breaking Bad Wolf
  - type: movie
    year: 2023
    title: "Daniel Brühl: Breaking Bad"
  - type: movie
    year: 1977
    title: The Bad News Bears in Breaking Training
  - type: tv
    year: 2008
    title: Breaking Bad
  - type: tv
    year: 2009
    title: "Breaking Bad: Original Minisodes"
  - type: tv
    year: 2016
    title: Breaking Bad Fortune Teller
  - type: tv
    year: 2025
    title: Breaking the Deal with My Hockey Bad Boy
  - type: tv
    year: 2025
    title: "The Bad Guys: The Series"
```

### Query 3: `{"query": "interstellar"}`, 0.76 s (TMDB returned only 3 TV shows)

```
androidAppfunctionsReturnValue:
  - type: movie
    year: 2014
    title: Interstellar
  - type: movie
    year: 2015
    title: "Inside 'Interstellar'"
  - type: movie
    year: 2019
    title: Interstellar Wandering
  - type: movie
    year: 2016
    title: Interstellar Wars
  - type: movie
    year: 2026
    title: "Short cuts : Interstellar"
  - type: tv
    year: 2022
    title: Interstellar Ella
  - type: tv
    year: 2022
    title: Interstellar Wanderer
  - type: tv
    year: 2025
    title: "I'm the Evil Lord of an Intergalactic Empire!"
```

### Query 4: `{"query": "the office"}`, 0.64 s

```
androidAppfunctionsReturnValue:
  - type: movie
    year: 1996
    title: The Office
  - type: movie
    year: 1981
    title: The Office
  - type: movie
    year: 2020
    title: The Office
  - type: movie
    year: 1930
    title: The Office Wife
  - type: movie
    year: 2019
    title: The office man
  - type: tv
    year: 2005
    title: The Office
  - type: tv
    year: 2001
    title: The Office
  - type: tv
    year: 2021
    title: The Office PL
  - type: tv
    year: 2019
    title: The Office
  - type: tv
    year: 2024
    title: The Office
```

### Cold start: `{"query": "inception"}` after `am force-stop`, 2.08 s and 2.04 s (first 12 lines)

```
androidAppfunctionsReturnValue:
  - type: movie
    year: 2010
    title: Inception
  - type: movie
    year: 2015
    title: Bikini Inception
  - type: movie
    year: 1980
    title: Inception
  - type: movie
    year: 2010
```

Logcat shows the system starting the process for the bound service only, with no activity:
`ActivityManager: Start proc 20080:com.zobaer53.zedmovies.appfn/u0a1264 for bound-service {com.zobaer53.zedmovies.appfn/com.zobaer53.zedmovies.appfunctions.SearchAppFunctionService}`

### Bad and empty queries

Nonsense query `{"query": "qxzvwplk"}`, 1.34 s, exit 0:
```
{
  "androidAppfunctionsReturnValue": []
}
```
Empty query `{"query": ""}`, 0.13 s, exit 255:
```
Error executing app function: android.app.appfunctions.AppFunctionException: query must not be blank (code 1001). See logcat for more details. 
```
Whitespace only `{"query": "   "}`, 0.12 s, exit 255:
```
Error executing app function: android.app.appfunctions.AppFunctionException: query must not be blank (code 1001). See logcat for more details. 
```
Missing parameter `{}`, 0.09 s, exit 255 (rejected by the library before my code runs):
```
Error executing app function: android.app.appfunctions.AppFunctionException: Parameter query should be the type of AppFunctionStringTypeMetadata(isNullable=false, description=, patternMatchers=null, format=null, enumValues=null) (code 1001). See logcat for more details. 
```
Wrong type `{"query": 42}`, 0.10 s, exit 255:
```
Error executing app function: android.app.appfunctions.AppFunctionException: Parameter query should be the type of AppFunctionStringTypeMetadata(isNullable=false, description=, patternMatchers=null, format=null, enumValues=null) (code 1001). See logcat for more details. 
```
Function that doesn't exist (`#searchMovies`), 0.10 s, exit 255:
```
Error executing app function: android.app.appfunctions.AppFunctionException: App function not found. (code 1003). See logcat for more details. 
```

### Minified release build (R8 full mode, package `.appfnr`)

`dune` returned exactly the same 10 results as the debug build in 1.36 s, and `breaking bad` the same 10 in 0.46 s.

### Existing search unchanged

All 54 JVM unit tests pass (`./gradlew :app:testDebugUnitTest`). Typing "dune" into the Search tab of the release build shows Dune (2021) then Dune: Part Two (2024), the same order the AppFunction returns.

## 5. Numbers

| | |
|---|---|
| Lines added | 134 (83 service + helper, 21 Hilt module, 19 manifest, 5 metadata XML, 3 catalog, 2 build file, 1 string). 0 lines changed or removed. This report not counted. |
| Files touched | 7: 3 new (`SearchAppFunctionService.kt`, `AppFunctionsModule.kt`, `res/xml/app_metadata.xml`) and 4 edited (`libs.versions.toml`, `app/build.gradle`, `AndroidManifest.xml`, `strings.xml`) |
| Step 0: read docs and code | ~3 min (12:58–13:00) |
| Step 1: implement | ~3 min (13:01–13:04), including one failed Hilt build |
| Step 2: install and prove | ~15 min (13:04–13:19), including finding a device, a signature conflict, the release build and the UI check |
| Step 3: re-measure and report | ~12 min |
| Clean `:app:assembleDebug` before | 14.2, 22.4, 18.0, 17.8 s (a first run of 31.6 s with a cold Gradle daemon is excluded) |
| Clean `:app:assembleDebug` after | 22.1, 16.4, 16.0 s |
| Release build after (R8) | 1 min 50 s (not measured before, so no comparison) |

Build time: **no measurable change.** The difference is smaller than the run-to-run noise of ±4 s. All timings are `:app:clean` then `assembleDebug --no-build-cache --no-configuration-cache` with a warm daemon. The step times are an AI agent's wall clock; a person reading the docs for the first time would take longer.

## 6. Problems

1. **The docs lag the library by four releases.** The main guide ("Add the AppFunctions API to your app") and the official agent skill pin `1.0.0-alpha10`. Google Maven has `1.0.0-rc01`, released 2026-11-04, the day before this test. Code copied from the guide would not compile on rc01:
   - `@AppFunction` was renamed `@AppFunctionDeclaration` in alpha13. The guide still uses `@AppFunction`.
   - The `appfn:description` attribute of `AppFunctionAppMetadata` was renamed `appfn:instructions` in beta01. The guide's `app_metadata.xml` still uses `description`.
   - `isDescribedByKDoc` lost its default in beta01 and must be set explicitly.
   - The skill's troubleshooting section says to set the KSP option `appfunctions:aggregateAppFunctions`, but rc01 "remove[d] legacy aggregation compiler option".

   I caught these by reading the release notes before coding, so none turned into a build error. That was luck of process, not the docs. The overview page also still calls the API an "experimental preview" while the library is a release candidate.
2. **Hilt could not inject the repositories into the service.** The first build failed with:
   ```
   error: [Dagger/MissingBinding] com.zobaer53.zedmovies.domain.repository.MovieRepository cannot be provided without an @Provides-annotated method.
   error: [Dagger/MissingBinding] com.zobaer53.zedmovies.domain.repository.TvShowRepository cannot be provided without an @Provides-annotated method.
   ```
   NoFlix binds its repositories in `ViewModelComponent` only. That is specific to this app, but any app that scopes repositories to ViewModels will hit it. Fix: a 2-binding module in `ServiceComponent`. I didn't move the existing bindings, because that would change their scoping for the screens.
3. **Search returns `Flow<PagingData<T>>`, not a list.** AppFunctions need a plain return value, and the docs don't cover adapting paged data. Fix: the `firstPage()` helper using `PagingDataPresenter` (public since Paging 3.3), so the AppFunction runs the exact same paging source as the Search tab instead of a copy of it.
4. **No device at first.** `adb devices` started a fresh adb server and listed nothing. The Pixel 6a reappeared over wireless adb about 5 minutes later.
5. **Install conflict.** The phone has the real NoFlix (3.0.4, with real data) and an older `.test` build signed with a different key:
   ```
   adb: failed to install app/build/outputs/apk/debug/app-debug.apk: Failure [INSTALL_FAILED_UPDATE_INCOMPATIBLE: Existing package com.zobaer53.zedmovies.test signatures do not match newer version; ignoring!]
   ```
   Rather than uninstall anything, I built with `-PappIdSuffix=.appfn` (debug) and `.appfnr` (release) as separate packages. The function id doesn't change with the package, because it is based on the class name.
6. **My own measurement mistakes, both fixed:** (a) the first timeout wrapper always waited its full 45 s, so the first call showed "elapsed 45.06s". I switched to a `perl alarm` timeout, and the real time is about 1.4 s. (b) The first "before" build re-measurement used `git stash`, which skipped the new files because the repo's `.gitignore` ignores `/app/`. Those runs were invalid, so I moved the files out and measured again.
7. **KDoc links leak into the agent-facing text.** `[BaseSearchAppFunctionService.search]` in a KDoc went into the description verbatim. I changed it to plain words, reinstalled, and checked again.

## 7. Surprises

Easier than expected:
- KSP generates the whole service and the XML schema. The hand-written part is about 15 lines.
- No minSdk change (library minSdk 24) and no R8 keep rules, even with R8 full mode.
- The library validates parameter types itself (`{}` and `{"query": 42}` never reach my code).
- A null `year` is simply left out of the output ("Breaking Bad Wolf").
- It works on a fresh install before the app has ever been opened. Cold calls take about 2 s with no UI.
- `adb shell cmd app_function` is a good test tool: list, execute, enable/disable, with JSON or YAML output.

Harder than expected:
- The docs lag (problem 1). That is the biggest trap for anyone copying from developer.android.com today.
- Fitting into an existing architecture (Hilt scoping, paged results) took more thought than the AppFunctions API itself.
- Who can actually call it: the permission is privileged-only (section 9).

## 8. What a user or agent can do now

An on-device agent with AppFunctions access can answer "Is there a Dune TV series, and what year is it from?" by calling NoFlix's `search("dune")`. It gets back `Dune: Prophecy · tv · 2024` (plus the 1984/2021/2024/2026 films) in about a second, without opening NoFlix or the browser, and from the same TMDB search and content-language setting the app uses. Before this change, NoFlix's search existed only behind its own UI.

## 9. Limits

- **Not tested with a real AI agent.** On this phone `android.permission.EXECUTE_APP_FUNCTIONS` is `prot=internal|privileged|knownSigner` and only `com.google.android.googlequicksearchbox` and `com.google.android.apps.restore` hold it. A normal agent app from the Play Store cannot call AppFunctions. Google's FAQ says only a limited set of apps and system agents can use the full pipeline right now, and Gemini support is a private preview. I also did not try Google's "AppFunctions testing agent" sample app. So "an AI agent on the phone can call it" is true at the OS level, but not yet for most agents.
- **Small results:** only the first TMDB page, at most 5 movies and 5 TV shows, with title/type/year only. There's no TMDB id, so an agent can't follow up with details or playback. No filters, no paging.
- **`type` is a free string.** It isn't declared as an enum (`@AppFunctionStringValueConstraint` could do that).
- **Network errors untested.** The network-failure path (`AppFunctionSystemUnknownException("Search failed: …")`) was not exercised: I didn't turn off Wi-Fi because adb runs over Wi-Fi.
- **One device only.** Tested on one Pixel 6a with Android 17. Not tested on Android 16, or on Android 15 and lower, where the service should simply be inert.
- **Theoretical hang in `firstPage()`.** It waits until the first page loads or paging reports the end. If TMDB ever returned an empty first page that still had a next page, it would wait until the system's 30 s timeout. That can't happen with unfiltered search (an empty result means no next page), but it isn't guarded.
- **Runs on the main thread.** The generated service runs the function on the main dispatcher. My code makes only suspending Retrofit/DataStore calls and doesn't block, so I didn't add `withContext(Dispatchers.IO)` as the docs suggest. No main-thread warnings appeared in logcat, but I didn't profile it.
- **Pre-release API:** 1.0.0-rc01 is a release candidate published a day before this test, so details can still change before 1.0.0.
