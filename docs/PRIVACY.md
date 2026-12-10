# Komiyomi Privacy Policy

_Last updated: 2026-12-10_

Komiyomi is a free, open-source Android app for tracking, reading and watching anime and manga. This policy explains what data the app handles. In short: **Komiyomi has no servers and collects no data about you.** Everything stays on your device, except what you choose to send to the services listed below.

## What Komiyomi does not do
- No accounts with us, no analytics, no ads, no tracking, no automatic crash reporting.
- We (the Komiyomi developers) never receive your library, history, logins or files.

## Data stored on your device
Your library, reading/watching history, settings, downloads, backups and tracker login tokens are stored only on your device (and in backup files you create). Uninstalling the app or clearing its data deletes them.

## Services the app talks to, and only when you use them
| Service | When | What is sent |
|---|---|---|
| **Trackers** you log in to (AniList, MyAnimeList, Kitsu, Shikimori, Bangumi, Simkl, MangaUpdates, MangaBaka, Hikka, and self-hosted Komga, Kavita, Suwayomi, Jellyfin) | When you log in, track a title or update progress | Your login token and the titles, statuses, scores and progress you track |
| **AniList / MyAnimeList public APIs** | Discover, Search, title pages, airing calendar, recommendations | Search terms and title IDs (no account needed) |
| **Jikan, MangaUpdates** | Only if you turn on extra recommendation sources (off by default) | Title IDs |
| **AniSkip** | Only if you turn on intro/outro skipping in the player | The anime's ID and episode number |
| **Google Drive** | Only if you choose Drive when saving/restoring a backup, or turn on sync (off by default) | Your backup file, stored in **your own** Google Drive. Sync uses a hidden app folder that only Komiyomi can see. |
| **GitHub** | Checking for app updates, if enabled | The app version |
| **Extensions** you install | When you browse, search, read or watch | Extensions are third-party add-ons not made by Komiyomi. They contact their own websites, and those websites' privacy policies apply. |

Each service handles data under its own privacy policy.

## Google user data
If you connect Google Drive, Komiyomi asks only for access to files it creates (`drive.file`) and its hidden app-data folder (`drive.appdata`). It uses this access only to upload, download and sync **your own** backup data. It does not read your other files, does not share Google data with anyone, and does not use it for advertising or any other purpose. You can revoke access at any time at <https://myaccount.google.com/permissions>.

## Crash logs
Crash logs are saved on your device only. They are shared only if you choose to share them yourself (for example, by attaching them to a GitHub issue).

## Children
Komiyomi is not directed at children under 13 and does not knowingly collect data from anyone.

## Changes
Changes to this policy are published in this file, with a new "Last updated" date. The history is visible in the project's Git repository.

## Contact
Questions: open an issue at <https://github.com/komiyomi-app/komiyomi/issues>.
