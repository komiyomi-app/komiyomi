# 5. Upstream, git & releases

## Remotes
| Remote | Points to | Use |
|---|---|---|
| `origin` | Your Komiyomi GitHub repo | Push your work |
| `upstream` | `https://github.com/aniyomiorg/aniyomi` | Pull Aniyomi updates |

Check with `git remote -v`. Komiyomi is based on Aniyomi commit `9741444`, but its git history starts fresh, so Git does not see the two as related.

## Branching
- `main` — always builds and runs.
- `feat/<name>` — one feature per branch; merge into `main` when it works on your phone.
- Commit small and often. Message style: `feat(discover): add trending section`, `fix(player): …`, `chore: …`.

## Bringing in Aniyomi updates (about monthly)
Komiyomi has no shared history with Aniyomi, so `git merge upstream/main` does not work. Port changes instead:
```bash
git fetch upstream
```
```bash
git log --oneline 9741444..upstream/main
```
- Read the list, pick the fixes you want, and see what changed in a file with:
```bash
git diff 9741444 upstream/main -- path/to/file.kt
```
- Files with `// KOMI -->` markers need care: keep upstream's new code plus your marked block.
- Build, run, test the main flows (Discover → Watch, reader, player, backup), then commit.
- After a full catch-up, write the new Aniyomi commit you are based on here, in place of `9741444`.

### Last checks
- Aniyomi: no new commits after `9741444` (checked 2026-12-23).
- Mihon: bug fixes checked and ported up to `e432937` (2026-12-16). Not ported yet: predictive back (`fc09f26`); chapter thumbnails (`2cf5477`) wait on the tachiyomix 1.7 source API (`f8d0357`, ~100 files, DB migration), not worth porting until extensions built on lib 1.7 exist (Mihon still loads only 1.6). Next time start from `git -C upstream/mihon log --oneline e432937..origin/main`.

### Pulling individual features from Mihon / TachiyomiSY
They aren't remotes (different history). Port by hand — see [recipes](04-recipes.md#port-a-tachiyomisy--mihon-feature). Refresh the reference clones in `upstream/` with:
```bash
git -C upstream/tachiyomisy pull --depth 1
```

## Versioning
- `versionName` / `versionCode` in `app/build.gradle.kts`.
- Use `MAJOR.MINOR.PATCH` (start at `0.1.0`); bump `versionCode` by 1 on every release — Android refuses to update to a lower or equal code.
- Note changes in `CHANGELOG.md` under a new version heading.

## Signing and publishing
See [RELEASING.md](../RELEASING.md): signing key, GitHub secrets, and pushing a `v*` tag to build a signed draft release.

## Publishing checklist
- [ ] `versionCode` bumped, `CHANGELOG.md` updated
- [ ] Release build tested on a real phone (fresh install **and** update over previous version)
- [ ] Backup → restore tested
- [ ] No sources or repo URLs bundled
- [ ] GitHub Release with APK + changelog
- Later: F-Droid / IzzyOnDroid (need reproducible builds / metadata; IzzyOnDroid is the easier first step).

## Accounts & secrets to keep track of
| What | Where it's used | Notes |
|---|---|---|
| AniList / MAL / Shikimori / Bangumi / Simkl / MangaBaka / Hikka OAuth apps | Tracker login | Redirect `komiyomi://<tracker>-auth`; client IDs in `komiyomi/KomiyomiLinks.kt` (AniList, MangaBaka, Hikka) or the tracker's `*Api.kt` |
| Google Cloud OAuth client (Drive API) | C25 Google Drive sync | Create in Google Cloud Console → APIs & Services → Credentials; enable the Drive API; scopes `drive.file` + `drive.appdata`; Android client per app ID with "Custom URI scheme" on; redirect `<app ID>:/oauth2redirect` (built from the app ID). Paste ID (and secret, if any) into `KomiyomiLinks.GOOGLE_DRIVE_CLIENT_ID/SECRET`. Testing mode = 100 test users until Google verifies. Users can paste their own ID in Settings instead |
| Signing keystore | Releases | Back up! |
| `komiyomi.app` domain | App ID ownership, privacy policy page | Renew yearly |
| GitHub repo | Code, releases, CI | |
