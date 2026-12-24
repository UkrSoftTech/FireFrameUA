# One-step app installs, and Ukrainian apps in the setup guide: Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Install an app update (or a missing Ukrainian app) with one press in FireFrame. APKMirror's own page runs hidden underneath, and there are three other ways: Downloader as the fallback, Downloader only, or Aurora Store. The *App installs* setting chooses among them.

**Architecture:**
- **In FireFrame's process:**
  - A layer on the home screen, `InstallScreen`, drives a queue of apps.
  - For each app it asks a WebView service in its own process (`:web`) to load APKMirror's variant page and press its button.
  - It then downloads the file the WebView hands over, checks it (the plain-Java `ApkPage` and `ApkChecks`), and installs it through a `PackageInstaller` session (`AppInstaller`).
- **Routing:** `AppInstalls` sends each app the way the setting says. Downloader stays as today's `AppUpdates` flow.
- **The setup guide step:** `UaAppsStep` draws a checklist in `Welcome`, through marked hook lines.

**Tech Stack:**
- Java 8 language level, the Android SDK only (minSdk 22, targetSdk 34); `build.sh` (javac and d8, no Gradle, no libraries).
- Plain-Java tests through `test.sh`.
- `check-fork.sh` checks the hook lines.

**Spec:** `docs/superpowers/specs/2026-12-24-one-step-install-design.md`

## Global Constraints

**Devices and build**
- Fire OS 6 (API 25), 7 (API 28) and 8 (API 30); minSdk 22, targetSdk 34. The WebView must not stay in FireFrame's process (its memory is measured in `docs/measurements`).
- No libraries and no Gradle; everything compiles with `build.sh` at Java 8.

**The fork's pattern**
- FireFrame's own files (`Welcome.java`, `SettingsPages.java`, `L.java`, `HomeScreen.java`, `AndroidManifest.xml`, `test/.../Tests.java`) get only marked one-line hooks.
- `check-fork.sh` checks each hook, and `docs/CONTRIBUTING.md` lists them.
- Everything else goes in new fork files.

**Texts**
- Every new English text gets German in `AppUpdateTexts.DE` (no new `L.java` hook) and Ukrainian in `Uk.java`.
- Keep `%s`. The Ukrainian apostrophe is `’`.
- `test.sh` must still print `All checks passed`.

**Requests to APKMirror**
- One page load per app screen, one download per press, one connection, nothing fetched before the press, no retries by itself.
- Lookups go 3 s apart (`AppUpdates.PAUSE`).
- The WebView keeps its default user agent, and the download sends that same agent plus the WebView's cookies.
- The daily check keeps `User-Agent: FireFrame`.
- Never answer a check that needs a person (a checkbox, a puzzle, a block page), and never accept a consent dialog: fall back instead.

**What gets installed**
- Never install a file whose SHA-256, package, version code or signer doesn't match (see Task 2).
- An installed app's signer is the reference. For a fresh install it's APKMirror's page.
- If the signer can't be read: an update goes on (Android checks the signer itself), and a fresh install fails with "FireFrame can't check who signed the app."
- Each app needs its own press and Android's own OK. Nothing installs silently.

**Releases**
- No version bump in this work (it happens at release).
- Commit messages have no mention of AI or a co-author.
- **A TV stick only after the owner's go.** Before any step that needs a Fire TV stick (Task 5, Task 7 step 8,
  Task 9), ask the owner to get one online and free, naming the stick, what will be installed and about how long it
  takes, and wait for their yes. Meanwhile go on with the work that doesn't need it.
- **A download only after the owner's go.** Pinning a hash (Aurora Store in Task 6, TV Bro in Task 7) downloads a
  file: name it, its source and its size, and wait for a yes.

## Review Focus

These are the conditions most likely to break for an owner. Each one has a test or a TV check in the task that owns it.

1. **The owner presses Home or Back mid-download.**
   - Expected: the download stops, the partial file is deleted, the `:web` process ends, and the next press works (`UpdateStep` back at IDLE).
   - How: the cancel path calls `AppInstaller.step.ended(...)`, deletes `installs/` and unbinds the service (Task 4).
   - Check: Task 5, step 3, on the TV. `UpdateStep` itself is already covered by `Tests`.
2. **Android's install prompt opened from the overlay home screen on Fire OS 7.**
   - Expected: the prompt is visible, not covered by FireFrame's overlay.
   - Fix: `AppInstaller` calls `HomeService.pause(false)` before it starts the prompt, only when the job came from a `HomeService` context.
   - Check: Task 5, on a Fire OS 7 stick if one is at hand; otherwise noted as unchecked.
3. **APKMirror serves a Cloudflare or "checking your browser" page, or a page of another host.**
   - Expected: *Preparing…* waits up to the timeout, then the fallback (with *Auto*) or the reason (with *Built-in only*). Never a click on it.
   - Test: Task 1 (`ApkPage` rejects a block page and a page without the button or facts).
   - Check: the service's host check is Android-only, so Task 5 covers it on the TV.
4. **A bundle whose `.apkm` isn't a plain zip, or has no `base.apk`.**
   - Expected: "Android can't read this bundle." and the fallback. No crash.
   - Test: Task 2 (`ApkChecks.splits` returns an empty list without `base.apk`).
   - How: Task 4 maps a `ZipException` to the same reason.
5. **The guide's checklist when one of the four apps is installed while the guide is open, or all are unchecked.**
   - Expected: *Next* with nothing checked ends the guide. An app installed meanwhile isn't installed again: the queue drops installed packages when it starts.
   - Test: Task 7 (`UaAppsTests`).

---

### Task 1: Read APKMirror's variant page (plain Java)

**Files:**
- Create: `app/src/com/fireframe/home/ApkPage.java`
- Create: `test/com/fireframe/home/InstallTests.java`
- Modify: `test.sh` (add `$S/ApkPage.java` to the javac list)
- Modify: `test/com/fireframe/home/Tests.java`: add `InstallTests.run(); // One-step installs` after `UaWallpaperTests.run(); // Ukrainian wallpapers`
- Fixtures, already recorded on 2026-12-24: `test/apkmirror/kyivstar-1.14.3-variant.html` (plain APK) and `test/apkmirror/sweet-3.63.0-variant.html` (bundle)

