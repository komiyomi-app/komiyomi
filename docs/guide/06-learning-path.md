# 6. Learning path

You don't need to understand the whole codebase. Learn just enough for the next feature, in this order. All resources are free.

## Stage 1 — Kotlin basics (≈1 week)
- [Kotlin tour](https://kotlinlang.org/docs/kotlin-tour-welcome.html) — variables, functions, classes, null safety, collections, lambdas.
- Focus on: `data class`, `?.` / `?:`, `when`, extension functions, lambdas (`list.map { it.title }`).
- Practice: [Kotlin Koans](https://play.kotlinlang.org/koans/overview) in the browser.

## Stage 2 — Coroutines & Flow (≈3 days)
- [Coroutines guide](https://kotlinlang.org/docs/coroutines-guide.html): `suspend`, `launch`, `withContext`.
- [Flow basics](https://developer.android.com/kotlin/flow).
- In this codebase: `launchIO { }`, `withIOContext { }`, `.collectAsState()`.

## Stage 3 — Jetpack Compose (≈1–2 weeks)
- [Android Basics with Compose](https://developer.android.com/courses/android-basics-compose/course) — units 1–4 are enough.
- Focus on: `@Composable`, `Column/Row/Box`, `LazyColumn`, `Scaffold`, `remember`, state hoisting, `Modifier`.
- In this codebase: look at `eu/kanade/presentation/*` — every screen's UI.

## Stage 4 — This project's patterns (≈1 week, while building)
- Voyager: [voyager.adriel.cafe](https://voyager.adriel.cafe/) — `Screen`, `Tab`, `ScreenModel`, `navigator.push`.
- SQLDelight: [sqldelight.github.io](https://sqldelight.github.io/sqldelight/) — `.sq` files, migrations.
- Injekt: just the pattern in [recipes](04-recipes.md#register-a-class-for-injection).
- AniList GraphQL: [docs.anilist.co](https://docs.anilist.co/) — try queries in the [explorer](https://studio.apollographql.com/sandbox/explorer?endpoint=https://graphql.anilist.co).

## Stage 5 — Git (as you go)
- [Pro Git book](https://git-scm.com/book/en/v2), chapters 2–3 (basics, branching).
- Daily: `git status`, `git add -p`, `git commit`, `git switch`, `git merge`, `git log --oneline`.

## How to work on a feature without an AI assistant
1. Read the feature's row in [03-features.md](03-features.md) and how it is used in the [User guide](../USER_GUIDE.md).
2. Find the closest existing screen/feature and read it top to bottom (UI → ScreenModel → interactor → repository).
3. Copy the pattern into `komiyomi/<feature>/`, change one thing at a time, build often.
4. Stuck? Read Logcat, search the error text, check how upstream solved something similar (`grep -rn` in `upstream/`), or ask in the Mihon/Aniyomi developer communities (be clear it's a fork).
5. Done → update [03-features.md](03-features.md) and commit.
