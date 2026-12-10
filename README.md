<div align="center">

<img src="docs/brand/icon-a-play-page.svg" width="110" alt="Komiyomi icon"/>

# Komiyomi

### Your anime & manga list, finally in one app.

**Discover with your tracker. Read or watch with the extensions you choose.**
**Progress syncs by itself.**

[![License: Apache-2.0](https://img.shields.io/badge/license-Apache--2.0-blue.svg?style=for-the-badge)](LICENSE)
![Android 8.0+](https://img.shields.io/badge/Android-8.0%2B-3DDC84?style=for-the-badge&logo=android&logoColor=white)
![Material 3 Expressive](https://img.shields.io/badge/Material%203-Expressive-7F52FF?style=for-the-badge&logo=materialdesign&logoColor=white)
![Status](https://img.shields.io/badge/status-early%20development-orange?style=for-the-badge)

[**Features**](#-features) · [**Screenshots**](#-screenshots) · [**Get started**](#-get-started) · [**User guide**](docs/USER_GUIDE.md) · [**Build**](#-building-from-source)

<br/>

<img src="fastlane/metadata/android/en-US/images/phoneScreenshots/1.jpg" width="200" alt="Discover"/>&nbsp;&nbsp;
<img src="fastlane/metadata/android/en-US/images/phoneScreenshots/3.jpg" width="200" alt="Title page"/>&nbsp;&nbsp;
<img src="fastlane/metadata/android/en-US/images/phoneScreenshots/5.jpg" width="200" alt="Library"/>

</div>

<br/>

## ✨ Why Komiyomi?

Most apps like this are **source-first**: install extensions → browse a source → add to library → maybe link a tracker.

Komiyomi flips it around:

<table>
<tr>
<td width="33%" valign="top">

### 🏠 Your tracker is home
Discover, search, title pages and progress all come from **AniList, MyAnimeList** and more.

</td>
<td width="33%" valign="top">

### ▶️ Extensions are the player
Tap **Read / Watch** and Komiyomi finds the title in your installed extensions. You pick the best match.

</td>
<td width="33%" valign="top">

### 🔄 Tracking just works
The tracker link is made for you, and progress syncs while you read or watch.

</td>
</tr>
</table>

> [!NOTE]
> **No sources included.** Komiyomi ships with no sources and no extension repositories. You add the ones you trust.

## 📱 Screenshots

<div align="center">

| Discover (manga) | Discover (anime) | Title page |
|:---:|:---:|:---:|
| <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/1.jpg" width="240" alt="Discover manga"/> | <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/2.jpg" width="240" alt="Discover anime"/> | <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/3.jpg" width="240" alt="Title page"/> |
| **Airing calendar** | **Library** | **Search** |
| <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/4.jpg" width="240" alt="Airing calendar"/> | <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/5.jpg" width="240" alt="Library"/> | <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/6.jpg" width="240" alt="Search"/> |

</div>

## 🎯 Features

| | |
|---|---|
| 🧭 **Discover** | Continue, Trending, This season, For you, Popular, Upcoming. Filters, an airing calendar and rows you can reorder. Works offline from cache. |
| 🔎 **Search** | Search your tracker's whole catalog, anime or manga, with recent searches. |
| 📖 **Clean title pages** | Score, year, your list status, story, genres, related titles and "More like this". Add or remove from your library with one tap (with **Undo**). |
| ▶️ **Read / Watch** | Finds the title across your extensions; you pick the match and tracking is set up for you. |
| 📚 **Library** | Categories, filters, drag-and-drop order, downloads, updates, history and a next-episode badge. |
| 🔄 **Trackers** | AniList, MyAnimeList, Kitsu, Shikimori, Bangumi, Simkl, MangaUpdates, Komga, Kavita, Suwayomi, Jellyfin, MangaBaka, Hikka. Edit your list from the app, import it, or move your library to another tracker. |
| 🎬 **Player & reader** | mpv player (subtitles, audio tracks, quality, PiP, external players) and a manga reader (paged, webtoon, RTL / LTR / vertical). |
| 🧩 **Extensions** | Works with Mihon / Tachiyomi manga extensions (lib 1.4–1.6) and Aniyomi anime extensions. |
| 💾 **Backups** | Local files or Google Drive. Restores Mihon, Aniyomi and TachiyomiSY backups. |

<details>
<summary><b>⚡ Power-user extras</b> (kept out of the way under menus and <i>Advanced</i>)</summary>

<br/>

Merge one title from several sources with fallback order · bulk change source · migrate · saved searches · source feed · edit title info · library grouping · tracking filter · advanced search · NSFW hide · continue button on covers · cover view / save / share · clean titles · batch add · source categories · update error log · webtoon auto-detect · autoscroll · smart background · page preview · preload & cache settings · new-episode notifications · "Continue watching" widget · tracker profile · two-way device sync.

</details>

How to use everything: 📘 **[User guide](docs/USER_GUIDE.md)**

## 🚀 Get started

### 1. Install

> [!IMPORTANT]
> There's no public release yet. When there is:

1. Download the latest `.apk` from [Releases](https://github.com/komiyomi-app/komiyomi/releases).
2. Open it on your phone. Allow "Install unknown apps" if asked.
3. Komiyomi installs **next to** Aniyomi / Mihon. It doesn't replace them.

F-Droid / IzzyOnDroid may come later.

### 2. Set up in five steps

1. **Pick a tracker** on the welcome screen. New to trackers? **AniList** is free and covers anime and manga. You can also continue as a guest.
2. **Log in** in the browser window that opens.
3. **Browse Discover** and open any title.
4. **Add an extension repository** (Komiyomi includes none): **Extensions → Repositories → Add**, paste a URL you trust, then install extensions from **Extensions → Available**.
5. Back on the title, tap **Read / Watch**, pick the best match, and enjoy. 🎉

<details>
<summary><b>💾 Backups</b></summary>

<br/>

- **Settings → Backup → Create backup** saves a file you can keep anywhere.
- To keep it on **Google Drive**, choose Google Drive in the save screen. To restore, pick the file from Drive.
- Backups from **Mihon, Aniyomi and TachiyomiSY** can be restored into Komiyomi.

</details>

## 🧑‍🤝‍🧑 Based on great work

Komiyomi is built on [**Aniyomi**](https://github.com/aniyomiorg/aniyomi), with features ported from [**TachiyomiSY**](https://github.com/jobobby04/TachiyomiSY) and [**Mihon**](https://github.com/mihonapp/mihon). Package name: `app.komiyomi`.

---

## 🔧 Building from source

Requirements: Android Studio (recent), Android SDK 36, JDK 17 (Gradle downloads it if missing), ~10 GB free disk.

```bash
git clone https://github.com/komiyomi-app/komiyomi.git
```
```bash
cd komiyomi
```
```bash
./gradlew assembleDebug
```

The APK appears in `app/build/outputs/apk/debug/`. Full guide: [docs/guide/01-setup-and-build.md](docs/guide/01-setup-and-build.md).

## 📚 Documentation

| Doc | For |
|---|---|
| [docs/USER_GUIDE.md](docs/USER_GUIDE.md) | **Using the app** — setup, extensions, Read/Watch, library, backups |
| [docs/LOCAL_SOURCE.md](docs/LOCAL_SOURCE.md) | Reading and watching files stored on your phone |
| [docs/README.md](docs/README.md) | **Developer docs** — setup & build, architecture, features → code, recipes, releases |

## 🐞 Reporting issues

Bugs and feature requests: [GitHub Issues](https://github.com/komiyomi-app/komiyomi/issues). Komiyomi has no built-in sources, so problems with an extension go to that extension's own repository.

## 📢 Disclaimer

Komiyomi is a reader/player and tracker client. It does not host, include or link to any content, sources or extension repositories. The developer is not affiliated with any content provider or extension repository. Users are responsible for what they add.

## 🙏 Credits

Komiyomi stands on the work of:
- [Tachiyomi](https://github.com/tachiyomiorg/tachiyomi) — the original project
- [Mihon](https://github.com/mihonapp/mihon) — its continuation
- [Aniyomi](https://github.com/aniyomiorg/aniyomi) — anime support; Komiyomi's base
- [TachiyomiSY](https://github.com/jobobby04/TachiyomiSY) — power-user features

All are Apache-2.0. See [NOTICE](NOTICE).

## 📄 License

```
Copyright © 2015 Javier Tomás
Copyright © 2024 The Mihon Open Source Project
Copyright © 2024 The Aniyomi Open Source Project
Copyright © 2026 The Komiyomi Open Source Project

Licensed under the Apache License, Version 2.0.
```
See [LICENSE](LICENSE).
