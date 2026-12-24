package com.fireframe.home;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.Process;
import android.os.SystemClock;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.Toast;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.lang.ref.WeakReference;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

// Updates of apps that didn't come from a store, and that nothing on the TV updates: once a day it looks for
// newer versions on APKMirror. Choosing one installs it from FireFrame's own screen (InstallScreen), or, if that
// fails, opens its page in the Downloader app, where the owner clicks Download.
//
// This is the only class of the app updates that knows Android and FireFrame. FireFrame's own files call it in six
// lines, see docs/CONTRIBUTING.md. AppCheck decides what to check and offer, ApkMirror reads the pages.
final class AppUpdates {
    private AppUpdates() {}

    static final String SITE = "www.apkmirror.com";
    static final String APPSTORE = "com.amazon.venezia", INSTALLER = "com.apkmirror.helper.prod";
    static final long PAUSE = 3000;                // between two requests, as APKMirror's robots.txt asks for
    static final long REMIND = 30 * 60 * 1000L;    // so long the next step is shown after a page was opened
    static final int MOST_BYTES = 2 * 1024 * 1024; // its pages have up to 400 KB

    // Both are only used on the main thread.
    static boolean running;
    static WeakReference<HomeScreen> front = new WeakReference<>(null); // the home screen shown last: the app's or the overlay's

    static SharedPreferences notes(Context c) {
        return c.getSharedPreferences("app_updates", Context.MODE_PRIVATE);
    }

    static AppCheck checks(Context c) {
        final SharedPreferences notes = notes(c);
        return new AppCheck(new AppCheck.Store() {
            @Override public String get(String key) { return notes.getString(key, null); }
            @Override public void put(String key, String value) { notes.edit().putString(key, value).apply(); } // null removes it
        });
    }

    // ---- What FireFrame calls ----

    // Whenever the home screen appears: tells what an earlier check found, and checks once a day.
    static void check(HomeScreen s) {
        front = new WeakReference<>(s);
        if (s.settings.settingsRefresh != null) s.settings.settingsRefresh.run(); // back from an installation
        boolean reminded = remind(s);
        AppInstalls.resume(s); // apps of the setup guide that wait while the owner was in Downloader or Aurora Store
        if ("off".equals(s.prefs.getString("update_check", "daily"))) return;
        if (s.prefs.getString("welcome", "").isEmpty()) return; // the setup guide comes first, and says what is sent
        if (!reminded) tell(s);
        if (AppCheck.due(notes(s.ctx).getLong("at", 0), System.currentTimeMillis(), AppCheck.DAY)) start(s, true);
    }

    // The entry in the menu of the gear, as long as there is an update.
    static void addTo(List<String> items, List<Runnable> actions, final HomeScreen s, final View anchor) {
        AppCheck checks = checks(s.ctx);
        final List<AppCheck.App> updates = updates(s.ctx, checks);
        if (updates.isEmpty()) return;
        final AppCheck.App first = updates.get(0);
        items.add(updates.size() > 1 ? L.t("Updates") : String.format(L.t("Update to %s"), label(first, checks)));
        actions.add(() -> {
            if (updates.size() > 1) open(s, anchor); else choose(s, first);
        });
    }

    static boolean owns(String key) {
        return "app_updates".equals(key);
    }

    // What the row in the settings shows.
    static String value(HomeScreen s) {
        if (running) return L.t("Checking…");
        AppCheck checks = checks(s.ctx);
        List<AppCheck.App> updates = updates(s.ctx, checks);
        if (!updates.isEmpty()) return label(updates.get(0), checks);
        SharedPreferences notes = notes(s.ctx);
        return notes.getBoolean("failed", false) ? L.t("Check failed") : notes.contains("at") ? L.t("Up to date") : "›";
    }

    // The menu with all apps that APKMirror has.
    static void open(final HomeScreen s, View anchor) {
        AppCheck checks = checks(s.ctx);
        final List<AppCheck.App> apps = checks.listed(apps(s.ctx));
        List<String> items = new ArrayList<>();
        for (AppCheck.App a : apps) {
            items.add(checks.update(a) != null ? String.format(L.t("Update to %s"), label(a, checks)) : label(a, checks));
        }
        items.add(L.t("Check for updates"));
        s.menu(anchor, items.toArray(new String[0]), which -> {
            if (which < apps.size()) choose(s, apps.get(which)); else start(s, false);
        });
        // Without room below the row, FireFrame's menu opens above it, and a long one would start above the screen.
        View box = s.top().getChildAt(0);
        if (box == null || !(box.getLayoutParams() instanceof FrameLayout.LayoutParams)) return;
        FrameLayout.LayoutParams place = (FrameLayout.LayoutParams) box.getLayoutParams();
        place.topMargin = Math.max(place.topMargin, s.px(40));
        box.setLayoutParams(place);
    }

