package com.fireframe.home;

import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageInstaller;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InterruptedIOException;
import java.io.OutputStream;
import java.lang.ref.WeakReference;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Enumeration;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

// Downloads an app's file, reads what it is, and hands it to Android's installer, which asks for the OK on the TV.
// Like FireFrame's own updates in Updater, but for other apps, and for bundles of several APKs. One at a time.
// InstallScreen drives it; the installer's answer comes back here.
public class AppInstaller extends BroadcastReceiver {
    static final long MOST_FILE = 500L * 1024 * 1024;
    static final String BROKE_OFF = "The download broke off.";
    static final String NO_SPACE = "Not enough space on the TV.";
    static final String BAD_BUNDLE = "Android can't read this bundle.";
    static final String NOT_INSTALLED = "Android didn't install it: %s";

    interface Progress { void at(long done, long total); }

    // Called on the main thread. failed gets the text to show, already translated. declined: Cancel in Android's prompt.
    interface Answer { void prompt(); void installed(); void declined(); void failed(String text); }

    // A reason to stop that the screen shows: its message is one of the English texts above.
    static final class Refused extends IOException {
        Refused(String reason) { super(reason); }
    }

    // Only used on the main thread.
    static final UpdateStep step = new UpdateStep();
    private static WeakReference<Answer> waiting = new WeakReference<>(null);
    private static boolean overlay;
    private static Intent confirm; // Android's prompt for the session that waits for the OK

    // Shows Android's prompt again, if one waits for the OK: the owner may have left it with Home. False if none waits.
    static boolean reprompt(Context c) {
        if (step.now != UpdateStep.CONFIRM || confirm == null) return false;
        try {
            if (c.getPackageManager().getPackageInstaller().getSessionInfo(step.session) == null) return false;
            c.startActivity(confirm);
            return true;
        } catch (RuntimeException e) {
            return false;
        }
    }

    // ---- Downloading ----

    // One connection, no retries. A file that ends early, or a redirect away from https, is refused.
    static void download(String url, String agent, String cookies, String referer, File to, Progress p) throws IOException {
        HttpURLConnection h = (HttpURLConnection) new URL(url).openConnection();
        try {
            if (agent != null) h.setRequestProperty("User-Agent", agent);
            if (cookies != null && !cookies.isEmpty()) h.setRequestProperty("Cookie", cookies);
            if (referer != null) h.setRequestProperty("Referer", referer);
            h.setConnectTimeout(15000);
            h.setReadTimeout(30000);
            if (h.getResponseCode() != 200 || !"https".equals(h.getURL().getProtocol())) throw new Refused(BROKE_OFF);
            long total = h.getContentLength();
            if (total > MOST_FILE) throw new Refused(BROKE_OFF);
            File dir = to.getParentFile();
            if (dir != null && total > dir.getUsableSpace()) throw new Refused(NO_SPACE);
            long done = 0;
            try (InputStream in = h.getInputStream(); OutputStream out = new FileOutputStream(to)) {
                byte[] buf = new byte[64 * 1024];
                for (int n; (n = in.read(buf)) > 0; ) {
                    if (Thread.currentThread().isInterrupted()) throw new InterruptedIOException();
                    out.write(buf, 0, n);
                    done += n;
                    if (done > MOST_FILE) throw new Refused(BROKE_OFF);
                    p.at(done, total);
                }
            }
            if (total > 0 && done != total) throw new Refused(BROKE_OFF);
        } catch (Refused | InterruptedIOException e) {
            throw e;
        } catch (IOException e) {
            throw new Refused(BROKE_OFF);
        } finally {
            h.disconnect();
        }
    }

    // ---- What the file is ----

    // The APKs of a bundle to install on this TV, unpacked into dir. base.apk comes first.
    static List<File> unpack(File apkm, File dir, String[] abis) throws IOException {
        List<File> out = new ArrayList<>();
        try (ZipFile zip = new ZipFile(apkm)) {
            List<String> names = new ArrayList<>();
            for (Enumeration<? extends ZipEntry> e = zip.entries(); e.hasMoreElements(); ) names.add(e.nextElement().getName());
            List<String> chosen = ApkChecks.splits(names, abis);
            if (chosen.isEmpty()) throw new Refused(BAD_BUNDLE);
            if (!dir.isDirectory() && !dir.mkdirs()) throw new Refused(NO_SPACE);
            for (String name : chosen) {
                File f = new File(dir, name);
                try (InputStream in = zip.getInputStream(zip.getEntry(name)); OutputStream o = new FileOutputStream(f)) {
                    byte[] buf = new byte[64 * 1024];
                    for (int n; (n = in.read(buf)) > 0; ) o.write(buf, 0, n);
                }
                out.add(f);
            }
        } catch (Refused e) {
            throw e;
        } catch (IOException e) {
            throw new Refused(BAD_BUNDLE); // not a plain zip of APKs
        }
        return out;
    }

    static String sha256(File f) throws IOException {
        try (InputStream in = new FileInputStream(f)) {
            return ApkChecks.sha256(in);
        }
    }

