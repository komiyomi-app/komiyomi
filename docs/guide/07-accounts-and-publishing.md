# 7. Accounts, privacy policy and app stores

One-time setup jobs that only the project owner can do. The code is already wired: you only paste values into **one file**, `app/src/main/java/komiyomi/KomiyomiLinks.kt`, rebuild, and test.

## 1. Tracker logins (OAuth apps)

Each tracker needs Komiyomi registered as an "app" on its website. Use these values everywhere:
- **App name:** Komiyomi
- **Website / homepage:** `https://github.com/komiyomi-app/komiyomi`
- **Privacy policy:** your published policy URL (see [§2](#2-privacy-policy))
- **Redirect / callback URL:** exactly as in the table (all lowercase, no trailing slash)

| Tracker | Where to register | Redirect URL | Paste into `KomiyomiLinks.kt` |
|---|---|---|---|
| AniList | anilist.co → Settings → Developer → **Create new client** | `komiyomi://anilist-auth` | `ANILIST_CLIENT_ID` (the number) |
| MyAnimeList | myanimelist.net → Account settings → **API** → Create ID. App type: **Android** | `komiyomi://myanimelist-auth` | `MAL_CLIENT_ID` |
| Shikimori | shikimori.one → Settings → **OAuth applications** → New. Scope: `user_rates` | `komiyomi://shikimori-auth` | `SHIKIMORI_CLIENT_ID`, `SHIKIMORI_CLIENT_SECRET` |
| Bangumi | bgm.tv → **Developer** (bgm.tv/dev/app) → Create app | `komiyomi://bangumi-auth` | `BANGUMI_CLIENT_ID` (App ID), `BANGUMI_CLIENT_SECRET` |
| Simkl | simkl.com → Settings → **Developer** → New app | `komiyomi://simkl-auth` | `SIMKL_CLIENT_ID`, `SIMKL_CLIENT_SECRET` |
| MangaBaka | mangabaka.org → account → developer / OAuth apps. Public client (PKCE, no secret). Scopes: `library.read library.write offline_access openid` | `komiyomi://mangabaka-auth` | `MANGABAKA_CLIENT_ID` |
| Hikka | hikka.io → account → developer / clients. Scopes: `readlist`, `read:user-details` | `komiyomi://hikka-auth` | `HIKKA_CLIENT_REFERENCE` (UUID), `HIKKA_CLIENT_SECRET` |

Menu names on these sites change sometimes; if you can't find the page, search the site's help for "API" or "OAuth".

**How the fallback works:** while `MAL_*`, `SHIKIMORI_*`, `BANGUMI_*` and `SIMKL_*` are empty, Komiyomi keeps using Aniyomi's registered apps so those logins still work. As soon as you paste your own ID, it switches to your app and the `komiyomi://` redirect. AniList, MangaBaka and Hikka have no fallback, so their logins only work after you paste an ID.

**After pasting:** rebuild, log out of the tracker in **Settings → Tracking**, log in again, and check that the browser comes back to Komiyomi.

**About secrets:** mobile apps can't truly hide a client secret; anyone can extract it from the APK. This is normal for these trackers (Aniyomi does the same). Never reuse these secrets anywhere else.

Kitsu, MangaUpdates, Komga, Kavita, Suwayomi and Jellyfin log in with a username/password or server URL, so they need no registration.

## 2. Privacy policy

The policy is in the repo: [`docs/PRIVACY.md`](../PRIVACY.md). Keep it in step with the app: if a new feature talks to a new service, add it to the table there.

### Publish it as a web page (GitHub Pages)
1. On GitHub: repo → **Settings → Pages**.
2. **Source:** "Deploy from a branch". **Branch:** `main`, folder **`/docs`**. Save.
3. After a minute the policy is at `https://komiyomi-app.github.io/komiyomi/PRIVACY` (GitHub shows the exact base URL on the Pages screen).
4. Open it in a browser to check. Use this URL wherever a privacy policy link is asked for.

### Google Drive sign-in (only needed for C25 two-way sync)
Drive **backup/restore** goes through the phone's file picker and needs nothing here. Only **Settings → Data and storage → Advanced → Sync** needs a Google OAuth client.
1. Go to console.cloud.google.com → create a project "Komiyomi".
2. **APIs & Services → Library:** enable **Google Drive API**.
3. **OAuth consent screen:** User type **External**. App name Komiyomi, support email, app home page = GitHub repo, privacy policy = your Pages URL from above. Scopes: `.../auth/drive.file` and `.../auth/drive.appdata`.
4. While the app is in **Testing**, add yourself (and testers) under **Test users** (up to 100).
5. **Credentials → Create credentials → OAuth client ID.** Type **Android**, package name `app.komiyomi`, and the SHA-1 fingerprint of your release key:
   ```bash
   keytool -list -v -keystore ~/komiyomi-release.jks -alias komiyomi
   ```
   Preview builds are a separate app (`app.komiyomi.debug`, signed with the debug key), so make a **second** Android client for them with the debug SHA-1:
   ```bash
   keytool -list -v -keystore ~/.android/debug.keystore -alias androiddebugkey -storepass android
   ```
6. In each client's **Advanced settings**, turn on **Custom URI scheme**. The app signs in with the redirect `<package name>:/oauth2redirect` (e.g. `app.komiyomi:/oauth2redirect`); the code builds it from the app ID, so there's nothing to type.
7. Paste the release client ID into `GOOGLE_DRIVE_CLIENT_ID` (Android clients have no secret; leave `GOOGLE_DRIVE_CLIENT_SECRET` empty). To test sync on a preview build, paste the preview client ID in the app instead: **Settings → Data and storage → Advanced → Sync → own client ID**.
8. **Publishing:** to let anyone sign in (not just test users), press **Publish app** on the consent screen. Google may ask to verify the app (home page and privacy policy on a domain you control; GitHub Pages works). Until then, sync only works for test users.

Users can also paste their **own** Google client ID in the Sync settings; theirs wins over yours.

Huawei phones without Google services can't use Google sign-in; backup to a file still works.

## 3. App stores: F-Droid and IzzyOnDroid (optional, for later)

Do this after the first signed GitHub release (see [RELEASING.md](../RELEASING.md)). Store text comes from `fastlane/metadata/android/en-US/` (title, short and full description). Add an icon (`images/icon.png`, 512×512) and screenshots (`images/phoneScreenshots/1.png`, …) there first.

### IzzyOnDroid (easier, start here)
IzzyOnDroid takes the signed APKs from your GitHub Releases, so there is nothing to build for them.
1. Make sure each release has APKs attached (the release workflow does this) and the app has no proprietary tracking libraries.
2. Open an inclusion request in the IzzyOnDroid repo on GitLab ("request for packaging" / new app issue), with the GitHub repo link.
3. They check the APK. Big APKs may need the per-ABI APKs instead of the universal one; mention that the release has `arm64-v8a` / `armeabi-v7a` / `x86` / `x86_64` APKs.
4. New GitHub releases are picked up automatically after that.

### F-Droid main repository (harder)
F-Droid builds the app from source on their servers, and signs it with **their** key, so F-Droid installs and GitHub installs can't update each other (unless reproducible builds are set up).
1. Read F-Droid's inclusion policy. Apps that use third-party extensions or non-free network services get **anti-feature** labels (e.g. "NonFreeNet"); that's allowed but shown to users.
2. Fork `fdroiddata` on GitLab, add `metadata/app.komiyomi.yml` (build recipe: Gradle, `app` module, release flavour, `versionCode` from tags), and open a merge request.
3. Expect review rounds; dependencies must all be open source and downloadable from public Maven repos.

Google Play is not recommended for this kind of app.

## Accounts checklist
| What | Where it's used | Notes |
|---|---|---|
| Tracker OAuth apps | Tracker logins | §1 above |
| Google Cloud project | C25 Drive sync | §2 above |
| GitHub Pages | Privacy policy URL | §2 above |
| Signing keystore | Releases | [RELEASING.md](../RELEASING.md). Back it up! |
