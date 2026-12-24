package com.fireframe.home;

import android.annotation.SuppressLint;
import android.app.Service;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.Message;
import android.os.Messenger;
import android.os.RemoteException;
import android.webkit.CookieManager;
import android.webkit.JsPromptResult;
import android.webkit.JsResult;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import org.json.JSONArray;

// APKMirror's download page, loaded where nobody sees it: in a WebView of its own, in a process of its own
// (":web", see AndroidManifest.xml), so that the launcher's memory stays as it is. The page's own scripts,
// cookies and redirects run as in a browser. InstallScreen asks it to load a page, then to press its Download
// button, and gets back what the page says and the file's address. It goes away with the screen.
//
// It does what a browser does, no more: its own user agent, one page, one press. A page that asks for a person
// (a check, a block page, a dialog) is never answered; the time runs out, and the screen falls back.
public class ApkPageService extends Service {
    static final int LOAD = 1, PRESS = 2;                      // asked by the screen
    static final int READY = 10, FILE = 11, FAILED = 12;       // answered
    static final long READY_TIMEOUT = 45000, FILE_TIMEOUT = 60000, POLL = 1000; // the file starts once the next page has loaded, plus 3 s
    static final String PAGE_FAILED = ApkPage.PAGE_FAILED, NO_DOWNLOAD = ApkPage.NO_DOWNLOAD;

    private final Handler main = new Handler(Looper.getMainLooper());
    private final Messenger messenger = new Messenger(new Handler(Looper.getMainLooper(), this::handle));
    private WebView web;
    private Messenger client;
    private ApkPage.Facts facts;
    private long deadline;
    private int asked; // which request the answers are for; a later one makes the earlier one's timers void
    private boolean pressed;

    @Override public IBinder onBind(Intent i) { return messenger.getBinder(); }

    @Override
    public boolean onUnbind(Intent i) {
        if (web != null) web.destroy();
        web = null;
        stopSelf();
        android.os.Process.killProcess(android.os.Process.myPid()); // the WebView's memory goes with the process
        return false;
    }

    private boolean handle(Message m) {
        client = m.replyTo;
        if (m.what == LOAD) load(m.getData().getString("page", ""));
        if (m.what == PRESS) press();
        return true;
    }

    private void load(String page) {
        final int now = ++asked;
        facts = null;
        pressed = false;
        if (!page.startsWith("/apk/") || page.contains("..")) { fail(now, PAGE_FAILED); return; }
        if (web == null) web = create();
        deadline = System.currentTimeMillis() + READY_TIMEOUT;
        web.loadUrl("https://" + AppUpdates.SITE + page);
        main.postDelayed(() -> poll(now), POLL);
    }

    // Once a second until the page has its button: a check that clears itself takes a few seconds.
    private void poll(final int now) {
        if (now != asked || web == null || facts != null || pressed) return;
        if (System.currentTimeMillis() > deadline) { fail(now, PAGE_FAILED); return; }
        String url = web.getUrl();
        if (url != null && !AppUpdates.SITE.equals(Uri.parse(url).getHost())) { fail(now, PAGE_FAILED); return; }
        web.evaluateJavascript("document.documentElement.outerHTML", json -> {
            if (now != asked || facts != null) return;
            try {
                facts = ApkPage.read(new JSONArray("[" + json + "]").getString(0));
                Bundle b = new Bundle();
                b.putString("pkg", facts.pkg);
                b.putString("version", facts.version);
                b.putLong("code", facts.code);
                b.putLong("bytes", facts.bytes);
                b.putString("sha256", facts.sha256);
                b.putString("cert", facts.certSha1);
                b.putBoolean("bundle", facts.bundle);
                answer(READY, b);
            } catch (Exception e) {
                main.postDelayed(() -> poll(now), POLL); // not there yet, or not this page
            }
        });
    }

    private void press() {
        final int now = asked;
        if (facts == null || pressed) { fail(now, NO_DOWNLOAD); return; }
        pressed = true;
        web.loadUrl("https://" + AppUpdates.SITE + facts.button);
        main.postDelayed(() -> { if (now == asked && pressed) fail(now, NO_DOWNLOAD); }, FILE_TIMEOUT);
    }

    @SuppressLint("SetJavaScriptEnabled")
    private WebView create() {
        WebView w = new WebView(this);
        w.getSettings().setJavaScriptEnabled(true);
        w.getSettings().setDomStorageEnabled(true);
        w.getSettings().setSupportMultipleWindows(false);
        w.layout(0, 0, 1280, 2000); // never shown, but with a size like a browser window's
        w.setWebViewClient(new WebViewClient() {
            // Also called for the newer form with a WebResourceRequest, whose default comes here.
            @SuppressWarnings("deprecation")
            @Override public boolean shouldOverrideUrlLoading(WebView v, String url) {
                if (pressed && ApkPage.isFile(url)) {
                    // The page's script clicks its link to the file. A hidden WebView drops a download that no person
                    // started, so FireFrame takes the link and downloads it itself, once, as the browser would.
                    handOver(url, v.getSettings().getUserAgentString(), v.getUrl(), -1);
                    return true;
                }
                return !url.startsWith("https://"); // no intent:// or market:// to other apps
            }

            @Override public void onReceivedError(WebView v, WebResourceRequest r, WebResourceError e) {
                if (r.isForMainFrame() && !pressed) fail(asked, PAGE_FAILED);
            }

            @SuppressWarnings("deprecation")
            @Override public void onReceivedError(WebView v, int code, String description, String url) {
                if (url != null && url.equals(v.getUrl()) && !pressed) fail(asked, PAGE_FAILED); // before Android 6
            }
        });
        w.setWebChromeClient(new WebChromeClient() { // dialogs are never accepted
            @Override public boolean onJsAlert(WebView v, String url, String message, JsResult r) { r.cancel(); return true; }
            @Override public boolean onJsConfirm(WebView v, String url, String message, JsResult r) { r.cancel(); return true; }
            @Override public boolean onJsPrompt(WebView v, String url, String message, String value, JsPromptResult r) { r.cancel(); return true; }
        });
        // A page that starts its file without a script's click.
        w.setDownloadListener((url, agent, disposition, mime, length) -> {
            if (pressed) handOver(url, agent, "https://" + AppUpdates.SITE + facts.button, length);
        });
        return w;
    }

    private void handOver(String url, String agent, String referer, long length) {
        pressed = false;
        if (web != null) web.stopLoading();
        Bundle b = new Bundle();
        b.putString("url", url);
        b.putString("agent", agent);
        b.putString("cookies", CookieManager.getInstance().getCookie(url));
        b.putString("referer", referer);
        b.putLong("length", length);
        answer(FILE, b);
    }

    private void fail(int now, String reason) {
        if (now != asked) return;
        asked++; // nothing more is answered for this request
        pressed = false;
        Bundle b = new Bundle();
        b.putString("reason", reason);
        answer(FAILED, b);
    }

    private void answer(int what, Bundle data) {
        if (client == null) return;
        Message m = Message.obtain(null, what);
        m.setData(data);
        try {
            client.send(m);
        } catch (RemoteException e) {
            // the screen is gone; onUnbind follows
        }
    }
}