**Interfaces:**
- Produces:
  - `final class ApkPage { static Facts read(String html) throws IOException; }`
  - `static final class Facts { final String pkg, version, sha256, certSha1, button; final long code, bytes; final boolean bundle; }`
    - `sha256` is the *file's* (or bundle's) hash, from the block after `file hashes</h4>`. It is not the certificate's.
    - `certSha1` is the SHA-1 after `APK certificate fingerprints</h4>`, or null if that block is missing.
    - `button` is the `href` of the `a` whose class contains `downloadButton`, with `&amp;` turned into `&`.
    - `bytes` is parsed from `(23,600,700 bytes)`.
    - `bundle` is true when the page says `APK bundle file hashes` (or the button says `Download APK Bundle`).
  - `read` throws `IOException("APKMirror's page looks different")` if the button, package, version code or file SHA-256 is missing, or if the button's href doesn't start with `/apk/` or contains `..`.

- [ ] **Step 1: Write the failing tests** in `InstallTests.java`, in the style of `AppUpdateTests`: `check(what, ok)` prefixes "Installs: ", `run()` calls each group, and `AppUpdateTests.file(name)` reads the fixtures.

```java
static void pages() throws Exception {
    ApkPage.Facts k = ApkPage.read(AppUpdateTests.file("kyivstar-1.14.3-variant.html"));
    check("package of the APK", k.pkg.equals("com.kyivstar.tv.androidtv"));
    check("version and code", k.version.equals("1.14.3") && k.code == 121);
    check("size", k.bytes == 23600700L);
    check("file hash, not the certificate's", k.sha256.equals("220d51fcb098d8b3a71c6c6482f72c55b62897f271276dca075e3e0ac68aa617"));
    check("certificate", "cf66c2d7a29391015c6efcc4b7fbbabe89b63ad9".equals(k.certSha1));
    check("button, unescaped", k.button.equals("/apk/kyivstar/kyivstar-tv-for-android-tv/kyivstar-tv-for-android-tv-1-14-3-release/kyivstar-tv-for-android-tv-1-14-3-android-apk-download/download/?key=0ecdcf4c0b44544b88f1823400ecfe1cc3608c30&forcebaseapk=true"));
    check("an APK isn't a bundle", !k.bundle);

    ApkPage.Facts s = ApkPage.read(AppUpdateTests.file("sweet-3.63.0-variant.html"));
    check("bundle", s.bundle && s.pkg.equals("tv.sweet.tvplayer") && s.code == 2252 && s.version.equals("3.63.0"));
    check("bundle hash", s.sha256.equals("4f43ce963855a64af700d7fb9870ea134ab3de5b081d85b0c18e3422e48a8881"));
    check("bundle certificate", "7a5625d30bea9aef751210435774daefd896018e".equals(s.certSha1));

    String page = AppUpdateTests.file("kyivstar-1.14.3-variant.html");
    check("no button: refused", fails(page.replace("downloadButton", "nothing")));
    check("no file hash: refused", fails(page.replace("APK file hashes", "x").replace("220d51fc", "zz")));
    check("a button out of /apk/: refused", fails(page.replace("href=\"/apk/kyivstar/kyivstar-tv-for-android-tv/kyivstar-tv-for-android-tv-1-14-3-release/kyivstar-tv-for-android-tv-1-14-3-android-apk-download/download/", "href=\"https://elsewhere.example/")));
    check("no certificate: read, but null", ApkPage.read(page.replace("APK certificate fingerprints", "x")).certSha1 == null);
    check("a block page: refused", fails("<html><title>Just a moment...</title></html>"));
}
```

  `fails(html)` is true if `ApkPage.read` throws an `IOException`.

- [ ] **Step 2: Run `sh test.sh`.** Expected: a compile error, since `ApkPage` isn't defined yet.
- [ ] **Step 3: Implement `ApkPage.read`** with `Pattern`s that tolerate whitespace (`\s*`):
  - Package: `Package:\s*([A-Za-z0-9._]+)`.
  - Version and code: `Version:\s*([^<(]+?)\s*\((\d{1,18})\)`.
  - Size: `\(([\d,]+) bytes\)`.
  - Hashes: search for `SHA-256:` only after the index of `file hashes</h4>`, and for the cert `SHA-1:` only between `certificate fingerprints</h4>` and `file hashes</h4>`. Take the first 64 or 40 hex characters after the label. Keep the values lowercase.
- [ ] **Step 4: Run `sh test.sh`.** Expected: `All checks passed`.
- [ ] **Step 5: Commit** `test.sh`, `Tests.java`, `InstallTests.java`, `ApkPage.java` and the two fixtures, with the message "Read the file's hash, signer and button from APKMirror's download page".

### Task 2: The checks and the bundle's parts (plain Java)

**Files:**
- Create: `app/src/com/fireframe/home/ApkChecks.java`
- Modify: `test.sh` (add `$S/ApkChecks.java`)
- Modify: `test/com/fireframe/home/InstallTests.java`

**Interfaces:**
- Consumes: `ApkPage.Facts` (Task 1).
- Produces:
  - `static String sha256(InputStream in) throws IOException` and `static String sha1(byte[] data)`: lowercase hex.
  - `static final class Found { final String pkg, sha256, certSha1; final long code; }`. `certSha1` is null if Android couldn't read it.
  - `static String problem(ApkPage.Facts page, String expectedPkg, long expectedCode, String installedCert, Found f)`: null if the file may be installed, else one of these constants (English, translated by the caller):
    - `WRONG_FILE = "The file isn't the one APKMirror lists."`
    - `OTHER_SIGNER = "The app is signed by someone else than the installed one."`
    - `CANT_CHECK = "FireFrame can't check who signed the app."`
  - `static String before(ApkPage.Facts page, String expectedPkg, long expectedCode, String installedCert)`: the same rules, with only what is known before the download: package and code on the page, and the page's signer against the installed one. Checking this first saves the download.
  - `static List<String> splits(List<String> entries, String[] abis)`: `base.apk` first, then every `split_*.apk`, leaving out ABI splits (`split_config.<abi>.apk` with abi in `armeabi`, `armeabi_v7a`, `arm64_v8a`, `x86`, `x86_64`) whose abi, with `_` read as `-`, isn't in `abis`. Returns an empty list if there's no `base.apk`.

