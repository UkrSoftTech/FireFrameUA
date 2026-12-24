package com.fireframe.home;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

// Checks for one-step installs: what APKMirror's download page says, and what is made of it.
final class InstallTests {
    static void check(String what, boolean ok) {
        Tests.check("Installs: " + what, ok);
    }

    static void run() throws Exception {
        pages();
        checks();
        bundles();
        queue();
        texts();
        ways();
    }

    // ---- APKMirror's download page ----

    static final String KYIVSTAR_BUTTON = "/apk/kyivstar/kyivstar-tv-for-android-tv/kyivstar-tv-for-android-tv-1-14-3-release/"
            + "kyivstar-tv-for-android-tv-1-14-3-android-apk-download/download/?key=0ecdcf4c0b44544b88f1823400ecfe1cc3608c30&forcebaseapk=true";

    static void pages() throws Exception {
        ApkPage.Facts k = ApkPage.read(AppUpdateTests.file("kyivstar-1.14.3-variant.html"));
        check("package of the APK", k.pkg.equals("com.kyivstar.tv.androidtv"));
        check("version and code", k.version.equals("1.14.3") && k.code == 121);
        check("size", k.bytes == 23600700L);
        check("file hash, not the certificate's", k.sha256.equals("220d51fcb098d8b3a71c6c6482f72c55b62897f271276dca075e3e0ac68aa617"));
        check("certificate", "cf66c2d7a29391015c6efcc4b7fbbabe89b63ad9".equals(k.certSha1));
        check("button, unescaped", k.button.equals(KYIVSTAR_BUTTON));
        check("an APK isn't a bundle", !k.bundle);

        ApkPage.Facts s = ApkPage.read(AppUpdateTests.file("sweet-3.63.0-variant.html"));
        check("bundle", s.bundle && s.pkg.equals("tv.sweet.tvplayer") && s.code == 2252 && s.version.equals("3.63.0"));
        check("bundle hash", s.sha256.equals("4f43ce963855a64af700d7fb9870ea134ab3de5b081d85b0c18e3422e48a8881"));
        check("bundle certificate", "7a5625d30bea9aef751210435774daefd896018e".equals(s.certSha1));
        check("bundle size", s.bytes == 37267377L);

        String page = AppUpdateTests.file("kyivstar-1.14.3-variant.html");
        check("no button: refused", fails(page.replace("downloadButton", "nothing")));
        check("no file hash: refused", fails(page.replace("APK file hashes", "x").replace("220d51fc", "zz")));
        check("no package: refused", fails(page.replace("Package: com.kyivstar.tv.androidtv", "")));
        check("a button out of /apk/: refused", fails(page.replace(
                "href=\"/apk/kyivstar/kyivstar-tv-for-android-tv/kyivstar-tv-for-android-tv-1-14-3-release/kyivstar-tv-for-android-tv-1-14-3-android-apk-download/download/",
                "href=\"https://elsewhere.example/")));
        check("a button with ..: refused", fails(page.replace("/download/?key=", "/../download/?key=")));
        check("no certificate: read, but null", ApkPage.read(page.replace("APK certificate fingerprints", "x")).certSha1 == null);
        check("a block page: refused", fails("<html><title>Just a moment...</title></html>"));
        check("the page's file link is caught", ApkPage.isFile("https://www.apkmirror.com/wp-content/themes/APKMirror/download.php?id=6365174&key=d955&forcebaseapk=true"));
        check("other links aren't", !ApkPage.isFile("https://www.apkmirror.com/apk/kyivstar/x/download/?key=1")
                && !ApkPage.isFile("http://www.apkmirror.com/wp-content/themes/APKMirror/download.php?id=1")
                && !ApkPage.isFile("https://elsewhere.example/wp-content/themes/APKMirror/download.php?id=1")
                && !ApkPage.isFile("https://www.apkmirror.com.example/wp-content/themes/APKMirror/download.php?id=1"));
    }

    // ---- The checks ----

    static final String KYIVSTAR_CERT = "cf66c2d7a29391015c6efcc4b7fbbabe89b63ad9";
    static final String KYIVSTAR_FILE = "220d51fcb098d8b3a71c6c6482f72c55b62897f271276dca075e3e0ac68aa617";
    static final String ZEROS = "0000000000000000000000000000000000000000";

