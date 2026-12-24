package com.fireframe.home;

import android.content.pm.PackageManager;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

// The setup guide's last step on a stick that lacks some of UaApps: a list with a checkbox for each missing app,
// checked when the step opens. Next installs the checked ones, one after another, the way Settings > Updates >
// App installs says. With none missing, the step isn't there and the guide ends as before. Welcome calls it in four
// lines marked "// Ukrainian apps", see docs/CONTRIBUTING.md.
final class UaAppsStep {
    private UaAppsStep() {}

    // ---- What Welcome calls ----

    // Draws the step when the guide has come past its own steps. False for every other step.
    static boolean show(Welcome w) {
        if (w.index != Welcome.STEPS.length) return false;
        draw(w);
        return true;
    }

    // 1 while there is a missing app, so the guide counts this step; 0 without one.
    static int extra(Welcome w) {
        return UaApps.missing(installed(w.s)).isEmpty() ? 0 : 1;
    }

    // The last of the guide's own steps says Next instead of Finish when this step follows.
    static String label(Welcome w, String value, String label) {
        return "done".equals(value) && extra(w) == 1 ? "Next" : label;
    }

    // Finish on the last of the guide's own steps goes on to this step, if there is one.
    static boolean next(Welcome w, String value) {
        if (!"done".equals(value) || extra(w) == 0) return false;
        w.index = Welcome.STEPS.length;
        w.show();
        return true;
    }

    // ---- The step ----

    static Set<String> installed(HomeScreen s) {
        Set<String> out = new HashSet<>();
        for (String p : UaApps.PKGS) {
            try {
                s.pm.getPackageInfo(p, 0);
                out.add(p);
            } catch (PackageManager.NameNotFoundException e) {
                // missing
            }
        }
        return out;
    }

    private static void draw(final Welcome w) {
        final HomeScreen s = w.s;
        final Set<String> unchecked = new HashSet<>();
        final List<String> missing = UaApps.missing(installed(s));
        TextView title = new TextView(s.ctx), count = new TextView(s.ctx), text = new TextView(s.ctx), hint = new TextView(s.ctx);
        s.style(title, 56, s.semibold);
        s.style(count, 26, s.medium);
        s.style(text, 32, s.medium);
        s.style(hint, 24, s.medium);
        count.setAlpha(0.6f);
        text.setAlpha(0.85f);
        text.setLineSpacing(0, 1.2f);
        hint.setAlpha(0.55f);
        title.setText(L.t(UaApps.TITLE));
        count.setText((w.index + 1) + " / " + (Welcome.STEPS.length + 1));
        text.setText(L.t(UaApps.TEXT));
        hint.setText(L.t(UaApps.HINT));
        w.content.addView(title, s.at(140, 90, -2, -2));
        w.content.addView(count, s.at(1640, 108, -2, -2));
        w.content.addView(text, s.at(140, 230, 1240, -2));
        w.content.addView(hint, s.at(140, 960, -2, -2));

        View first = null;
        for (int i = 0; i < UaApps.PKGS.length; i++) {
            final String pkg = UaApps.PKGS[i];
            boolean isMissing = missing.contains(pkg);
            FrameLayout row = s.focusTile(24, 1.02f);
            TextView name = new TextView(s.ctx);
            s.style(name, 30, s.medium);
            name.setText(L.t(UaApps.NAMES[i])); // Київстар ТБ in Ukrainian, as the app calls itself
            name.setPadding(s.px(isMissing ? 96 : 32), 0, 0, 0);
            row.addView(name, new FrameLayout.LayoutParams(-2, -2, Gravity.LEFT | Gravity.CENTER_VERTICAL));
            if (isMissing) {
                final GradientDrawable box = new GradientDrawable();
                box.setCornerRadius(s.px(6));
                box.setStroke(Math.max(2, s.px(3)), 0xFFFFFFFF);
                box.setColor(0xFFFFFFFF); // checked
                View mark = new View(s.ctx);
                mark.setBackground(box);
                FrameLayout.LayoutParams at = new FrameLayout.LayoutParams(s.px(36), s.px(36), Gravity.LEFT | Gravity.CENTER_VERTICAL);
                at.leftMargin = s.px(36);
                row.addView(mark, at);
                row.setOnClickListener(v -> {
                    if (!unchecked.remove(pkg)) unchecked.add(pkg);
                    box.setColor(unchecked.contains(pkg) ? 0x00000000 : 0xFFFFFFFF);
                });
                if (first == null) first = row;
            } else {
                TextView done = new TextView(s.ctx);
                s.style(done, 30, s.medium);
                done.setAlpha(0.6f);
                done.setText(L.t("Installed"));
                done.setPadding(0, 0, s.px(32), 0);
                row.addView(done, new FrameLayout.LayoutParams(-2, -2, Gravity.RIGHT | Gravity.CENTER_VERTICAL));
                row.setFocusable(false);
                row.setClickable(false);
                name.setAlpha(0.6f);
            }
            w.content.addView(row, s.at(140, 380 + i * 92, 1100, 84));
        }

        FrameLayout next = s.focusTile(28, 1.04f);
        TextView label = new TextView(s.ctx);
        s.style(label, 30, s.medium);
        label.setText(L.t("Next"));
        label.setGravity(Gravity.CENTER);
        next.addView(label, new FrameLayout.LayoutParams(-1, -1));
        next.setOnClickListener(v -> {
            List<String> chosen = UaApps.toInstall(missing, unchecked, installed(s));
            s.closeLayer(); // the guide ends; the installs follow on a screen of their own
            List<InstallWays.Entry> apps = new ArrayList<>();
            for (String p : chosen) apps.add(UaApps.entry(p));
            if (!apps.isEmpty()) AppInstalls.installAll(s, apps);
        });
        w.content.addView(next, s.at(140, 780 + (UaApps.PKGS.length - 4) * 92, 460, 100));
        (first != null ? first : next).requestFocus();
    }
}