**The rules for `problem`, in order:**
1. `!f.sha256.equalsIgnoreCase(page.sha256)` gives WRONG_FILE.
2. `!f.pkg.equals(expectedPkg)`, `f.code != expectedCode`, `!page.pkg.equals(expectedPkg)` or `page.code != expectedCode` gives WRONG_FILE.
3. For an update (`installedCert != null`):
   - `page.certSha1 != null && !page.certSha1.equalsIgnoreCase(installedCert)` gives OTHER_SIGNER.
   - `f.certSha1 != null && !f.certSha1.equalsIgnoreCase(installedCert)` gives OTHER_SIGNER.
   - Otherwise null (Android checks the signer itself).
4. For a fresh install:
   - `page.certSha1 == null || f.certSha1 == null` gives CANT_CHECK.
   - Different signers give OTHER_SIGNER.
   - Otherwise null.

- [ ] **Step 1: Write the failing tests** in `InstallTests.checks()` and `InstallTests.bundles()`, using the Kyivstar facts from Task 1:
  - `sha256` of the bytes `"abc"` (UTF-8) equals `ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad`.
  - The matching file, as an update with installed cert `cf66c2d7…ad9`: `problem` is null.
  - The matching file, as a fresh install: null.
  - Wrong hash, wrong package, code 120: WRONG_FILE.
  - An installed cert `0000…` (40 zeros): OTHER_SIGNER, from `before` too.
  - Fresh install with `f.certSha1 == null`: CANT_CHECK.
  - Update with `f.certSha1 == null`: null.
  - `splits(["icon.png", "split_config.xhdpi.apk", "split_config.arm64_v8a.apk", "base.apk", "split_config.armeabi_v7a.apk", "info.json"], {"armeabi-v7a", "armeabi"})` equals `["base.apk", "split_config.xhdpi.apk", "split_config.armeabi_v7a.apk"]`.
  - `splits(["info.json", "split_config.xhdpi.apk"], …)` is empty.
- [ ] **Step 2: Run `sh test.sh`.** Expected: a compile error, since `ApkChecks` doesn't exist yet.
- [ ] **Step 3: Implement `ApkChecks`** with `MessageDigest` (`SHA-256`, `SHA-1`).
- [ ] **Step 4: Run `sh test.sh`.** Expected: `All checks passed`.
- [ ] **Step 5: Commit** with the message "Check a downloaded app against APKMirror's page and the installed app".

### Task 3: The hidden APKMirror page in a process of its own

**Files:**
- Create: `app/src/com/fireframe/home/ApkPageService.java`
- Modify: `app/AndroidManifest.xml`. Inside `<application>`, after the `Updater` receiver, add `<service android:name="com.fireframe.home.ApkPageService" android:process=":web" android:exported="false" /> <!-- One-step installs -->`.

**Interfaces:**
- Consumes: `ApkPage.read` (Task 1), `AppUpdates.SITE`.
- Produces: a bound `Service` with a `Messenger`. The client's `msg.replyTo` gets the answers.
  - Requests:
    - `LOAD = 1`, with data `"page"`: the variant page's path, e.g. `Update.page`.
    - `PRESS = 2`: follow the button.
  - Answers:
    - `READY = 10`, with data `pkg, version, code, bytes, sha256, cert, bundle`: the `Facts` fields.
    - `FILE = 11`, with data `url, agent, cookies, referer, length`.
    - `FAILED = 12`, with data `"reason"`: one of the English texts below.

**What it does:**
- **On `LOAD`:**
  - It creates one `WebView` from the service's context, with JavaScript and DOM storage on and its default user agent. It isn't attached to a window.
  - It loads `https://www.apkmirror.com` + page.
  - After each `onPageFinished`, if the host is `www.apkmirror.com`, it reads `document.documentElement.outerHTML` with `evaluateJavascript` and tries `ApkPage.read`.
  - It retries every 1 s until 45 s have passed (`READY_TIMEOUT = 45000`), so a check that clears itself has time to.
  - It answers `READY` when the read succeeds. Otherwise, or on another host or `onReceivedError` for the main frame, it answers `FAILED "APKMirror's page didn't open."`.
- **On `PRESS`:**
  - `loadUrl("https://www.apkmirror.com" + facts.button)`. The `DownloadListener` answers `FILE`: the url, the user agent, `CookieManager.getInstance().getCookie(url)`, the current page's URL as referer, and the content length.
  - With no download within 30 s (`FILE_TIMEOUT = 30000`), it answers `FAILED "APKMirror didn't start the download."`.
  - A page that asks for anything (`onJsAlert`, `onJsConfirm`, a consent dialog) is never answered: the timeout runs out.
- **On `onUnbind`:** `webView.destroy()`, `stopSelf()`, then `android.os.Process.killProcess(android.os.Process.myPid())`, so the `:web` process doesn't stay.

- [ ] **Step 1: Implement `ApkPageService`** as above, with the constants named as given. Android-only, so there's no `test.sh` test; Task 5 checks it on the TV.
- [ ] **Step 2: Run `sh build.sh`.** Expected: `Built out/fireframe.apk`. Then run `sh check-fork.sh`. Expected: `The fork's identity is in order.`
- [ ] **Step 3: Commit** with the message "Load APKMirror's download page hidden, in a process of its own".

### Task 4: Download, check and install: the install screen

