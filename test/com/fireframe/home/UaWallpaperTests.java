package com.fireframe.home;

import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import javax.imageio.ImageIO;

// Checks for the Ukrainian wallpapers: each listed photo is there, fits the screen, has its captions and is credited.
final class UaWallpaperTests {
    static void check(String what, boolean ok) {
        Tests.check("Ukrainian wallpapers: " + what, ok);
    }

    static void run() throws Exception {
        String notices = new String(Files.readAllBytes(new File("THIRD_PARTY_NOTICES.md").toPath()), StandardCharsets.UTF_8);

        check("ten photos", UaWallpapers.PHOTOS.length == 10);
        check("six holiday photos", UaWallpapers.HOLIDAYS.length == 6);
        check("keys in order, with the prefix", UaWallpapers.keys("ukraine").size() == 10
                && UaWallpapers.keys("ukraine").get(0).equals("ua:" + UaWallpapers.PHOTOS[0][0]));
        check("holiday keys in order, with the prefix", UaWallpapers.keys("holidays").size() == 6
                && UaWallpapers.keys("holidays").get(0).equals("ua:" + UaWallpapers.HOLIDAYS[0][0]));
        check("All has Ukraine, then Holidays", UaWallpapers.keys("all").size() == 16
                && UaWallpapers.keys("all").get(0).equals("ua:" + UaWallpapers.PHOTOS[0][0])
                && UaWallpapers.keys("all").get(10).equals("ua:" + UaWallpapers.HOLIDAYS[0][0]));
        check("other sources have none of them", UaWallpapers.keys("builtin").isEmpty()
                && UaWallpapers.keys("nasa").isEmpty() && UaWallpapers.keys("photos").isEmpty());
        check("each holiday photo has a name of its own",
                new java.util.HashSet<>(UaWallpapers.keys("all")).size() == 16);
        for (String[] row : UaWallpapers.PHOTOS) {
            check("ua:" + row[0] + " is in wallpapers-ua",
                    UaWallpapers.asset("ua:" + row[0]).equals("wallpapers-ua/" + row[0] + ".jpg"));
        }
        for (String[] row : UaWallpapers.HOLIDAYS) {
            check("ua:" + row[0] + " is in wallpapers-ua-holidays",
                    UaWallpapers.asset("ua:" + row[0]).equals("wallpapers-ua-holidays/" + row[0] + ".jpg"));
        }
        java.util.List<String[]> rows = new java.util.ArrayList<>(java.util.Arrays.asList(UaWallpapers.PHOTOS));
        rows.addAll(java.util.Arrays.asList(UaWallpapers.HOLIDAYS));
        for (String[] row : rows) {
            String key = UaWallpapers.PREFIX + row[0];
            File f = new File("app/assets/" + UaWallpapers.asset(key));
            BufferedImage img = f.exists() ? ImageIO.read(f) : null;
            check(key + " is in the assets", img != null);
            check(key + " is 1920x1080", img != null && img.getWidth() == 1920 && img.getHeight() == 1080);
            String en = UaWallpapers.caption(key, false), uk = UaWallpapers.caption(key, true);
            check(key + " has captions in the form place  ·  credit",
                    en != null && en.contains("  ·  ") && uk != null && uk.contains("  ·  "));
            check(key + " has a Ukrainian place name", uk != null && !uk.equals(en));
            check(key + " is credited in THIRD_PARTY_NOTICES.md", notices.contains("| " + row[0] + ".jpg |"));
        }
        String[] files = new File("app/assets/wallpapers-ua").list();
        check("no other file in wallpapers-ua", files != null && files.length == 10);
        String[] holidayFiles = new File("app/assets/wallpapers-ua-holidays").list();
        check("no other file in wallpapers-ua-holidays", holidayFiles != null && holidayFiles.length == 6);
        check("an unknown key has no caption",
                UaWallpapers.caption("ua:nothing", false) == null && UaWallpapers.caption("aurora", true) == null);
        // The setup guide's choices are a row of tiles from x 140 on a 1920 wide screen, 24 apart.
        check("up to four choices keep their size", UaWallpapers.tileWidth(2) == 360 && UaWallpapers.tileWidth(4) == 360);
        for (int n = 1; n <= 6; n++) {
            int w = UaWallpapers.tileWidth(n);
            check(n + " choices fit on the screen", 140 + n * w + (n - 1) * 24 <= 1920 - 140);
        }
        check("five choices stay wide enough for their names", UaWallpapers.tileWidth(5) >= 300);
        check("six choices stay wide enough for their names", UaWallpapers.tileWidth(6) >= 250);
        check("German name of the source","Ukraine".equals(UaWallpapers.DE.get("Ukraine")));
        check("Ukrainian name of the source", "Україна".equals(Uk.TEXTS.get("Ukraine")));
        check("German name of the holiday source", "Feiertage".equals(UaWallpapers.DE.get("Holidays")));
        check("French name of the holiday source", "Fêtes".equals(UaWallpapers.FR.get("Holidays")));
        check("Ukrainian name of the holiday source", "Свята".equals(Uk.TEXTS.get("Holidays")));
    }
}