    static void checks() throws Exception {
        check("sha256 of abc", ApkChecks.sha256(new ByteArrayInputStream("abc".getBytes(StandardCharsets.UTF_8)))
                .equals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad"));
        check("sha1 of abc", ApkChecks.sha1("abc".getBytes(StandardCharsets.UTF_8)).equals("a9993e364706816aba3e25717850c26c9cd0d89d"));
        ApkPage.Facts page = ApkPage.read(AppUpdateTests.file("kyivstar-1.14.3-variant.html"));
        String pkg = "com.kyivstar.tv.androidtv";
        ApkChecks.Found right = new ApkChecks.Found(pkg, 121, KYIVSTAR_FILE.toUpperCase(), KYIVSTAR_CERT);
        check("the right file, as an update", ApkChecks.problem(page, pkg, 121, KYIVSTAR_CERT, right) == null);
        check("the right file, as a fresh install", ApkChecks.problem(page, pkg, 121, null, right) == null);
        check("before: the right page", ApkChecks.before(page, pkg, 121, KYIVSTAR_CERT) == null && ApkChecks.before(page, pkg, 121, null) == null);
        check("another hash", ApkChecks.WRONG_FILE.equals(ApkChecks.problem(page, pkg, 121, null,
                new ApkChecks.Found(pkg, 121, KYIVSTAR_FILE.replace('2', '3'), KYIVSTAR_CERT))));
        check("another package in the file", ApkChecks.WRONG_FILE.equals(ApkChecks.problem(page, pkg, 121, null,
                new ApkChecks.Found("com.other", 121, KYIVSTAR_FILE, KYIVSTAR_CERT))));
        check("another code in the file", ApkChecks.WRONG_FILE.equals(ApkChecks.problem(page, pkg, 121, null,
                new ApkChecks.Found(pkg, 120, KYIVSTAR_FILE, KYIVSTAR_CERT))));
        check("a page of another version", ApkChecks.WRONG_FILE.equals(ApkChecks.problem(page, pkg, 122, null, right))
                && ApkChecks.WRONG_FILE.equals(ApkChecks.before(page, pkg, 122, null)));
        check("a page of another app", ApkChecks.WRONG_FILE.equals(ApkChecks.before(page, "com.other", 121, null)));
        check("the installed app has another signer", ApkChecks.OTHER_SIGNER.equals(ApkChecks.problem(page, pkg, 121, ZEROS, right))
                && ApkChecks.OTHER_SIGNER.equals(ApkChecks.before(page, pkg, 121, ZEROS)));
        ApkChecks.Found unread = new ApkChecks.Found(pkg, 121, KYIVSTAR_FILE, null);
        check("signer unknown, fresh install: can't check", ApkChecks.CANT_CHECK.equals(ApkChecks.problem(page, pkg, 121, null, unread)));
        check("signer unknown, update: Android checks it", ApkChecks.problem(page, pkg, 121, KYIVSTAR_CERT, unread) == null);
        ApkChecks.Found other = new ApkChecks.Found(pkg, 121, KYIVSTAR_FILE, ZEROS);
        check("a file signed by someone else, fresh", ApkChecks.OTHER_SIGNER.equals(ApkChecks.problem(page, pkg, 121, null, other)));
        check("a file signed by someone else, update", ApkChecks.OTHER_SIGNER.equals(ApkChecks.problem(page, pkg, 121, KYIVSTAR_CERT, other)));
        ApkPage.Facts noCert = ApkPage.read(AppUpdateTests.file("kyivstar-1.14.3-variant.html").replace("APK certificate fingerprints", "x"));
        check("no signer on the page, fresh: can't check", ApkChecks.CANT_CHECK.equals(ApkChecks.problem(noCert, pkg, 121, null, right)));
        check("no signer on the page, update: goes on", ApkChecks.problem(noCert, pkg, 121, KYIVSTAR_CERT, right) == null);
        check("installed, but its signer unread: Android checks it", ApkChecks.before(page, pkg, 121, "") == null
                && ApkChecks.problem(page, pkg, 121, "", other) == null && ApkChecks.problem(page, pkg, 121, "", unread) == null);
    }

    static void bundles() {
        String[] abis = {"armeabi-v7a", "armeabi"};
        check("the splits for this TV", ApkChecks.splits(Arrays.asList("icon.png", "split_config.xhdpi.apk", "split_config.arm64_v8a.apk",
                "base.apk", "split_config.armeabi_v7a.apk", "info.json"), abis)
                .equals(Arrays.asList("base.apk", "split_config.xhdpi.apk", "split_config.armeabi_v7a.apk")));
        check("no base: nothing", ApkChecks.splits(Arrays.asList("info.json", "split_config.xhdpi.apk"), abis).isEmpty());
        check("a path in the zip isn't taken", ApkChecks.splits(Arrays.asList("base.apk", "x/split_a.apk", "../split_b.apk"), abis)
                .equals(Collections.singletonList("base.apk")));
    }

    // ---- The queue of apps to install ----

    static boolean same(InstallWays.Entry a, InstallWays.Entry b) {
        return a.pkg.equals(b.pkg) && a.name.equals(b.name) && a.version.equals(b.version) && a.code == b.code
                && a.bundle == b.bundle && a.sha256.equals(b.sha256) && (a.page == null ? b.page == null : a.page.equals(b.page));
    }

    static void queue() {
        InstallWays.Entry update = new InstallWays.Entry("tv.sweet.tvplayer", "SWEET.TV", "3.63.0", "/apk/van-group/x-download/", 2252, true, "");
        InstallWays.Entry fresh = new InstallWays.Entry("com.megogo.application", "MEGOGO", "", null, 0, false, "");
        InstallWays.Entry direct = new InstallWays.Entry("com.aurora.store", "Aurora Store", "4.8.6",
                "https://gitlab.com/AuroraOSS/AuroraStore/uploads/x/AuroraStore-4.8.6.apk", 0, false, KYIVSTAR_FILE);
        List<InstallWays.Entry> back = InstallWays.decode(InstallWays.encode(Arrays.asList(update, fresh, direct)));
        check("the queue comes back as it was", back.size() == 3 && same(back.get(0), update) && same(back.get(1), fresh) && same(back.get(2), direct));
        check("only a file of its own is direct", !update.direct() && !fresh.direct() && direct.direct());
        InstallWays.Entry odd = new InstallWays.Entry("a.b", "A|B\nC", "1", null, 0, false, "");
        check("a name can't break the queue", InstallWays.decode(InstallWays.encode(Collections.singletonList(odd))).get(0).name.equals("A/B/C"));
        check("a broken queue is empty", InstallWays.decode("garbage\n\n").isEmpty() && InstallWays.decode(null).isEmpty());
    }

    // The reasons that reach L.t through a variable, which Tests' own search doesn't follow.
    static void texts() {
        for (String text : new String[] {ApkChecks.WRONG_FILE, ApkChecks.OTHER_SIGNER, ApkChecks.CANT_CHECK, ApkPage.PAGE_FAILED,
                ApkPage.NO_DOWNLOAD, InstallWays.AURORA_FIRST}) {
            Tests.translated(text, "InstallTests.java");
        }
    }

    // ---- The App installs setting ----

    static void ways() {
        check("an unknown way is Auto", InstallWays.way(null).equals("auto") && InstallWays.way("").equals("auto") && InstallWays.way("nonsense").equals("auto"));
        check("a known way stays", InstallWays.way("aurora").equals("aurora") && InstallWays.way("downloader").equals("downloader"));
        check("every way has a label", InstallWays.VALUES.length == InstallWays.SHOWN.length && InstallWays.VALUES[0].equals(InstallWays.DEF));
        for (String label : InstallWays.SHOWN) Tests.translated(label, "InstallWays.java");
        check("Aurora's file is pinned", InstallWays.AURORA_SHA256.matches("[0-9a-f]{64}") && InstallWays.AURORA_APK.startsWith("https://")
                && InstallWays.aurora().direct() && InstallWays.aurora().pkg.equals(InstallWays.AURORA_PKG));
    }

    static boolean fails(String html) {
        try {
            ApkPage.read(html);
            return false;
        } catch (IOException e) {
            return true;
        }
    }
}
