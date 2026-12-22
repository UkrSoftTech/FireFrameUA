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

        // TV Bro can pay there and Silk can't, so Silk is only for a TV without TV Bro.
        check("TV Bro before Silk", PaymentHints.TV_BRO.equals(PaymentHints.browser(true, true)));
        check("TV Bro alone", PaymentHints.TV_BRO.equals(PaymentHints.browser(true, false)));
        check("Silk without TV Bro", PaymentHints.SILK.equals(PaymentHints.browser(false, true)));
        check("no browser", PaymentHints.browser(false, false) == null);
        check("TV Bro comes from its developer, over https, in the small version",
                PaymentHints.TV_BRO_APK.matches("https://github\\.com/truefedex/tv-bro/releases/download/v[0-9.]+/tvbro-[0-9.]+-generic-geckoExcluded\\.apk"));

        check("TV Bro's checksum is written as it's computed", PaymentHints.TV_BRO_SHA256.matches("[0-9a-f]{64}")
                && PaymentHints.hex(new byte[] {0, 10, (byte) 0xFF}).equals("000aff"));

        for (PaymentHints.App app : PaymentHints.APPS) {
            check(app.name + " has messages", app.messages.length > 0);
            check(app.name + "'s website is only a host, as the card shows it", app.site.matches("[a-z0-9.-]+\\.[a-z]+"));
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
