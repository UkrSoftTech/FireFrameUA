package com.fireframe.home;

import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;

// Checks for the hint about payments without Google Play: which messages it answers, and what its card needs.
final class PaymentHintTests {
    static final String MEGOGO = "com.megogo.application";

    static void check(String what, boolean ok) {
        Tests.check("Payment hint: " + what, ok);
    }

    static void run() throws Exception {
        // Recorded on a Fire TV Stick 4K Plus on 2026-12-21, as Android's accessibility event has it.
        String seen = "[Схоже ми забули вказати ціну. Будь ласка, зверніться в службу підтримки, Виникла помилка]";
        PaymentHints.App megogo = PaymentHints.find(MEGOGO, seen);
        check("MEGOGO's message is known", megogo != null && megogo.name.equals("MEGOGO") && megogo.site.equals("megogo.net"));

        // The other languages of MEGOGO 4.15.0
        for (String text : new String[] {
                "It seems we have forgotten to put a price in here. Please, contact support",
                "Біз бағаны қосуды ұмытып кеткен сияқтымыз. Қолдау қызметіне хабарласыңыз",
                "Wygląda na to, że zapomnieliśmy podać cenę. Prosimy o kontakt z działem obsługi klienta",
                "Se pare că am uitat să specificăm prețul. Vă rugăm să contactați serviciul de asistență",
                "Похоже мы забыли указать цену. Пожалуйста, обратитесь в службу поддержки",
                "Šķiet, ka cena nav norādīta. Lūdzu, sazinieties ar atbalstu"}) {
            check("known too: " + text, PaymentHints.find(MEGOGO, "[" + text + "]") == megogo && megogo != null);
        }

        check("another message of MEGOGO's", PaymentHints.find(MEGOGO, "[Виникла помилка]") == null);
        check("no text", PaymentHints.find(MEGOGO, null) == null && PaymentHints.find(MEGOGO, "[]") == null);
        check("the same words from another app", PaymentHints.find("tv.sweet.tvplayer", seen) == null);
        check("no app", PaymentHints.find(null, seen) == null);

        // The film's title from the screen, and the search for it. Views as MEGOGO 4.15.0 names them (seen on 2026-12-23).
        java.util.List<PaymentHints.Label> screen = java.util.Arrays.asList(
                new PaymentHints.Label("title", "Олексій Завгородній"),
                new PaymentHints.Label("titleImdb", "IMDb"),
                new PaymentHints.Label("periodTitle", "НАЗАВЖДИ"),
                new PaymentHints.Label("message", seen),
                new PaymentHints.Label("videoTitle", "  Дюна:\n частина друга "),
                new PaymentHints.Label("objectTitle", "Інший"));
        check("the title is the first of the app's views for it, not an actor's name or a price group", "Дюна: частина друга".equals(PaymentHints.title(megogo, screen)));
        check("the title over the prices", "Заколот".equals(PaymentHints.title(megogo, java.util.Arrays.asList(
                new PaymentHints.Label("objectTitle", "Заколот"), new PaymentHints.Label("groupTitle", "НА 7 ДНІВ")))));
        String longer = "Генерал Де Голль: Супротив. Історія людини, яка сказала «ні» — і повела за собою Францію (2026)";
        check("a long title with punctuation stays whole", longer.equals(PaymentHints.title(megogo, java.util.Arrays.asList(new PaymentHints.Label("videoTitle", longer)))));
        check("the message itself isn't a title", PaymentHints.title(megogo, java.util.Arrays.asList(new PaymentHints.Label("videoTitle", seen))) == null);
        check("no title on the screen", PaymentHints.title(megogo, java.util.Arrays.asList(new PaymentHints.Label("title", "Купити"))) == null);
        check("nothing on the screen", PaymentHints.title(megogo, new java.util.ArrayList<>()) == null);
        check("the search for the film", "https://megogo.net/search-extended?q=%D0%94%D1%8E%D0%BD%D0%B0%3A+%D1%87%D0%B0%D1%81%D1%82%D0%B8%D0%BD%D0%B0+%D0%B4%D1%80%D1%83%D0%B3%D0%B0"
                .equals(PaymentHints.page(megogo, "Дюна: частина друга")));
        check("characters of a URL are kept in the query", PaymentHints.page(megogo, "Tom & Jerry?").endsWith("?q=Tom+%26+Jerry%3F"));
        check("a colon, quotes and a dash are kept in the query", PaymentHints.page(megogo, "Де Голль: «Ні» — 1940").endsWith(
                "?q=%D0%94%D0%B5+%D0%93%D0%BE%D0%BB%D0%BB%D1%8C%3A+%C2%AB%D0%9D%D1%96%C2%BB+%E2%80%94+1940"));
        check("the website's start without a title", "https://megogo.net".equals(PaymentHints.page(megogo, null))
                && "https://megogo.net".equals(PaymentHints.page(megogo, " ")));

        // Whether the search is still there is asked without the title, and only when there's a title to search.
        check("the search is checked without the title", "https://megogo.net/search-extended?q=".equals(PaymentHints.searchCheck(megogo, "Заколот")));
        check("nothing to check without a title", PaymentHints.searchCheck(megogo, null) == null && PaymentHints.searchCheck(megogo, " ") == null);
        String search = PaymentHints.page(megogo, "Заколот");
        check("the search when it's there", search.equals(PaymentHints.page(megogo, "Заколот", 200)));
        check("the website's start when the search is gone", "https://megogo.net".equals(PaymentHints.page(megogo, "Заколот", 404))
                && "https://megogo.net".equals(PaymentHints.page(megogo, "Заколот", 410)));
        check("the search without an answer yet, or none at all", search.equals(PaymentHints.page(megogo, "Заколот", 0)));
        check("the search when the server has trouble", search.equals(PaymentHints.page(megogo, "Заколот", 503)));
        check("the website's start without a title, whatever the answer", "https://megogo.net".equals(PaymentHints.page(megogo, null, 200)));

        // TV Bro can pay there and Silk can't, so Silk is only for a TV without TV Bro.
        check("TV Bro before Silk", PaymentHints.TV_BRO.equals(PaymentHints.browser(true, true)));
        check("TV Bro alone", PaymentHints.TV_BRO.equals(PaymentHints.browser(true, false)));
        check("Silk without TV Bro", PaymentHints.SILK.equals(PaymentHints.browser(false, true)));
        check("no browser", PaymentHints.browser(false, false) == null);
        check("TV Bro comes from its developer, over https, in the small version",
                PaymentHints.TV_BRO_APK.matches("https://github\\.com/truefedex/tv-bro/releases/download/v[0-9.]+/tvbro-[0-9.]+-generic-geckoExcluded\\.apk"));

        for (PaymentHints.App app : PaymentHints.APPS) {
            check(app.name + " has messages", app.messages.length > 0);
            check(app.name + "'s website is only a host, as the card shows it", app.site.matches("[a-z0-9.-]+\\.[a-z]+"));
            check(app.name + "'s search is on its website, and ends where the query goes", app.search == null
                    || app.search.startsWith(app.site + "/") && app.search.matches("[^ ]+[?&][a-z_]+="));
            for (String m : app.messages) check(app.name + "'s messages aren't too short to go by: " + m, m.length() >= 15);
            File file = new File("app/assets/" + app.picture);
            BufferedImage code = file.isFile() ? ImageIO.read(file) : null;
            check(app.name + " has a square QR code of one pixel per module", code != null
                    && code.getWidth() == code.getHeight() && code.getWidth() < 60);
            if (code == null) continue;
            boolean border = true;
            for (int i = 0; i < code.getWidth(); i++) for (int j = 0; j < 4; j++) {
                int far = code.getWidth() - 1 - j;
                border &= white(code, i, j) && white(code, j, i) && white(code, i, far) && white(code, far, i);
            }
            check(app.name + "'s QR code has the white border that phones need", border);
        }
    }

    private static boolean white(BufferedImage b, int x, int y) {
        return (b.getRGB(x, y) & 0xFFFFFF) == 0xFFFFFF;
    }
}
