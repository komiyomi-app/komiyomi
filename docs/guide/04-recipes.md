# 4. Recipes

Step-by-step patterns for common changes. Before each: create a branch (`git switch -c feat/<name>`). After each: `./gradlew spotlessApply`, build, test on the phone, commit.

**Find an example first.** Almost everything you'll write already exists in a similar form. Search the code (Android Studio: *Ctrl+Shift+F*) and copy the pattern.

---

## Add a new screen
1. Create `app/src/main/java/komiyomi/<area>/MyScreen.kt`:
   ```kotlin
   class MyScreen(private val id: Long) : Screen() {
       @Composable
       override fun Content() {
           val navigator = LocalNavigator.currentOrThrow
           val screenModel = rememberScreenModel { MyScreenModel(id) }
           val state by screenModel.state.collectAsState()
           MyScreenContent(state = state, onBack = navigator::pop)
       }
   }
   ```
   (`Screen` is `eu.kanade.presentation.util.Screen`.)
2. Create the ScreenModel:
   ```kotlin
   class MyScreenModel(
       private val id: Long,
       private val getSomething: GetSomething = Injekt.get(),
   ) : StateScreenModel<MyScreenModel.State>(State()) {
       init {
           screenModelScope.launchIO {
               val data = getSomething.await(id)
               mutableState.update { it.copy(data = data, loading = false) }
           }
       }
       data class State(val loading: Boolean = true, val data: Something? = null)
   }
   ```
3. Write the UI as a plain `@Composable fun MyScreenContent(state, onBack)` using `Scaffold` + `AppBar` from existing screens.
4. Open it from somewhere: `navigator.push(MyScreen(id))`.

## Add a bottom-bar tab
Tabs are Voyager `Tab` objects. Copy `ui/stats/StatsTab.kt` (has `options` with title/icon and `Content()`), then add it to the tab list in `ui/home/HomeScreen.kt` inside `// KOMI -->` markers.

## Add a setting
1. Add a function to a preferences class (or create `komiyomi/KomiPreferences.kt`):
   ```kotlin
   class KomiPreferences(private val store: PreferenceStore) {
       fun discoverShowUpcoming() = store.getBoolean("komi_discover_show_upcoming", false)
   }
   ```
   Prefix keys with `komi_` so they never collide with upstream keys.
2. Register the class for injection (next recipe) if new.
3. Show it on a settings screen in `eu/kanade/presentation/more/settings/screen/Settings*Screen.kt`:
   ```kotlin
   Preference.PreferenceItem.SwitchPreference(
       preference = komiPreferences.discoverShowUpcoming(),
       title = stringResource(KMR.strings.pref_discover_show_upcoming),
   )
   ```
4. Read it anywhere: `komiPreferences.discoverShowUpcoming().get()`; in Compose: `.collectAsState()`.

## Register a class for injection
Add to `app/src/main/java/eu/kanade/tachiyomi/di/AppModule.kt` (or a new `komiyomi/di/KomiModule.kt` called from `App.kt`):
```kotlin
addSingletonFactory { KomiPreferences(get()) }
```
Then use it with `Injekt.get<KomiPreferences>()`. A crash saying *"No registered instance"* means you forgot this.

## Add a user-visible string
1. Add to `i18n-komiyomi/src/commonMain/moko-resources/base/strings.xml` (create the module by copying `i18n-aniyomi`, changing `resourcesPackage` to `tachiyomi.i18n.komiyomi`, and adding `include(":i18n-komiyomi")` to `settings.gradle.kts`):
   ```xml
   <string name="discover_trending">Trending now</string>
   ```
2. Use it: `stringResource(KMR.strings.discover_trending)`.
Never hard-code text in UI code.

