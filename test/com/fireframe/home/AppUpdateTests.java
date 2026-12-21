package com.fireframe.home;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

// Checks for the updates of sideloaded apps: what APKMirror's pages say, and what is made of it.
final class AppUpdateTests {
    static void check(String what, boolean ok) {
        Tests.check("App updates: " + what, ok);
    }

    static void run() throws Exception {
        versions();
        findingPages();
        recordedReleases();
        choosingAVariant();
        failures();
        sideloaded();
        times();
        remembering();
        interrupted();
        offering();
    }

    // ---- APKMirror, without the network ----

    static final String MEGOGO = "megogo-llc/megogo-tv-movies-cartoons-audiobooks-android-tv";
    static final String SWEET = "van-group/sweet-tv-android-tv";
    static final String KYIVSTAR = "kyivstar/kyivstar-tv-for-android-tv";
    static final String KEYBOARD = "liskovsoft/leankeyboard";
    static final String[] ABIS = {"armeabi-v7a", "armeabi"}; // the Fire TV Stick 4K Plus: Android 11, 320 dpi

    // Serves what was put in, and nothing else. REFUSED stands for a page that APKMirror doesn't give away.
    static final class Site implements ApkMirror.Web {
        static final String REFUSED = "refused";
        final Map<String, String> pages = new HashMap<>();
        final List<String> asked = new ArrayList<>();
        int pauses;

        @Override public String get(String path) throws IOException {
            asked.add(path);
            String page = pages.get(path);
            if (page == null) throw new ApkMirror.Gone();
            if (page.equals(REFUSED)) throw new IOException("HTTP 403");
            return page;
        }

        Site with(String path, String page) {
            pages.put(path, page);
            return this;
        }

        ApkMirror mirror() {
            return new ApkMirror(this, () -> pauses++, ABIS, 30, 320);
        }
    }

    static String file(String name) throws IOException {
        return new String(Files.readAllBytes(Paths.get("test/apkmirror", name)), StandardCharsets.UTF_8);
    }

    static String search(String pkg) {
        return "/?post_type=app_release&searchtype=app&s=" + pkg;
    }

    static String feed(String page) {
        return "/apk/" + page + "/feed/";
    }

    // The page of an app, as far as it matters here.
    static String app(String pkg) {
        return "<a href=\"https://play.google.com/store/apps/details?id=" + pkg + "\"></a><div class=\"appRow\"></div>";
    }

    static String found(String... pages) {
        StringBuilder s = new StringBuilder();
        for (String p : pages) s.append("<div class=\"appRow\"><a class=\"fontBlack\" href=\"/apk/").append(p).append("/\">").append(p).append("</a></div>\n");
        return s.toString();
    }

    // A made-up app "dev/app": its feed, and one release with its variants.
    static String releases(String... versions) {
        StringBuilder s = new StringBuilder("<rss><channel><title>App</title>\n");
        for (String v : versions) {
            s.append("<item>\n <title>App ").append(v).append(" by Dev</title>\n <link>https://www.apkmirror.com")
                    .append(release(v)).append("</link>\n</item>\n");
        }
        return s.append("</channel></rss>").toString();
    }

    static String release(String version) {
        return "/apk/dev/app/app-" + version.replace('.', '-') + "-release/";
    }

    static String link(String name) {
        return "/apk/dev/app/app-release/" + name + "-download/";
    }

    static String variants(String... rows) {
        return "<div class=\"table topmargin variants-table\"><div class=\"table-row headerFont\"><div class=\"table-cell\">Variant</div></div>"
                + String.join("", rows) + "</div>";
    }

    static String variant(String link, long code, String type, String abis, String android, String dpi) {
        return "<div class=\"table-row headerFont\"><div class=\"table-cell dowrap-break-all\"><a class=\"accent_color\" href=\"" + link + "\">x</a>"
                + "<span class=\"apkm-badge success\">" + type + "</span><br><span class=\"colorLightBlack\">" + code + "</span></div>"
                + "<div class=\"table-cell dowrap\">" + abis + "</div><div class=\"table-cell dowrap\">" + android + "</div>"
                + "<div class=\"table-cell dowrap\">" + dpi + "</div></div>";
    }

