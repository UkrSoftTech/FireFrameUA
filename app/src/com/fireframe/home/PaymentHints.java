package com.fireframe.home;

import java.util.HashMap;
import java.util.Map;

// Apps that can only be paid through Google Play here, and the message each shows when that fails. For another app,
// add an entry to APPS and its QR code to assets/pay, see docs/CONTRIBUTING.md. Only for one whose payment was seen to
// fail on a TV: a hint would be in the way of an app that takes cards itself.
final class PaymentHints {
    private PaymentHints() {}

    static final class App {
        final String pkg, name, site, picture;
        final String[] messages; // a part of the message is enough, in each of the app's languages

        App(String pkg, String name, String site, String picture, String... messages) {
            this.pkg = pkg;
            this.name = name;
            this.site = site;
            this.picture = picture;
            this.messages = messages;
        }
    }

    // The browsers that the card can open the website in. MEGOGO turns Silk away by its name and offers no payment there
    // (seen on 2026-12-21), but takes TV Bro.
    static final String TV_BRO = "com.phlox.tvwebbrowser", SILK = "com.amazon.cloud9";

    // The version that was tried on a TV, without Firefox's engine: 4 MB instead of more than 150. TV Bro looks for
    // later versions itself.
    static final String TV_BRO_APK = "https://github.com/truefedex/tv-bro/releases/download/v3.2.0/tvbro-3.2.0-generic-geckoExcluded.apk";
    static final String TV_BRO_SHA256 = "4e610697825f57b468c5da13a66b9473411d0a39282d2cf4759ca475613de510";

    static String hex(byte[] bytes) {
        StringBuilder out = new StringBuilder();
        for (byte b : bytes) out.append(String.format("%02x", b));
        return out.toString();
    }

    // The one to use, or null.
    static String browser(boolean tvBro, boolean silk) {
        return tvBro ? TV_BRO : silk ? SILK : null;
    }

    static final App[] APPS = {
        // Says that it forgot to put a price in, when no way to pay is left. Texts of version 4.15.0.
        new App("com.megogo.application", "MEGOGO", "megogo.net", "pay/megogo.png",
                "Схоже ми забули вказати ціну",
                "Похоже мы забыли указать цену",
                "It seems we have forgotten to put a price in",
                "Біз бағаны қосуды ұмытып кеткен",
                "zapomnieliśmy podać cenę",
                "am uitat să specificăm prețul",
                "Šķiet, ka cena nav norādīta"),
    };

    // The app whose payment just failed for want of Google Play, or null.
    static App find(String pkg, CharSequence message) {
        if (pkg == null || message == null) return null;
        String text = message.toString();
        for (App app : APPS) {
            if (!app.pkg.equals(pkg)) continue;
            for (String part : app.messages) if (text.contains(part)) return app;
        }
        return null;
    }

    // The German texts. They are here and not in L, so that taking over a later FireFrame stays easy.
    static final Map<String, String> DE = new HashMap<>();
    static {
        DE.put("This TV has no Google Play", "Auf diesem TV gibt es kein Google Play");
        DE.put("%s only takes payments through Google Play here, so the purchase didn't work.", "%s nimmt Zahlungen hier nur über Google Play an, deshalb hat der Kauf nicht geklappt.");
        DE.put("Buy at %s on your phone, with the same account, and watch it here.", "Kaufe auf %s mit dem Handy, mit demselben Konto, und schau hier.");
        DE.put("Got it", "Verstanden");
        DE.put("Open here in Silk", "Hier in Silk öffnen");
        DE.put("Open here in TV Bro", "Hier in TV Bro öffnen");
        DE.put("To buy on this TV, install the TV Bro browser.", "Um auf diesem TV zu kaufen, installiere den Browser TV Bro.");
        DE.put("Install TV Bro", "TV Bro installieren");
        DE.put("Downloading TV Bro…", "TV Bro wird heruntergeladen…");
        DE.put("Couldn't install TV Bro. Check the Wi-Fi and try again.", "TV Bro konnte nicht installiert werden. Prüfe das WLAN und versuche es noch einmal.");
    }
}
