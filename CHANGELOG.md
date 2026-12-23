# Changelog

All notable changes to this project will be documented in this file.

The format is a modified version of [Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).
- `Added` - for new features.
- `Changed ` - for changes in existing functionality.
- `Improved` - for enhancement or optimization in existing functionality.
- `Removed` - for now removed features.
- `Fixed` - for any bug fixes.
- `Other` - for technical stuff.

## [Unreleased]

## [0.1.3] - 2026-12-23

### Added

- WebView: sites fill the screen, with a status bar in the site's colour, a loading cover and all controls in a bottom panel behind a floating button.
- WebView: block ads and block redirects, with switches in the bottom panel.
- Extensions: tapping an installed extension, or a source on its page, browses it. The gear opens settings.
- Downloads: an error log that shows why a download failed.
- First start: Komiyomi can create its own storage folder for you.
- MangaBaka: new entries go to your default list.
- Messages when a browser tracker login works or fails.
- Warnings for sync servers without https and for backups that hold logins.

### Improved

- Removing a Discover feed asks first.
- More icon buttons have names for screen readers.
- Tablet: sheets fit narrow screens and stay above the keyboard.
- Reader: the chapter bar stays clear of side camera cutouts.

### Fixed

- Saving images on Android 9 and below asks for storage permission first.
- Tracker fixes for Shikimori, MangaBaka, MangaUpdates, MyAnimeList and Kavita.
- A crash when zooming wide pages, wrong reads from some archive files, and sources with the same name missing from global search.
- Security: links from websites can no longer log you out of a tracker or into someone else's account; Google Drive sign-in is protected the same way.
- Security: other apps can no longer send fake results to the anime extension installer.
- Security: source headers are only sent to the source's own site, the video helper server only answers this phone, and verbose logs hide login headers.

## [0.1.0] - 2026-12-10

### Added

- First Komiyomi release: tracker-first Discover, Search and title pages, Read/Watch matching across extensions, new navigation, onboarding and selected TachiyomiSY features. See [docs/guide/03-features.md](docs/guide/03-features.md).

Komiyomi is based on Aniyomi v0.18.2.1. For changes before that, see [Aniyomi's changelog](https://github.com/aniyomiorg/aniyomi/blob/main/CHANGELOG.md).
