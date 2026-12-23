# Ukrainian wallpapers: design

Approved 2026-12-23.

## Intent

FireFrameUA should look Ukrainian on the home screen. A set of Ukrainian photos becomes a wallpaper source of
its own, next to Built-in, Wikimedia daily and NASA daily. Ten built-in photos are enough; there is no daily update.

## Goals

- A new item in Background > Wallpaper source: "Ukraine" ("Україна"), placed after "Built-in", both in the settings
  and in the welcome screen's wallpaper step.
- With "Ukraine" chosen, the wallpaper changes only among the 10 Ukrainian photos, by the remote and by the slideshow.
- "All" includes them, before the NASA photos, so a new install opens on a Ukrainian photo. "All" stays the default.
- Switching shows a caption with the place and the author, e.g. "Синевир  ·  Rbrechko, CC BY-SA 4.0".

## Non-goals

- No daily or online update, no network use at all: the photos ship in the app.
- No version bump; that happens at release.

## Anti-goals

- A photo whose licence doesn't allow shipping it in an app.
- Changes spread through FireFrame's own files that make merging a later FireFrame harder.

## Constraints

- Licences, checked 2026-12-23:
  - WallpaperCave and Magnific (formerly Freepik) forbid use in apps.
  - Pexels forbids wallpaper apps in its API rules and wallpaper platforms in its licence.
  - Pixabay forbids handing out content unchanged.
  - The Unsplash licence allows shipping hand-picked photos in an app, without credit; its API is not to be used
    (wallpaper apps are forbidden there).
  - Wikimedia Commons photos under CC BY, CC BY-SA or public domain may ship with the author and licence named. A
    cropped CC BY-SA photo stays under CC BY-SA.
- Photos are 1920×1080 JPEG, like the NASA ones (175–500 KB each); the set adds about 3–4 MB.
- The fork's pattern: its features live in files of their own, FireFrame's files only carry a line or two that call
  them, `check-fork.sh` checks those lines are still there, and `docs/CONTRIBUTING.md` says where each belongs.

## Approaches

- **A. A separate fork-only set (chosen).** Photos in `app/assets/wallpapers-ua/`, their list and captions in a new
  fork-only file, short hooks in FireFrame's files guarded by `check-fork.sh`. A few more files, but upstream merges
  stay as easy as now. Chosen because it matches how the rest of the fork is built.
- B. Add the photos to FireFrame's `WALLPAPERS` list. Fewest lines, but that list is the original's: every upstream
  change to it conflicts, and "Built-in" would mix NASA and Ukraine without more code.
- C. Download the chosen photos from Commons on first use. Small app, but needs the internet and works only for
  Commons; dropped because built-in photos were asked for.

## Decided

- Way A, as above.
- 10 photos, chosen by the owner from a gallery of about 25 candidates from Unsplash and Wikimedia Commons (mountains,
  Kyiv and Lviv, sea, fields, castles), cropped to 1920×1080.
- `THIRD_PARTY_NOTICES.md` lists each photo with its source page, author and licence.
- The README names the new source in its features and its settings table; development details go in
  `docs/CONTRIBUTING.md`.
- Ukrainian and German texts for the new item, through the fork's own texts. The help text of the wallpaper step
  stays as it is: "The built-in pictures work offline" covers the Ukrainian photos too.

## Left to the builder

- The names of the new file, keys and preference value (e.g. `ukraine`).
- Exactly how the hooks look in `Wallpapers.java` (choices, caption, opening the asset), `SettingsPages.java`,
  `Welcome.java` and the texts.
- Tests: what `test.sh` should check (e.g. every listed photo exists and is 1920×1080, the hooks are present).