## Add a database column or table
1. Decide which DB: manga → `data/src/main/sqldelight/`, anime → `data/src/main/sqldelightanime/`. Feature for both → do both.
2. Edit/create the `.sq` file (`CREATE TABLE`, plus named queries):
   ```sql
   CREATE TABLE komi_media_link(
       _id INTEGER NOT NULL PRIMARY KEY,
       tracker_id INTEGER NOT NULL,
       remote_id INTEGER NOT NULL,
       anime_id INTEGER NOT NULL
   );
   getByRemote:
   SELECT * FROM komi_media_link WHERE tracker_id = ? AND remote_id = ?;
   ```
3. Add a migration file `migrations/<next number>.sqm` in the same DB folder containing the same `CREATE TABLE` / `ALTER TABLE … ADD COLUMN …`. The number is the highest existing one + 1. **Never edit old migrations.**
4. Build — SQLDelight generates Kotlin (`komi_media_linkQueries`).
5. Add a repository interface in `domain`, the implementation in `data`, an interactor in `domain`, and register them for injection.
6. If the data should survive backups, add it to the backup models (recipe below).

## Add data to backups
1. Add a field to the right model in `app/.../data/backup/models/` with a **ProtoNumber ≥ 1000** (Aniyomi uses up to the 500s and TachiyomiSY the 600s, so 1000+ never collides):
   ```kotlin
   @ProtoNumber(1000) var komiLinks: List<BackupKomiLink> = emptyList(),
   ```
2. Fill it in the creator (`data/backup/create/creators/`) and read it in the restorer (`data/backup/restore/restorers/`).
3. Test: create backup → clear app data → restore.

**Exception — porting SY data:** when you port an SY feature that has backup data (saved searches = 600, feeds = 601, source categories = 602, …), reuse **SY's exact ProtoNumbers** so that TachiyomiSY backups restore into Komiyomi. Check them in `upstream/tachiyomisy/app/src/main/java/eu/kanade/tachiyomi/data/backup/models/Backup.kt`.

## Call the AniList API
`AnilistApi.kt` shows the pattern: build a GraphQL query string, POST it as JSON to `https://graphql.anilist.co/` with `client.newCall(POST(…)).awaitSuccess()`, parse with kotlinx.serialization DTOs. Public queries (trending, search, recommendations) need **no token**. Cache results and back off on HTTP 429 (rate limit).

## Add or update a tracker
1. Copy the closest tracker folder in `data/track/` (or port from `upstream/mihon/.../data/track/<name>`).
2. Give it a new unique ID in `TrackerManager.kt` and add it to the `trackers` list.
3. If it uses OAuth: register an app on the tracker's site with redirect `komiyomi://<name>-auth`, add the host to the auth `intent-filter` in `AndroidManifest.xml`, and handle it in the tracker login activity.
4. Add a logo drawable and strings.

## Port a TachiyomiSY / Mihon feature
1. Find it: `grep -rn "<keyword>" upstream/tachiyomisy/app/src/main/java` (or `upstream/mihon`, `upstream/aniyomi`).
2. Read the whole feature first: UI, ScreenModel, interactors, `.sq` changes, preferences, backup fields.
3. Copy files into `komiyomi/<feature>/` with the header `// Ported from TachiyomiSY <path> @ <commit>`.
4. Adapt:
   - DI: SY's Metro (`@Inject` constructors) → Injekt (`= Injekt.get()` defaults + registration).
   - Navigation: SY's `core:navigation` → Voyager `Screen` / `navigator.push`.
   - Manga-only code → add the anime version (`Anime`, `Episode`, anime DB) where the feature applies to anime.
   - Strings → `i18n-komiyomi`.
5. Wire it into the UI following the [UI placement rules](../README.md#ui-placement-rules), behind a preference flag if not finished.
6. Update [03-features.md](03-features.md) status.

## Keep the UI clean (checklist for every feature)
- [ ] Does a beginner need it? If not, it goes in a `⋮` menu, a sheet, or *Settings → Advanced*.
- [ ] No more than 3 icons in the top bar.
- [ ] No new bottom-bar tab.
- [ ] Advanced features default **off**, with a one-line description.
