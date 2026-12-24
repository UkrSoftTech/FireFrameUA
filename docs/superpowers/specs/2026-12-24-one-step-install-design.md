# One-step app installs, and Ukrainian apps in the setup guide: design

Written 2026-12-24.

## Intent

An update of a sideloaded app now takes Downloader, a click on APKMirror's page, then APKMirror Installer for a
bundle, or Downloader's *Done* for a plain APK. FireFrame's own updates take one OK. Sideloaded apps should get the
same: choose the update in FireFrame, press its Download button, confirm Android's prompt, done.

Once that works, a fresh stick should get the Ukrainian streaming apps the same way, from a last step of the setup
guide, without a computer.

## Goals

1. **One-step update.** Choosing an update (the gear's menu, *Settings > Updates > Apps*) opens a FireFrame screen with the app, the version, the size and a *Download* button. One OK downloads the file
   and Android's install prompt follows. Plain APKs and APKMirror bundles (`.apkm`, base APK plus splits) both.
2. **APKMirror's own logic does the download.** FireFrame loads APKMirror's page for the chosen variant in a hidden
   WebView and presses APKMirror's download button there when the owner presses FireFrame's. The page's scripts,
   cookies and redirects run as in a browser. FireFrame catches the file the WebView would download.
3. **Checked before it's installed.** The file is installed only if its SHA-256 matches the page, its package and
   version code are the ones offered, and its signing certificate matches the installed app's. For an app that
   isn't installed yet, it must match the certificate fingerprint on APKMirror's page.
4. **Today's flow as the fallback.** If anything fails (page, download, check, installation), the screen says why
   and offers the current way: the page in Downloader, then APKMirror Installer or *Done*, as `AppUpdates.choose`
   does now.
5. **Ukrainian apps step.** A new last step of the setup guide lists MEGOGO, Kyivstar TV, SWEET.TV and the TV Bro
   browser with checkboxes, the missing ones checked. *Next* installs the checked ones, one after another with the same screen;
   the owner can uncheck any first.
6. **A choice of how apps are installed,** in *Settings > Updates*: *App installs* with *Auto* (the default),
   *Built-in*, *Downloader* and *Aurora Store*. See "The App installs setting" below.
7. **Aurora Store checked on a Fire TV,** as the last action item: does it run with the remote, find the three apps
   in their TV editions in Ukraine, and install them, through FireFrame's *Aurora Store* choice.

## Non-goals

- Other download sources. APKPure (its download host's robots.txt is `Disallow: /`), Aptoide (its terms forbid
  automated access, and its TV store has SWEET.TV 1.5.9 and MEGOGO 2.10.9) and vendor links (only MEGOGO has one)
  were looked at on 2026-12-24 and dropped. Aurora Store comes in only as an app FireFrame hands over to.
- Falling back from Aurora Store: once its page is open, FireFrame can't tell whether it worked.
- Building Aurora Store's Google Play library into FireFrame: GPL-3.0 in an MIT app, Kotlin in a build without
  Gradle, and FireFrame would become an unofficial Google Play client.
- TV Bro's installation from the payment hint keeps going through Downloader for now (the setup guide's step
  installs it the new way).
- Installing without the owner's OK, or several apps without a press for each.
- No version bump; that happens at release.

## Anti-goals

- An app installed from a file that wasn't checked, or signed by someone else than the installed app.
- FireFrame trying to get past a refusal: a Cloudflare check, a block page, an error. It falls back instead.
- More requests to APKMirror than a person would make: one page load per screen, one download per press, one
  connection, no download ahead of the press.
- A broken update path. Whatever fails, the owner can still update the way it works today.
- Changes spread through FireFrame's own files that make merging a later FireFrame harder.

## Constraints

- Fire TV sticks: Fire OS 6 (API 25), 7 (API 28) and 8 (API 30); minSdk 22, targetSdk 34. Little memory: the
  launcher's memory is measured (`docs/measurements`), and a WebView costs tens of MB.
- Build with `build.sh`: javac and d8, Java 8 language level, no Gradle, no libraries.
- `test.sh` covers only plain Java. Android parts are checked on a TV.
- The fork's pattern: features live in files of their own; FireFrame's files carry only marked one-line hooks,
  `check-fork.sh` checks that they're there, and `docs/CONTRIBUTING.md` lists where each belongs.