    // Package, version code and signer of an APK file. The signer is null if Android doesn't say.
    @SuppressWarnings("deprecation")
    static ApkChecks.Found inspect(Context c, File apk, String sha256) throws Refused {
        PackageManager pm = c.getPackageManager();
        PackageInfo p = null;
        if (Build.VERSION.SDK_INT >= 28) p = pm.getPackageArchiveInfo(apk.getPath(), PackageManager.GET_SIGNING_CERTIFICATES);
        String cert = null;
        if (p != null && p.signingInfo != null && p.signingInfo.getApkContentsSigners().length > 0) {
            cert = ApkChecks.sha1(p.signingInfo.getApkContentsSigners()[0].toByteArray());
        } else {
            PackageInfo old = pm.getPackageArchiveInfo(apk.getPath(), PackageManager.GET_SIGNATURES);
            if (old != null) p = old;
            if (old != null && old.signatures != null && old.signatures.length > 0) cert = ApkChecks.sha1(old.signatures[0].toByteArray());
        }
        if (p == null) throw new Refused(ApkChecks.WRONG_FILE); // not an APK at all
        return new ApkChecks.Found(p.packageName, p.versionCode, sha256, cert);
    }

    // The SHA-1 of the installed app's signing certificate, or null if it isn't installed.
    @SuppressWarnings("deprecation")
    static String installedCert(Context c, String pkg) {
        try {
            Signature[] s = c.getPackageManager().getPackageInfo(pkg, PackageManager.GET_SIGNATURES).signatures;
            return s == null || s.length == 0 ? "" : ApkChecks.sha1(s[0].toByteArray()); // "" if installed but unread
        } catch (PackageManager.NameNotFoundException e) {
            return null;
        }
    }

    // ---- Installing ----

    // Hands the APKs to Android in one session. a hears the rest. fromOverlay: started from FireFrame's copy over
    // Amazon's home screen, which would cover Android's prompt on Fire OS 7, so it steps aside first.
    static void install(final Context c, final String pkg, final List<File> apks, boolean fromOverlay, final Answer a) {
        if (step.now == UpdateStep.CONFIRM) {
            // A prompt left with Home never answers. The owner is starting another install, so the old one goes.
            PackageInstaller pi = c.getPackageManager().getPackageInstaller();
            try {
                if (pi.getSessionInfo(step.session) != null) pi.abandonSession(step.session);
            } catch (RuntimeException e) {
                // already gone
            }
            step.ended(step.session);
            confirm = null;
        }
        if (!step.start()) {
            a.failed(String.format(L.t(NOT_INSTALLED), L.t("Confirm on the TV")));
            return;
        }
        waiting = new WeakReference<>(a);
        overlay = fromOverlay;
        final Handler main = new Handler(Looper.getMainLooper());
        new Thread(() -> {
            PackageInstaller pi = c.getPackageManager().getPackageInstaller();
            int id = -1;
            try {
                PackageInstaller.SessionParams params = new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
                params.setAppPackageName(pkg);
                id = pi.createSession(params);
                PackageInstaller.Session s = pi.openSession(id);
                for (File f : apks) {
                    try (InputStream in = new FileInputStream(f); OutputStream out = s.openWrite(f.getName(), 0, f.length())) {
                        byte[] buf = new byte[64 * 1024];
                        for (int n; (n = in.read(buf)) > 0; ) out.write(buf, 0, n);
                        s.fsync(out);
                    }
                }
                final int session = id;
                main.post(() -> step.committed(session));
                Intent answer = new Intent(c, AppInstaller.class).addFlags(Intent.FLAG_RECEIVER_FOREGROUND);
                int flags = PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 31 ? 0x02000000 : 0); // mutable: the installer adds its result
                s.commit(PendingIntent.getBroadcast(c, id, answer, flags).getIntentSender());
                s.close();
            } catch (Exception e) {
                if (id >= 0) pi.abandonSession(id);
                final String why = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
                main.post(() -> { step.ended(step.session); a.failed(String.format(L.t(NOT_INSTALLED), why)); });
            }
        }).start();
    }

    @Override
    public void onReceive(Context c, Intent i) {
        int status = i.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE);
        int session = i.getIntExtra(PackageInstaller.EXTRA_SESSION_ID, -1);
        Answer a = waiting.get();
        if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            Intent confirm = i.getParcelableExtra(Intent.EXTRA_INTENT);
            if (confirm == null || !step.asked(session)) return;
            if (overlay) HomeService.pause(false);
            try {
                AppInstaller.confirm = confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                c.startActivity(AppInstaller.confirm);
                if (a != null) a.prompt();
            } catch (RuntimeException e) {
                step.ended(session);
                if (a != null) a.failed(String.format(L.t(NOT_INSTALLED), e.getClass().getSimpleName()));
            }
            return;
        }
        if (!step.ended(session)) return; // an older session's answer
        confirm = null;
        AppUpdates.refresh();
        if (a == null) return;
        if (status == PackageInstaller.STATUS_SUCCESS) {
            a.installed();
        } else if (status == PackageInstaller.STATUS_FAILURE_ABORTED) {
            a.declined();
        } else {
            String m = i.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE);
            a.failed(String.format(L.t(NOT_INSTALLED), m == null ? String.valueOf(status) : m));
        }
    }

    static void clean(File dir) {
        File[] files = dir.listFiles();
        if (files != null) for (File f : files) { if (f.isDirectory()) clean(f); f.delete(); }
    }

    static List<File> one(File f) {
        return Collections.singletonList(f);
    }
}
