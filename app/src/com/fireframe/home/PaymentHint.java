package com.fireframe.home;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.PixelFormat;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.SystemClock;
import android.util.Log;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityWindowInfo;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;

// Fire TVs have no Google Play, and an app that needs it for a purchase may only say that something went wrong. This
// recognises such a message (see PaymentHints), and explains it on a card over the app, with a QR code to buy on a
// phone. OK on the code opens the website in TV Bro, or else in Silk: at its search for the film whose title the app's
// screen shows, or at its start. As the card shows, FireFrame asks whether that search is still there, and opens the
// start if it's gone. Without TV Bro, the card also has a button to install it with Downloader. Nothing else is sent:
// the message is only compared, the title only goes to the app's own website on OK, and the code is a picture in the app.
final class PaymentHint {
    static final int TOO_SOON = 800; // ms in which keys do nothing: they were meant for the app underneath

    private final HomeService service;
    private Card card;
    private PaymentHints.App app; // the one the card is about

    PaymentHint(HomeService service) {
        this.service = service;
    }

    // Whatever goes wrong here must not take the Home button with it, so it ends here.
    void event(AccessibilityEvent e) {
        try {
            handle(e);
        } catch (Throwable t) {
            Log.w("FireFrame", "No hint about the payment", t);
            close();
        }
    }

    private void handle(AccessibilityEvent e) throws IOException {
        String pkg = String.valueOf(e.getPackageName());
        if (e.getEventType() == AccessibilityEvent.TYPE_NOTIFICATION_STATE_CHANGED) {
            if (card != null || !String.valueOf(e.getClassName()).contains("Toast")) return;
            PaymentHints.App found = PaymentHints.find(pkg, String.valueOf(e.getText()));
            // With Google Play, the app's own message may be true.
            if (found != null && !left() && !has("com.android.vending") && !Safe.active(service)) show(found);
        } else if (e.getEventType() == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED && card != null) {
            // Another app came to the front, or Amazon's launcher: the card has nothing to do there.
            if (!pkg.equals(app.pkg) && !pkg.equals(service.getPackageName()) && !HomeService.IGNORED.contains(pkg)) close();
        }
    }

    // The message can come late, when the app was left with Home already.
    private boolean left() {
        return service.showing || String.valueOf(HomeService.front).startsWith(HomeService.AMAZON_HOME + "/");
    }

    // An app that is switched off doesn't count.
    private boolean has(String pkg) {
        try {
            return service.getPackageManager().getApplicationInfo(pkg, 0).enabled;
        } catch (PackageManager.NameNotFoundException e) {
            return false;
        }
    }