**Files:**
- Create: `app/src/com/fireframe/home/AppInstaller.java` (download, session, the installer's answer)
- Create: `app/src/com/fireframe/home/InstallScreen.java` (the layer and the queue it works through)
- Create: `app/src/com/fireframe/home/InstallWays.java` (plain Java: the setting's values, the queue's entries, Aurora's pin; Aurora's fields stay empty until Task 6)
- Modify: `app/AndroidManifest.xml`. After the line from Task 3, add `<receiver android:name="com.fireframe.home.AppInstaller" android:exported="false" /> <!-- One-step installs -->`.
- Modify: `test.sh` (add `$S/InstallWays.java`), `InstallTests.java`, `AppUpdateTexts.java`, `Uk.java`
- Modify: `app/src/com/fireframe/home/AppUpdates.java`:
  - make `read(String)` package-private;
  - rename `choose`'s body to `static void downloader(HomeScreen s, String pkg, ApkMirror.Update u, String page)` (today's behaviour, unchanged);
  - make `choose` call `AppInstalls.update(s, a)` (Task 6). Until Task 6 lands, `choose` calls `InstallScreen.open(s, entries, true)`.

**Interfaces:**
- Consumes: `ApkPageService` messages (Task 3), `ApkPage.Facts`, `ApkChecks` (Task 2), `UpdateStep`, `AppUpdates.read`, `AppUpdates.PAUSE`, `ApkMirror` (`findPage`, `newest`).
- Produces:
  - `InstallWays.Entry { final String pkg, name, version, page, sha256; final long code; final boolean bundle; }`, made with `new Entry(pkg, name, version, page, code, bundle, sha256)`. `version` and `code` are the version to install (empty and 0 until a fresh app is looked up). `sha256` is the pinned hash of a direct file (Aurora Store, TV Bro), empty for APKMirror.
  - `boolean Entry.direct()`: `page != null && page.startsWith("https://")`.
    - `page` is null when it isn't known yet (a fresh app: it's looked up), or a full `https://` URL for a direct file (Aurora Store, TV Bro).
  - `static String InstallWays.encode(List<Entry>)` and `static List<Entry> InstallWays.decode(String)`:
    - one entry per line, fields split by `|`;
    - `|` and newlines in a name become `/`;
    - an empty or broken line is skipped.
  - `static void InstallScreen.open(HomeScreen s, List<InstallWays.Entry> queue, boolean fallback)`: opens the layer for the first entry. `fallback` false is *Built-in only*.
  - `static void AppInstaller.download(String url, String agent, String cookies, String referer, File to, Progress p) throws IOException`, with `interface Progress { void at(long done, long total); }`.
  - `static void AppInstaller.install(Context c, String pkg, List<File> apks, boolean fromOverlay, Answer a)`, with `interface Answer { void prompt(); void installed(); void failed(String reason); }`, called on the main thread.
  - `static final UpdateStep AppInstaller.step = new UpdateStep();`: one install at a time, separate from `Updater.step`.

**The screen:**
- A layer like the setup guide's: `GlassView(s, 0, 0xE6000000)` and `s.style`, opened with `s.openLayer`. A `View.OnAttachStateChangeListener` on the layer cancels everything when it's removed (Back, Home, `closeLayer`).
- Lines:
  - the app's name (56 px, semibold);
  - `"<installed> → <new>  ·  %s MB  ·  from APKMirror"`, or `"<new>  ·  …"` for a fresh app (32 px);
  - the button (a `s.focusTile`);
  - a status line under it.
- **States and button texts:**
  - *Looking for the apps…*: while entries without `page` are looked up, on one background thread with one `ApkMirror(AppUpdates::read, () -> SystemClock.sleep(AppUpdates.PAUSE), Build.SUPPORTED_ABIS, Build.VERSION.SDK_INT, densityDpi)` for the whole queue. The lookup is `findPage(pkg)`, then `newest(page, "0", 0, null)`.
    - An app APKMirror doesn't have shows "APKMirror doesn't have it."
    - If APKMirror can't be reached, the screen shows "Couldn't reach APKMirror."
    - In both cases the button becomes *Next* (or *Finish* on the last entry), which moves on.
  - *Preparing…*: the service binds and `LOAD` is sent. The button is disabled.
  - *Download*: after `READY`, and after `ApkChecks.before(...)` passed. The installed signer comes from `GET_SIGNATURES`, SHA-1 of `signatures[0].toByteArray()`; null if the app isn't installed.
  - *Downloading…* with `"%s / %s MB"`: after the press. `FILE` is downloaded to `getCacheDir()/installs/<pkg>.apk` or `.apkm`.
  - *Checking the file…*: SHA-256, then for a bundle `ZipFile` and `ApkChecks.splits`, extracting the chosen entries to `installs/<pkg>/`. Then `getPackageArchiveInfo` of the APK or `base.apk`: `GET_SIGNING_CERTIFICATES` on API 28+, else `GET_SIGNATURES`. Then `ApkChecks.problem`.
  - *Confirm on the TV*: after the session commit.
  - *Installed*: after success; then the next entry after 1.5 s, or the layer closes after the last one.
- **On any failure:** the status line shows the reason (`L.t`).
  - With `fallback` true, the button becomes *Use Downloader*, which calls `AppUpdates.downloader(s, pkg, update, page)` and moves the queue on.
  - With `fallback` false, the button becomes *Next* or *Finish*.
