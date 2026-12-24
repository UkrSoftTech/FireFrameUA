package com.fireframe.home;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

// Reads APKMirror: which page an app has there, and its newest version that fits this TV. Plain Java, so
// test.sh can check it without Android.
//
// Its rules (robots.txt) allow reading pages, 3 seconds apart, and keep crawlers away from its downloads. So this
// only finds the page with the Download button; the file comes when the owner presses Download (InstallScreen).
// If APKMirror refuses, or sends something else than expected, nothing more is asked: a page that blocks can look
// like a normal answer.
final class ApkMirror {
    // Gives the page at a path of APKMirror, which starts with "/". Throws Gone if there is no such page.
    interface Web { String get(String path) throws IOException; }

    static final class Gone extends IOException {}

    // A version to download. page is the path of the page with its Download button.
    static final class Update {
        final String version, page;
        final long code;
        final boolean bundle; // several APKs in one file, which Android's own installer can't open

        Update(String version, long code, String page, boolean bundle) {
            this.version = version;
            this.code = code;
            this.page = page;
            this.bundle = bundle;
        }
    }

    static final int MOST_PAGES = 3; // so many apps of a search, or releases of an app, are looked at

    private static final String PART = "[A-Za-z0-9._%-]+";
    private static final Pattern FOUND = Pattern.compile("<a class=\"fontBlack\" href=\"/apk/(" + PART + "/" + PART + ")/\">([^<]*)</a>");
    private static final Pattern PLAY_STORE = Pattern.compile("play\\.google\\.com/store/apps/details\\?id=([A-Za-z0-9._]+)");
    private static final Pattern RELEASE = Pattern.compile("<item>\\s*<title>([^<]*)</title>\\s*<link>https://www\\.apkmirror\\.com"
            + "(/apk/" + PART + "/" + PART + "/" + PART + "-release/)</link>");
    private static final Pattern LINK = Pattern.compile("href=\"(/apk/" + PART + "/" + PART + "/" + PART + "/" + PART + "-download/)\"");
    private static final Pattern CODE = Pattern.compile("colorLightBlack\">(\\d{1,18})<");
    private static final Pattern BUNDLE = Pattern.compile("apkm-badge[^>]*>BUNDLE<");
    private static final Pattern CELL = Pattern.compile("<div class=\"table-cell[^\"]*\">([^<]*)</div>");
    private static final Pattern DOTTED = Pattern.compile("(?:^|\\s)v?(\\d+(?:\\.\\d+)+)");
    private static final Pattern ANDROID = Pattern.compile("Android (\\d+)(?:\\.(\\d+))?(L)?");
    private static final Pattern DPI = Pattern.compile("(\\d+)(?:-(\\d+))?");

    private static final Map<String, Integer> API_LEVELS = new HashMap<>();
    static {
        String[] names = {"5.0", "5.1", "6.0", "7.0", "7.1", "8.0", "8.1", "9.0", "10.0", "11.0", "12.0", "12.0L", "13.0", "14.0", "15.0", "16.0"};
        for (int i = 0; i < names.length; i++) API_LEVELS.put(names[i], 21 + i);
    }

    private final Web web;
    private final Runnable pause;
    private final List<String> abis;
    private final int sdk, density;
    private boolean asked, failed;

    // pause waits for the time APKMirror wants between two requests. The rest describes the TV.
    ApkMirror(Web web, Runnable pause, String[] abis, int sdk, int density) {
        this.web = web;
        this.pause = pause;
        this.abis = Arrays.asList(abis);
        this.sdk = sdk;
        this.density = density;
    }

    // Where APKMirror has the app, as "developer/app", or null if it doesn't. A phone and a TV edition can have the
    // same package, so those for Android TV come first. The page's link to Google Play tells whether it's the app.
    String findPage(String pkg) throws IOException {
        // Every search also lists popular apps, with links to one of their releases. So the sign is there without a result.
        String results = get("/?post_type=app_release&searchtype=app&s=" + pkg, "<a class=\"fontBlack\" href=\"/apk/");
        List<String> tv = new ArrayList<>(), others = new ArrayList<>();
        for (Matcher m = FOUND.matcher(results); m.find(); ) {
            if (!m.group(1).contains("..")) (m.group(2).toLowerCase(java.util.Locale.ROOT).contains("android tv") ? tv : others).add(m.group(1));
        }
        tv.addAll(others);
        for (String page : tv.subList(0, Math.min(MOST_PAGES, tv.size()))) {
            try {
                Matcher id = PLAY_STORE.matcher(get("/apk/" + page + "/", "appRow"));
                if (id.find() && id.group(1).equals(pkg)) return page;
            } catch (Gone e) {
                // The next one, then.
            }
        }
        return null;
    }

