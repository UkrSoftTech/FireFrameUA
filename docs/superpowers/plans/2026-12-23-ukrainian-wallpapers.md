# Ukrainian Wallpapers Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** A "Ukraine" wallpaper source with 10 built-in Ukrainian photos, in the same menu as Built-in, Wikimedia daily and NASA daily.

**Architecture:** The photos ship in `app/assets/wallpapers-ua/`. Their list, captions and German text live in a new fork-only, plain-Java file `UaWallpapers.java`. FireFrame's own files only get short hook lines marked `// Ukrainian wallpapers`, which `check-fork.sh` guards and `docs/CONTRIBUTING.md` lists, like the app updates and the payment hint.

**Tech Stack:** Plain Java (Android API 22+, no libraries), `sh test.sh` (JDK only), `sh check-fork.sh`, `sh build.sh`.

**Spec:** `docs/superpowers/specs/2026-12-23-ukrainian-wallpapers-design.md`

## Global Constraints

- Exactly 10 photos, each a 1920×1080 JPEG, about 3–4 MB in all.
- Only photos from Unsplash (Unsplash License) or Wikimedia Commons (CC BY, CC BY-SA or public domain). Nothing from WallpaperCave, Magnific/Freepik, Pexels or Pixabay. Never through the Unsplash API.
- No network use: no download at run time, no daily update.
- Source value `ukraine`, shown as "Ukraine" ("Україна" in Ukrainian, "Ukraine" in German), placed right after "Built-in".
- "All" lists the Ukrainian photos before the NASA ones. "All" stays the default.
- Caption format as the NASA ones: `<place>  ·  <author>, <licence>` (two spaces around `·`), e.g. `Synevyr National Park  ·  Rbrechko, CC BY-SA 4.0`; for Unsplash `<place>  ·  <author>, Unsplash`.
- No version bump (that happens at release).
- Placeholders such as `%s` are kept in translations. Commit messages don't mention AI or a co-author. Commit locally only; don't push.
- `sh test.sh` ends with `All checks passed`; `sh check-fork.sh` ends with `The fork's identity is in order.`

## Review Focus

1. **Switching to Ukraine with a NASA photo on screen:** the first Ukrainian photo shows at once (`newSource` picks `choices().get(0)`). Checked on the TV in Task 3.
2. **The welcome screen's Background step with five choices instead of four:** all five are visible and reachable with the remote. Checked on the TV in Task 3.
3. **A merge from upstream that drops a hook line:** `check-fork.sh` names it. Pinned by the guards in Task 3.
4. **A photo file renamed, missing or not 1920×1080, or a leftover file in the folder:** `test.sh` fails. Pinned in Task 2.
5. **Captions in Ukrainian with FireFrame in Ukrainian, in English otherwise (also in German):** pinned in Task 2 for `caption(key, ukrainian)`. Checked on the TV in Task 3.

---

### Task 1: Choose and prepare the 10 photos (with the owner)

**Files:**
- Create: `app/assets/wallpapers-ua/<name>.jpg` × 10 (`<name>`: short lowercase ASCII, e.g. `synevyr`, `kyiv-lavra`)
- Modify: `THIRD_PARTY_NOTICES.md`
- Scratch (not committed): `out/ua-gallery.html`, a crop tool in the session's scratchpad

**Interfaces:**
- Produces: the 10 file names, and for each its English place, Ukrainian place, author, licence and source page. Task 2 copies these into `UaWallpapers.PHOTOS`.