- **Failure reasons beyond Tasks 2 and 3** (English, exact):
  - "The download broke off." (an HTTP status other than 200, a short read, or an `IOException`)
  - "Not enough space on the TV." (the length exceeds `getCacheDir().getUsableSpace()`)
  - "Android can't read this bundle." (a `ZipException`, or `splits` is empty)
  - "Android didn't install it: %s" (the installer's status message)
- **Downloading:**
  - One `HttpURLConnection` with `User-Agent`, `Cookie` and `Referer` from `FILE`; connect timeout 15 s, read timeout 30 s.
  - At most `MOST_FILE = 500L * 1024 * 1024` bytes. Redirects are followed only to `https`.
  - No `Range` requests and no retries.
- **Installing:**
  - Like `Updater.install`: `MODE_FULL_INSTALL`, `setAppPackageName(pkg)`, one `openWrite` per file (named as in the bundle, or `base.apk`), `fsync`.
  - Commit with `PendingIntent.getBroadcast(c, id, new Intent(c, AppInstaller.class).addFlags(FLAG_RECEIVER_FOREGROUND), FLAG_UPDATE_CURRENT | (SDK >= 31 ? FLAG_MUTABLE : 0))`.
  - `onReceive` handles `STATUS_PENDING_USER_ACTION` like `Updater.onReceive`. Before `startActivity`, it calls `HomeService.pause(false)` if the job is `fromOverlay` (Review Focus 2).
  - The receiver finds its screen through a static `WeakReference<Answer>`.
- **A direct entry** (`direct()`): no service, no lookup. The line is `"<version>  ·  from its developers"`, and the
  press downloads `page` with `User-Agent: FireFrame` and no cookies. Its checks: SHA-256 equals `sha256`, and the
  archive's package equals `pkg`; no signer check, the pin is the check. On failure with `fallback`, *Use Downloader*
  calls `Downloader.open(c, page)`.
- **Cleanup:** `installs/` is deleted when the screen opens, after each install's answer, and on cancel.

- [ ] **Step 1: Write the failing tests** in `InstallTests.queue()`:
  - Encoding three entries (an update, a fresh app with `page == null`, a direct file with a `sha256`), then decoding them, gives the same fields; only the third is `direct()`.
  - A name `"A|B\nC"` comes back as `"A/B/C"`.
  - `decode("garbage\n\n")` is empty.
- [ ] **Step 2: Run `sh test.sh`.** Expected: a compile error, since `InstallWays` doesn't exist yet.
- [ ] **Step 3: Implement `InstallWays`** (the queue part), `AppInstaller` and `InstallScreen` as above. Wire `AppUpdates.choose` to `InstallScreen.open(s, single entry from checks.update(a), true)`.
- [ ] **Step 4: Add the texts** in this task, with German in `AppUpdateTexts.DE` and Ukrainian in `Uk.java`:

| English | German | Ukrainian |
| --- | --- | --- |
| Looking for the apps… | Apps werden gesucht… | Пошук застосунків… |
| Preparing… | Wird vorbereitet… | Підготовка… |
| Download | Herunterladen | Завантажити |
| Checking the file… | Datei wird geprüft… | Перевірка файлу… |
| Installed | Installiert | Встановлено |
| Use Downloader | Downloader verwenden | Через Downloader |
| from APKMirror | von APKMirror | з APKMirror |
| %s MB | %s MB | %s МБ |
| %s / %s MB | %s / %s MB | %s / %s МБ |
| APKMirror's page didn't open. | Die Seite von APKMirror ging nicht auf. | Сторінка APKMirror не відкрилася. |
| APKMirror didn't start the download. | APKMirror hat den Download nicht gestartet. | APKMirror не почав завантаження. |
| APKMirror doesn't have it. | APKMirror hat es nicht. | На APKMirror його немає. |
| Couldn't reach APKMirror. | APKMirror war nicht erreichbar. | Не вдалося зв’язатися з APKMirror. |
| The download broke off. | Der Download brach ab. | Завантаження перервалося. |
| Not enough space on the TV. | Nicht genug Platz auf dem Fernseher. | Недостатньо місця на телевізорі. |
| The file isn't the one APKMirror lists. | Die Datei ist nicht die, die APKMirror angibt. | Файл не той, що вказано на APKMirror. |
| The app is signed by someone else than the installed one. | Die App ist von jemand anderem signiert als die installierte. | Застосунок підписав не той, хто підписав встановлений. |
| FireFrame can't check who signed the app. | FireFrame kann nicht prüfen, wer die App signiert hat. | FireFrame не може перевірити, хто підписав застосунок. |
| Android can't read this bundle. | Android kann dieses Paket nicht lesen. | Android не може прочитати цей пакет. |
| Android didn't install it: %s | Android hat es nicht installiert: %s | Android не встановив його: %s |

  `ApkChecks`' constants are only passed to `L.t` as variables, so `Tests`' scan doesn't see them. Add explicit `Tests.translated(text, "ApkChecks.java")` calls for its three constants and the service's two reasons in `InstallTests.texts()`.
- [ ] **Step 5: Run `sh test.sh`, then `sh build.sh`, then `sh check-fork.sh`.** Expected: `All checks passed`, then `Built out/fireframe.apk`, then `The fork's identity is in order.`
- [ ] **Step 6: Commit** with the message "Install an app update from FireFrame's own screen, with Downloader as the fallback".

### Task 5: Gate — the test build on the 4K Plus (owner)

This one is the owner's check, not code. **Ask the owner for an online, free 4K Plus first** and wait for their yes. It decides whether B2 goes on (design, "Calls on the reviewer's questions", 1).

- [ ] **Step 1:** Build with `sh build.sh` and install with `sh fireframe.sh install` on the Fire TV Stick 4K Plus (Fire OS 8).
- [ ] **Step 2:** With an older SWEET.TV (a bundle) and an older Kyivstar TV (an APK) installed, run the daily check, then choose each update from the gear menu.
  - Note whether *Preparing…* ends in *Download*.
  - Note whether the press gets the file, whether the checks pass, whether Android's prompt shows, and whether the app is updated.
- [ ] **Step 3:** Press Home mid-download, then choose the update again.
  - Expected: it starts afresh.
  - Check that the `:web` process is gone: `adb shell ps | grep fireframe` shows no `:web` line a few seconds after the screen closed.
  - Check FireFrame's memory with the method in `docs/measurements`. Expected: it's no higher than before the screen opened.
- [ ] **Step 4:** Check whether the download link works a second time. Log the `FILE` url, and note whether the download that follows gets HTTP 200.
  - If APKMirror refuses a second fetch (403 or a page), switch the download to the WebView's own request (`shouldInterceptRequest` on the `download.php` URL, streaming its response to the file) before going on (design, call 5).
- [ ] **Step 5:** Record the results in `docs/CONTRIBUTING.md` under *Checked on a real TV*.
  - **If B2 doesn't work** (the page or the download fails in the hidden WebView, or Android refuses the bundle): stop and bring it back to the owner. Tasks 6 to 8 still go on with *Use Downloader* as the only way (the screen's lookup and the Downloader button).
