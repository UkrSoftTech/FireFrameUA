package com.fireframe.home;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

// The Ukrainian wallpapers of this fork: ten photos in assets/wallpapers-ua, chosen as the wallpaper source "Ukraine",
// and six of Christmas and New Year in assets/wallpapers-ua-holidays, chosen as "Holidays". "All" shows both, in that
// order, before NASA's. They are here and not in Wallpapers, so that taking over a later FireFrame stays easy;
// FireFrame's files only call this in the lines listed in docs/CONTRIBUTING.md. Credits: THIRD_PARTY_NOTICES.md.
final class UaWallpapers {
    private UaWallpapers() {}

    static final String SOURCE = "ukraine", HOLIDAYS_SOURCE = "holidays"; // the stored values of bg_source
    static final String PREFIX = "ua:"; // a wallpaper key is PREFIX + the file name without .jpg

    // The file name, the caption in English and in Ukrainian, as the wallpaper changes.
    static final String[][] PHOTOS = {
        {"synevyr-park", "Synevyr National Park  ·  Rbrechko, CC BY-SA 4.0",
                "Національний парк «Синевир»  ·  Rbrechko, CC BY-SA 4.0"},
        {"synevyr-lake", "Morning on Lake Synevyr  ·  Misha Reme, CC BY-SA 4.0",
                "Ранок на озері Синевир  ·  Misha Reme, CC BY-SA 4.0"},
        {"carpathian-morning", "Frosty morning in the Carpathians  ·  Vian, CC BY-SA 4.0",
                "Морозний ранок у Карпатах  ·  Vian, CC BY-SA 4.0"},
        {"hoverla", "Hoverla and Petros from the Kukul meadow  ·  Misha Reme, CC BY-SA 4.0",
                "Говерла і Петрос з полонини Кукул  ·  Misha Reme, CC BY-SA 4.0"},
        {"vukhatyi-kamin", "Rhododendrons at dawn on Vukhatyi Kamin  ·  Misha Reme, CC BY-SA 4.0",
                "Рододендрони на світанку на Вухатому Камені  ·  Misha Reme, CC BY-SA 4.0"},
        {"dniester-hills", "Hills over the Dniester  ·  Serhii Zysko, CC BY-SA 4.0",
                "Пагорби над Дністром  ·  Serhii Zysko, CC BY-SA 4.0"},
        {"kamianets", "Kamianets-Podilskyi Fortress  ·  Rbrechko, CC BY-SA 4.0",
                "Кам’янець-Подільська фортеця  ·  Rbrechko, CC BY-SA 4.0"},
        {"khotyn", "Khotyn Fortress  ·  Rbrechko, CC BY-SA 4.0",
                "Хотинська фортеця  ·  Rbrechko, CC BY-SA 4.0"},
        {"kyiv-night", "The Dnipro and its bridges in Kyiv at night  ·  Maksym Diachenko, Unsplash",
                "Дніпро і мости Києва вночі  ·  Maksym Diachenko, Unsplash"},
        {"lviv-bernardine", "Bernardine Monastery, Lviv  ·  Dima Pima, Unsplash",
                "Бернардинський монастир, Львів  ·  Dima Pima, Unsplash"},
    };

    // Christmas and New Year, in the same form as PHOTOS. Their names differ from those in PHOTOS.
    static final String[][] HOLIDAYS = {
        {"lviv-opera-tree", "Christmas stars by the tree at the Lviv Opera  ·  Halyna Kuchmanych, CC BY-SA 4.0",
                "Різдвяні звізди біля ялинки при Львівській опері  ·  Halyna Kuchmanych, CC BY-SA 4.0"},
        {"kyiv-sophia-lights", "New Year on Sophia Square, Kyiv  ·  SergKh78, CC BY-SA 4.0",
                "Новий рік на Софійській площі, Київ  ·  SergKh78, CC BY-SA 4.0"},
        {"lviv-town-hall-stars", "Christmas stars by the Lviv Town Hall  ·  Halyna Kuchmanych, CC BY-SA 4.0",
                "Різдвяні звізди біля Львівської ратуші  ·  Halyna Kuchmanych, CC BY-SA 4.0"},
        {"poliana-tree", "New Year tree in the snow, Poliana, Zakarpattia  ·  Revtiy, CC BY-SA 4.0",
                "Новорічна ялинка в снігу, Поляна, Закарпаття  ·  Revtiy, CC BY-SA 4.0"},
        {"lviv-nativity", "Christmas nativity scene in Lviv  ·  MarianaSenkiv, CC BY 4.0",
                "Різдвяна шопка у Львові  ·  MarianaSenkiv, CC BY 4.0"},
        {"kyiv-golden-tree", "Christmas tree in Kyiv  ·  KressInsel, CC BY-SA 4.0",
                "Різдвяна ялинка в Києві  ·  KressInsel, CC BY-SA 4.0"},
    };

    // The German and French texts. The Ukrainian ones are in Uk.
    static final Map<String, String> DE = new HashMap<>(), FR = new HashMap<>();
    static {
        DE.put("Ukraine", "Ukraine");
        FR.put("Ukraine", "Ukraine");
        DE.put("Holidays", "Feiertage");
        FR.put("Holidays", "Fêtes");
    }

    // The width of a choice in the setup guide, which shows them in a row from x 140 on a 1920 wide screen, 24 apart.
    // 360 as in FireFrame, narrower when more would run off the screen: the wallpaper step has six with Ukraine and
    // Holidays.
    static int tileWidth(int tiles) {
        return Math.min(360, (1920 - 2 * 140 - 24 * (tiles - 1)) / tiles);
    }

    // The keys of the photos for a value of bg_source: "ukraine", "holidays", both for "all", none for any other.
    static List<String> keys(String source) {
        List<String> keys = new ArrayList<>();
        boolean all = source.equals("all");
        if (all || source.equals(SOURCE)) for (String[] p : PHOTOS) keys.add(PREFIX + p[0]);
        if (all || source.equals(HOLIDAYS_SOURCE)) for (String[] p : HOLIDAYS) keys.add(PREFIX + p[0]);
        return keys;
    }

    static String asset(String key) {
        String name = key.substring(PREFIX.length());
        for (String[] p : HOLIDAYS) if (p[0].equals(name)) return "wallpapers-ua-holidays/" + name + ".jpg";
        return "wallpapers-ua/" + name + ".jpg";
    }

    // The caption of a listed photo, or null.
    static String caption(String key, boolean ukrainian) {
        for (String[][] set : new String[][][] {PHOTOS, HOLIDAYS}) {
            for (String[] p : set) if ((PREFIX + p[0]).equals(key)) return ukrainian ? p[2] : p[1];
        }
        return null;
    }
}