    private void show(PaymentHints.App about) throws IOException {
        List<PaymentHints.Label> labels = labels(about.pkg);
        String title = PaymentHints.title(about, labels);
        if (title != null) Log.i("FireFrame", "Payment hint for " + about.name + ": " + title);
        else { // the names of the views, not their texts, to see in adb logcat which one has the title
            StringBuilder ids = new StringBuilder();
            for (PaymentHints.Label l : labels) ids.append(' ').append(l.id);
            Log.i("FireFrame", "Payment hint for " + about.name + " without a title. Views:" + ids);
        }
        Card made = new Card(about, title);
        service.wm.addView(made, new WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY, HomeService.SHOWN, PixelFormat.TRANSLUCENT));
        app = about;
        card = made;
        made.button.requestFocus();
        String check = PaymentHints.searchCheck(about, title);
        if (check != null) new Thread(() -> made.searchStatus = status(about, check), "FireFrame payment hint").start();
    }

    // The status of the page, after any redirects, without its contents. 0 when there's no answer.
    private static int status(PaymentHints.App about, String url) {
        HttpURLConnection h = null;
        try {
            h = (HttpURLConnection) new URL(url).openConnection();
            h.setRequestMethod("HEAD");
            h.setRequestProperty("User-Agent", "FireFrame");
            h.setConnectTimeout(5000);
            h.setReadTimeout(5000);
            int status = h.getResponseCode();
            Log.i("FireFrame", "Search of " + about.name + ": " + status);
            return status;
        } catch (IOException | RuntimeException e) {
            Log.i("FireFrame", "Search of " + about.name + " not checked: " + e);
            return 0;
        } finally {
            if (h != null) h.disconnect();
        }
    }

    // The texts on the app's windows, in the order of the screen, with the names of their views.
    private List<PaymentHints.Label> labels(String pkg) {
        List<PaymentHints.Label> found = new ArrayList<>();
        try {
            for (AccessibilityWindowInfo w : service.getWindows()) {
                AccessibilityNodeInfo root = w.getRoot();
                if (root != null && pkg.contentEquals(String.valueOf(root.getPackageName()))) collect(root, found, 0);
            }
        } catch (RuntimeException e) {
            Log.w("FireFrame", "No texts of " + pkg, e); // then the card opens the website's start
        }
        return found;
    }

    private static void collect(AccessibilityNodeInfo n, List<PaymentHints.Label> found, int depth) {
        if (depth > 40 || found.size() > 400) return;
        String id = n.getViewIdResourceName();
        CharSequence text = n.getText() != null ? n.getText() : n.getContentDescription();
        if (id != null && text != null) found.add(new PaymentHints.Label(id.substring(id.indexOf('/') + 1), text.toString()));
        for (int i = 0; i < n.getChildCount(); i++) {
            AccessibilityNodeInfo c = n.getChild(i);
            if (c != null) collect(c, found, depth + 1);
        }
    }

    // The browser is named, because other apps take web links too: SWEET.TV has a browser of its own.
    static void openSite(Context c, String url, String browser) {
        try {
            c.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url))
                    .setPackage(browser).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (RuntimeException e) {
            Toast.makeText(c, L.t("Couldn't open that"), Toast.LENGTH_SHORT).show();
        }
    }

    void close() {
        if (card == null) return;
        try { service.wm.removeViewImmediate(card); } catch (RuntimeException e) { /* already gone */ }
        card = null;
        app = null;
    }

    private final class Card extends FrameLayout {
        final long since = SystemClock.uptimeMillis();
        final FrameLayout button;
        volatile int searchStatus; // of the website's search, from another thread; 0 until it's known

        Card(PaymentHints.App about, String title) throws IOException {
            super(service);
            HomeScreen s = service.overlay; // for its fonts and its measures
            boolean tvBro = has(PaymentHints.TV_BRO);
            String browser = PaymentHints.browser(tvBro, has(PaymentHints.SILK));
            setBackgroundColor(0xB3000000);

            LinearLayout box = new LinearLayout(service);
            box.setOrientation(LinearLayout.HORIZONTAL);
            box.setGravity(Gravity.CENTER_VERTICAL);
            GradientDrawable bg = new GradientDrawable();
            bg.setColor(0xF7202024);
            bg.setCornerRadius(s.px(36));
            box.setBackground(bg);
            box.setPadding(s.px(72), s.px(64), s.px(72), s.px(64));

            LinearLayout words = new LinearLayout(service);
            words.setOrientation(LinearLayout.VERTICAL);
            words.addView(text(s, L.t("This TV has no Google Play"), 44, true));
            words.addView(text(s, String.format(L.t("%s only takes payments through Google Play here, so the purchase didn't work."), about.name), 30, false), below(s, 32));
            words.addView(text(s, String.format(L.t("Buy at %s on your phone, with the same account, and watch it here."), about.site), 30, false), below(s, 22));
            if (!tvBro) words.addView(text(s, L.t("To buy on this TV, install the TV Bro browser."), 30, false), below(s, 22));
            LinearLayout buttons = new LinearLayout(service);
            button = button(s, L.t("Got it"), v -> close());
            buttons.addView(button, new LinearLayout.LayoutParams(-2, -2));
            if (!tvBro) {
                LinearLayout.LayoutParams next = new LinearLayout.LayoutParams(-2, -2);
                next.leftMargin = s.px(16);
                buttons.addView(button(s, L.t("Install TV Bro"), v -> {
                    close();
                    if (!Downloader.ready(service)) return;
                    Downloader.remindOfDone(service);
                    Downloader.open(service, PaymentHints.TV_BRO_APK);
                }), next);
            }
            words.addView(buttons, below(s, 44));
            box.addView(words, new LinearLayout.LayoutParams(s.px(940), -2));

            Bitmap code;
            try (InputStream in = service.getAssets().open(about.picture)) {
                code = BitmapFactory.decodeStream(in);
            }
            if (code == null) throw new IOException("No picture in " + about.picture);
            // One pixel per module, so it's only ever enlarged by whole numbers, and stays sharp.
            BitmapDrawable sharp = new BitmapDrawable(service.getResources(), code);
            sharp.setFilterBitmap(false);
            ImageView picture = new ImageView(service);
            picture.setScaleType(ImageView.ScaleType.FIT_XY);
            picture.setImageDrawable(sharp);
            int side = code.getWidth() * Math.max(1, s.px(11));
            LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(-2, -2);
            plp.leftMargin = s.px(56);
            box.addView(browser != null ? link(s, about, title, picture, side, browser) : framed(picture, side), plp);

            addView(box, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));
        }

        private FrameLayout button(HomeScreen s, String name, OnClickListener pressed) {
            FrameLayout tile = s.focusTile(22, 1f);
            TextView label = text(s, name, 30, true);
            label.setPadding(s.px(48), s.px(20), s.px(48), s.px(20));
            tile.addView(label, new FrameLayout.LayoutParams(-2, -2));
            tile.setOnClickListener(pressed);
            return tile;
        }

        private View framed(ImageView picture, int side) {
            FrameLayout frame = new FrameLayout(service);
            frame.addView(picture, new FrameLayout.LayoutParams(side, side));
            return frame;
        }

        // The code as a button: it lights up when it's selected, and says what OK does.
        private View link(HomeScreen s, PaymentHints.App about, String title, ImageView picture, int side, String browser) {
            LinearLayout column = new LinearLayout(service);
            column.setOrientation(LinearLayout.VERTICAL);
            column.setPadding(s.px(18), s.px(18), s.px(18), s.px(18));
            column.addView(picture, new LinearLayout.LayoutParams(side, side));
            TextView label = text(s, browser.equals(PaymentHints.TV_BRO) ? L.t("Open here in TV Bro") : L.t("Open here in Silk"), 26, true);
            label.setGravity(Gravity.CENTER_HORIZONTAL);
            LinearLayout.LayoutParams lp = below(s, 18);
            lp.width = side;
            column.addView(label, lp);
            FrameLayout tile = s.focusTile(26, 1f);
            tile.addView(column, new FrameLayout.LayoutParams(-2, -2));
            tile.setOnClickListener(v -> { close(); openSite(service, PaymentHints.page(about, title, searchStatus), browser); });
            return tile;
        }

        private TextView text(HomeScreen s, String words, float size, boolean strong) {
            TextView t = new TextView(service);
            s.style(t, size, strong ? s.semibold : s.medium);
            t.setLineSpacing(0, 1.2f);
            t.setText(words);
            return t;
        }

        private LinearLayout.LayoutParams below(HomeScreen s, int gap) {
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
            lp.topMargin = s.px(gap);
            return lp;
        }

        @Override
        public boolean dispatchKeyEvent(KeyEvent e) {
            if (SystemClock.uptimeMillis() - since < TOO_SOON) return true;
            if (e.getKeyCode() == KeyEvent.KEYCODE_BACK) {
                if (e.getAction() == KeyEvent.ACTION_UP) close();
                return true;
            }
            return super.dispatchKeyEvent(e);
        }
    }
}