- [ ] **Step 6: Commit** the notes, with the message "Note how one-step installs worked on the 4K Plus".

### Task 6: The App installs setting, and Aurora Store

**Files:**
- Create: `app/src/com/fireframe/home/AppInstalls.java` (Android: routing, the Aurora handover, the queue that waits for the home screen)
- Modify: `InstallWays.java`, `InstallTests.java`, `AppUpdateTexts.java`, `Uk.java`, `AppUpdates.java`
- Modify: `app/src/com/fireframe/home/SettingsPages.java`. At the end of `UPDATE_SETTINGS`, after the `app_updates` line, add `new Setting("app_installs", "App installs", "auto", InstallWays.VALUES, InstallWays.SHOWN), // App installs`.

**Interfaces:**
- Consumes: `InstallScreen.open` (Task 4), `AppUpdates.downloader` (Task 4), `Downloader.open`, `AppUpdates.notes`.
- Produces:
  - `InstallWays.KEY = "app_installs"`, `DEF = "auto"`, `VALUES = {"auto", "builtin", "downloader", "aurora"}`, `SHOWN = {"Auto", "Built-in only", "Downloader", "Aurora Store"}`.
    - The label is *Built-in only*, not *Built-in*, because `"Built-in"` is already the wallpaper source, translated as plural pictures. This is the designer's call.
  - `InstallWays.way(String stored)`: `stored` if it's one of `VALUES`, else `DEF`.
  - `InstallWays.AURORA_PKG = "com.aurora.store"`, `AURORA_VERSION = "4.8.6"`, `AURORA_APK = "https://gitlab.com/AuroraOSS/AuroraStore/uploads/551ebd2299b8146144a3a3907c46c0ee/AuroraStore-4.8.6.apk"`, and `AURORA_SHA256`: see step 1.
  - `static void AppInstalls.update(HomeScreen s, AppCheck.App a)`: for one update, from the gear menu or *Settings > Updates > Apps*.
  - `static void AppInstalls.installAll(HomeScreen s, List<InstallWays.Entry> apps)`: for the guide.
  - `static void AppInstalls.resume(HomeScreen s)`: called from `AppUpdates.check` once the home screen shows and `s.layers.isEmpty()`. It opens the next entry of the queue that's kept in `AppUpdates.notes` under `"queue"`.

**Ways:**

| Way | `update` / `installAll` |
| --- | --- |
| `auto` | `InstallScreen.open(s, apps, true)` |
| `builtin` | `InstallScreen.open(s, apps, false)` |
| `downloader` | One app: `AppUpdates.downloader(...)` as today. Several: `InstallScreen` with *Open in Downloader* as the only button. Pressing it stores the rest of the queue under `"queue"` and opens Downloader; `resume` brings up the next one. |
| any | A `direct()` entry (TV Bro from the guide) goes to `InstallScreen` with `auto` and `builtin` as in those rows, and with `aurora` as with `auto`; with `downloader` it's `Downloader.open(c, page)`. |
| `aurora` | If `AURORA_PKG` is installed: `ACTION_VIEW market://details?id=<pkg>`, `setPackage(AURORA_PKG)`, `FLAG_ACTIVITY_NEW_TASK`, one app at a time through `"queue"` and `resume`, as with Downloader. The screen's button is *Open in Aurora Store*. If Aurora isn't installed: put `new Entry(AURORA_PKG, "Aurora Store", AURORA_VERSION, AURORA_APK, 0, false, AURORA_SHA256)` at the head of the queue. |

- **Aurora's own entry:** a direct entry (Task 4), with "FireFrame installs apps through Aurora Store, so it comes first." as its text.
- **Back on any screen:** clears `"queue"`.

- [ ] **Step 1: Pin Aurora's hash.** This is a download, so ask the owner first, naming the file (`AuroraStore-4.8.6.apk`), the source (GitLab, the URL above) and the size as reported by a HEAD request.
  - With the owner's OK, download it to the scratchpad, compute `sha256sum`, and write the hash into `AURORA_SHA256`.
  - Check that the file is `com.aurora.store` version 4.8.6, its minSdk ≤ 25, and that it's signed by the developers' key: `apksigner verify --print-certs` shows the same certificate as the 4.8.5 release, not F-Droid's.
  - If any of these fails, stop and tell the owner.
- [ ] **Step 2: Write the failing tests** in `InstallTests.ways()`:
  - `InstallWays.way(null)`, `way("")` and `way("nonsense")` give `"auto"`; `way("aurora")` gives `"aurora"`.
  - `VALUES.length == SHOWN.length`.
  - Each of `SHOWN` and of this task's new texts passes `Tests.translated(text, "InstallWays.java")`.
  - `AURORA_SHA256.matches("[0-9a-f]{64}")`.
- [ ] **Step 3: Run `sh test.sh`.** Expected: FAIL, on missing symbols or translations.
- [ ] **Step 4: Implement `AppInstalls`** and the rest of `InstallWays`.
  - Change `AppUpdates.choose` to call `AppInstalls.update(s, a)`.
  - Add `AppInstalls.resume(s);` in `AppUpdates.check` after `remind(s)`. This is a fork file, so the call needs no marker.
- [ ] **Step 5: Add the texts:**