    static String fits(String name, long code) {
        return variant(link(name), code, "APK", "armeabi-v7a", "Android 5.0+", "nodpi");
    }

    static boolean is(ApkMirror.Update u, String version, long code, boolean bundle, String pageEnd) {
        return u != null && u.version.equals(version) && u.code == code && u.bundle == bundle
                && u.page.startsWith("/apk/") && u.page.endsWith(pageEnd);
    }

    // ---- Versions ----

    static void versions() {
        check("a version", "3.63.0".equals(ApkMirror.versionOf("SWEET.TV (Android TV) 3.63.0 by VAN Group")));
        check("a version after other signs", "4.15.0".equals(ApkMirror.versionOf("MEGOGO: Live TV &#038; movies (Android TV) 4.15.0 by MEGOGO")));
        check("a version with a build in brackets", "3.0.2".equals(ApkMirror.versionOf("APKMirror Installer (Official) 3.0.2 (44-17ea75d) by APKMirror")));
        check("a version without a dot", "17".equals(ApkMirror.versionOf("Google Services Framework 17 by Google LLC")));
        check("a version with a v", "24.1".equals(ApkMirror.versionOf("SmartTube v24.1 by Yuriy L")));
        check("a number in the name isn't a version", ApkMirror.versionOf("Channel 5 TV by Channel 5") == null);
        check("a title without a version", ApkMirror.versionOf("") == null && ApkMirror.versionOf("App by Dev") == null);
    }

    // ---- The page of an app ----

    static void findingPages() throws Exception {
        Site s = new Site().with(search("com.megogo.application"), file("search-megogo.html"))
                .with("/apk/" + MEGOGO + "/", app("com.megogo.application"))
                .with("/apk/megogo-llc/megogo-%d0%ba%d0%b8%d0%bd%d0%be-%d0%b8-%d1%82%d0%b2/", app("com.megogo.application"));
        check("the edition for Android TV", MEGOGO.equals(s.mirror().findPage("com.megogo.application")));
        check("it is looked at first", s.asked.size() == 2);

        s = new Site().with(search("cm.aptoidetv.pt"), file("search-aptoide.html"))
                .with("/apk/aptoide/aptoide-android-tv/", file("app-aptoide.html"))
                .with("/apk/aptoide/aptoide-tv-android-tv/", file("app-aptoide-tv.html"));
        check("not an app whose package only starts the same", "aptoide/aptoide-tv-android-tv".equals(s.mirror().findPage("cm.aptoidetv.pt")));
        check("both were looked at", s.asked.size() == 3 && s.pauses == 2);

        s = new Site().with(search("com.apkpure.aegon"), file("search-apkpure.html"));
        check("popular apps aren't what was searched for", s.mirror().findPage("com.apkpure.aegon") == null && s.asked.size() == 1);

        s = new Site().with(search("a.b"), found("d/one", "d/two", "d/three", "d/four"));
        for (String p : new String[] {"one", "two", "three", "four"}) s.with("/apk/d/" + p + "/", app("x.y"));
        check("at most three pages are looked at", s.mirror().findPage("a.b") == null && s.asked.size() == 4);

        s = new Site().with(search("a.b"), found("d/gone", "d/app")).with("/apk/d/app/", app("a.b"));
        check("a page that is gone is passed over", "d/app".equals(s.mirror().findPage("a.b")));

        check("a phone app without another edition", "d/app".equals(new Site().with(search("a.b"), found("d/app"))
                .with("/apk/d/app/", app("a.b")).mirror().findPage("a.b")));
    }

    // ---- The newest version ----

