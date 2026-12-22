package com.fireframe.home;

import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInstaller;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.widget.Toast;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.security.MessageDigest;

// Installs TV Bro from the payment hint (see PaymentHint), as Updater does it for FireFrame: straight into Android's
// installer, which asks for the OK. Not through Downloader, which fetches such a link twice when it wasn't running, and
// then asks twice. Afterwards the website opens in TV Bro.
public class BrowserInstall extends BroadcastReceiver {
    private static final String SITE = "site";
    private static boolean running; // on the main thread only

    static void start(final Context c, final String site) {
        if (running) return;
        running = true;
        toast(c, L.t("Downloading TV Bro…"));
        new Thread(() -> {
            boolean ok = download(c, site);
            new Handler(Looper.getMainLooper()).post(() -> {
                running = false;
                if (!ok) toast(c, L.t("Couldn't install TV Bro. Check the Wi-Fi and try again."));
            });
        }).start();
    }

    private static boolean download(Context c, String site) {
        PackageInstaller pi = c.getPackageManager().getPackageInstaller();
        int id = -1;
        try {
            // Android keeps the file of an attempt that was cancelled when it asked to allow FireFrame to install apps.
            for (PackageInstaller.SessionInfo old : pi.getMySessions()) {
                if (PaymentHints.TV_BRO.equals(old.getAppPackageName())) pi.abandonSession(old.getSessionId());
            }
            PackageInstaller.SessionParams params = new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
            params.setAppPackageName(PaymentHints.TV_BRO);
            id = pi.createSession(params);
            try (PackageInstaller.Session s = pi.openSession(id)) {
                MessageDigest sha = MessageDigest.getInstance("SHA-256");
                try (InputStream in = Updater.open(PaymentHints.TV_BRO_APK); OutputStream out = s.openWrite("tvbro.apk", 0, -1)) {
                    byte[] buf = new byte[64 * 1024];
                    for (int n; (n = in.read(buf)) > 0; ) {
                        out.write(buf, 0, n);
                        sha.update(buf, 0, n);
                    }
                    s.fsync(out);
                }
                // Only the very file that was tried on a TV.
                if (!PaymentHints.TV_BRO_SHA256.equals(PaymentHints.hex(sha.digest()))) throw new IOException("Another file than expected");
                // The installer adds its result to this intent, so it has to be mutable.
                int flags = PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 31 ? 0x02000000 : 0);
                Intent result = new Intent(c, BrowserInstall.class).putExtra(SITE, site);
                s.commit(PendingIntent.getBroadcast(c, id, result, flags).getIntentSender());
            }
            return true;
        } catch (Exception e) {
            Log.w("FireFrame", "No TV Bro", e);
            try { if (id >= 0) pi.abandonSession(id); } catch (RuntimeException gone) { /* already closed */ }
            return false;
        }
    }

    // The installer's answer: show its "Install?" prompt, open the website, or say that it failed.
    @Override
    public void onReceive(Context c, Intent i) {
        int status = i.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE);
        if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            Intent confirm = i.getParcelableExtra(Intent.EXTRA_INTENT);
            if (confirm != null) c.startActivity(confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } else if (status == PackageInstaller.STATUS_SUCCESS) {
            PaymentHint.openSite(c, i.getStringExtra(SITE), PaymentHints.TV_BRO);
        } else if (status != PackageInstaller.STATUS_FAILURE_ABORTED) { // aborted: the owner said no
            Log.w("FireFrame", "TV Bro wasn't installed: " + i.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE));
            toast(c, L.t("Couldn't install TV Bro. Check the Wi-Fi and try again."));
        }
    }

    private static void toast(Context c, String text) {
        Toast.makeText(c, text, Toast.LENGTH_LONG).show();
    }
}