- New texts need Ukrainian in `Uk.java` and German in the fork's own text class. Keep placeholders such as `%s`.
- What APKMirror's download page has, as seen on 2026-12-24 (SWEET.TV 3.63.0 bundle variant):
  - the button `a.downloadButton`, linking to `…-download/download/?key=…`, a page that starts the file through
    `/wp-content/themes/APKMirror/download.php` (which robots.txt disallows to crawlers);
  - the file's size, MD5, SHA-1 and SHA-256, the package name, and "APK certificate fingerprints" with the
    certificate's SHA-1 (also in the recorded `test/apkmirror/kyivstar-1.14.3.html`);
  - for a bundle, "Base APK and 3 splits". APKMirror's FAQ says Cloudflare blocks download managers that fetch in
    parallel chunks, or dozens of files in minutes.
- Fire OS 8 doesn't let FireFrame read Downloader's files without all-files access. Downloading in FireFrame's own
  WebView avoids that: the file goes to FireFrame's own storage.

## Approaches

- **A. Downloader downloads, FireFrame installs.** The owner clicks Download in Downloader, FireFrame picks the file
  up from the Download folder. Needs all-files access on Fire OS 8, which only `fireframe.sh install` could grant.
- **B1. APKMirror's page shown inside a FireFrame frame.** The owner clicks APKMirror's own button on the visible
  page, FireFrame catches the download. Depends on moving through a web page with the remote.
- **B2. FireFrame's own button, APKMirror's page hidden (chosen).** FireFrame's screen, with the page loaded in a
  hidden WebView, and APKMirror's button pressed for the owner. Cleanest to use; depends on APKMirror's page
  working in a hidden WebView, and breaks when the page changes, so the fallback has to be solid.
- C. Other sources: APKPure, Aptoide, vendor links, Aurora Store. See Non-goals.

The owner chose B2: APKMirror mirrors Google Play rather than selling anything, and a press in FireFrame is a
person's download as much as a click in Downloader is.

## Decided