    static void recordedReleases() throws Exception {
        Site s = new Site().with(feed(SWEET), file("sweet-feed.xml"))
                .with("/apk/" + SWEET + "/sweet-tv-android-tv-3-63-0-release/", file("sweet-3.63.0.html"));
        check("SWEET.TV", is(s.mirror().newest(SWEET, "3.61.2", 2249, null), "3.63.0", 2252, true, "sweet-tv-android-tv-3-63-0-android-apk-download/"));
        check("SWEET.TV takes two requests, and one pause", s.asked.size() == 2 && s.pauses == 1);
        s.asked.clear();
        check("nothing if it's installed", s.mirror().newest(SWEET, "3.63.0", 2252, null) == null);
        check("nothing if a newer one is installed", s.mirror().newest(SWEET, "3.64.0", 2300, null) == null);
        check("then only the feed is read", s.asked.size() == 2);

        ApkMirror.Update known = new ApkMirror.Update("3.63.0", 2252, "/apk/a/b/c/d-download/", true);
        s.asked.clear();
        check("what is known isn't read again", s.mirror().newest(SWEET, "3.61.2", 2249, known) == known && s.asked.size() == 1);

        s = new Site().with(feed(MEGOGO), file("megogo-feed.xml"))
                .with("/apk/" + MEGOGO + "/megogo-live-tv-movies-android-tv-4-15-0-release/", file("megogo-4.15.0.html"));
        check("MEGOGO", is(s.mirror().newest(MEGOGO, "4.14.2", 2296, null), "4.15.0", 2297, true, "-android-apk-download/"));

        s = new Site().with(feed(KYIVSTAR), file("kyivstar-feed.xml"))
                .with("/apk/" + KYIVSTAR + "/kyivstar-tv-for-android-tv-1-14-3-release/", file("kyivstar-1.14.3.html"));
        check("Kyivstar TV", is(s.mirror().newest(KYIVSTAR, "1.14.2", 120, null), "1.14.3", 121, false, "-android-apk-download/"));

        s = new Site().with(feed(KEYBOARD), file("leankeyboard-feed.xml"))
                .with("/apk/" + KEYBOARD + "/leankeyboard-6-1-36-release/", file("leankeyboard-6.1.36.html"));
        check("a plain APK before a bundle", is(s.mirror().newest(KEYBOARD, "6.1.35", 205, null), "6.1.36", 206, false, "leankeyboard-6-1-36-android-apk-download/"));
    }

    // The newest version of the made-up app, for a TV with 1.0 (10). rows are the variants of 3.0; 2.0 (20) always fits.
    static ApkMirror.Update offered(String... rows) throws IOException {
        return new Site().with(feed("dev/app"), releases("3.0", "2.0", "1.0"))
                .with(release("3.0"), variants(rows)).with(release("2.0"), variants(fits("two", 20)))
                .mirror().newest("dev/app", "1.0", 10, null);
    }

    static void choosingAVariant() throws Exception {
        check("one that fits", is(offered(fits("three", 30)), "3.0", 30, false, "/three-download/"));
        check("for every processor", offered(variant(link("a"), 30, "APK", "noarch", "Android 5.0+", "nodpi")).code == 30
                && offered(variant(link("a"), 30, "APK", "universal", "Android 5.0+", "nodpi")).code == 30);
        check("one of several processors", offered(variant(link("a"), 30, "BUNDLE", "arm64-v8a + armeabi-v7a", "Android 11+", "nodpi")).code == 30);
        check("another processor: the release before", offered(variant(link("a"), 30, "APK", "arm64-v8a", "Android 5.0+", "nodpi")).code == 20);
        check("a newer Android: the release before", offered(variant(link("a"), 30, "APK", "noarch", "Android 12.0+", "nodpi")).code == 20);
        check("an unknown Android: the release before", offered(variant(link("a"), 30, "APK", "noarch", "Android 99", "nodpi")).code == 20
                && offered(variant(link("a"), 30, "APK", "noarch", "?", "nodpi")).code == 20);
        check("an old Android", offered(variant(link("a"), 30, "APK", "noarch", "Android 4.0.3+", "nodpi")).code == 30);
        check("the closest density", offered(variant(link("a"), 31, "APK", "noarch", "Android 5.0+", "240dpi"),
                variant(link("b"), 30, "APK", "noarch", "Android 5.0+", "320dpi")).code == 30);
        check("a range of densities", offered(variant(link("a"), 31, "APK", "noarch", "Android 5.0+", "480-640dpi"),
                variant(link("b"), 30, "APK", "noarch", "Android 5.0+", "120-640dpi")).code == 30);
        check("then the higher version code", offered(fits("a", 30), fits("b", 31)).code == 31);
        check("a variant that isn't newer doesn't hide one that is", offered(variant(link("a"), 9, "APK", "noarch", "Android 5.0+", "320dpi"),
                variant(link("b"), 30, "APK", "noarch", "Android 5.0+", "240dpi")).code == 30);
        check("a version code that isn't higher than the installed one", new Site().with(feed("dev/app"), releases("3.0"))
                .with(release("3.0"), variants(fits("a", 10))).mirror().newest("dev/app", "1.0", 10, null) == null);
        check("a page elsewhere isn't used", offered(variant("https://example.com/apk/dev/app/x/y-download/", 30, "APK", "noarch", "Android 5.0+", "nodpi")).code == 20
                && offered(variant("/apk/dev/../x/y-download/", 30, "APK", "noarch", "Android 5.0+", "nodpi")).code == 20);

        Site s = new Site().with(feed("dev/app"), releases("5.0", "4.0", "3.0", "2.0"));
        for (String v : new String[] {"5.0", "4.0", "3.0"}) s.with(release(v), variants(variant(link("a"), 50, "APK", "x86", "Android 5.0+", "nodpi")));
        s.with(release("2.0"), variants(fits("two", 20)));
        check("at most three releases are read", s.mirror().newest("dev/app", "1.0", 10, null) == null && s.asked.size() == 4);

        s = new Site().with(feed("dev/app"), releases("3.0", "2.0")).with(release("2.0"), variants(fits("two", 20)));
        check("a release that is gone is passed over", s.mirror().newest("dev/app", "1.0", 10, null).code == 20);
    }

