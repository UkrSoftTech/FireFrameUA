package com.fireframe.home;

import java.io.IOException;

// Checks for one-step installs: what APKMirror's download page says, and what is made of it.
final class InstallTests {
    static void check(String what, boolean ok) {
        Tests.check("Installs: " + what, ok);
    }

    static void run() throws Exception {
        pages();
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
