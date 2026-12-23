# Komiyomi — User guide

How to use the app. For a quick overview see the [README](../README.md); for building the app see the [developer docs](README.md).

## 1. First start
1. **Pick a tracker** on the welcome screen. New to trackers? **AniList** is free and covers anime and manga. You can also **continue as a guest** and log in later in **Settings → Tracking**.
2. **Log in** in the browser window that opens; you come back to the app automatically.
3. Optional: **Import my list** adds your whole tracker list to the Library (also in **Settings → Tracking**).
4. **Storage:** an **automatic folder** is set up for you (Komiyomi's own folder, no permission needed; Android deletes it when the app is uninstalled). Tap **Custom folder** to pick your own instead (it survives an uninstall). Downloads, backups and [local files](LOCAL_SOURCE.md) live there. Change it later in **Settings → Data and storage**.

## 2. The five tabs
| Tab | What it's for |
|---|---|
| **Discover** | Rows from your tracker: Continue, Trending, This season, For you, Popular, Upcoming. Pull down to refresh. Top bar: **Filters** (genres, tags, year, season, format, status, score, hide titles in my library; tap a chip's × to remove it), **calendar** (what airs this week) and **Customize sections** (show/hide/reorder rows). **Airing today** (first row, anime): episodes from your list that air today, with the time. **Long-press a cover** for quick actions: Plan to watch/read on your tracker, open on the tracker, share as a picture or a link. |
| **Library** | Everything you added, as Anime or Manga. Top bar: Updates, History, Downloads. Tracker chips filter by tracker; **long-press a chip** for your tracker profile. |
| **Search** | Search your tracker's catalog. Switch between Anime and Manga. **Anime + manga** searches both at once (each cover gets a label). Your **recent searches** show as chips (× removes one). **Long-press a cover** for quick actions (as on Discover). **Filters** (same as Discover) narrow the results, with or without search text. |
| **Extensions** | Add repositories, install extensions, manage sources. |
| **Settings** | Everything else. Power-user features live under **Advanced** and are off by default. |

The Anime/Manga switch is shared: changing it on one tab changes it everywhere.

## 3. Extensions (needed to read or watch)
Komiyomi includes **no sources and no repositories**. To read or watch:
1. Go to **Extensions → Repositories → Add** and paste a repository URL you trust (or tap an "add repo" link on a website; `komiyomi://`, `tachiyomi://` and `aniyomi://` add-repo links all work).
2. Install extensions from the **Available** list.
3. The **repo guide** (Extensions `⋮`) walks you through this step by step.

Komiyomi works with Mihon/Tachiyomi manga extensions and Aniyomi anime extensions. Problems with an extension go to that extension's own repository.

## 4. Read / Watch a title
1. Open any title from Discover, Search or the Library.
2. Tap **Watch** / **Read**. Komiyomi searches your installed extensions and shows matches as they arrive; the best one is marked **Best match**. You can also type your own search.
3. Pick a match. The title is added to your Library, linked to your tracker, and episodes/chapters you already finished on the tracker are marked as seen/read.
4. Progress syncs to your tracker as you watch or read.

Other title-page actions:
- **Library title page:** one row with **Continue/Start**, a **heart** (in library; long-press for categories) and **Tracking** (the badge shows how many trackers). Then a short story (tap for genres and the rest), and **54 chapters** with the next expected update (tap to change the interval). WebView, Copy link and **Recommendations** are in the top bar `⋮`.
- **Your list** (row under Read/Watch, when logged in to AniList or MyAnimeList): **Edit** or **Add to your list** changes status, progress and score on the tracker.
- **Share** (top bar): **Share as picture** makes a card with the cover, title and score; **Share link** sends the tracker link.
- **Heart** next to **Read/Watch**: empty = tap to add to your library; filled = in your library, tap to remove (with **Undo**; categories and progress are kept).
- The page reads top to bottom: facts line (score · year · length), your list row (tap to edit), story (**More** also shows other names), genres, **Related**, **More like this**.
- **Add to library** without picking a source ("plan to watch/read"). Pick a source later with **Watch/Read**.
- **More like this** row and **`⋮` → Recommendations**.
- **`⋮` → Change source** — move a library title to another extension, keeping progress.
- **`⋮` → Merge with…** — combine the same title from several sources; **Source order** sets the fallback order.
- **`⋮` → Edit info** and **Clean title** — fix titles, covers and descriptions (library titles).
- **Tap the cover** to view, save or share it. **Tap a genre** to search your library for it.

## 5. Library
- **Filter / sort / display** sheet (top bar): categories, grouping (category, source, tracking status, status), tracking-status filter, **NSFW (18+)** filter, Continue button on covers.
- **Search** supports advanced syntax:
  - `-word` excludes, `"a phrase"` matches exactly, `a || b` means either, `( )` groups.
  - Fields: `title:` `author:` `studio:` `artist:` `desc:` `genre:` `tag:` `source:` `lang:` `status:` `track:` `id:`
  - Numbers and dates: `unread>3`, `seen<=10`, `total=12`, `added>=2024-01-01`.
- **Clean many titles at once:** long-press covers to select them, then top bar `⋮` → **Clean titles**. You see old → new before anything changes.
- **Switch tracker:** **Settings → Quick settings → Move library to another tracker** copies your library (status, progress, score) from AniList to MyAnimeList or back, and tracks it there. Your old list stays.
- **Hide spoilers:** **Settings → Quick settings → Hide spoilers** shows unwatched episodes and unread chapters by number only (no titles, previews or summaries).
- **Colours from cover:** title pages take their colours from the cover. Turn it off in **Settings → Quick settings → Colours from cover**.
- **Keep next ones downloaded:** **Settings → Quick settings** — after each library update, the next 2 episodes or chapters of what you're watching or reading (on AniList/MAL, or started if not tracked there) are downloaded. Respects "only on Wi-Fi".
- **Download queue:** **Library → Downloads**. Downloads are grouped by source, then by title, with a count and a status (Downloading, Waiting or Error). Tap a source or title row to fold or unfold it. A row's **⋮** moves the whole group to the top or bottom, or cancels it. Drag a chapter or episode by its handle to reorder it inside its title. The queue comes back in the same order after a crash or a restart.
- **Download errors:** **Library → Downloads →** bug icon (a dot means there are errors) opens the **Error log**: which title and chapter/episode failed, the error, and **Details** (where in the app it happened). Copy one entry or all to paste into a bug report.
- **Offline edits:** changing a status, progress or score without internet saves it on the phone and sends it to AniList/MAL once you're online again.
- **Because you liked…:** a Discover row with titles like one of your best-scored ones (it changes daily). "For you" now also works when your library is tracked on AniList without being added from Discover.
- **My year:** **Library → ⋮ → Stats → 🎉** makes a picture of what you watched and read this year (top 3 titles, episodes, chapters, hours) to share. It uses the phone's own history, so no login is needed.
- **Friends:** **Library → ⋮ → Stats → 👥** shows what the people you follow on AniList watched and read lately. Tap one to open the title.
- **Next episode badge:** anime covers show "Ep 5 · 2d" when the next episode airs within a week (from AniList).
- **Change source for several titles:** long-press covers to select them, then `⋮` → **Change source**. Each title gets its own sheet ("2 / 5"); close a sheet to skip that title.
- **Sync from tracker:** top bar `⋮` → **Sync from tracker** marks episodes/chapters as seen/read up to your tracker progress (for when you watched or read elsewhere). It only marks, never unmarks.
- **Undo:** after removing titles from the Library, tap **Undo** on the message at the bottom.
- **Move titles to another source:** top bar `⋮` → **Migrate** lists your library by source; tap a source, then a title. (One title: its page → `⋮` → **Change source**.)
- **Your own order:** top bar `⋮` → **Reorder titles**, drag the handle, **Save**. The category switches to **Custom order** (also in the filter sheet → Sort).
- **+1:** long-press covers to select them, then **+1** in the bottom bar marks the next chapter/episode as done and updates your trackers (titles without chapters just go up by one on the tracker).
- **Stats:** top bar `⋮` → **Stats** shows your AniList totals: titles, episodes/chapters, days watched, mean score, top genres and your list by status.
- **Finished? Rate it:** when you finish the last chapter/episode of an unscored title, a sheet asks for a 1–10 score and sends it to your tracker.
- **Import my list** (Settings → Tracking) can also put titles into categories named after your AniList custom lists, including titles already in your library.
- **Updates `⋮` → Update errors** lists titles that failed to update; tap to open, or retry.

## 6. Reader and player
- **Reader sheet → General:** webtoon auto-detect, autoscroll.
- **Settings → Reader → Advanced:** page preview strip, preload size. Reader theme **Automatic** picks a background that matches the page.
- The **player** (mpv) supports subtitles, audio tracks, quality, picture-in-picture, external players and custom buttons (**Settings → Player**).

## 7. Sources (Extensions → Sources)
- In **Extensions → Installed**, **tap an extension** to browse it (pick a source if it has several); the **gear** opens its page.
- In an extension's page, **tap a source** to browse it; the **gear** opens its settings and the **switch** turns it on or off.
- **Long-press a source** → **Source settings** (hide it from global search and matching, skip it in library updates) or **Categories**.
- In a source's browse screen, the **filter sheet** can save searches as chips (long-press a chip to delete it).
- **Extensions `⋮` → Batch add:** paste one link per line to add many titles at once.
- **Discover → Customize sections → "From your sources"** adds rows from your sources to Discover (off by default).

- **Extension info:** **Update** shows when a newer version is in the repo; App info, Open repo and Copy package name are in `⋮`.
- **Settings → Data and storage → Remove leftover titles** deletes titles that aren't in your library and have no progress (left over from browsing and changing sources).

### WebView: full screen, ads and redirects
A site opened in the WebView fills the screen, and the status bar takes the site's colour. While it first loads, a Komiyomi cover hides it (**✕** closes it); after that, a thin line at the top shows when a page is loading.

Tap the **floating button** for the controls: close, back, forward, refresh, share, open in browser and clear cookies. Drag the button if it covers something. Tap the site or go back to hide the controls. The web address is in the panel: check it before typing a password.

The panel also has two switches. A check mark means it is on. Both start on and are remembered for every site.
- **Block ads:** stops known ad, pop-up and tracking services. The number is how many requests were stopped on this page. Changing it reloads the page.
- **Block redirects:** stops pop-ups to other sites and jumps you didn't tap. A message names the site; tap **Open anyway** if you wanted it.

If a site won't load, log in or play, turn one off and try again.

## 8. Notifications and widget
- **Settings → Notifications:** get notified when a new episode airs for titles in your library, linked to AniList or MyAnimeList (off by default).
- **Continue watching** and **Continue reading** home-screen widgets: add them from your launcher's widget picker.

## 9. Backups and sync
- **Settings → Data and storage → Create backup** saves a backup file. To keep it on **Google Drive**, choose Drive in the save screen; to restore, pick the file from Drive.
- Backups from **Mihon, Aniyomi and TachiyomiSY** can be restored into Komiyomi.
- **Settings → Data and storage → Advanced → Sync** keeps two devices in step (off by default).

## 10. Local files
Read manga or watch anime stored on your phone: see [LOCAL_SOURCE.md](LOCAL_SOURCE.md).

## Help
- Crash? **Settings → Advanced → Share crash logs**, then attach the file to a [GitHub issue](https://github.com/komiyomi-app/komiyomi/issues).
- Known limitations: [features guide → Known gaps](guide/03-features.md#known-gaps).
