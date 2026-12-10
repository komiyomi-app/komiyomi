# Releasing Komiyomi

Releases are built by GitHub Actions (`.github/workflows/build_push.yml`).
Pushing a tag like `v0.1.0` builds, signs and uploads the APKs to a **draft** GitHub Release.

## One-time setup: signing key

Android only installs an update if it is signed with the **same key** as the installed app.
Make the key once and keep it forever.

1. Create the keystore (outside the repo, never commit it):
   ```bash
   keytool -genkeypair -v -keystore ~/komiyomi-release.jks -alias komiyomi -keyalg RSA -keysize 4096 -validity 36500
   ```
   It asks for a password and your name/organization (any name is fine).
   Use the same password for the key if it asks for one separately.
2. **Back it up** (password manager, encrypted USB, etc.). Lost key = users must uninstall to update.
3. Turn it into base64 text and copy it:
   ```bash
   base64 -w0 ~/komiyomi-release.jks > ~/komiyomi-release.b64
   ```
4. On GitHub: repo → **Settings → Secrets and variables → Actions → New repository secret**. Add:

   | Name | Value |
   | --- | --- |
   | `SIGNING_KEY` | contents of `komiyomi-release.b64` |
   | `ALIAS` | `komiyomi` |
   | `KEY_STORE_PASSWORD` | the keystore password |
   | `KEY_PASSWORD` | the key password (same as above if you used one) |

   Then delete `~/komiyomi-release.b64`.
5. Check repo → **Settings → Actions → General → Workflow permissions** allows "Read and write"
   (the workflow also asks for `contents: write` itself).

## Each release

1. Bump `versionCode` (+1) and `versionName` in `app/build.gradle.kts`, commit to `main`.
2. Tag and push:
   ```bash
   git tag v0.1.0
   git push origin main v0.1.0
   ```
3. Watch the **Actions** tab. When it finishes, open **Releases**, edit the draft,
   write the changelog above the checksums, and press **Publish**.

The in-app updater (`KomiyomiLinks.GITHUB_REPO`) reads the latest published release and
picks the APK matching the phone's CPU (`komiyomi-arm64-v8a-…`), or the universal one.

## Test builds

Every push to any branch also builds an **unsigned** arm64 APK, downloadable from
that run's page under **Actions → Artifacts**. Unsigned APKs must be signed before installing;
for quick phone testing use `./gradlew assembleDebug` locally instead.