    // ---- The apps ----

    // The apps that nothing else updates, as far as they can be opened: Android doesn't show the others.
    private static List<AppCheck.App> apps(Context c) {
        PackageManager pm = c.getPackageManager();
        List<AppCheck.App> out = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (String cat : new String[] {Intent.CATEGORY_LEANBACK_LAUNCHER, Intent.CATEGORY_LAUNCHER}) {
            for (ResolveInfo r : pm.queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(cat), 0)) {
                ApplicationInfo i = r.activityInfo.applicationInfo;
                boolean system = (i.flags & ApplicationInfo.FLAG_SYSTEM) != 0;
                if (system || !seen.add(i.packageName)) continue;
                try {
                    // The name takes the longest, so it's only read for the apps that need it.
                    String source = pm.getInstallerPackageName(i.packageName);
                    if (!AppCheck.sideloaded(new AppCheck.App(i.packageName, "", "", 0, source, false), c.getPackageName())) continue;
                    PackageInfo p = pm.getPackageInfo(i.packageName, 0);
                    out.add(new AppCheck.App(i.packageName, i.loadLabel(pm).toString(), p.versionName, p.versionCode, source, false));
                } catch (PackageManager.NameNotFoundException | IllegalArgumentException e) {
                    // Uninstalled just now.
                }
            }
        }
        return out;
    }

    private static List<AppCheck.App> updates(Context c, AppCheck checks) {
        List<AppCheck.App> out = new ArrayList<>();
        for (AppCheck.App a : checks.listed(apps(c))) if (checks.update(a) != null) out.add(a);
        return out;
    }

    // "SWEET.TV 3.63.1": the version of the update, or else the installed one.
    private static String label(AppCheck.App a, AppCheck checks) {
        ApkMirror.Update u = checks.update(a);
        return (a.name + " " + (u != null ? u.version : a.version)).trim();
    }

    private static boolean installed(Context c, String pkg) {
        try {
            c.getPackageManager().getPackageInfo(pkg, 0);
            return true;
        } catch (PackageManager.NameNotFoundException e) {
            return false;
        }
    }

    // ---- Choosing an app ----

    // An update installs from FireFrame's own screen; an app without one opens its page, as before.
    private static void choose(HomeScreen s, AppCheck.App a) {
        AppCheck checks = checks(s.ctx);
        ApkMirror.Update u = checks.update(a);
        if (u == null) {
            downloader(s, a.pkg, null, checks.page(a));
            return;
        }
        AppInstalls.update(s, new InstallWays.Entry(a.pkg, a.name, u.version, u.page, u.code, u.bundle, ""));
    }

    // The way it worked before FireFrame installed apps itself, and still does when that fails: the page in
    // Downloader, where the owner clicks Download. u is the update, or null for the app's page (developer/app).
    static void downloader(HomeScreen s, String pkg, ApkMirror.Update u, String page) {
        if (!Downloader.ready(s.ctx)) return;
        if (u != null && u.bundle && !installed(s.ctx, INSTALLER)) {
            toast(s.ctx, L.t("Install APKMirror Installer first. It installs the downloaded file."));
            Downloader.open(s.ctx, "https://" + SITE + "/apk/apkmirror/apkmirror-installer-official/");
        } else {
            if (u != null && u.bundle) {
                notes(s.ctx).edit().putString("opened", pkg).putLong("opened_at", System.currentTimeMillis()).apply();
                toast(s.ctx, nextStep());
            } else if (u != null) {
                Downloader.remindOfDone(s.ctx);
            }
            Downloader.open(s.ctx, "https://" + SITE + (u != null ? u.page : "/apk/" + page + "/"));
        }
    }

    private static String nextStep() {
        return L.t("After the download, open the file with APKMirror Installer, from the list of apps.");
    }

    // Downloader can't open a bundle and doesn't say what can. So the next step is shown as its page opens, and again
    // on the home screen, on the way to the list of apps: for half an hour, or until the update is installed.
    private static boolean remind(HomeScreen s) {
        SharedPreferences notes = notes(s.ctx);
        String opened = notes.getString("opened", null);
        if (opened == null || !(s.ctx instanceof Activity) || !s.layers.isEmpty()) return false;
        if (!AppCheck.due(notes.getLong("opened_at", 0), System.currentTimeMillis(), REMIND)) {
            for (AppCheck.App a : updates(s.ctx, checks(s.ctx))) {
                if (!a.pkg.equals(opened)) continue;
                toast(s.ctx, nextStep()); // stays longer than FireFrame's own messages
                return true;
            }
        }
        notes.edit().remove("opened").remove("opened_at").apply();
        return false;
    }

    private static void toast(Context c, String text) {
        Toast.makeText(c, text, Toast.LENGTH_LONG).show();
    }

    // ---- Checking ----

    // Starts a check, unless one is running. Everything but the result happens on a thread of its own.
    private static void start(HomeScreen s, final boolean automatic) {
        if (running) return;
        running = true;
        front = new WeakReference<>(s);
        final Context c = s.ctx.getApplicationContext();
        // Failed until it's done, so that a check that was cut off doesn't look like a good one.
        notes(c).edit().putLong("at", System.currentTimeMillis()).putBoolean("failed", true).apply();
        refresh();
        new Thread(() -> {
            Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND);
            Throwable failure = null;
            try {
                if (c.getPackageManager().hasSystemFeature("amazon.hardware.fire_tv") && !installed(c, APPSTORE)) {
                    throw new IOException("The Appstore can't be seen, so its apps can't be told from the others");
                }
                ApkMirror mirror = new ApkMirror(AppUpdates::read, () -> SystemClock.sleep(PAUSE), Build.SUPPORTED_ABIS,
                        Build.VERSION.SDK_INT, c.getResources().getDisplayMetrics().densityDpi);
                checks(c).run(apps(c), mirror, System.currentTimeMillis());
            } catch (Throwable e) {
                failure = e; // offline, a refusal, or a page that looks different: never a reason to crash
            } finally {
                final Throwable f = failure;
                new Handler(Looper.getMainLooper()).post(() -> done(c, f, automatic));
            }
        }).start();
    }

    private static void done(Context c, Throwable failure, boolean automatic) {
        running = false;
        SharedPreferences.Editor notes = notes(c).edit().putLong("at", AppCheck.noted(System.currentTimeMillis(), failure))
                .putBoolean("failed", failure != null);
        // While the TV is offline, this comes every 10 minutes and finds nothing: no reason to tell again.
        if (!AppCheck.offline(failure)) notes.putBoolean("tell", automatic);
        notes.apply();
        refresh();
        HomeScreen s = front.get();
        if (s != null && s.hasWindowFocus()) tell(s);
    }

    static void refresh() { // Updater calls this too
        HomeScreen s = front.get();
        if (s != null && s.settings.settingsRefresh != null) s.settings.settingsRefresh.run();
    }

    // Tells about an update, once after each automatic check. If another app or a menu is open when the check ends, it
    // waits for the home screen: the app's own, because the overlay only shows for a moment.
    private static void tell(HomeScreen s) {
        SharedPreferences notes = notes(s.ctx);
        if (!notes.getBoolean("tell", false) || !(s.ctx instanceof Activity) || !s.layers.isEmpty()) return;
        notes.edit().putBoolean("tell", false).apply();
        AppCheck checks = checks(s.ctx);
        List<AppCheck.App> updates = updates(s.ctx, checks);
        if (!updates.isEmpty()) s.showCaption(String.format(L.t("%s is out. Update it from Settings, top right."), label(updates.get(0), checks)));
    }

    // The page at a path of APKMirror.
    static String read(String path) throws IOException {
        HttpURLConnection h = (HttpURLConnection) new URL("https://" + SITE + path).openConnection();
        try {
            h.setRequestProperty("User-Agent", "FireFrame");
            h.setConnectTimeout(15000);
            h.setReadTimeout(30000);
            int status = h.getResponseCode();
            if (status == 404) throw new ApkMirror.Gone();
            if (status != 200) throw new IOException("HTTP " + status);
            if (!SITE.equals(h.getURL().getHost())) throw new IOException("Sent on to " + h.getURL().getHost());
            try (InputStream in = h.getInputStream()) {
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                byte[] buf = new byte[16 * 1024];
                for (int n; (n = in.read(buf)) > 0; ) {
                    out.write(buf, 0, n);
                    if (out.size() > MOST_BYTES) throw new IOException("More than " + MOST_BYTES + " bytes");
                }
                return out.toString("UTF-8");
            }
        } finally {
            h.disconnect();
        }
    }
}
