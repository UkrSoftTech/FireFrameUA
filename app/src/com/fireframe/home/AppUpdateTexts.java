package com.fireframe.home;

import java.util.HashMap;
import java.util.Map;

// The German texts of the app updates. They are here and not in L, so that taking over a later FireFrame stays
// easy. The Ukrainian ones are in Uk.
final class AppUpdateTexts {
    private AppUpdateTexts() {}

    static final Map<String, String> DE = new HashMap<>();
    static {
        DE.put("Update to %s", "Auf %s aktualisieren");
        DE.put("%s is out. Update it from Settings, top right.", "%s ist da. Aktualisiere es in den Einstellungen oben rechts.");
        DE.put("After the download, open the file with APKMirror Installer, from the list of apps.", "Öffne die Datei nach dem Download mit APKMirror Installer aus der App-Liste.");
        DE.put("After the installation, choose Done in Downloader.", "Wähle nach der Installation Done in Downloader.");
        DE.put("Install Downloader first. It opens the download pages.", "Installiere zuerst Downloader. Damit öffnen sich die Download-Seiten.");
        DE.put("Install APKMirror Installer first. It installs the downloaded file.", "Installiere zuerst APKMirror Installer. Damit wird die geladene Datei installiert.");
        // One-step installs
        DE.put("Looking for the apps…", "Apps werden gesucht…");
        DE.put("Preparing…", "Wird vorbereitet…");
        DE.put("Download", "Herunterladen");
        DE.put("Checking the file…", "Datei wird geprüft…");
        DE.put("Installed", "Installiert");
        DE.put("Use Downloader", "Downloader verwenden");
        DE.put("Install", "Installieren");
        DE.put("from APKMirror", "von APKMirror");
        DE.put("from its developers", "von den Entwicklern");
        DE.put("%s MB", "%s MB");
        DE.put("%s / %s MB", "%s / %s MB");
        DE.put("APKMirror's page didn't open.", "Die Seite von APKMirror ging nicht auf.");
        DE.put("APKMirror didn't start the download.", "APKMirror hat den Download nicht gestartet.");
        DE.put("APKMirror doesn't have it.", "APKMirror hat es nicht.");
        DE.put("Couldn't reach APKMirror.", "APKMirror war nicht erreichbar.");
        DE.put("The download broke off.", "Der Download brach ab.");
        DE.put("Not enough space on the TV.", "Nicht genug Platz auf dem Fernseher.");
        DE.put("The file isn't the one APKMirror lists.", "Die Datei ist nicht die, die APKMirror angibt.");
        DE.put("The file isn't the one FireFrame expects.", "Die Datei ist nicht die, die FireFrame erwartet.");
        DE.put("The app is signed by someone else than the installed one.", "Die App ist von jemand anderem signiert als die installierte.");
        DE.put("FireFrame can't check who signed the app.", "FireFrame kann nicht prüfen, wer die App signiert hat.");
        DE.put("Android can't read this bundle.", "Android kann dieses Paket nicht lesen.");
        DE.put("Android didn't install it: %s", "Android hat es nicht installiert: %s");
        DE.put("App installs", "App-Installation");
        DE.put("Built-in only", "Nur eingebaut");
        DE.put("Downloader", "Downloader");
        DE.put("Aurora Store", "Aurora Store");
        DE.put("Open in Downloader", "In Downloader öffnen");
        DE.put("Open in Aurora Store", "In Aurora Store öffnen");
        // Ukrainian apps in the setup guide
        DE.put("Kyivstar TV", "Kyivstar TV");
        DE.put("Ukrainian apps", "Ukrainische Apps");
        DE.put("Uncheck the ones you don't want, then press Next. Each one is installed after your OK on the TV.", "Entferne den Haken bei denen, die du nicht willst, und drücke dann Weiter. Jede wird erst nach deinem OK am Fernseher installiert.");
        DE.put("OK Check or uncheck  ·  Back Leave the guide", "OK Haken setzen oder entfernen  ·  Zurück Assistent verlassen");
        DE.put("FireFrame installs apps through Aurora Store, so it comes first.", "FireFrame installiert Apps über Aurora Store, deshalb kommt es zuerst.");
    }
}
