Looking to report a bug or request a feature? Open an issue on [GitHub](https://github.com/komiyomi-app/komiyomi/issues).

---

Thanks for your interest in contributing to Komiyomi!

# Code contributions

Pull requests are welcome! If you want to take on [an open issue](https://github.com/komiyomi-app/komiyomi/issues), please comment on it so others know.

Before you start, read:

- [docs/README.md](docs/README.md) — the developer guide (setup, architecture, conventions, recipes)
- [docs/USER_GUIDE.md](docs/USER_GUIDE.md) — how the app is used

Key rules (details in the docs):

- Komiyomi is based on Aniyomi. Keep edits to upstream files small and wrap them in `// KOMI -->` … `// KOMI <--`.
- New code goes in `komiyomi` packages; new strings in `i18n-komiyomi`.
- Database changes always get a new SQLDelight migration (`.sqm`); never edit old ones.
- No bundled sources and no suggested repository URLs.
- One feature per pull request.

## Prerequisites

- Basic [Android development](https://developer.android.com/) and [Kotlin](https://kotlinlang.org/)
- [Android Studio](https://developer.android.com/studio)
- An emulator or a phone with developer options enabled

# Forks

Forks are allowed as long as they follow [the project's LICENSE](LICENSE).

When creating a fork, remember to:

- Avoid confusion with Komiyomi: change the app name and icon, and change or disable the app update checker (`KomiyomiLinks.GITHUB_REPO` in `app/src/main/java/komiyomi/KomiyomiLinks.kt`).
- Avoid install conflicts: change the `applicationId` in [`app/build.gradle.kts`](app/build.gradle.kts).
- Use your own OAuth client IDs for trackers and Google Drive (`KomiyomiLinks.kt`).