    // ---- Failures ----

    interface Call { Object run() throws IOException; }

    static boolean fails(Call c) {
        try { c.run(); return false; } catch (ApkMirror.Gone e) { return false; } catch (IOException e) { return true; }
    }

    static void failures() throws Exception {
        String blocked = "<html><title>Just a moment...</title></html>"; // answered with 200, like a normal page
        check("a search that is blocked", fails(() -> new Site().with(search("a.b"), blocked).mirror().findPage("a.b")));
        // Every real search also lists popular apps, so one without any link looks different now.
        check("a search that looks different", fails(() -> new Site().with(search("a.b"),
                file("search-megogo.html").replace("class=\"fontBlack\"", "class=\"title\"")).mirror().findPage("a.b")));
        check("a page of an app that is blocked", fails(() -> new Site().with(search("a.b"), found("d/app"))
                .with("/apk/d/app/", blocked).mirror().findPage("a.b")));
        check("a feed that is blocked", fails(() -> new Site().with(feed("dev/app"), blocked).mirror().newest("dev/app", "1.0", 10, null)));
        check("an empty feed", fails(() -> new Site().with(feed("dev/app"), releases()).mirror().newest("dev/app", "1.0", 10, null)));
        check("an empty answer", fails(() -> new Site().with(feed("dev/app"), "").mirror().newest("dev/app", "1.0", 10, null)));
        check("a feed that looks different", fails(() -> new Site().with(feed("dev/app"), "<item><name>App 3.0</name></item>").mirror().newest("dev/app", "1.0", 10, null)));
        check("a release without variants", fails(() -> new Site().with(feed("dev/app"), releases("3.0"))
                .with(release("3.0"), blocked).mirror().newest("dev/app", "1.0", 10, null)));

        boolean gone = false;
        try { new Site().mirror().newest("dev/app", "1.0", 10, null); } catch (ApkMirror.Gone e) { gone = true; }
        check("a feed that is gone", gone);

        Site s = new Site().with(feed("dev/app"), Site.REFUSED).with(feed("dev/two"), releases("1.0"));
        ApkMirror m = s.mirror();
        check("a refusal", fails(() -> m.newest("dev/app", "1.0", 10, null)));
        check("nothing is asked after a refusal", fails(() -> m.newest("dev/two", "1.0", 10, null))
                && fails(() -> m.findPage("a.b")) && s.asked.size() == 1);
        Site b = new Site().with(feed("dev/app"), blocked).with(feed("dev/two"), releases("1.0"));
        ApkMirror n = b.mirror();
        check("nor after a page that blocks", fails(() -> n.newest("dev/app", "1.0", 10, null))
                && fails(() -> n.newest("dev/two", "1.0", 10, null)) && b.asked.size() == 1);
    }