- [ ] **Step 1: Gather about 25 candidates.** Use Wikimedia Commons (Featured pictures of Ukraine, the Wiki Loves Earth winners in Ukraine for 2015–2020, other categories of Ukrainian places) and Unsplash searches for Ukrainian places, through their web pages. Take only landscape photos at least 1920 px wide that show a place in Ukraine (mountains, Kyiv, Lviv, the sea, fields, castles; no macro shots, objects, interiors, flags or recognisable people). For each, note the source page, author and licence.
- [ ] **Step 2: Show them as a gallery.** Write `out/ua-gallery.html`: numbered cards with a preview, place, author, licence and a link to the source page. Send it to the owner, who picks 10 by number. Wait for the choice.
- [ ] **Step 3: Download and crop.** Download the 10 originals (on Unsplash, the photo's own download link; on Commons, the original file or a thumbnail at least 1920 wide). Scale each to cover 1920×1080, crop from the centre, and save as JPEG quality 85 in `app/assets/wallpapers-ua/<name>.jpg`. Use a small Java tool in the scratchpad (`ImageIO` and `Graphics2D` with bicubic interpolation), or the crop the owner prefers for a photo.
- [ ] **Step 4: Verify the files.** Run `file app/assets/wallpapers-ua/*.jpg` and `du -ch app/assets/wallpapers-ua/*.jpg | tail -1`. Expected: 10 files, all `1920x1080`, about 3–4 MB in total. Look at each crop. If one cuts off what matters, crop it off-centre.
- [ ] **Step 5: Credit them.** In `THIRD_PARTY_NOTICES.md`, add a row to the asset table: `Ukrainian wallpapers (app/assets/wallpapers-ua)`, from Wikimedia Commons and Unsplash, under each photo's own licence (below). Under the NASA table, add a table headed `Ukrainian wallpapers:` with the columns `| File | Source | Author | License |`, one row per photo with a link to its source page. Add one line saying that the files are cropped to 1920×1080 and that cropped CC BY-SA photos stay under CC BY-SA.
- [ ] **Step 6: Commit**

```bash
git add -- app/assets/wallpapers-ua THIRD_PARTY_NOTICES.md
git commit -m "Add ten Ukrainian photos for the wallpaper" -- app/assets/wallpapers-ua THIRD_PARTY_NOTICES.md
```

### Task 2: The list of Ukrainian wallpapers and its texts

**Files:**
- Create: `app/src/com/fireframe/home/UaWallpapers.java`
- Create: `test/com/fireframe/home/UaWallpaperTests.java`
- Modify: `test.sh` (add `$S/UaWallpapers.java` to the `javac` line)
- Modify: `test/com/fireframe/home/Tests.java` (after `PaymentHintTests.run(); // Payment hint`, add `UaWallpaperTests.run(); // Ukrainian wallpapers`)
- Modify: `app/src/com/fireframe/home/L.java` (after the line with `PaymentHints.DE`, add `DE.putAll(UaWallpapers.DE); // Ukrainian wallpapers`)
- Modify: `app/src/com/fireframe/home/Uk.java` (add `{"Ukraine", "Україна"},` next to the other wallpaper-source texts, after `{"NASA daily", …}`)

**Interfaces:**
- Consumes: the 10 photos and their data from Task 1.
- Produces, all in `final class UaWallpapers` (plain Java, no Android imports):
  - `static final String SOURCE = "ukraine";` the stored value of `bg_source`
  - `static final String PREFIX = "ua:";` a wallpaper key is `PREFIX + name`
  - `static final String[][] PHOTOS` with rows `{name, English caption, Ukrainian caption}`, in the order shown
  - `static List<String> keys()` returns `PREFIX + name` for each row, in order
  - `static String asset(String key)` returns `"wallpapers-ua/" + name + ".jpg"` for a key with the prefix
  - `static String caption(String key, boolean ukrainian)` returns that row's Ukrainian or English caption, or `null` for a key that isn't listed
  - `static final Map<String, String> DE` contains `"Ukraine" → "Ukraine"`

- [ ] **Step 1: Write the failing tests** in `UaWallpaperTests.java`, in the style of `PaymentHintTests` (`static void run()`, `check` prefixed with `"Ukrainian wallpapers: "`):

```java
check("ten photos", UaWallpapers.PHOTOS.length == 10);
check("keys in order, with the prefix", UaWallpapers.keys().size() == 10
        && UaWallpapers.keys().get(0).equals("ua:" + UaWallpapers.PHOTOS[0][0]));
for (String[] row : UaWallpapers.PHOTOS) {
    String key = UaWallpapers.PREFIX + row[0];
    File f = new File("app/assets/" + UaWallpapers.asset(key));
    BufferedImage img = f.exists() ? ImageIO.read(f) : null;
    check(key + " is in the assets", img != null);
    check(key + " is 1920x1080", img != null && img.getWidth() == 1920 && img.getHeight() == 1080);
    String en = UaWallpapers.caption(key, false), uk = UaWallpapers.caption(key, true);
    check(key + " has captions in the form place  ·  credit", en != null && en.contains("  ·  ") && uk != null && uk.contains("  ·  "));
    check(key + " has a Ukrainian place name", uk != null && !uk.equals(en));
    check(key + " is credited in THIRD_PARTY_NOTICES.md", notices.contains(row[0] + ".jpg"));
}
check("no other file in wallpapers-ua", new File("app/assets/wallpapers-ua").list().length == 10);
check("an unknown key has no caption", UaWallpapers.caption("ua:nothing", false) == null && UaWallpapers.caption("aurora", true) == null);
check("German name of the source", "Ukraine".equals(UaWallpapers.DE.get("Ukraine")));
check("Ukrainian name of the source", "Україна".equals(Uk.TEXTS.get("Ukraine")));
```

`notices` is `THIRD_PARTY_NOTICES.md` read as UTF-8.

- [ ] **Step 2: Run the tests and confirm they fail.** Run `sh test.sh`. Expected: compile error, `cannot find symbol … UaWallpapers`.
- [ ] **Step 3: Implement `UaWallpapers.java`** with the interface above, plus the `test.sh`, `Tests.java`, `L.java` and `Uk.java` lines named under Files. Header comment in the style of `AppUpdateTexts`: the fork's Ukrainian wallpapers, kept apart so that taking over a later FireFrame stays easy, with the hooks listed in `docs/CONTRIBUTING.md`. Captions are copy: the English one is `<English place>  ·  <author>, <licence or Unsplash>`, and the Ukrainian one has the same credit after a Ukrainian place name.
- [ ] **Step 4: Run the tests and confirm they pass.** Run `sh test.sh`. Expected: `All checks passed`. The existing translation checks now also cover `"Ukraine"` through `L.DE` and `Uk.TEXTS`.
- [ ] **Step 5: Commit**

```bash
git add -- app/src/com/fireframe/home/UaWallpapers.java app/src/com/fireframe/home/L.java app/src/com/fireframe/home/Uk.java test.sh test/com/fireframe/home/UaWallpaperTests.java test/com/fireframe/home/Tests.java
git commit -m "List the Ukrainian wallpapers with their captions" -- app/src/com/fireframe/home/UaWallpapers.java app/src/com/fireframe/home/L.java app/src/com/fireframe/home/Uk.java test.sh test/com/fireframe/home/UaWallpaperTests.java test/com/fireframe/home/Tests.java
```

### Task 3: The "Ukraine" source in the menu, and its guards

**Files:**
- Modify: `check-fork.sh`
- Modify: `app/src/com/fireframe/home/Wallpapers.java`
- Modify: `app/src/com/fireframe/home/SettingsPages.java`
- Modify: `app/src/com/fireframe/home/Welcome.java`
- Modify: `docs/CONTRIBUTING.md`

**Interfaces:**
- Consumes: `UaWallpapers.SOURCE`, `PREFIX`, `keys()`, `asset(key)`, `caption(key, ukrainian)` from Task 2, and `L.ukrainian()`.

- [ ] **Step 1: Write the guards first.** In `check-fork.sh`, after the payment-hint block, add a `wallpapers()` helper like `hint()` that names the missing line and points to `docs/CONTRIBUTING.md`. Each of these must appear exactly once in its file:
  - `Wallpapers.java`: `if (src.equals("all") || src.equals(UaWallpapers.SOURCE)) c.addAll(UaWallpapers.keys());`
  - `Wallpapers.java`: `if (next.startsWith(UaWallpapers.PREFIX)) credit = UaWallpapers.caption(next, L.ukrainian());`
  - `Wallpapers.java`: `if (key.startsWith(UaWallpapers.PREFIX)) return s.ctx.getAssets().open(UaWallpapers.asset(key));`
  - `L.java`: `DE.putAll(UaWallpapers.DE);`
  - `SettingsPages.java` and `Welcome.java`: `"builtin", "ukraine"` and `"Built-in", "Ukraine"`
- [ ] **Step 2: Run the guards and confirm they fail.** Run `sh check-fork.sh`. Expected: it names the three `Wallpapers.java` lines and the two missing pairs in each of `SettingsPages.java` and `Welcome.java`, and doesn't end with `The fork's identity is in order.`
- [ ] **Step 3: Add the hooks,** each marked `// Ukrainian wallpapers` where a comment fits on the line:
  - `Wallpapers.choices()`: the first line above, right before the line that adds the built-in `WALLPAPERS`. This puts them after the user's photos and before NASA's.
  - `Wallpapers.nextWallpaper()`: the second line, right after the loop over `WALLPAPERS` that sets `credit`.
  - `Wallpapers.open()`: the third line, as its first line.
  - `SettingsPages.BACKGROUND_SETTINGS`: values `{"all", "builtin", "ukraine", "photos", "wiki", "nasa"}`, shown as `{"All", "Built-in", "Ukraine", "My photos", "Wikimedia daily", "NASA daily"}`.
  - `Welcome`, the `bg_source` step: values `{"all", "builtin", "ukraine", "wiki", "nasa"}`, shown as `{"All", "Built-in", "Ukraine", "Wikimedia daily", "NASA daily"}`. Its help text stays as it is: "The built-in pictures work offline" covers the Ukrainian ones, and its German and Ukrainian translations stay valid.
- [ ] **Step 4: Run both checks and confirm they pass.** Run `sh check-fork.sh` and `sh test.sh`. Expected: `The fork's identity is in order.` and `All checks passed`.
- [ ] **Step 5: Document the hooks.** In `docs/CONTRIBUTING.md`, add "the Ukrainian wallpapers" to the **Here** list under "Where a change belongs". Add a section `## Ukrainian wallpapers` after "Payments without Google Play", in the style of "App updates":
  - a table of `UaWallpapers.java`, `app/assets/wallpapers-ua` and `UaWallpaperTests.java`;
  - a table of each hook line (file, place, line);
  - how to change a photo: replace the file, edit `PHOTOS` and `THIRD_PARTY_NOTICES.md`, and run `sh test.sh`;
  - which sites' licences rule them out, and why.
- [ ] **Step 6: Build and try it on the TV.** Run `sh build.sh` and install `out/fireframe.apk` on the Fire TV Stick 4K Plus. Check:
  - (a) Settings > Background > Wallpaper source shows Ukraine after Built-in. Choosing it shows a Ukrainian photo at once, and Right/Left change only among the 10.
  - (b) The caption is in Ukrainian with FireFrame in Ukrainian, and in English with it in English.
  - (c) "All" goes from your own photos to the Ukrainian ones, then to NASA's.
  - (d) After clearing FireFrame's data, the welcome screen's Background step shows all five choices, and each can be reached and chosen with the remote.

  Note the results for `docs/CONTRIBUTING.md`'s "Checked on a real TV".
- [ ] **Step 7: Commit**

```bash
git add -- check-fork.sh app/src/com/fireframe/home/Wallpapers.java app/src/com/fireframe/home/SettingsPages.java app/src/com/fireframe/home/Welcome.java docs/CONTRIBUTING.md
git commit -m "Offer the Ukrainian photos as a wallpaper source" -- check-fork.sh app/src/com/fireframe/home/Wallpapers.java app/src/com/fireframe/home/SettingsPages.java app/src/com/fireframe/home/Welcome.java docs/CONTRIBUTING.md
```

### Task 4: Tell users

**Files:**
- Modify: `README.md`

- [ ] **Step 1: Update the README for users.** Only user-facing facts go here; development details are in `docs/CONTRIBUTING.md`.
  - In the features list, the **Wallpapers** item: add ten Ukrainian photos next to the five NASA ones.
  - In the settings table, the `Background > Wallpaper source` row: `All (default), Built-in, Ukraine, My photos, Wikimedia daily, NASA daily`.
  - **Small and fast:** replace "A 2 MB app" with the size of `out/fireframe.apk` from Task 3, rounded to whole MB.
  - Where the README says the built-in wallpapers are all NASA photos, mention the Ukrainian set and point to `THIRD_PARTY_NOTICES.md` for their credits.
- [ ] **Step 2: Run the checks.** Run `sh test.sh` and `sh check-fork.sh`. Expected: `All checks passed` and `The fork's identity is in order.`
- [ ] **Step 3: Commit**

```bash
git add -- README.md
git commit -m "Describe the Ukrainian wallpapers" -- README.md
```
