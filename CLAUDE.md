# Komiyomi — notes for Claude sessions

Komiyomi is a **tracker-first anime + manga Android app**, based on Aniyomi (git history starts fresh at one Komiyomi commit; Aniyomi's history is not included).
The developer is a solo beginner (new to Kotlin/Android) on a limited usage plan:
explain simply, keep token use low, explore with targeted `grep`s instead of reading whole files.

## Read first
- `docs/README.md` — docs index, conventions and UI placement rules.
- `docs/guide/03-features.md` — every feature, where its code lives, and **Known gaps** (the open work).
- `docs/USER_GUIDE.md` — how the app is used (keep it in step when UI changes).
- For porting, grep the reference clones in `upstream/`.
- Do only the task you were asked for.

## Repo layout
- Remotes: `upstream` = aniyomiorg/aniyomi, `origin` = the Komiyomi GitHub repo. Based on Aniyomi `9741444`; no shared git history, so upstream changes are ported by hand.
- `upstream/` (git-ignored) holds read-only reference clones of aniyomi, mihon, tachiyomisy. Never edit or build them; grep only.
- Stack (inherited, don't replace): Kotlin, Jetpack Compose, Voyager (navigation), Injekt (`get()`/`injectLazy()` DI), SQLDelight.
- App ID `app.komiyomi` (`.debug` / `.dev` suffixes). Kotlin namespace stays `eu.kanade.tachiyomi`.
- Deep links: `komiyomi://add-repo`, `komiyomi://extension-store`, `komiyomi://<tracker>-auth`.
  Keep `tachiyomi://` and `aniyomi://` add-repo filters for compatibility.
- Shared Komiyomi constants: `app/src/main/java/komiyomi/KomiyomiLinks.kt`.

## Conventions
- **Branches:** `main` = releasable; one feature branch per task; port Aniyomi changes by hand (no shared history, see `docs/guide/05-upstream-and-release.md`).
- **Edit markers:** wrap changes in upstream files with `// KOMI -->` and `// KOMI <--`
  (in XML: `<!-- KOMI start: why -->` … `<!-- KOMI end -->`). Keep upstream edits minimal.
- **New code** goes in `komiyomi` packages (e.g. `app/src/main/java/komiyomi/...`).
- **Ports:** add a header like `// Ported from TachiyomiSY exh/recs/RecommendsScreen.kt @ c66aa22`.
- **Strings:** new strings go in an `i18n-komiyomi` module (create it when first needed, like `i18n-aniyomi`).
- **DB:** always add a new SQLDelight migration `.sqm`; never edit old ones.
- **No sources policy:** no bundled sources, no default/suggested repo URLs, no repo names in the app or docs.
- **Extension compatibility:** keep `tachiyomi.extension` / `tachiyomi.animeextension` feature flags and metadata keys.
- **Licensing:** keep `LICENSE` and all copyright headers; credit upstreams in `NOTICE`.
- **Small commits/PRs:** one feature each; commit at the end of every session.

## Build
- `./gradlew assembleDebug` → `app/build/outputs/apk/debug/`. Needs `local.properties` with `sdk.dir`
  (git-ignored). Gradle downloads JDK 17 itself. First build is slow; run it in the background.
- Install on a phone: `adb install -r app/build/outputs/apk/debug/<apk>`.