    // ---- Which apps, and when ----

    static final long NOW = 1797811200000L, HOUR = 60 * 60 * 1000L; // 2026-12-21

    static final class Kept implements AppCheck.Store {
        final Map<String, String> notes = new HashMap<>();
        @Override public String get(String key) { return notes.get(key); }
        @Override public void put(String key, String value) {
            if (value == null) notes.remove(key); else notes.put(key, value);
        }
    }

    static AppCheck.App from(String source, boolean system) {
        return new AppCheck.App("a.b", "App", "1.0", 10, source, system);
    }

    static AppCheck.App app(String pkg, String name, String version, long code) {
        return new AppCheck.App(pkg, name, version, code, null, false);
    }

    static void sideloaded() {
        String self = "ua.ukrsofttech.fireframe";
        check("installed by firetv", AppCheck.sideloaded(from(null, false), self));
        check("installed by other apps", AppCheck.sideloaded(from("com.apkmirror.helper.prod", false), self)
                && AppCheck.sideloaded(from("com.android.packageinstaller", false), self));
        check("the stores update their own", !AppCheck.sideloaded(from("com.amazon.venezia", false), self)
                && !AppCheck.sideloaded(from("com.android.vending", false), self));
        check("a part of Fire OS", !AppCheck.sideloaded(from(null, true), self));
        check("FireFrame itself", !AppCheck.sideloaded(from(null, false), "a.b"));
    }

    static void times() {
        check("the first check", AppCheck.due(0, NOW, AppCheck.DAY));
        check("a day later", AppCheck.due(NOW - 25 * HOUR, NOW, AppCheck.DAY));
        check("not an hour later", !AppCheck.due(NOW - HOUR, NOW, AppCheck.DAY));
        check("a time noted while the clock was wrong", AppCheck.due(NOW + 365 * 24 * HOUR, NOW, AppCheck.DAY));

        // A Fire TV shows its home screen before the Wi-Fi is there. Without this, a stick that is switched on
        // once a day would never get to check.
        long offline = AppCheck.noted(NOW, new java.net.UnknownHostException("www.apkmirror.com"));
        check("soon again if the TV was offline", AppCheck.due(offline, NOW + HOUR / 4, AppCheck.DAY));
        check("but not at once", !AppCheck.due(offline, NOW + HOUR / 60, AppCheck.DAY));
        check("a refusal counts for the day", !AppCheck.due(AppCheck.noted(NOW, new IOException("HTTP 403")), NOW + 23 * HOUR, AppCheck.DAY));
        check("and so does a check that worked", !AppCheck.due(AppCheck.noted(NOW, null), NOW + 23 * HOUR, AppCheck.DAY));
    }

    // ---- What is remembered ----

    // "a.b" has the page dev/app with 3.0 (30).
    static Site site() {
        return new Site().with(search("a.b"), found("dev/app")).with("/apk/dev/app/", app("a.b"))
                .with(feed("dev/app"), releases("3.0", "1.0")).with(release("3.0"), variants(fits("three", 30)));
    }

    static List<AppCheck.App> list(AppCheck.App... apps) {
        return Arrays.asList(apps);
    }

