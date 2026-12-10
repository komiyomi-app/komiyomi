# 2. Architecture & modules

Komiyomi is a fork of **Aniyomi**, which is a fork of **Mihon** (formerly Tachiyomi) with anime added. Most code still uses Mihon/Tachiyomi package names (`eu.kanade.*`, `tachiyomi.*`) — that's normal; renaming would make upstream merges impossible.

## The big picture

```
 ┌───────────────────────────── app ─────────────────────────────┐
 │  UI (Compose screens, Voyager navigation, ScreenModels)       │
 │  Player (mpv) · Reader · Downloads · Backup · Trackers        │
 │  Extension loading (manga + anime APKs)                        │
 └──────────────┬───────────────────────────────┬────────────────┘
                │ uses                          │ uses
        ┌───────▼────────┐             ┌────────▼─────────┐
        │ presentation-  │             │     domain       │  business rules, interactors,
        │ core / widget  │             │                  │  models, repository interfaces
        └────────────────┘             └────────▲─────────┘
                                                │ implements
                                       ┌────────┴─────────┐
                                       │      data        │  SQLDelight DBs, repository impls
                                       └────────▲─────────┘
                                                │
   source-api  ◀── extensions compile against this (manga + anime)
   source-local     reading files on the device
   core:common, core:archive, core-metadata   shared utilities
   i18n, i18n-aniyomi (+ i18n-komiyomi)       strings / translations
```

Rule of thumb: **UI → ScreenModel → interactor (domain) → repository (data) → database / network.**

## Modules
| Module | What it is | Touch it when… |
|---|---|---|
| `app` | The Android app: screens, navigation, player, reader, downloads, backup, trackers, extension loading, DI setup | Almost every feature |
| `domain` | Pure-Kotlin business layer: models (`Manga`, `Anime`, `Chapter`, `Episode`, `Track`…), *interactors* (one use case per class, e.g. `GetLibraryManga`), repository interfaces | Adding a use case or model |
| `data` | Repository implementations; **two SQLDelight databases**: manga (`src/main/sqldelight`, package `tachiyomi.data`) and anime (`src/main/sqldelightanime`, package `tachiyomi.mi.data`) | Adding tables/columns/queries |
| `source-api` | The API extensions are compiled against: `MangaSource`, `CatalogueSource`, `AnimeSource`, `AnimeCatalogueSource`, models (`SManga`, `SChapter`, `SAnime`, `SEpisode`, `Video`) | **Avoid changing** — it would break extension compatibility |
| `source-local` | The built-in "Local source" (files on device) for manga and anime | Local files features |
| `presentation-core` | Shared Compose components, theme pieces, icons | Reusable UI widgets |
| `presentation-widget` | Home-screen widgets (Glance) | D3 widget |
| `core:common` | Utilities: preferences (`PreferenceStore`), networking (`NetworkHelper`), logging, storage | Shared helpers |
| `core:archive` | Reading CBZ/ZIP/RAR archives | Rarely |
| `core-metadata` | ComicInfo/metadata models | Rarely |
| `i18n` | Mihon strings (`MR.strings.*`) | Rarely (upstream-owned) |
| `i18n-aniyomi` | Aniyomi strings (`AYMR.strings.*`) | Rarely (upstream-owned) |
| `i18n-komiyomi` | **Komiyomi strings** | Every new user-visible text |
| `macrobenchmark` | Startup/performance benchmarks | Rarely |
| `buildSrc` | Shared Gradle build logic (SDK versions, Compose setup, lint) | Changing build config |

## Packages inside `app/src/main/java`
| Package | Contents |
|---|---|
| `eu/kanade/tachiyomi/ui/*` | Screens grouped by area: `home` (bottom bar), `library`, `entries` (title screens), `browse` (sources, extensions, migration, global search), `player`, `reader`, `updates`, `history`, `download`, `setting`, `stats`, `more` |
| `eu/kanade/presentation/*` | Compose UI for those screens (the "view" part), including `more/settings/screen/*` and `more/onboarding/*` |
| `eu/kanade/tachiyomi/data/*` | App-level services: `track` (trackers), `backup`, `download`, `library` (update job), `notification`, `player`, `torrent`, `updater` |
| `eu/kanade/tachiyomi/extension/{manga,anime}` | Extension managers, loaders, installers |
| `eu/kanade/tachiyomi/di` | Dependency injection setup (`AppModule.kt`, `PreferenceModule.kt`) |
| `eu/kanade/domain/*` | App-level interactors (e.g. tracker progress sync) |
| `mihon/*`, `aniyomi/*` | Newer code from those projects |
| `komiyomi/*` | **All new Komiyomi code** (onboarding, discover, search, match, library wrapper, recommendations, gdrive…) |

