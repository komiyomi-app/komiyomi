# 1. Setup & build

## Tools you need
| Tool | Version | Notes |
|---|---|---|
| Android Studio | recent stable | Includes the SDK manager, emulator, Logcat |
| Android SDK | Platform 36, Build-tools 35.0.1 | Install from Android Studio → *SDK Manager* |
| Android NDK | 27.1.12297006 | Installed automatically by Gradle if missing (needs SDK licenses accepted) |
| JDK | 17 | Gradle's toolchain resolver downloads it if missing; a newer JDK on PATH (e.g. 21) is fine for running Gradle |
| Git | any | |
| Disk | ~10 GB free | Gradle caches + build outputs |

The exact numbers live in `buildSrc/src/main/kotlin/mihon/buildlogic/AndroidConfig.kt`.

## First build
1. Open the project folder in Android Studio (*File → Open* → `komiyomi`). Let Gradle sync finish (first time: 10–30 min).
2. If Android Studio doesn't create it, add `local.properties` at the repo root (never commit it):
   ```properties
   sdk.dir=/home/<you>/Android/Sdk
   ```
3. Build from the terminal:
   ```bash
   ./gradlew assembleDebug
   ```
   Output: `app/build/outputs/apk/debug/*.apk` (one per CPU type; most phones want `app-arm64-v8a-debug.apk`).
   The very first build took ~30 min here (Gradle + JDK 17 downloads); later builds ~5–10 min.

VS Code users: open `komiyomi.code-workspace` (File → Open Workspace from File) for docs editing and code browsing; build and run from Android Studio or the terminal.

> If a JitPack download fails with "Could not find …", that library version no longer builds on JitPack. The rebrand already swapped the broken `com.github.arkon.FlexibleAdapter` for `eu.davidea:flexible-adapter:5.1.0` in `gradle/libs.versions.toml`.

## Run on a phone
1. On the phone: *Settings → About phone →* tap *Build number* 7 times → *Developer options → USB debugging* on.
2. Connect via USB, accept the prompt on the phone.
3. Check it's visible:
   ```bash
   adb devices
   ```
4. Install:
   ```bash
   ./gradlew installDebug
   ```
   Or press ▶ *Run* in Android Studio.

The debug build's ID is `app.komiyomi.dev` (Aniyomi's debug suffix is `.dev`), so it installs next to a release build and next to Aniyomi.

## Build types
| Type | ID suffix | Use |
|---|---|---|
| `debug` | `.dev` | Everyday development; debuggable, not minified |
| `preview` | `.debug` | Testing an optimized build |
| `release` | none | What users install; minified; needs a signing key ([guide 5](05-upstream-and-release.md)) |
| `benchmark` | — | Performance tests (`macrobenchmark` module) |

## Everyday commands
| Command | Does |
|---|---|
| `./gradlew assembleDebug` | Build debug APK |
| `./gradlew installDebug` | Build + install on connected phone |
| `./gradlew spotlessApply` | Auto-format code (run before every commit — CI fails otherwise) |
| `./gradlew spotlessCheck` | Check formatting only |
| `./gradlew testDebugUnitTest` | Run unit tests |
| `./gradlew assembleRelease` | Build release APK (needs signing) |
| `./gradlew clean` | Delete build outputs (try when builds act strange) |

## Logs & debugging
- **Logcat** (Android Studio, bottom panel) → filter by package `app.komiyomi.dev`.
- From a terminal:
  ```bash
  adb logcat --pid=$(adb shell pidof -s app.komiyomi.dev)
  ```
- The code logs with `logcat { "message" }` (from `tachiyomi.core.common.util.system.logcat`).
- In the app: *Settings → Advanced → Dump crash logs* writes a log file you can share.
- Breakpoints: run with the 🐞 *Debug* button in Android Studio.

## Common problems
| Symptom | Fix |
|---|---|
| `SDK location not found` | Create `local.properties` with `sdk.dir=…` |
| `Failed to install the following SDK components` / license errors | Android Studio → SDK Manager → install the missing items, or run `sdkmanager --licenses` |
| `Unsupported class file major version` | Gradle is running on a too-old JDK; set *Settings → Build Tools → Gradle → Gradle JDK* to 17 or 21 |
| Out of memory during build | Close apps; in `gradle.properties` raise `org.gradle.jvmargs=-Xmx6g` locally |
| `spotlessCheck` fails in CI | Run `./gradlew spotlessApply` and commit |
| SQLDelight "migration" errors | You changed a `.sq` table without adding a `.sqm` migration — see [recipes](04-recipes.md#add-a-database-column-or-table) |
| App installed but crashes on start | Read Logcat; usually a missing Injekt registration (`No registered instance…`) — see [recipes](04-recipes.md#register-a-class-for-injection) |