    static void remembering() throws Exception {
        AppCheck.App a = app("a.b", "App", "1.0", 10);
        Kept kept = new Kept();
        AppCheck c = new AppCheck(kept);
        check("nothing before the first check", c.page(a) == null && c.update(a) == null && c.listed(list(a)).isEmpty());
        Site s = site();
        c.run(list(a), s.mirror(), NOW);
        check("its page and its update are found", "dev/app".equals(c.page(a)) && is(c.update(a), "3.0", 30, false, "/three-download/"));
        c = new AppCheck(kept);
        check("and kept", "dev/app".equals(c.page(a)) && is(c.update(a), "3.0", 30, false, "/three-download/"));
        s.asked.clear();
        c.run(list(a), s.mirror(), NOW + 24 * HOUR);
        check("the next check only reads the feed", s.asked.size() == 1 && s.asked.get(0).equals(feed("dev/app")));
        check("and still knows the update", is(c.update(a), "3.0", 30, false, "/three-download/"));

        check("gone once it's installed", c.update(app("a.b", "App", "3.0", 30)) == null);
        check("gone if something newer is installed", c.update(app("a.b", "App", "4.0", 40)) == null);
        c.run(list(app("a.b", "App", "3.0", 30)), s.mirror(), NOW + 48 * HOUR);
        check("an update that is installed isn't kept", c.update(a) == null && "dev/app".equals(c.page(a)));

        s = new Site().with(search("a.b"), file("search-apkpure.html"));
        c = new AppCheck(new Kept());
        c.run(list(a), s.mirror(), NOW);
        c.run(list(a), s.mirror(), NOW + 29 * 24 * HOUR);
        check("an app that isn't there isn't searched for again soon", s.asked.size() == 1 && c.page(a) == null);
        c.run(list(a), s.mirror(), NOW + 30 * 24 * HOUR);
        check("but after 30 days", s.asked.size() == 2);

        AppCheck.App plain = app("a.b", "App", null, 10);
        c = new AppCheck(new Kept());
        c.run(list(plain), site().mirror(), NOW);
        check("an app without a version name", c.update(plain) != null && c.listed(list(plain)).size() == 1);

        for (String damaged : new String[] {"x", "", "1|a|b|c", "3.0|30|/apk/x", "|||"}) {
            kept = new Kept();
            kept.put("page:a.b", "dev/app");
            kept.put("update:a.b", damaged);
            check("a damaged note: " + damaged, new AppCheck(kept).update(a) == null);
        }
    }

    static void interrupted() throws Exception {
        AppCheck.App a = app("a.b", "A", "1.0", 10), b = app("b.c", "B", "1.0", 10), d = app("c.d", "C", "1.0", 10);
        Site s = site().with(search("b.c"), Site.REFUSED);
        Kept kept = new Kept();
        AppCheck c = new AppCheck(kept);
        ApkMirror m = s.mirror();
        check("a refusal ends the check", fails(() -> { c.run(list(a, b, d), m, NOW); return null; }));
        check("what was found before is kept", c.update(a) != null);
        check("the other apps aren't asked for", !s.asked.contains(search("c.d")));
        check("an app that couldn't be searched for isn't noted as missing", !kept.notes.toString().contains("b.c"));

        Kept two = new Kept();
        two.put("page:a.b", "dev/old");
        two.put("update:a.b", "2.0|20|/apk/dev/old/x/y-download/|false");
        two.put("page:b.c", "dev/app");
        AppCheck e = new AppCheck(two);
        Site t = site();
        e.run(list(a, b), t.mirror(), NOW);
        check("a page that is gone is forgotten", e.page(a) == null && e.update(a) == null);
        check("the other apps are still checked", e.update(b) != null);
        e.run(list(a, b), t.mirror(), NOW + 24 * HOUR);
        check("and it's searched for again", "dev/app".equals(e.page(a)));
    }

    static void offering() {
        Kept kept = new Kept();
        List<AppCheck.App> apps = new ArrayList<>();
        for (String name : new String[] {"beta", "Alpha", "gamma", "Delta"}) apps.add(app("x." + name, name, "1.0", 10));
        for (String name : new String[] {"beta", "Alpha", "Delta"}) kept.put("page:x." + name, "dev/" + name);
        kept.put("update:x.Delta", "2.0|20|/apk/d/e/f/g-download/|true");
        StringBuilder names = new StringBuilder();
        for (AppCheck.App a : new AppCheck(kept).listed(apps)) names.append(a.name).append(' ');
        check("updates first, then by name, and none without a page", "Delta Alpha beta ".equals(names.toString()));
        check("a bundle", new AppCheck(kept).update(apps.get(3)).bundle);

        for (int i = 0; i < 20; i++) {
            apps.add(app("y" + i, "y" + i, "1.0", 10));
            kept.put("page:y" + i, "dev/y");
        }
        check("at most ten", new AppCheck(kept).listed(apps).size() == 10);
    }
}
