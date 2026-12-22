package com.fireframe.home;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.widget.Toast;

// The one way to get apps from the web: everything goes through the Downloader app, where the owner sees what is
// downloaded, and Android asks before it's installed. AppUpdates opens its pages here, and PaymentHint TV Bro's file.
final class Downloader {
    private Downloader() {}

    static final String PKG = "com.esaba.downloader";

    // If it's missing, says so and opens its page in the Appstore.
    static boolean ready(Context c) {
        try {
            c.getPackageManager().getPackageInfo(PKG, 0);
            return true;
        } catch (PackageManager.NameNotFoundException e) {
            toast(c, L.t("Install Downloader first. It opens the download pages."));
            HomeService.pause(false); // on Fire OS 7 it would cover the Appstore, see HomeScreen.launch
            start(c, new Intent(Intent.ACTION_VIEW, Uri.parse("amzn://apps/android?p=" + PKG)));
            return false;
        }
    }

    // Opens a page, or downloads a file and offers to install it. Downloader takes no ordinary web links on a Fire TV,
    // but these are made for other apps. It's started afresh: otherwise Android only brings it back as it was left when
    // it gets the same link again, with the dialog about the last file, or empty.
    static void open(Context c, String url) {
        start(c, new Intent(Intent.ACTION_VIEW, Uri.parse("downloader://" + url)).setPackage(PKG)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK));
    }

    // For a file that Downloader installs itself. With its dialog left open, it can download the next file twice.
    static void remindOfDone(Context c) {
        toast(c, L.t("After the installation, choose Done in Downloader."));
    }

    private static void start(Context c, Intent i) {
        try {
            c.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (RuntimeException e) {
            toast(c, L.t("Couldn't open that"));
        }
    }

    private static void toast(Context c, String text) {
        Toast.makeText(c, text, Toast.LENGTH_LONG).show();
    }
}
