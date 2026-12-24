package com.fireframe.home;

import java.io.IOException;
import java.io.InputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

// Whether a downloaded app may be installed: it must be the file APKMirror's page lists, and signed by whoever
// signed the installed app (or, for a fresh install, by whoever the page names). Plain Java, so test.sh covers it.
final class ApkChecks {
    private ApkChecks() {}

    // What went wrong, in English: the screen passes it to L.t.
    static final String WRONG_FILE = "The file isn't the one APKMirror lists.";
    static final String OTHER_SIGNER = "The app is signed by someone else than the installed one.";
    static final String CANT_CHECK = "FireFrame can't check who signed the app.";

    // What the downloaded file is. certSha1 is null if Android couldn't read it.
    static final class Found {
        final String pkg, sha256, certSha1;
        final long code;

        Found(String pkg, long code, String sha256, String certSha1) {
            this.pkg = pkg;
            this.code = code;
            this.sha256 = sha256;
            this.certSha1 = certSha1;
        }
    }

    private static final List<String> ABI_SPLITS = Arrays.asList("armeabi", "armeabi_v7a", "arm64_v8a", "x86", "x86_64");

    static String sha256(InputStream in) throws IOException {
        MessageDigest d = digest("SHA-256");
        byte[] buf = new byte[64 * 1024];
        for (int n; (n = in.read(buf)) > 0; ) d.update(buf, 0, n);
        return hex(d.digest());
    }

    static String sha1(byte[] data) {
        return hex(digest("SHA-1").digest(data));
    }

    // What can be told before the download: is the page this app's version, and is it signed as the installed one.
    // installedCert is null for an app that isn't installed, and "" for one whose signer Android didn't give: then
    // Android checks the signer itself. Null if nothing speaks against it.
    static String before(ApkPage.Facts page, String expectedPkg, long expectedCode, String installedCert) {
        if (!page.pkg.equals(expectedPkg) || page.code != expectedCode) return WRONG_FILE;
        if (installedCert != null && !installedCert.isEmpty() && page.certSha1 != null && !page.certSha1.equalsIgnoreCase(installedCert)) return OTHER_SIGNER;
        return null;
    }

    // Everything, once the file is here. Null if it may be installed.
    static String problem(ApkPage.Facts page, String expectedPkg, long expectedCode, String installedCert, Found f) {
        if (!f.sha256.equalsIgnoreCase(page.sha256)) return WRONG_FILE;
        if (!f.pkg.equals(expectedPkg) || f.code != expectedCode) return WRONG_FILE;
        String early = before(page, expectedPkg, expectedCode, installedCert);
        if (early != null) return early;
        if (installedCert != null) {
            // Android refuses an update signed by someone else anyway, so a signer it can't read here isn't a reason to stop.
            return !installedCert.isEmpty() && f.certSha1 != null && !f.certSha1.equalsIgnoreCase(installedCert) ? OTHER_SIGNER : null;
        }
        if (page.certSha1 == null || f.certSha1 == null) return CANT_CHECK;
        return f.certSha1.equalsIgnoreCase(page.certSha1) ? null : OTHER_SIGNER;
    }

    // The APKs of a bundle (.apkm) to install on this TV: base.apk first, then the splits, without those for
    // processors the TV doesn't have. Empty if there is no base.apk. Only names at the top of the zip are taken.
    static List<String> splits(List<String> entries, String[] abis) {
        List<String> out = new ArrayList<>();
        if (!entries.contains("base.apk")) return out;
        out.add("base.apk");
        List<String> tv = Arrays.asList(abis);
        for (String e : entries) {
            if (!e.startsWith("split_") || !e.endsWith(".apk") || e.contains("/") || e.contains("\\")) continue;
            String config = e.startsWith("split_config.") ? e.substring("split_config.".length(), e.length() - 4) : "";
            if (ABI_SPLITS.contains(config) && !tv.contains(config.replace('_', '-'))) continue;
            out.add(e);
        }
        return out;
    }

    private static MessageDigest digest(String name) {
        try {
            return MessageDigest.getInstance(name);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e); // every Java and Android has both
        }
    }

    private static String hex(byte[] b) {
        StringBuilder s = new StringBuilder(b.length * 2);
        for (byte x : b) s.append(String.format(Locale.ROOT, "%02x", x));
        return s.toString();
    }
}
