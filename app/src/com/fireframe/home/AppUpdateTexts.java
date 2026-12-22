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
    }
}
