# Komiyomi documentation

## Using the app
| Doc | What's inside |
|---|---|
| [User guide](USER_GUIDE.md) | First start, the five tabs, extensions, Read/Watch, library, reader/player, backups |
| [Local files](LOCAL_SOURCE.md) | Reading and watching files stored on your phone |
| [Privacy policy](PRIVACY.md) | What data the app handles |

## Developer guide (`guide/`)
Read in order the first time.

| # | Guide | What's inside |
|---|---|---|
| 1 | [Setup & build](guide/01-setup-and-build.md) | Tools, building, running on a phone, logs, common errors |
| 2 | [Architecture & modules](guide/02-architecture.md) | How the app is layered, every module, the key libraries and patterns |
| 3 | [Features → code](guide/03-features.md) | Every feature, its status, the files that implement it, and known gaps |
| 4 | [Recipes](guide/04-recipes.md) | Step-by-step: add a screen, setting, string, DB table/column, tracker; port an SY feature |
| 5 | [Upstream, git & releases](guide/05-upstream-and-release.md) | Bringing in Aniyomi updates, branching, versioning |
| 6 | [Learning path](guide/06-learning-path.md) | What to learn (Kotlin, Compose, …) and in what order, with free resources |
| 7 | [Accounts, privacy policy & app stores](guide/07-accounts-and-publishing.md) | Tracker OAuth apps, Google Drive client, publishing the privacy policy, F-Droid / IzzyOnDroid |
| — | [Releasing](RELEASING.md) | Signing key, GitHub secrets, publishing a release |

## Conventions in one minute
- Base is **Aniyomi**. Stay on its stack: **Kotlin, Jetpack Compose, Voyager, Injekt, SQLDelight**.
- New code goes in **`komiyomi.*` packages**, in new files.
- When you must change an upstream file, wrap the change:
  ```kotlin
  // KOMI -->
  ...your change...
  // KOMI <--
  ```
- Ported code gets a header: `// Ported from TachiyomiSY <path> @ <commit>`.
- New strings go in `i18n-komiyomi`. Database changes always get a new `.sqm` migration.
- **Never** add bundled sources or default extension repos, and don't name repos in the app or docs.

## UI placement rules
Many features, but the default screens must look simple.
1. **Three levels of visibility:**
   - **On screen:** only what a beginner needs (bottom bar, Read/Watch, Add to library, status/progress, search).
   - **One tap away:** overflow `⋮` menus, bottom sheets, long-press actions.
   - **Settings → Advanced:** power-user features, **off by default**, each with a one-line explanation.
2. **Max 3 icons in any top app bar**; the rest go into `⋮`.
3. **No feature adds a bottom-bar tab.**
4. **Empty states teach** (e.g. empty Library → "Find something on Discover") instead of permanent hint banners.
