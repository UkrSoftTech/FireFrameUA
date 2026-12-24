package com.fireframe.home;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.Message;
import android.os.Messenger;
import android.os.RemoteException;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.IOException;
import java.io.InterruptedIOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

// FireFrame's own screen for installing apps, one after another: an update chosen in the menu, or the apps of
// the setup guide's last step. For each app, APKMirror's page loads hidden (ApkPageService), the owner presses
// Download, and the file is checked (ApkChecks) before Android's installer asks for the OK (AppInstaller). If
// anything fails, the screen says why and, unless the owner chose "Built-in only", offers Downloader instead.
final class InstallScreen implements AppInstaller.Answer {
    static final String LOOKING = "Looking for the apps…", PREPARING = "Preparing…", DOWNLOAD = "Download";
    static final String CHECKING = "Checking the file…", INSTALLED = "Installed", USE_DOWNLOADER = "Use Downloader";
    static final String MISSING = "APKMirror doesn't have it.", OFFLINE = "Couldn't reach APKMirror.";
    static final String NOT_EXPECTED = "The file isn't the one FireFrame expects.";
    static final String IN_DOWNLOADER = "Open in Downloader", IN_AURORA = "Open in Aurora Store", INSTALL = "Install";
    static final long NEXT_AFTER = 1500;

    private static InstallScreen open; // the one on screen, or null: one at a time

    final HomeScreen s;
    final Context c;
    final List<InstallWays.Entry> queue;
    final String[] trouble; // why an app can't be installed, found while looking it up
    final String way;        // InstallWays: auto, builtin, downloader or aurora
    final boolean fallback;  // Downloader when FireFrame's own way fails: not with "Built-in only"
    final Handler main = new Handler(Looper.getMainLooper());
    final File dir;
    FrameLayout layer;
    TextView name, line, text, status, label;
    FrameLayout button;
    Runnable action; // what the button does now; null while it waits
    int at = -1;
    boolean closed, handedOver;
    boolean withAndroid; // this app went to Android's installer, whose prompt closes FireFrame's layers on the way back
    Thread worker;
    Messenger service;
    ServiceConnection connection;
    ApkPage.Facts facts;
    boolean awaitingWeb; // a LOAD or PRESS was sent and its answer hasn't come
    List<File> apks; // checked and handed to Android: kept for another try after Cancel
    String installedCert;

    // way is the setting App installs (InstallWays.way).
    static void open(HomeScreen s, List<InstallWays.Entry> queue, String way) {
        if (queue.isEmpty()) return;
        if (open != null && !open.closed) return;
        open = new InstallScreen(s, queue, way);
        open.start();
    }

    private InstallScreen(HomeScreen s, List<InstallWays.Entry> queue, String way) {
        this.s = s;
        this.c = s.ctx.getApplicationContext();
        this.queue = new ArrayList<>(queue);
        this.trouble = new String[queue.size()];
        this.way = way;
        this.fallback = !"builtin".equals(way);
        this.dir = new File(c.getCacheDir(), "installs");
    }

