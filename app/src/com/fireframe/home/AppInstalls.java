package com.fireframe.home;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

// Sends an app the way Settings > Updates > App installs says (InstallWays): FireFrame's own screen, Downloader, or
// Aurora Store. While the owner is in Downloader or Aurora Store, the apps still to come wait here, and the screen
// comes back with the next one when the home screen shows again.
final class AppInstalls {
    private AppInstalls() {}

    static String way(HomeScreen s) {
        return InstallWays.way(s.prefs.getString(InstallWays.KEY, InstallWays.DEF));
    }

    // One update, chosen in the menu.
    static void update(HomeScreen s, InstallWays.Entry e) {
        String way = way(s);
        if ("downloader".equals(way)) {
            AppUpdates.downloader(s, e.pkg, new ApkMirror.Update(e.version, e.code, e.page, e.bundle), null);
        } else if ("aurora".equals(way) && installed(s.ctx, InstallWays.AURORA_PKG)) {
            openInAurora(s.ctx, e.pkg);
        } else {
            installAll(s, Collections.singletonList(e));
        }
    }

    // Several apps, one after another: the setup guide's. Aurora Store comes first if it's the way and missing.
    static void installAll(HomeScreen s, List<InstallWays.Entry> apps) {
        String way = way(s);
        List<InstallWays.Entry> queue = new ArrayList<>();
        if ("aurora".equals(way) && !installed(s.ctx, InstallWays.AURORA_PKG) && anyFromStore(apps)) queue.add(InstallWays.aurora());
        queue.addAll(apps);
        InstallScreen.open(s, queue, way);
    }

    private static boolean anyFromStore(List<InstallWays.Entry> apps) {
        for (InstallWays.Entry e : apps) if (!e.direct()) return true;
        return false;
    }

    static void openInAurora(Context c, String pkg) {
        try {
            c.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=" + pkg)).setPackage(InstallWays.AURORA_PKG)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (RuntimeException e) {
            Toast.makeText(c, L.t("Couldn't open that"), Toast.LENGTH_LONG).show();
        }
    }

    static boolean installed(Context c, String pkg) {
        try {
            c.getPackageManager().getPackageInfo(pkg, 0);
            return true;
        } catch (PackageManager.NameNotFoundException e) {
            return false;
        }
    }

    // ---- The apps that wait while the owner is in another app ----

    private static SharedPreferences notes(Context c) {
        return AppUpdates.notes(c);
    }

    static void keep(Context c, List<InstallWays.Entry> rest) {
        if (rest.isEmpty()) cancelled(c);
        else notes(c).edit().putString("queue", InstallWays.encode(rest)).apply();
    }

    static void cancelled(Context c) {
        notes(c).edit().remove("queue").apply();
    }

    // When the home screen shows: the screen comes back with the apps that are still to come. After the home screen
    // has closed its layers, which it does on the way back from another app.
    static void resume(final HomeScreen s) {
        if (!(s.ctx instanceof Activity) || notes(s.ctx).getString("queue", null) == null) return;
        s.post(() -> {
            String kept = notes(s.ctx).getString("queue", null);
            if (kept == null || !s.layers.isEmpty()) return;
            cancelled(s.ctx);
            List<InstallWays.Entry> rest = InstallWays.decode(kept);
            if (!rest.isEmpty()) InstallScreen.open(s, rest, way(s));
        });
    }
}
