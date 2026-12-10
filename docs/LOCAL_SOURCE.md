# Local files (Local source)

Komiyomi can show anime and manga stored on your phone. They appear under the **Local source** in Extensions → Sources.

## Where to put the files
Inside the Komiyomi folder you chose in **Settings → Data and storage → Storage location**:

```
Komiyomi/
├── local/              ← manga
│   └── <Series name>/
│       ├── cover.jpg          (optional)
│       ├── ComicInfo.xml      (optional: title, author, description, genres)
│       ├── Chapter 1.cbz
│       └── Chapter 2/         (a folder of images also works)
└── localanime/         ← anime
    └── <Series name>/
        ├── cover.jpg          (optional)
        ├── details.json       (optional: title, author, description, genres)
        ├── Episode 1.mkv
        └── Episode 2.mp4
```

## Supported formats
- **Manga chapters:** folders of images, `zip`/`cbz`, `rar`/`cbr`, `7z`/`cb7`, `tar`/`cbt`, `epub`.
- **Anime episodes:** `mp4`, `mkv`, `webm`, `avi`, `mov`, `flv`, `wmv`, `torrent`.

Chapter and episode numbers are read from the file names, so name them in order (e.g. `Episode 01`, `Episode 02`).

## Not showing up?
- Pull to refresh the Local source, or update the library.
- Check that each series is in its **own folder** under `local/` or `localanime/`.
- Make sure Komiyomi still has access to the storage folder (pick it again in Settings if needed).
