package com.fireframe.home;

import java.io.IOException;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

// Reads a variant's page on APKMirror, the one with its Download button: what the file must be (package, version
// code, SHA-256) and who signed it. Plain Java, so test.sh can check it without Android. ApkPageService loads the
// page, InstallScreen checks the downloaded file against what is read here.
final class ApkPage {
    private ApkPage() {}

    // Why the page didn't get as far as a file, in English: the screen passes it to L.t.
    static final String PAGE_FAILED = "APKMirror's page didn't open.";
    static final String NO_DOWNLOAD = "APKMirror didn't start the download.";

    static final class Facts {
        final String pkg, version, sha256, certSha1, button; // certSha1 is null if the page doesn't say
        final long code, bytes;
        final boolean bundle; // an .apkm with a base APK and splits

        Facts(String pkg, String version, long code, long bytes, String sha256, String certSha1, String button, boolean bundle) {
            this.pkg = pkg;
            this.version = version;
            this.code = code;
            this.bytes = bytes;
            this.sha256 = sha256;
            this.certSha1 = certSha1;
            this.button = button;
            this.bundle = bundle;
        }
    }

    private static final Pattern PACKAGE = Pattern.compile("Package:\\s*([A-Za-z0-9._]+)");
    private static final Pattern VERSION = Pattern.compile("Version:\\s*([^<(]+?)\\s*\\((\\d{1,18})\\)");
    private static final Pattern BYTES = Pattern.compile("\\(([\\d,]{1,20}) bytes\\)");
    private static final Pattern BUTTON = Pattern.compile("<a [^>]*class=\"[^\"]*\\bdownloadButton\\b[^\"]*\"[^>]*href=\"([^\"]*)\"");
    private static final Pattern SHA256 = Pattern.compile("SHA-256:[^0-9a-fA-F]*(?:<[^>]*>[^0-9a-fA-F<]*)*([0-9a-fA-F]{64})");
    private static final Pattern SHA1 = Pattern.compile("SHA-1:[^0-9a-fA-F]*(?:<[^>]*>[^0-9a-fA-F<]*)*([0-9a-fA-F]{40})");
    private static final String CERT = "certificate fingerprints</h4>", FILE = "file hashes</h4>";

    // The link with which the download page starts the file: its script clicks it a few seconds after loading.
    static final String FILE_PREFIX = "https://www.apkmirror.com/wp-content/themes/APKMirror/download.php?";

    static boolean isFile(String url) {
        return url != null && url.startsWith(FILE_PREFIX);
    }

    static Facts read(String html) throws IOException {
        Matcher pkg = PACKAGE.matcher(html), version = VERSION.matcher(html), button = BUTTON.matcher(html);
        int file = html.indexOf(FILE), cert = html.indexOf(CERT);
        if (!pkg.find() || !version.find() || !button.find() || file < 0) throw different();
        Matcher sha256 = SHA256.matcher(html);
        if (!sha256.find(file)) throw different();
        String href = button.group(1).replace("&amp;", "&");
        if (!href.startsWith("/apk/") || href.contains("..")) throw different();
        String certSha1 = null;
        if (cert >= 0 && cert < file) {
            Matcher sha1 = SHA1.matcher(html).region(cert, file);
            if (sha1.find()) certSha1 = sha1.group(1).toLowerCase(java.util.Locale.ROOT);
        }
        Matcher bytes = BYTES.matcher(html);
        long size = bytes.find() ? Long.parseLong(bytes.group(1).replace(",", "")) : 0;
        boolean bundle = html.contains("APK bundle file hashes") || html.contains("Download APK Bundle");
        return new Facts(pkg.group(1), version.group(1).trim(), Long.parseLong(version.group(2)), size,
                sha256.group(1).toLowerCase(java.util.Locale.ROOT), certSha1, href, bundle);
    }

    private static IOException different() {
        return new IOException("APKMirror's page looks different");
    }
}
