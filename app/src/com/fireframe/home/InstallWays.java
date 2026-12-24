package com.fireframe.home;

import java.util.ArrayList;
import java.util.List;

// How apps are installed: the apps waiting to be installed, one after another. Plain Java, so test.sh covers it.
// AppInstalls and InstallScreen have the Android part.
final class InstallWays {
    private InstallWays() {}

    // The setting Settings > Updates > App installs: how a chosen update, or the setup guide's apps, get installed.
    // auto: FireFrame's own screen, with Downloader when that fails. builtin: the screen only. downloader: the page
    // in Downloader, as before. aurora: the app's page in Aurora Store.
    static final String KEY = "app_installs", DEF = "auto";
    static final String[] VALUES = {"auto", "builtin", "downloader", "aurora"};
    static final String[] SHOWN = {"Auto", "Built-in only", "Downloader", "Aurora Store"};

    static String way(String stored) {
        for (String v : VALUES) if (v.equals(stored)) return v;
        return DEF;
    }

    // Aurora Store, from its developers' own release (not F-Droid's build, which is signed with another key), checked
    // against the hash of the file as it was on 2026-12-24.
    static final String AURORA_PKG = "com.aurora.store", AURORA_VERSION = "4.8.6";
    static final String AURORA_APK = "https://auroraoss.com/downloads/AuroraStore/Release/AuroraStore-4.8.6.apk";
    static final String AURORA_SHA256 = "2d8af441c4c6ba638bd549c281dc8bea04bd8ae8389c916bfb11a92fb7e75045";
    static final String AURORA_FIRST = "FireFrame installs apps through Aurora Store, so it comes first.";

    static Entry aurora() {
        return new Entry(AURORA_PKG, "Aurora Store", AURORA_VERSION, AURORA_APK, 0, false, AURORA_SHA256);
    }

    // An app to install. page is the variant's page on APKMirror, null while it isn't known yet (a fresh app, looked
    // up first), or the https address of a file of its own (Aurora Store, TV Bro), whose SHA-256 is fixed in sha256.
    // version and code are the version to install: empty and 0 until a fresh app is looked up.
    static final class Entry {
        final String pkg, name, version, page, sha256;
        final long code;
        final boolean bundle;

        Entry(String pkg, String name, String version, String page, long code, boolean bundle, String sha256) {
            this.pkg = pkg;
            this.name = name;
            this.version = version == null ? "" : version;
            this.page = page;
            this.code = code;
            this.bundle = bundle;
            this.sha256 = sha256 == null ? "" : sha256;
        }

        boolean direct() {
            return page != null && page.startsWith("https://");
        }
    }

    // One app a line: package|name|version|page|code|bundle|sha256.
    static String encode(List<Entry> queue) {
        StringBuilder s = new StringBuilder();
        for (Entry e : queue) {
            s.append(e.pkg).append('|').append(e.name.replaceAll("[|\r\n]", "/")).append('|').append(e.version).append('|')
                    .append(e.page == null ? "" : e.page).append('|').append(e.code).append('|').append(e.bundle).append('|')
                    .append(e.sha256).append('\n');
        }
        return s.toString();
    }

    static List<Entry> decode(String text) {
        List<Entry> out = new ArrayList<>();
        if (text == null) return out;
        for (String line : text.split("\n")) {
            String[] f = line.split("\\|", -1);
            if (f.length != 7 || f[0].isEmpty()) continue;
            try {
                out.add(new Entry(f[0], f[1], f[2], f[3].isEmpty() ? null : f[3], Long.parseLong(f[4]), "true".equals(f[5]), f[6]));
            } catch (NumberFormatException e) {
                // a broken line is left out
            }
        }
        return out;
    }
}