- Approach B2 for updates, with today's Downloader flow as the fallback.
- The Ukrainian apps step at the end of the setup guide, built on the same screen, hooked into `Welcome.java` with
  marked lines only. It's a checklist: the missing apps checked by default, *Next* installs what's checked (the
  owner's call).
- APKMirror stays the reference: where an app's page is, which variant fits the TV (`ApkMirror.best`), and which
  certificate a fresh install must have.
- A setting *App installs* chooses the way: *Auto* (built-in, Downloader as fallback), *Built-in*, *Downloader*,
  *Aurora Store*. Aurora Store is installed first if it's missing.
- Aurora Store's check on the TV comes last.

## How it works (calls made by the designer, open to change)

### The install screen

```
┌──────────────────────────────────────────────────────────────┐
│  SWEET.TV                                                    │
│  3.63.0 → 3.63.2  ·  35.5 MB  ·  from APKMirror              │
│                                                              │
│  [ Download ]                     Back  Cancel               │
│                                                              │
│  ▓▓▓▓▓▓▓▓░░░░░░  18 / 35 MB                                   │
└──────────────────────────────────────────────────────────────┘
          → Android's "Do you want to install this update?" → Install
```

- A FireFrame layer like the setup guide (GlassView, FireFrame's fonts and focus tiles), opened from
  `AppUpdates.choose` instead of Downloader.
- As it opens, the hidden WebView loads the variant's page (`Update.page`, the `-download/` path that
  `ApkMirror` already finds). *Download* is enabled once the page has loaded and its download button is found; until
  then it says *Preparing…*.
- On *Download*, FireFrame makes the WebView follow APKMirror's button. The WebView's `DownloadListener` hands over
  the final URL; FireFrame downloads it with the WebView's cookies and user agent, in one connection, to its own
  cache, with progress on the screen.
- Then the checks (Goal 3), then an install session as in `Updater.install`: one APK, or the base and splits of the
  bundle. Android's prompt shows; the result comes back as for FireFrame's own updates.
- Back cancels at any point: page load, download (the partial file is deleted), not Android's prompt.
- The screen tells *Confirm on the TV*, *Installed*, or why it failed. On failure the button becomes *Use Downloader*,
  which does what `AppUpdates.choose` does today.
- One install at a time, like FireFrame's own updates (`UpdateStep`).
- The WebView runs in a process of its own (`android:process`), started for the screen and gone after it, so the
  launcher's memory stays as measured. The screen itself is in that process too (an activity), or in FireFrame's
  process talking to it: left to the builder.

### What fails over to Downloader

The page doesn't load or isn't APKMirror's (block page, Cloudflare check, error, another host), no download button
within a timeout, no download after the press, HTTP error or cut-off download, a check fails, the bundle can't be
read (an `.apkm` that isn't a plain zip of APKs), Android refuses the session or the installation. FireFrame never
retries by itself; the owner can press again or take Downloader.

### The checks

Plain Java where possible, so `test.sh` covers them with recorded pages:
- read SHA-256, package, version code and certificate SHA-1 from the variant's page (extends `ApkMirror`);
- compare the file's SHA-256;
- read package, version code and signing certificate of the downloaded base APK (`PackageManager.getPackageArchiveInfo`,
  Android) and compare with the installed app, or with the page for a fresh install.

### The Ukrainian apps step

```
┌──────────────────────────────────────────────────────────────┐
│  Ukrainian apps                                              │
│  Uncheck the ones you don't want, then press Next.           │
│                                                              │
│  [✓] MEGOGO                                                  │
│  [✓] Kyivstar TV                                             │
│   ·  SWEET.TV          Installed                             │
│  [✓] TV Bro                                                  │
│                                                              │
│  [ Next ]                                                    │
└──────────────────────────────────────────────────────────────┘
```

- After *Fewer Amazon ads and less tracking*, a step *Ukrainian apps* that lists MEGOGO
  (`com.megogo.application`), Kyivstar TV (`com.kyivstar.tv.androidtv`) and SWEET.TV (`tv.sweet.tvplayer`), the
  fork's first three dock apps, then the TV Bro browser (`com.phlox.tvwebbrowser`, which the payment hint
  offers too), in that order. The step before it then says *Next* instead of *Finish*. If none is
  missing, the step isn't shown and the guide ends as today.
- Each missing app has a checkbox, checked when the step opens. An installed one shows *Installed* and can't be
  checked (designer's call: the owner sees the whole list, and nothing installed gets offered again).
- With the remote: Up and Down move between the rows and *Next*, OK on a row checks or unchecks it.
- *Next* goes through the checked apps one after another the way *App installs* says (with *Auto*, the install
  screen); each needs its own press of *Download* and its own OK in Android's prompt. After the last one, or Back,
  the guide closes. With nothing checked, *Next* just ends the guide, so it also stands for *Skip*.
- TV Bro doesn't come from APKMirror: it's the release that `PaymentHints.TV_BRO_APK` pins (GitHub,
  `geckoExcluded`), checked against a SHA-256 fixed with it, like Aurora Store's. With *Auto*, *Built-in* and
  *Aurora Store* it goes through the install screen (with *Auto*, Downloader if that fails); with *Downloader*, the
  file opens in Downloader as the payment hint does it. The title stays *Ukrainian apps* (designer's call; the owner
  may rename it).
- Finding each checked app's newest TV variant takes a few APKMirror requests, 3 seconds apart, like the daily
  check; this starts on *Next*, only for the checked apps, and the step shows *Looking for the apps…* meanwhile. On a
  fresh stick the guide comes before the daily check, so nothing else asks APKMirror at the same time.
- The step's list, texts and logic live in a fork file; `Welcome.java` gets marked hook lines (adding the step,
  handling its choice), checked by `check-fork.sh` and listed in `docs/CONTRIBUTING.md`.
- The setup guide's first screen already says that the TV looks for updates of sideloaded apps; nothing new leaves
  the TV before the owner presses *Next* with an app checked.

### The App installs setting

A new row at the end of *Settings > Updates*, after *Apps*:

| Choice | Choosing an update, or *Next* in the setup guide's Ukrainian apps step |
| --- | --- |
| *Auto* (default) | The install screen. If it fails, its button becomes *Use Downloader*. |
| *Built-in* | The install screen, without the fallback: it only says why it failed. For trying the new way. |
| *Downloader* | Today's way: the page in Downloader, then APKMirror Installer or *Done* (`AppUpdates.choose` as now). |
| *Aurora Store* | The app's page in Aurora Store (`market://details?id=<package>`, sent to `com.aurora.store`). Aurora does the rest. |

- If *Aurora Store* is chosen and it isn't installed, FireFrame first offers to install it, from the developers' own
  release (not F-Droid's build, which is signed with another key and couldn't update itself from Aurora's releases).
  The version is fixed in the code like TV Bro's (`TV_BRO_APK`), and the file is checked against a SHA-256 fixed with
  it. It goes through the built-in installer, or Downloader if that fails.
- Aurora's first start (anonymous or own Google account) is left to Aurora and the owner.
- FireFrame still finds updates through APKMirror, whatever the choice. Aurora may offer another version than
  APKMirror; Android refuses one signed by someone else.
- The setting's values, labels and texts live in the fork's code; `SettingsPages.java` gets one marked line that adds
  the row, checked by `check-fork.sh`.

### Aurora Store check (last action item)

On the 4K Plus, with Fire OS 8, with *App installs* set to *Aurora Store*: let FireFrame install Aurora Store, sign in
anonymously, and note whether the remote reaches everything, whether it finds MEGOGO, Kyivstar TV and SWEET.TV in
their Android TV editions, which versions it offers against APKMirror's, and whether it installs them. The result goes
to `docs/CONTRIBUTING.md` under *Checked on a real TV*, and to the README's description of the setting.

### Checks on a TV

Every check on a real TV (the test build, the guide's step, Aurora Store) waits until the owner says a stick is
online and free: the builder asks first, naming the stick, what will be installed and roughly how long it takes.

### Calls on the reviewer's questions

Made by the designer after a builder's review, for the owner to check:

1. **A gate after the test build.** If APKMirror's page or download doesn't work in a hidden WebView on the 4K Plus,
   or Android refuses the bundle, the work stops there and comes back to the owner (B1, or stop). The page reading,
   the checks and the Ukrainian apps step don't depend on B2: with *Use Downloader* as the only way, the step still
   lists the apps and opens each checked one in Downloader. So those parts are built either way.
2. **Browser behaviour, no more.** The WebView keeps its own default user agent, and FireFrame's download of the file
   sends the same, with the WebView's cookies. A check that clears itself in a browser (a page that waits a few
   seconds and goes on) is waited for, within the timeout. Anything that needs a person (a checkbox, a picture
   puzzle, a block page) means falling back to Downloader; FireFrame never answers it. The daily check keeps sending
   `FireFrame` as now.
3. **Certificate on old Fire OS.** `getPackageArchiveInfo` reads the certificate. If it can't (an old Fire OS and a
   newer signature scheme), an update still goes ahead, because Android's installer refuses another signer itself;
   a fresh install falls back to Downloader.
4. **The home screen message stays as it is,** a caption that points to Settings. No new hook in `HomeScreen.java`.
5. **Two requests for the file are fine.** The WebView starts the request, gets the answer's headers and hands the
   URL over; FireFrame then downloads it once. That's how every app built on WebView downloads. If APKMirror's link
   works only once, the builder takes the WebView's request over instead (`shouldInterceptRequest`).
6. **Consent dialogs are never accepted.** FireFrame follows the download button's link without touching a cookie or
   consent dialog. If that doesn't work with the dialog there, it falls back to Downloader.

## Documentation

- `docs/CONTRIBUTING.md`: *App updates* and *Installing apps* say how FireFrame downloads and installs now, the new
  files and hooks, and replace "So FireFrame only opens the page. Keep it that way" with the new rules: one page and
  one download per press, one connection, no retry and nothing to get past a refusal.
- README: the shorter way to update, and the new setup step.

## Left to the builder

- Names of the new classes, layout details, timeouts.
- How the screen and the WebView's process talk (activity in the WebView's process, or a bound service).
- How to press APKMirror's button: load its `href` or click it by script, whichever runs APKMirror's own logic.
- Which splits of a bundle to install: all, or base plus those for the TV's ABI, density and language. Start with
  what Android accepts on the TV.
- Whether the step's apps get their APKMirror pages from a search, as `ApkMirror.findPage` does, or from pages known
  ahead with a search as fallback.
- Tests: the page reading and the checks in `test.sh`, with recorded pages; the hooks in `check-fork.sh`.
- A test build for the 4K Plus early on, to see that APKMirror's page and download work in a hidden WebView and that
  Android takes the bundle, before the rest is built.