| English | German | Ukrainian |
| --- | --- | --- |
| App installs | App-Installation | Встановлення застосунків |
| Built-in only | Nur eingebaut | Лише вбудоване |
| Downloader | Downloader | Downloader |
| Aurora Store | Aurora Store | Aurora Store |
| Open in Downloader | In Downloader öffnen | Відкрити в Downloader |
| Open in Aurora Store | In Aurora Store öffnen | Відкрити в Aurora Store |
| from its developers | von den Entwicklern | від розробників |
| FireFrame installs apps through Aurora Store, so it comes first. | FireFrame installiert Apps über Aurora Store, deshalb kommt es zuerst. | FireFrame встановлює застосунки через Aurora Store, тож спершу потрібен він. |

- [ ] **Step 6: Add the hook check.** In `check-fork.sh`, add a function `installs()` like `wallpapers()`, with the message "…for one-step installs…", and check:
  - `SettingsPages.java` has `new Setting("app_installs", "App installs", "auto", InstallWays.VALUES, InstallWays.SHOWN),`;
  - `AndroidManifest.xml` has `com.fireframe.home.ApkPageService` and `com.fireframe.home.AppInstaller`. The path for these two is `app/AndroidManifest.xml`, so `installs` takes the full path.
- [ ] **Step 7: Run `sh test.sh`, `sh build.sh` and `sh check-fork.sh`.** Expected: all three pass, as in Task 4.
- [ ] **Step 8: Commit** with the message "Choose how apps are installed: built-in, Downloader, or Aurora Store".

### Task 7: The Ukrainian apps step in the setup guide

**Files:**
- Create: `app/src/com/fireframe/home/UaApps.java` (plain Java: the four apps, what's missing, what's checked)
- Create: `app/src/com/fireframe/home/UaAppsStep.java` (Android: the checklist in the guide)
- Create: `test/com/fireframe/home/UaAppsTests.java`
- Modify: `test.sh` (add `$S/UaApps.java`), `Tests.java` (`UaAppsTests.run(); // Ukrainian apps`), `AppUpdateTexts.java`, `Uk.java`, `check-fork.sh`
- Modify: `app/src/com/fireframe/home/Welcome.java`, with four marked lines (`// Ukrainian apps`). Nothing else in it changes, and `STEPS` stays as it is.
  1. In `show()`, right after `content.removeAllViews();` and before `final Step st = STEPS[index];` (`index == STEPS.length` would be out of bounds there): `if (UaAppsStep.show(this)) return; // Ukrainian apps`.
  2. Replace `count.setText((index + 1) + " / " + STEPS.length);` with `count.setText((index + 1) + " / " + (STEPS.length + UaAppsStep.extra(this))); // Ukrainian apps`.
  3. Replace `label.setText(L.t(st.labels[i]));` with `label.setText(L.t(UaAppsStep.label(this, value, st.labels[i]))); // Ukrainian apps`.
  4. First line of `choose(...)`: `if (UaAppsStep.next(this, value)) return; // Ukrainian apps`.

**Interfaces:**
- Consumes: `Welcome`'s fields `s`, `content`, `index`, `STEPS`, and `AppInstalls.installAll` (Task 6).
- Produces:
  - `UaApps.PKGS = {"com.megogo.application", "com.kyivstar.tv.androidtv", "tv.sweet.tvplayer", PaymentHints.TV_BRO}` and `UaApps.NAMES = {"MEGOGO", "Kyivstar TV", "SWEET.TV", "TV Bro"}`.
  - `UaApps.TV_BRO_VERSION = "3.2.0"` (the version in `PaymentHints.TV_BRO_APK`) and `UaApps.TV_BRO_SHA256`: see step 1.
  - `static InstallWays.Entry UaApps.entry(String pkg)`: TV Bro gives `new Entry(PaymentHints.TV_BRO, "TV Bro", TV_BRO_VERSION, PaymentHints.TV_BRO_APK, 0, false, TV_BRO_SHA256)`; the others `new Entry(pkg, name, "", null, 0, false, "")`.
  - `static List<String> UaApps.missing(Set<String> installed)`, in that order.
  - `static List<String> UaApps.toInstall(List<String> missing, Set<String> unchecked, Set<String> installedNow)`: the checked ones that still aren't installed, in order.
  - `UaAppsStep.show(Welcome w)`: true and draws the step when `w.index == Welcome.STEPS.length`.
  - `UaAppsStep.extra(Welcome w)`: 1 if anything is missing, else 0.
  - `UaAppsStep.label(Welcome w, String value, String label)`: `"Next"` for `value` `"done"` when something is missing, else `label`.
  - `UaAppsStep.next(Welcome w, String value)`: for `"done"` with something missing, does `w.index++; w.show();` and returns true; otherwise returns false.
  - "Installed" means `PackageManager.getPackageInfo` succeeds.