    private void start() {
        dir.mkdirs();
        AppInstaller.clean(dir);
        layer = new FrameLayout(s.ctx);
        layer.addView(new GlassView(s, 0, 0xE6000000), new FrameLayout.LayoutParams(-1, -1));
        name = new TextView(s.ctx);
        line = new TextView(s.ctx);
        text = new TextView(s.ctx);
        status = new TextView(s.ctx);
        TextView hint = new TextView(s.ctx);
        s.style(name, 56, s.semibold);
        s.style(line, 32, s.medium);
        s.style(text, 30, s.medium);
        s.style(status, 30, s.medium);
        s.style(hint, 24, s.medium);
        line.setAlpha(0.85f);
        text.setAlpha(0.85f);
        text.setLineSpacing(0, 1.2f);
        status.setAlpha(0.85f);
        hint.setAlpha(0.55f);
        hint.setText(L.t("Back Cancel"));
        layer.addView(name, s.at(140, 90, -2, -2));
        layer.addView(line, s.at(140, 190, 1500, -2));
        layer.addView(text, s.at(140, 280, 1240, -2));
        layer.addView(status, s.at(140, 880, 1500, -2));
        layer.addView(hint, s.at(140, 960, -2, -2));
        button = s.focusTile(28, 1.04f);
        label = new TextView(s.ctx);
        s.style(label, 30, s.medium);
        label.setGravity(Gravity.CENTER);
        button.addView(label, new FrameLayout.LayoutParams(-1, -1));
        button.setOnClickListener(v -> { Runnable r = action; if (r != null) r.run(); });
        layer.addView(button, s.at(140, 740, 520, 100));
        layer.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            @Override public void onViewAttachedToWindow(View v) {}
            @Override public void onViewDetachedFromWindow(View v) { close(); }
        });
        s.openLayer(layer, null, button);
        if (needsLookup()) lookUp(); else show(0);
    }

    // ---- Looking up fresh apps on APKMirror ----

    private boolean needsLookup() {
        if ("aurora".equals(way)) return false; // Aurora Store finds the app itself
        for (InstallWays.Entry e : queue) if (e.page == null) return true;
        return false;
    }

    private void lookUp() {
        name.setText(L.t(LOOKING));
        wait(null);
        final int density = c.getResources().getDisplayMetrics().densityDpi;
        worker = new Thread(() -> {
            android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND);
            ApkMirror mirror = new ApkMirror(AppUpdates::read, () -> SystemClock.sleep(AppUpdates.PAUSE), Build.SUPPORTED_ABIS,
                    Build.VERSION.SDK_INT, density);
            boolean reached = true;
            for (int i = 0; i < queue.size() && !closed; i++) {
                InstallWays.Entry e = queue.get(i);
                if (e.page != null) continue;
                if (!reached) { trouble[i] = OFFLINE; continue; }
                try {
                    String page = mirror.findPage(e.pkg);
                    ApkMirror.Update u = page == null ? null : mirror.newest(page, "0", 0, null);
                    if (u == null) trouble[i] = MISSING;
                    else queue.set(i, new InstallWays.Entry(e.pkg, e.name, u.version, u.page, u.code, u.bundle, ""));
                } catch (ApkMirror.Gone g) {
                    trouble[i] = MISSING;
                } catch (IOException x) {
                    trouble[i] = OFFLINE; // ApkMirror asks nothing more after a failure, so neither do the others
                    reached = false;
                } catch (RuntimeException x) {
                    trouble[i] = MISSING; // a page that looks different: never a reason to crash
                    reached = false;
                }
            }
            main.post(() -> { if (!closed) show(0); });
        });
        worker.start();
    }

    // ---- One app ----

    private InstallWays.Entry entry() { return queue.get(at); }

    private boolean last() { return at >= queue.size() - 1; }

    private void show(int i) {
        if (closed) return;
        at = i;
        withAndroid = false;
        if (at >= queue.size()) { s.closeLayer(); return; }
        facts = null;
        apks = null;
        AppInstaller.clean(dir);
        InstallWays.Entry e = entry();
        name.setText(L.t(e.name));
        text.setText(InstallWays.AURORA_PKG.equals(e.pkg) ? L.t(InstallWays.AURORA_FIRST) : "");
        status.setText("");
        installedCert = AppInstaller.installedCert(c, e.pkg);
        if (trouble[at] != null) {
            line.setText("");
            failed(L.t(trouble[at]), false);
            return;
        }
        if (e.direct()) {
            line.setText(e.version + "  ·  " + L.t("from its developers"));
            if ("downloader".equals(way)) button(L.t(IN_DOWNLOADER), () -> handOver(() -> openDirect(e)));
            else ready(this::downloadDirect);
            return;
        }
        if ("aurora".equals(way)) {
            line.setText("Aurora Store");
            button(L.t(IN_AURORA), () -> handOver(() -> AppInstalls.openInAurora(s.ctx, e.pkg)));
            return;
        }
        line.setText(versions(e) + "  ·  " + L.t("from APKMirror"));
        if ("downloader".equals(way)) {
            button(L.t(IN_DOWNLOADER), () -> handOver(() -> openInDownloader(e)));
            return;
        }
        wait(L.t(PREPARING));
        connect(() -> send(ApkPageService.LOAD, e.page));
    }

    private String versions(InstallWays.Entry e) {
        try {
            String now = c.getPackageManager().getPackageInfo(e.pkg, 0).versionName;
            return now + " → " + e.version;
        } catch (PackageManager.NameNotFoundException x) {
            return e.version;
        }
    }

    private static String mb(long bytes) {
        return String.format(Locale.ROOT, "%.1f", bytes / 1048576.0);
    }

    private void wait(String text) {
        action = null;
        label.setText(text == null ? "" : text);
        button.setAlpha(0.5f);
    }

    private void ready(Runnable r) {
        action = r;
        label.setText(L.t(DOWNLOAD));
        button.setAlpha(1);
        button.requestFocus();
    }

    private void button(String text, Runnable r) {
        action = r;
        label.setText(text);
        button.setAlpha(1);
        button.requestFocus();
    }

    // Says why, and offers the way on: Downloader, or the next app.
    private void failed(String why, boolean offerDownloader) {
        if (closed) return;
        withAndroid = false; // Android is done with this app: Back from here drops the apps still to come
        status.setText(why);
        final InstallWays.Entry e = entry();
        if (offerDownloader && fallback) {
            button(L.t(USE_DOWNLOADER), () -> handOver(() -> { if (e.direct()) openDirect(e); else openInDownloader(e); }));
        } else {
            button(L.t(last() ? "Finish" : "Next"), () -> show(at + 1));
        }
    }

    // ---- Another app takes over ----

    // The owner goes to Downloader or Aurora Store. The apps after this one wait in AppInstalls, and the screen comes
    // back with them when the home screen shows again.
    private void handOver(Runnable open) {
        AppInstalls.keep(c, new ArrayList<>(queue.subList(at + 1, queue.size())));
        handedOver = true;
        s.closeLayer();
        open.run();
    }

    private void openInDownloader(InstallWays.Entry e) {
        AppUpdates.downloader(s, e.pkg, new ApkMirror.Update(e.version, e.code, e.page, e.bundle), null);
    }

    private void openDirect(InstallWays.Entry e) {
        if (Downloader.ready(s.ctx)) Downloader.open(s.ctx, e.page);
    }

    // ---- The hidden page ----

    private void connect(final Runnable then) {
        if (service != null) { then.run(); return; }
        final Runnable[] once = {then};
        connection = new ServiceConnection() {
            @Override public void onServiceConnected(ComponentName n, IBinder b) {
                service = new Messenger(b);
                Runnable r = once[0];
                once[0] = null; // Android binds again after the process died: that loads nothing by itself
                if (!closed && r != null) r.run();
            }

            // The :web process died (a crash, or Android short of memory). Its timers died with it.
            @Override public void onServiceDisconnected(ComponentName n) {
                service = null;
                try { c.unbindService(this); } catch (IllegalArgumentException e) { /* already gone */ }
                if (connection == this) connection = null;
                if (!closed && awaitingWeb) {
                    awaitingWeb = false;
                    failed(L.t(facts == null ? ApkPage.PAGE_FAILED : ApkPage.NO_DOWNLOAD), true);
                }
            }
        };
        if (!c.bindService(new Intent(c, ApkPageService.class), connection, Context.BIND_AUTO_CREATE)) {
            connection = null;
            failed(L.t(ApkPage.PAGE_FAILED), true);
        }
    }

    private final Messenger replies = new Messenger(new Handler(Looper.getMainLooper(), m -> {
        answered(m);
        return true;
    }));

    private void send(int what, String page) {
        awaitingWeb = true;
        Message m = Message.obtain(null, what);
        m.replyTo = replies;
        if (page != null) {
            Bundle b = new Bundle();
            b.putString("page", page);
            m.setData(b);
        }
        try {
            service.send(m);
        } catch (RemoteException | NullPointerException e) {
            failed(L.t(ApkPage.PAGE_FAILED), true);
        }
    }

    private void answered(Message m) {
        if (closed || at < 0 || at >= queue.size()) return;
        Bundle b = m.getData();
        final InstallWays.Entry e = entry();
        awaitingWeb = false;
        if (m.what == ApkPageService.FAILED) {
            failed(L.t(b.getString("reason", ApkPage.PAGE_FAILED)), true);
        } else if (m.what == ApkPageService.READY) {
            facts = new ApkPage.Facts(b.getString("pkg", ""), b.getString("version", ""), b.getLong("code"), b.getLong("bytes"),
                    b.getString("sha256", ""), b.getString("cert"), "", b.getBoolean("bundle"));
            String early = ApkChecks.before(facts, e.pkg, e.code, installedCert);
            if (early != null) { failed(L.t(early), true); return; }
            if (facts.bytes > 0) line.setText(versions(e) + "  ·  " + String.format(L.t("%s MB"), mb(facts.bytes)) + "  ·  " + L.t("from APKMirror"));
            ready(() -> {
                wait(L.t("Downloading…"));
                send(ApkPageService.PRESS, null);
            });
        } else if (m.what == ApkPageService.FILE) {
            final File file = new File(dir, e.pkg + (facts.bundle ? ".apkm" : ".apk"));
            work(() -> {
                AppInstaller.download(b.getString("url"), b.getString("agent"), b.getString("cookies"), b.getString("referer"), file, this::progress);
                checking();
                String sha = AppInstaller.sha256(file);
                List<File> apks = facts.bundle ? AppInstaller.unpack(file, new File(dir, e.pkg), Build.SUPPORTED_ABIS) : AppInstaller.one(file);
                ApkChecks.Found found = AppInstaller.inspect(c, apks.get(0), sha);
                String problem = ApkChecks.problem(facts, e.pkg, e.code, installedCert, found);
                if (problem != null) throw new AppInstaller.Refused(problem);
                return apks;
            });
        }
    }

    // ---- A file of its own: Aurora Store, TV Bro ----

    private void downloadDirect() {
        final InstallWays.Entry e = entry();
        final File file = new File(dir, e.pkg + ".apk");
        wait(L.t("Downloading…"));
        work(() -> {
            AppInstaller.download(e.page, "FireFrame", null, null, file, this::progress);
            checking();
            String sha = AppInstaller.sha256(file);
            if (!sha.equalsIgnoreCase(e.sha256)) throw new AppInstaller.Refused(NOT_EXPECTED);
            ApkChecks.Found found = AppInstaller.inspect(c, file, sha);
            if (!found.pkg.equals(e.pkg)) throw new AppInstaller.Refused(NOT_EXPECTED);
            return AppInstaller.one(file);
        });
    }

    // ---- Downloading, checking, installing ----

    interface Work { List<File> run() throws IOException; }

    private void work(final Work w) {
        final InstallWays.Entry e = entry();
        final int which = at;
        worker = new Thread(() -> {
            try {
                final List<File> apks = w.run();
                main.post(() -> {
                    if (closed || at != which) return;
                    status.setText("");
                    this.apks = apks;
                    withAndroid = true;
                    AppInstaller.install(c, e.pkg, apks, s.ctx instanceof HomeService, this);
                });
            } catch (InterruptedIOException x) {
                // cancelled
            } catch (IOException | RuntimeException x) {
                // A RuntimeException is a file or page that Android or the parser didn't expect: never a reason to crash.
                final String why = x instanceof AppInstaller.Refused ? x.getMessage() : AppInstaller.BROKE_OFF;
                main.post(() -> { if (!closed && at == which) failed(L.t(why), true); });
            }
        });
        worker.start();
    }

    private long shown;

    private void progress(final long done, final long total) {
        long now = SystemClock.elapsedRealtime();
        if (now - shown < 500) return;
        shown = now;
        main.post(() -> {
            if (closed) return;
            String of = total > 0 ? String.format(L.t("%s / %s MB"), mb(done), mb(total)) : String.format(L.t("%s MB"), mb(done));
            status.setText(of);
        });
    }

    private void checking() {
        main.post(() -> { if (!closed) { status.setText(L.t(CHECKING)); wait(L.t(CHECKING)); } });
    }

    // Android's prompt is up. If the owner leaves it (Home) and comes back here, OK shows it again.
    @Override public void prompt() {
        if (closed) return;
        status.setText("");
        button(L.t("Confirm on the TV"), () -> AppInstaller.reprompt(c));
    }

    @Override public void installed() {
        if (closed) return;
        status.setText(L.t(INSTALLED));
        wait(L.t(INSTALLED));
        final int which = at;
        main.postDelayed(() -> { if (!closed && at == which) show(at + 1); }, NEXT_AFTER);
    }

    // The owner said no in Android's prompt: nothing failed, and the file is still here for another try.
    @Override public void declined() {
        if (closed || apks == null) return;
        final InstallWays.Entry e = entry();
        final List<File> files = apks;
        status.setText("");
        withAndroid = false;
        button(L.t(INSTALL), () -> {
            wait(L.t("Confirm on the TV"));
            withAndroid = true;
            AppInstaller.install(c, e.pkg, files, s.ctx instanceof HomeService, this);
        });
    }

    @Override public void failed(String text) {
        if (!closed) failed(text, true);
        else Toast.makeText(c, text, Toast.LENGTH_LONG).show(); // the screen went with Android's prompt
    }

    // Back, Home, or the last app done: everything stops, and the hidden page's process goes.
    private void close() {
        if (closed) return;
        closed = true;
        if (open == this) open = null;
        if (withAndroid && !handedOver) {
            // Not Back: coming back from Android's prompt closes FireFrame's layers. The apps after this one come
            // back with the home screen; this one is Android's to finish.
            AppInstalls.keep(c, new ArrayList<>(queue.subList(at + 1, queue.size())));
            handedOver = true;
        }
        if (worker != null) worker.interrupt();
        if (connection != null) {
            try { c.unbindService(connection); } catch (IllegalArgumentException e) { /* already gone */ }
            connection = null;
        }
        service = null;
        AppInstaller.clean(dir);
        if (!handedOver) AppInstalls.cancelled(c); // Back or Home: the apps still to come are dropped too
    }
}