## Key libraries & patterns

### Jetpack Compose — the UI
Every screen is a `@Composable` function. State flows in, events flow out.

### Voyager — navigation
- A screen is a class extending `eu.kanade.presentation.util.Screen` with a `@Composable Content()`.
- Bottom-bar tabs implement Voyager `Tab` (see `ui/home/HomeScreen.kt`, `ui/stats/StatsTab.kt`).
- Open a screen: `navigator.push(MyScreen(args))`; go back: `navigator.pop()`.
- Screen logic lives in a **ScreenModel** (like a ViewModel): `class MyScreenModel : StateScreenModel<MyState>(MyState())`, obtained in `Content()` with `rememberScreenModel { MyScreenModel() }`.

### Injekt — dependency injection
- Things are registered once in `di/AppModule.kt` (`addSingletonFactory { Foo(get()) }`) and domain modules like `eu/kanade/domain/DomainModule.kt`.
- Anywhere: `private val foo: Foo = Injekt.get()` or a constructor default `foo: Foo = Injekt.get()`.
- Note: Mihon and TachiyomiSY have moved to **Metro** DI. Code ported from them must be adapted to Injekt.

### SQLDelight — the database
- Tables and queries are written in SQL in `.sq` files; Kotlin code is generated at build time.
- Schema changes need a numbered migration `.sqm` file in the matching `migrations/` folder.
- Remember: manga and anime are **separate databases**.

### Preferences
- Grouped in classes like `domain/ui/UiPreferences.kt`:
  `fun startScreen() = preferenceStore.getEnum("start_screen", StartScreen.ANIME)`
- Read: `prefs.startScreen().get()`; observe in Compose: `prefs.startScreen().collectAsState()`; write: `.set(value)`.

### Coroutines & Flow
Async work uses Kotlin coroutines (`launchIO { }`, `withIOContext { }`); data that changes over time is a `Flow`.

### Networking
OkHttp via `NetworkHelper`; trackers have their own API classes (e.g. `data/track/anilist/AnilistApi.kt`, GraphQL).

### Background work
WorkManager jobs: library updates (`data/library`), backups (`data/backup/create/BackupCreateJob.kt`), downloads.

## Extensions — how compatibility works
- An extension is a separate APK. Komiyomi finds installed APKs that declare the feature `tachiyomi.extension` (manga) or `tachiyomi.animeextension` (anime) and loads the class named in their metadata.
- Loaders: `extension/manga/util/MangaExtensionLoader.kt`, `extension/anime/util/AnimeExtensionLoader.kt`. They check the extension **lib version** (manga 1.4–1.5 in Aniyomi, 1.6 to be added; anime 14/16/17).
- Repos are user-added URLs stored in the DB (`extension_repos.sq`). The default list is **empty** — keep it that way.
- **Don't change these feature names, metadata keys or `source-api` signatures**, or existing extensions stop working.

## Trackers
- Registry: `data/track/TrackerManager.kt` (IDs: MAL 1, AniList 2, Kitsu 3, Shikimori 4, Bangumi 5, Komga 6, MangaUpdates 7, Kavita 8, Suwayomi 9, Simkl 101, Jellyfin 102).
- Each tracker: a class (e.g. `Anilist.kt`) + API client + interceptor for auth. OAuth logins come back to the app through `komiyomi://<tracker>-auth` deep links (declared in `AndroidManifest.xml`).
- Each tracker needs **Komiyomi's own OAuth client ID** registered on that tracker's developer site.

## Data flow example: opening a title from the library
```
LibraryTab (Compose) ── tap ──▶ navigator.push(AnimeScreen(animeId))
AnimeScreen.Content() ─▶ AnimeScreenModel
AnimeScreenModel ─▶ domain interactors (GetAnimeWithEpisodesAndSeasons, track interactors…)
interactors ─▶ repositories (data module) ─▶ SQLDelight queries ─▶ anime DB
user taps episode ─▶ PlayerActivity (mpv) ─▶ on finish: update history + push progress to tracker
```