    // The newest version of the app at page that fits this TV, or null if the installed one (version and code) is
    // as new. known is what an earlier check found, or null: its page isn't read again.
    Update newest(String page, String version, long code, Update known) throws IOException {
        Matcher m = RELEASE.matcher(get("/apk/" + page + "/feed/", "<item>"));
        if (!m.find()) throw unexpected();
        int read = 0;
        do {
            String v = versionOf(m.group(1));
            if (v == null || m.group(2).contains("..") || !Version.newer(v, version)) continue;
            if (known != null && known.version.equals(v)) return known;
            read++;
            try {
                Update u = best(v, code, get(m.group(2), "variants-table"));
                if (u != null) return u;
            } catch (Gone e) {
                // The release before it, then.
            }
        } while (read < MOST_PAGES && m.find());
        return null;
    }

    // The version in a title such as "SWEET.TV (Android TV) 3.63.0 by VAN Group", or null.
    static String versionOf(String title) {
        Matcher m = DOTTED.matcher(title);
        if (m.find()) return m.group(1);
        int by = title.lastIndexOf(" by ");
        String name = by < 0 ? title : title.substring(0, by);
        String last = name.substring(name.lastIndexOf(' ') + 1);
        return last.matches("\\d+") ? last : null;
    }

    // The variant on a release's page that suits this TV best, of those newer than the installed version code: the
    // closest density, then the highest version code, then a plain APK before a bundle. Null if none fits.
    private Update best(String version, long installed, String html) throws IOException {
        Update best = null;
        int bestDistance = 0;
        boolean any = false;
        for (String row : html.substring(html.indexOf("variants-table")).split("<div class=\"table-row headerFont\">")) {
            Matcher code = CODE.matcher(row), link = LINK.matcher(row), cell = CELL.matcher(row);
            if (!code.find()) continue;
            any = true;
            String[] cells = new String[3]; // processors, Android, density
            int n = 0;
            while (n < 3 && cell.find()) cells[n++] = cell.group(1);
            if (n < 3 || !link.find() || link.group(1).contains("..") || !runs(cells[0]) || apiLevel(cells[1]) > sdk) continue;
            Update u = new Update(version, Long.parseLong(code.group(1)), link.group(1), BUNDLE.matcher(row).find());
            if (u.code <= installed) continue;
            int distance = distance(cells[2]);
            if (best == null || distance < bestDistance || distance == bestDistance
                    && (u.code > best.code || u.code == best.code && best.bundle && !u.bundle)) {
                best = u;
                bestDistance = distance;
            }
        }
        if (!any) throw unexpected();
        return best;
    }

    private boolean runs(String processors) {
        for (String p : processors.trim().split("\\s*\\+\\s*")) {
            if (p.equals("noarch") || p.equals("universal") || abis.contains(p)) return true;
        }
        return false;
    }

    // "Android 7.0+" is 24. One that isn't known is newer than all others.
    private static int apiLevel(String text) {
        Matcher m = ANDROID.matcher(text);
        if (!m.find() || m.group(1).length() > 3) return Integer.MAX_VALUE;
        if (Integer.parseInt(m.group(1)) < 5) return 1;
        Integer level = API_LEVELS.get(m.group(1) + "." + (m.group(2) == null ? "0" : m.group(2)) + (m.group(3) == null ? "" : "L"));
        return level == null ? Integer.MAX_VALUE : level;
    }

    // How far the TV's density is from "320dpi" or "120-640dpi". "nodpi" suits every TV.
    private int distance(String text) {
        int best = Integer.MAX_VALUE;
        for (Matcher m = DPI.matcher(text); m.find(); ) {
            if (m.group(1).length() > 5 || m.group(2) != null && m.group(2).length() > 5) continue;
            int from = Integer.parseInt(m.group(1)), to = m.group(2) == null ? from : Integer.parseInt(m.group(2));
            best = Math.min(best, density < from ? from - density : density > to ? density - to : 0);
        }
        return best == Integer.MAX_VALUE ? 0 : best;
    }

    // The page at path. sign is what every page of its kind has.
    private String get(String path, String sign) throws IOException {
        if (failed) throw new IOException("APKMirror failed before, so it isn't asked again");
        if (asked) pause.run();
        asked = true;
        try {
            String page = web.get(path);
            if (!page.contains(sign)) throw unexpected();
            return page;
        } catch (Gone e) {
            throw e;
        } catch (IOException e) {
            failed = true;
            throw e;
        }
    }

    private IOException unexpected() {
        failed = true;
        return new IOException("APKMirror sent something else than expected");
    }
}
