package com.fireframe.home;

import java.io.IOException;
import java.net.UnknownHostException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

// The updates of sideloaded apps: which apps are checked, what is remembered of them, and what is offered.
// Plain Java, so test.sh can check it without Android. AppUpdates has the rest.
final class AppCheck {
    static final long DAY = 24 * 60 * 60 * 1000L;
    static final long SEARCH_AGAIN = 30 * DAY; // for an app that APKMirror didn't have
    static final long OFFLINE = 10 * 60 * 1000L;
    static final int MOST_ROWS = 10;           // FireFrame's menu doesn't scroll

    // Where the notes are kept. get gives null if there is none, and put(key, null) removes one.
    interface Store {
        String get(String key);
        void put(String key, String value);
    }

    // An installed app. source is the app that installed it, or null.
    static final class App {
        final String pkg, name, version, source;
        final long code;
        final boolean system; // came with the TV

        App(String pkg, String name, String version, long code, String source, boolean system) {
            this.pkg = pkg;
            this.name = name;
            this.version = version == null ? "" : version;
            this.code = code;
            this.source = source;
            this.system = system;
        }
    }

    private final Store store;

    AppCheck(Store store) { this.store = store; }

    // Nothing else updates this app. self is FireFrame's own package: it has an updater of its own.
    static boolean sideloaded(App a, String self) {
        return !a.system && !a.pkg.equals(self) && !"com.amazon.venezia".equals(a.source) && !"com.android.vending".equals(a.source);
    }

    // span has passed since at. So it has if at is in the future: the clock is wrong until a Fire TV is online.
    static boolean due(long at, long now, long span) {
        return Math.abs(now - at) >= span;
    }

    // The time to note for a check that ended with failure, or with null. If the TV was offline, APKMirror wasn't
    // asked at all, so the next check may come after 10 minutes and not after a day.
    static long noted(long now, Throwable failure) {
        return offline(failure) ? now - DAY + OFFLINE : now;
    }

    static boolean offline(Throwable failure) {
        return failure instanceof UnknownHostException;
    }

    // Checks all these apps. What is found is kept app by app, also if APKMirror refuses halfway.
    void run(List<App> apps, ApkMirror mirror, long now) throws IOException {
        for (App a : apps) {
            String page = page(a);
            if (page == null) {
                if (!due(number(store.get("looked:" + a.pkg)), now, SEARCH_AGAIN)) continue;
                page = mirror.findPage(a.pkg);
                store.put("page:" + a.pkg, page);
                store.put("looked:" + a.pkg, page == null ? String.valueOf(now) : null);
                if (page == null) continue;
            }
            try {
                keep(a, mirror.newest(page, a.version, a.code, kept(a)));
            } catch (ApkMirror.Gone e) {
                store.put("page:" + a.pkg, null); // the next check searches for it again
                keep(a, null);
            }
        }
    }

    // Where APKMirror has the app, as "developer/app", or null if that isn't known.
    String page(App a) {
        return store.get("page:" + a.pkg);
    }

    // The update that was found, or null. It's gone as soon as it, or something newer, is installed.
    ApkMirror.Update update(App a) {
        ApkMirror.Update u = kept(a);
        return u != null && u.code > a.code ? u : null;
    }

    // The apps to show: those that APKMirror has, the ones with an update first.
    List<App> listed(List<App> apps) {
        List<App> out = new ArrayList<>();
        for (App a : apps) if (page(a) != null) out.add(a);
        Collections.sort(out, (a, b) -> {
            boolean first = update(a) != null, second = update(b) != null;
            return first != second ? (first ? -1 : 1) : a.name.compareToIgnoreCase(b.name);
        });
        return out.size() > MOST_ROWS ? out.subList(0, MOST_ROWS) : out;
    }

    private void keep(App a, ApkMirror.Update u) {
        store.put("update:" + a.pkg, u == null ? null : u.version + "|" + u.code + "|" + u.page + "|" + u.bundle);
    }

    private ApkMirror.Update kept(App a) {
        String note = store.get("update:" + a.pkg);
        String[] parts = note == null ? new String[0] : note.split("\\|");
        if (parts.length != 4 || number(parts[1]) == 0) return null;
        return new ApkMirror.Update(parts[0], number(parts[1]), parts[2], "true".equals(parts[3]));
    }

    private static long number(String text) {
        try { return Long.parseLong(text); } catch (NumberFormatException e) { return 0; } // also if text is null
    }
}