**The step** (the design's sketch):
- Title "Ukrainian apps".
- Text "Uncheck the ones you don't want, then press Next. Each one is installed after your OK on the TV."
- One `s.focusTile(24, 1.02f)` row per app, 1100 × 84 px: on the left a 36 px box (`GradientDrawable`, 3 px white stroke, filled white when checked), then the name.
  - An installed app has no box. It shows "Installed" on the right, and its row isn't focusable.
- OK on a row checks or unchecks it. Up and Down move between the rows and the *Next* tile under them (`s.focusTile(28, 1.04f)`, labelled with the existing "Next"). Focus starts on the first missing app.
- Hint "OK Check or uncheck  ·  Back Leave the guide". The count shows `12 / 12`.
- *Next*:
  - closes the guide (`s.closeLayer()`);
  - if `UaApps.toInstall` isn't empty, calls `AppInstalls.installAll(s, entries)` with `UaApps.entry(pkg)` for each app.
  - With nothing to install, it only closes the guide.

- [ ] **Step 1: Pin TV Bro's hash.** Ask the owner first (Global Constraints), naming `tvbro-3.2.0-generic-geckoExcluded.apk`, GitHub and its size. With a yes, download it to the scratchpad, compute `sha256sum`, write it into `TV_BRO_SHA256`, and check with `aapt2 dump badging` that it's `com.phlox.tvwebbrowser` 3.2.0.
- [ ] **Step 2: Write the failing tests** in `UaAppsTests`:
  - The first three of `UaApps.PKGS` equal the first three of `check-fork.sh`'s `DOCK`; the fourth is `PaymentHints.TV_BRO`.
  - `UaApps.entry(PaymentHints.TV_BRO).direct()` and its `sha256` matches `[0-9a-f]{64}`; `UaApps.entry("tv.sweet.tvplayer")` isn't direct and has `page == null`.
  - `missing({"tv.sweet.tvplayer"})` equals `["com.megogo.application", "com.kyivstar.tv.androidtv", "com.phlox.tvwebbrowser"]`.
  - `missing` of all four is empty.
  - `toInstall(missing, {"com.megogo.application"}, {})` equals `["com.kyivstar.tv.androidtv"]`.
  - `toInstall(missing, {}, {"com.kyivstar.tv.androidtv"})` equals `["com.megogo.application"]` (Review Focus 5).
  - `toInstall(missing, all, {})` is empty.
  - The new texts are translated: `Tests.translated(text, "UaAppsStep.java")`.
- [ ] **Step 3: Run `sh test.sh`.** Expected: FAIL (`UaApps` is missing).
- [ ] **Step 4: Implement `UaApps`, `UaAppsStep` and the four Welcome hooks.**
- [ ] **Step 5: Add the texts:**

| English | German | Ukrainian |
| --- | --- | --- |
| Ukrainian apps | Ukrainische Apps | Українські застосунки |
| Uncheck the ones you don't want, then press Next. Each one is installed after your OK on the TV. | Entferne den Haken bei denen, die du nicht willst, und drücke dann Weiter. Jede wird erst nach deinem OK am Fernseher installiert. | Зніміть позначку з тих, які вам не потрібні, і натисніть «Далі». Кожен буде встановлено лише після вашого OK на телевізорі. |
| OK Check or uncheck  ·  Back Leave the guide | OK Haken setzen oder entfernen  ·  Zurück Assistent verlassen | OK Позначити або зняти  ·  Назад Вийти з майстра |

- [ ] **Step 6: Add the hook check.** In `check-fork.sh`, with a function `uaapps()` like `wallpapers()`, check that `Welcome.java` has each of the four lines once:
  - `if (UaAppsStep.show(this)) return;`
  - `count.setText((index + 1) + " / " + (STEPS.length + UaAppsStep.extra(this)));`
  - `label.setText(L.t(UaAppsStep.label(this, value, st.labels[i])));`
  - `if (UaAppsStep.next(this, value)) return;`
- [ ] **Step 7: Run `sh test.sh`, `sh build.sh` and `sh check-fork.sh`.** Expected: all three pass.
- [ ] **Step 8: Check on the TV, after the owner's go** (ask for the stick first). Run `adb shell pm clear` on FireFrame (a fresh install), with SWEET.TV installed and MEGOGO, Kyivstar TV and TV Bro missing.
  - Expected: the ads step says *Next*, the checklist shows three checked apps and SWEET.TV as *Installed*, and *Next* installs them one after another, TV Bro from its GitHub release.
  - Then again with both unchecked. Expected: *Next* ends the guide.
- [ ] **Step 9: Commit** with the message "Offer the missing Ukrainian apps and TV Bro at the end of the setup guide".

### Task 8: Documentation

**Files:**
- Modify: `docs/CONTRIBUTING.md`, `README.md`, the header comments of `ApkMirror.java` and `Downloader.java`

- [ ] **Step 1: Update `docs/CONTRIBUTING.md`.**
  - *App updates*:
    - Add the new files to the table: `ApkPage`, `ApkChecks`, `ApkPageService`, `AppInstaller`, `InstallScreen`, `InstallWays`, `AppInstalls`.
    - Add the hook lines of Tasks 1, 3, 4 and 6 to the hook table, with their places.
    - Replace the paragraph "The rules of APKMirror allow reading its pages… So FireFrame only opens the page. Keep it that way…" with the request rules from Global Constraints: one load per screen, one download per press, one connection, 3 s between lookups, the WebView's own user agent, and nothing that answers a check or a dialog. Also say that the file is installed only after the checks of Task 2.
  - *Installing apps*: say that updates and the guide's apps go through the install screen and the *App installs* setting; that TV Bro still goes through Downloader; and that Aurora Store 4.8.6 is pinned with its hash.
  - New section *Ukrainian apps in the setup guide*: the files, and the four `Welcome.java` hooks in a table like the wallpapers'.
- [ ] **Step 2: Update the README.** Describe *Settings > Updates > App installs* with its four choices, and the guide's Ukrainian apps step.
- [ ] **Step 3: Update the header comments** of `ApkMirror.java` and `Downloader.java`, so they no longer say FireFrame never downloads and that Downloader is the one way.
- [ ] **Step 4: Run `sh test.sh` and `sh check-fork.sh`.** Expected: both pass.
- [ ] **Step 5: Commit** with the message "Describe one-step installs, the App installs setting and the Ukrainian apps step".

### Task 9: Aurora Store check on the 4K Plus (last action item, owner)

**Ask the owner for an online, free 4K Plus first**, and wait for their yes.

- [ ] **Step 1:** Without Aurora Store installed, set *Settings > Updates > App installs* to *Aurora Store*. Choose an update.
  - Expected: FireFrame offers Aurora Store 4.8.6 "from its developers", installs it after Android's OK, then opens the app's page in Aurora.
- [ ] **Step 2:** Sign in anonymously in Aurora.
  - Note whether the remote reaches every control.
  - Note whether Aurora finds MEGOGO, Kyivstar TV and SWEET.TV in their Android TV editions in Ukraine, which versions it offers against APKMirror's, and whether it installs them.
- [ ] **Step 3:** Run the guide's Ukrainian apps step with *Aurora Store* set. Expected: one Aurora page per checked app, the next one after returning to the home screen.
- [ ] **Step 4:** Write the results into `docs/CONTRIBUTING.md` under *Checked on a real TV*, and into the README's description of the setting.
- [ ] **Step 5: Commit** with the message "Note how Aurora Store worked on the 4K Plus".
