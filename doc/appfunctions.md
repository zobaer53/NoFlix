# AppFunctions: how to add them, what limits them, and how NoFlix does it

AppFunctions (`androidx.appfunctions`) let an Android app expose typed functions that a system agent, such as an AI assistant, can discover and call without opening the app's UI. Your app only describes what it can do. The agent (the system) decides when to call it.

This guide has three parts:

1. [How to implement an AppFunction](#1-how-to-implement-an-appfunction)
2. [Limitations](#2-limitations)
3. [How NoFlix implements it](#3-how-noflix-implements-it)

NoFlix uses `androidx.appfunctions` **1.0.0**, the stable release from 18 November 2026. Its code is identical to 1.0.0-rc01, which the first version was built and tested with on a Pixel 6a running Android 17. The original test log (every command output, timings, problems) is in [`APPFUNCTION_REPORT.md`](../APPFUNCTION_REPORT.md).

---

## 1. How to implement an AppFunction

### Requirements

| | |
|---|---|
| compileSdk | 37 or higher (the official guide's current requirement; the library itself compiles against 36) |
| Android Gradle Plugin | 9.1.0 or higher (official guide) |
| OS that serves the functions | Android 16 (API 36) or higher |
| minSdk | Unchanged. The library's own minSdk is 24, so no `overrideLibrary` is needed. |
| KSP | Required. The compiler generates the service class and the schema XML. |
| R8 keep rules | None were needed, including R8 full mode. |

On Android 15 and lower the service is simply never bound, so the rest of the app is unaffected.

### Step 1: add the dependencies

`gradle/libs.versions.toml`:

```toml
[versions]
appfunctions = "1.0.0"

[libraries]
androidx-appfunctions = { module = "androidx.appfunctions:appfunctions", version.ref = "appfunctions" }
androidx-appfunctions-compiler = { module = "androidx.appfunctions:appfunctions-compiler", version.ref = "appfunctions" }
```

`app/build.gradle`:

```groovy
implementation libs.androidx.appfunctions
ksp libs.androidx.appfunctions.compiler
```

If the project already uses KSP (Room, Hilt), no new plugin and no KSP options are needed. The group's other artifacts: `appfunctions-testing` (optional, `AppFunctionTestRule` for Robolectric tests). `appfunctions-service` stopped at an alpha and is not needed.

### Step 2: write the service and the function

Declare an **abstract** class that extends `AppFunctionService`, annotated with `@AppFunctionServiceEntryPoint`. KSP generates the concrete service (named by `serviceName`) and the schema XML (named by `appFunctionXmlFileName`). Before Android 17 an app may have only one service that handles AppFunctions, so put all functions in one entry point.

```kotlin
@AppFunctionSerializable(isDescribedByKDoc = true)
data class SearchResult(
    /** The Movie Database (TMDB) ID. Together with type, it identifies the title. */
    val tmdbId: Int,
    /** The title of the movie or TV show. */
    val title: String,
    /** "movie" for a movie, "tv" for a TV show. */
    @property:AppFunctionStringValueConstraint(enumValues = ["movie", "tv"])
    val type: String,
    /** The release year (first air year for TV shows), or null when unknown. */
    val year: Int?
)

@RequiresApi(36)
@AndroidEntryPoint
@AppFunctionServiceEntryPoint(
    serviceName = "SearchAppFunctionService",
    appFunctionXmlFileName = "search_app_function_service"
)
abstract class BaseSearchAppFunctionService : AppFunctionService() {

    /**
     * Searches movies and TV shows by title. Returns up to 5 movies followed by up to 5 TV shows.
     *
     * @param query The title or part of it, for example "dune".
     * @param year Only return titles released in this year. Leave it out to search all years.
     * @return The matching movies and TV shows; empty when nothing matches.
     */
    @AppFunctionDeclaration(isDescribedByKDoc = true)
    suspend fun search(query: String, year: Int? = null): List<SearchResult> {
        if (query.isBlank()) throw AppFunctionInvalidArgumentException("query must not be blank")
        return withContext(Dispatchers.IO) { /* ... */ }
    }
}
```

Points worth knowing:

- **The KDoc is the description the agent reads.** With `isDescribedByKDoc = true`, the function KDoc, the `@param` text, the `@return` text and the KDoc on the fields of a serializable class all become agent-facing descriptions. Write them for a model, not for a colleague: start with a verb ("Searches…"), and don't mention internals the agent can't see ("the same search as the Search tab"). `isDescribedByKDoc` has no default, so you must set it explicitly.
- **Do not put KDoc links in the text** (for example `[Class.method]`). They are copied into the description verbatim. Use plain words.
- **Parameters and return types** must be supported types: primitives, strings, lists, `Uri`, `java.time` types, `PendingIntent` and other parcelables, and classes annotated with `@AppFunctionSerializable`. There is no Kotlin `enum` support: keep a `String` and list its values with `@AppFunctionStringValueConstraint(enumValues = …)`, which puts them in the schema. A function can't return `Flow` or `PagingData`, so adapt those to a plain value first.
- **Optional parameters** are parameters with a default value. Their schema says `isRequired = false`, so an agent may leave them out.
- **Errors:** only `AppFunctionException`s should leave the function, and the caller sees a coded error with your message. Pick the side correctly:
  - `AppFunctionInvalidArgumentException` for bad input.
  - `AppFunctionApp…Exception`s (for example `AppFunctionAppUnknownException`) for failures in your app, including your server or the network.
  - `AppFunctionSystem…Exception`s are for failures in the system, such as the service not being found. Don't throw them for your own errors.
- **Type checking is done for you.** A missing or wrongly typed parameter is rejected by the library with code 1001 before your code runs.
- **Threading:** platform calls start on the main thread. The official guide recommends wrapping the work in `withContext(Dispatchers.IO)`.

### Step 3: register the service in the manifest

The service entry is not generated or merged for you; declare it yourself:

```xml
<service
    android:name=".appfunctions.SearchAppFunctionService"
    android:permission="android.permission.BIND_APP_FUNCTION_SERVICE"
    android:exported="true"
    tools:targetApi="36">
    <property
        android:name="android.app.appfunctions.schema"
        android:value="app_functions_schema.xsd" />
    <property
        android:name="android.app.appfunctions.v2"
        android:value="search_app_function_service.xml" />
    <intent-filter>
        <action android:name="android.app.appfunctions.AppFunctionService" />
    </intent-filter>
</service>

<property
    android:name="android.app.appfunctions.app_metadata"
    android:resource="@xml/app_metadata" />
```

The service name is the one KSP generates, and the `v2` property value is the `appFunctionXmlFileName` plus `.xml`. The `android:permission` makes sure only the system can bind to the service.

### Step 4: add app metadata

`res/xml/app_metadata.xml`:

```xml
<AppFunctionAppMetadata xmlns:appfn="http://schemas.android.com/apk/androidx.appfunctions"
    appfn:instructions="One or two sentences telling the agent what this app is and what it can do."
    appfn:displayDescription="@string/app_function_description" />
```

`instructions` is read by the agent. Describe the app's domain and tasks there; don't repeat the function descriptions, which the agent already gets. If functions depend on each other (one returns an id another takes), say so here rather than in a function's KDoc. `displayDescription` is shown to the user, so it needs a string resource.

### Step 5: test without an agent

Test through the same system service an agent uses, from the adb shell:

```bash
adb shell cmd app_function help

# Is the function registered, and what do the agent-facing descriptions look like?
adb shell cmd app_function list-app-functions --package <your.package>

# Call it
adb shell "cmd app_function execute-app-function \
  --package <your.package> \
  --function '<fully.qualified.Class>#<functionName>' \
  --parameters '{\"query\": \"dune\"}' \
  --brief-yaml"

# Turn a function off and back on (default = what the code declares)
adb shell cmd app_function set-enabled --package <your.package> \
  --function '<fully.qualified.Class>#<functionName>' --state disable|enable|default
```

`--brief-yaml` prints readable output. Without it you get verbose JSON where every value is wrapped in an array. The function id is built from the class and method name, so it does not change with the application id.

To try a real model, Google's [AppFunctions Testing Agent](https://github.com/android/appfunctions) (pre-release) runs on a phone over adb without root and needs a Gemini API key.

The guide also asks you to test with input the way a model sends it: blank strings, synonyms, a year typed into the query, out-of-range values.

### Gotchas we hit

1. **Docs and samples written for the alphas don't compile.** Most of the official material now uses rc01 or 1.0.0, but older posts and samples use alpha APIs:
   - `@AppFunction` is now `@AppFunctionDeclaration` (renamed in alpha13).
   - `AppFunctionContext` and `AppFunctionConfiguration` were removed (alpha12); the old `AppFunctionManagerCompat` is now `AppFunctionManager`.
   - `appfn:description` in the metadata XML is now `appfn:instructions` (beta01).
   - `isDescribedByKDoc` needs an explicit value (beta01).
   - The KSP option `appfunctions:aggregateAppFunctions` was removed in rc01.
2. **Dependency injection.** If you use Hilt and the service needs your repositories, check where they are bound. The bindings must be reachable from `ServiceComponent`. See part 3.
3. **KDoc links leak** into the agent-facing description (see Step 2).

---

## 2. Limitations

### Who can call your function

This is the biggest practical limit. `android.permission.EXECUTE_APP_FUNCTIONS` is a `privileged|knownSigner` permission. On the test phone only the Google app and the Pixel restore app hold it.

- **A normal app, or any agent app from the Play Store, cannot call AppFunctions.** The system (Gemini and similar) is the agent. Your app only exposes functions.
- **Gemini only calls apps that are listed on Google Play.** You apply for the Connected Apps Platform developer preview, then register an "Android MCP" connected app in Google Connected Console, linked to your Play app. That needs an `.aab` on a Play testing track, a category, a 512 px icon, a short description, at least 3 capabilities, example prompts, and privacy policy and terms URLs. Testers must be on an allowlist of Google accounts and run exactly the submitted version code. Real users get it only after the Play production release passes Google's review. See [Create and manage connected apps](https://developer.android.com/ai/appfunctions/create-manage-connected-apps).
- **NoFlix ships only as an APK on GitHub**, so today the realistic callers are adb and the AppFunctions Testing Agent. We have **not** tested how reliably a real agent picks the function or how it phrases the arguments.

### Platform and library

- **Android 16+ only.** Older versions never bind the service.
- **From Android 17, the service always gets an empty calling package**, so behavior can't depend on who calls.
- **Android 17.2 adds a user-control opt-in** (`android.app.appfunctions.PROPERTY_SUPPORTS_APP_FUNCTION_USER_CONTROL`). Without it, callers are allowed by default and users can restrict them in Settings. NoFlix leaves it unset, which is fine for a read-only search.
- **No documented timeout, size or rate limits** for apps. Keep results small anyway: agents may not read all of a long answer.
- **Plain return values only.** No streams and no paging, so any paged data source has to be adapted.
- **Coming in 1.1.0 (alpha, unreleased):** `@AppFunctionBehaviorHints(isReadOnly, isDestructive, isIdempotent, isOpenWorld)` to describe side effects, and "elicitation" APIs to ask the user for missing input. `search()` would be `isReadOnly = true, isOpenWorld = true`.

### Limits of NoFlix's implementation

- **Small results:** only the first TMDB page, at most 5 movies and 5 TV shows. Each has the TMDB id, title, type, year, rating and a plot summary cut to about 200 characters.
- **No way to open a title in the app yet.** The id is returned, but there is no second function that opens the details screen (it would return a `PendingIntent`).
- **No filters beyond the year, and no paging.**
- **No Robolectric tests** of the service itself. The result shaping is unit-tested; the service is tested over adb.

---

## 3. How NoFlix implements it

NoFlix exposes one function, `search(query, year)`. It runs the same TMDB search as the Search tab (one request per type, first page only) and returns up to 5 movies followed by up to 5 TV shows.

### What was added

| File | Change |
|---|---|
| `gradle/libs.versions.toml` | `appfunctions = "1.0.0"` and the two libraries |
| `app/build.gradle` | `implementation` and `ksp` lines |
| `app/src/main/java/com/zobaer53/zedmovies/appfunctions/SearchAppFunctionService.kt` | **New.** The service, the function, the result class and how results are shaped |
| `domain/repository/MovieRepository.kt`, `TvShowRepository.kt` and their `*Impl` | `searchFirstPage(query, year)`: page 1 of the search in one request |
| `domain/usecase/SearchMoviesFirstPageUseCase.kt`, `SearchTvShowsFirstPageUseCase.kt` | **New.** The use cases the service injects |
| `app/src/main/java/com/zobaer53/zedmovies/di/AppFunctionsModule.kt` | **New.** Binds the repositories in `ServiceComponent` |
| `app/src/main/AndroidManifest.xml` | The `<service>` and the app-level metadata `<property>` |
| `app/src/main/res/xml/app_metadata.xml` | **New.** Agent instructions and the user-facing description |
| `app/src/main/res/values/strings.xml` | One string, `app_function_description` |
| `app/src/test/.../appfunctions/SearchResultShapeTest.kt` | **New.** Rating rounding and overview trimming |

### One request per type

Both searches run in parallel, off the main thread:

```kotlin
return withContext(Dispatchers.IO) {
    try {
        coroutineScope {
            val movies = async { searchMovies(title, year).valueOrThrow() }
            val tvShows = async { searchTvShows(title, year).valueOrThrow() }
            movies.await().take(MAX_PER_TYPE).map(MovieModel::asSearchResult) +
                tvShows.await().take(MAX_PER_TYPE).map(TvShowModel::asSearchResult)
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: AppFunctionException) {
        throw e
    } catch (e: Exception) {
        throw AppFunctionAppUnknownException("Couldn't reach The Movie Database. …")
    }
}
```

`searchFirstPage()` calls the same network data source and the same language setting as the Search tab's `search()`, but asks for page 1 only and returns a `ZedMoviesResult` instead of `PagingData`.

The first version read page 1 of the Search tab's `Flow<PagingData>` through Paging's `PagingDataPresenter`. That worked, but it waited until the page had items or paging reported the end. An empty first page that still had a next page would have made it wait until the system gave up. A direct one-page request can't hang that way, and it maps errors in one place.

### Errors

| Situation | Caller sees |
|---|---|
| Blank or whitespace query | `AppFunctionInvalidArgumentException`, "query must not be blank" |
| `year` outside 1870–2200 | `AppFunctionInvalidArgumentException`, "year must be a four-digit year, such as 2021" |
| TMDB error, no network, anything else | `AppFunctionAppUnknownException`, "Couldn't reach The Movie Database. Check the internet connection and try again." |
| No matches | An empty list, not an error |

### Hilt: repositories bound in `ServiceComponent`

The first build failed with `Dagger/MissingBinding` for `MovieRepository` and `TvShowRepository`. NoFlix's `RepositoryModule` binds them in `ViewModelComponent` only, and the service is not a ViewModel. We added `AppFunctionsModule`, a two-binding module installed in `ServiceComponent`. We left the existing bindings alone, because moving them would change their scoping for the screens.

The service class carries `@AndroidEntryPoint` so Hilt can inject it.

### Agent-facing text

- The function KDoc starts with a verb and says what comes back. The `query` description tells the agent to put a year in `year`, not in the query, because TMDB doesn't match "dune 2021" as a title.
- `type` lists its values (`movie`, `tv`) in the schema with `@AppFunctionStringValueConstraint`.
- `app_metadata.xml` describes the app, not the function: "NoFlix is a movie and TV show guide built on The Movie Database (TMDB). It can look up movies and TV shows by title and tell you their year, rating and plot."

### How it was tested

The first version (rc01) was tested through `adb shell cmd app_function execute-app-function` on a Pixel 6a with Android 17, on both a debug build and a minified R8 release build. A separate application id (`-PappIdSuffix=.appfn`) kept the test build next to the real install without touching its data.

| Check | Result |
|---|---|
| Registration (`list-app-functions`) | Function and KDoc descriptions present |
| `dune`, `breaking bad`, `interstellar`, `the office` | Real TMDB results in about 0.5–1.4 s warm |
| Cold start after `am force-stop` | About 2 s. The system starts the process for the bound service only, with no activity. |
| First call on a fresh install, before the app was ever opened | Works |
| Nonsense query | Empty list, no error |
| Blank or whitespace query | Code 1001, "query must not be blank" |
| Missing or wrongly typed parameter | Code 1001, rejected by the library |
| Unknown function id | Code 1003, "App function not found" |
| R8 full-mode release build | Identical results, no keep rules needed |

The 1.0.0 version's generated schema was checked after the build: `query` is required, `year` is optional, `type` lists `movie` and `tv`, and every field has its description. All JVM unit tests pass.

### Ideas for a next step

- Add `openTitle(tmdbId, type)`, which returns a `PendingIntent` to the title's details screen. That needs the main activity to open a details screen from an intent first. Use the TMDB id as the request code, because PendingIntents that differ only in extras collapse into one.
- Add `@AppFunctionBehaviorHints(isReadOnly = true, isOpenWorld = true)` once 1.1.0 is released.
- Robolectric tests with `AppFunctionTestRule`.
- A Play listing, if the app should be callable by Gemini.
