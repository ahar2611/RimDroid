package com.rimdroid.premium;

import android.app.Activity;
import android.app.Dialog;

import com.rimdroid.Haptics;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;

import java.util.ArrayList;
import java.util.List;

/**
 * The premium screens' one menu and question: a glass card with a title, its choices as 52 dp
 * rows, and (for a question) Cancel and one action. Replaces Android's popup menus and alert
 * dialogs, which look like a different app. In portrait it sits low, where the thumb is.
 */
final class Sheet {

    private final Activity a;
    private final CharSequence title;
    private CharSequence message;
    private final List<CharSequence> labels = new ArrayList<>();
    private final List<Runnable> actions = new ArrayList<>();
    private final List<Boolean> danger = new ArrayList<>();
    private final List<Boolean> checked = new ArrayList<>();
    private CharSequence confirm;
    private CharSequence cancelLabel;
    private boolean confirmDanger;
    private Runnable onConfirm;
    private boolean single;
    private View content;
    private boolean wide;
    private Dialog shown;

    Sheet(Activity a, CharSequence title) {
        this.a = a;
        this.title = title;
    }

    Sheet message(CharSequence m) { this.message = m; return this; }

    /** The question's way out, when "Cancel" isn't the right word ("Not now"). */
    Sheet cancelLabel(CharSequence l) { this.cancelLabel = l; return this; }

    /** Own content under the title (the app icon grid), scrolling like the rows do. */
    Sheet content(View v) { this.content = v; return this; }

    /** Landscape: up to 640 dp wide instead of 380, for content in two columns. */
    Sheet wide() { this.wide = true; return this; }

    void dismiss() { if (shown != null) shown.dismiss(); }

    Sheet item(CharSequence label, Runnable action) { return add(label, action, false, false); }

    Sheet danger(CharSequence label, Runnable action) { return add(label, action, true, false); }

    /** A choice among several (frame rate): the current one carries a check. */
    Sheet option(CharSequence label, boolean current, Runnable action) { return add(label, action, false, current); }

    /** A question: Cancel and this one action, side by side. */
    Sheet confirm(CharSequence label, boolean isDanger, Runnable action) {
        confirm = label;
        confirmDanger = isDanger;
        onConfirm = action;
        return this;
    }

    /** A notice: one full-width button, no Cancel. */
    Sheet ok(CharSequence label, Runnable action) {
        confirm(label, false, action);
        single = true;
        return this;
    }

    private Sheet add(CharSequence label, Runnable action, boolean isDanger, boolean isChecked) {
        labels.add(label);
        actions.add(action);
        danger.add(isDanger);
        checked.add(isChecked);
        return this;
    }

    void show() {
        Dialog d = new Dialog(a) {
            private TouchHaptics touch;
            @Override public boolean dispatchTouchEvent(android.view.MotionEvent e) {
                Window win = getWindow();
                if (touch == null && win != null) touch = new TouchHaptics(win.getDecorView());
                if (touch != null) touch.onTouch(e);
                return super.dispatchTouchEvent(e);
            }
        };
        shown = d;
        boolean choice = checked.contains(true);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        boolean port = PdUi.portrait(a);

        LinearLayout card = new LinearLayout(a);
        card.setOrientation(LinearLayout.VERTICAL);
        // Solid: on a dark card even a 5% see-through shows the buttons underneath.
        card.setBackground(PdUi.rounded(PdUi.SHEET, PdUi.GLASS_STROKE, a, PdUi.CARD_RADIUS));
        card.setClipToOutline(true);
        boolean headed = title != null || message != null;
        card.setPadding(0, PdUi.dp(a, headed ? 18 : 8), 0, PdUi.dp(a, confirm != null ? 16 : 8));

        if (title != null) {
            TextView t = PdUi.text(a, title, 17, 700, PdUi.TEXT);
            t.setPadding(PdUi.dp(a, 20), 0, PdUi.dp(a, 20), PdUi.dp(a, message != null ? 6 : 10));
            card.addView(t);
        }
        LinearLayout rows = new LinearLayout(a);
        rows.setOrientation(LinearLayout.VERTICAL);
        if (message != null) {
            TextView m = PdUi.text(a, message, 14, 400, PdUi.MUTED);
            m.setLineSpacing(PdUi.dp(a, 2), 1f);
            m.setPadding(PdUi.dp(a, 20), 0, PdUi.dp(a, 20), PdUi.dp(a, 12));
            rows.addView(m);
        }
        if (content != null) rows.addView(content);
        for (int i = 0; i < labels.size(); i++) {
            int index = i;
            LinearLayout row = new LinearLayout(a);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setMinimumHeight(PdUi.dp(a, 52));
            row.setPadding(PdUi.dp(a, 20), 0, PdUi.dp(a, 20), 0);
            TextView l = PdUi.oneLine(PdUi.text(a, labels.get(i), 15, 500, danger.get(i) ? PdUi.WARN : PdUi.TEXT));
            row.addView(l, new LinearLayout.LayoutParams(0, -2, 1f));
            if (checked.get(i)) row.addView(PdUi.text(a, "✓", 16, 700, PdUi.AMBER_TEXT));
            row.setBackground(PdUi.pressable(a, new ColorDrawable(0), 0));
            row.setClickable(true);
            // A choice list plays Select when the pick changes, not a Tap on touch.
            if (choice) TouchHaptics.kind(row, TouchHaptics.NONE);
            row.setOnClickListener(v -> {
                if (choice && !checked.get(index)) Haptics.play(v, Haptics.SELECT);
                d.dismiss();
                Runnable r = actions.get(index);
                if (r != null) r.run();
            });
            rows.addView(row, new LinearLayout.LayoutParams(-1, -2));
        }
        if (rows.getChildCount() > 0) {
            ScrollView sv = new ScrollView(a);
            sv.setVerticalScrollBarEnabled(false);
            sv.setVerticalFadingEdgeEnabled(true);
            sv.setFadingEdgeLength(PdUi.dp(a, 20));
            sv.addView(rows);
            int max = Math.round(a.getResources().getDisplayMetrics().heightPixels * (port ? 0.5f : 0.6f));
            card.addView(new MaxHeight(a, sv, max), new LinearLayout.LayoutParams(-1, -2));
        }

        if (confirm != null) {
            LinearLayout bar = new LinearLayout(a);
            bar.setOrientation(LinearLayout.HORIZONTAL);
            bar.setBaselineAligned(false);
            bar.setPadding(PdUi.dp(a, 16), PdUi.dp(a, 6), PdUi.dp(a, 16), 0);
            if (!single) {
                TextView cancel = PdUi.ghostButton(a,
                        cancelLabel != null ? cancelLabel : a.getString(android.R.string.cancel), v -> d.dismiss());
                bar.addView(cancel, new LinearLayout.LayoutParams(0, PdUi.dp(a, 48), 1f));
            }
            TextView go;
            if (confirmDanger) {
                go = PdUi.ghostButton(a, confirm, null);
                go.setTextColor(PdUi.WARN);
            } else {
                go = PdUi.primaryButton(a, confirm, null);
            }
            // A destructive yes lands with weight when it happens, not on touch.
            if (confirmDanger) TouchHaptics.kind(go, TouchHaptics.NONE);
            go.setOnClickListener(v -> {
                if (confirmDanger) Haptics.play(v, Haptics.HEAVY);
                d.dismiss();
                if (onConfirm != null) onConfirm.run();
            });
            LinearLayout.LayoutParams glp = new LinearLayout.LayoutParams(0, PdUi.dp(a, 48), 1f);
            if (!single) glp.setMarginStart(PdUi.dp(a, 10));
            bar.addView(go, glp);
            card.addView(bar, new LinearLayout.LayoutParams(-1, -2));
        }

        d.setContentView(card);
        d.setCanceledOnTouchOutside(true);
        Window w = d.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            // Portrait: a little wider and lower than the page's own bars, so no corner of a
            // button underneath peeks out past the sheet's rounded corners.
            int screen = a.getResources().getDisplayMetrics().widthPixels;
            int width = port ? Math.min(screen - PdUi.dp(a, 16), PdUi.dp(a, 600))
                    : Math.min(PdUi.dp(a, wide ? 640 : 380), screen - PdUi.dp(a, 40));
            w.setLayout(width, WindowManager.LayoutParams.WRAP_CONTENT);
            w.setGravity(port ? Gravity.BOTTOM : Gravity.CENTER);
            WindowManager.LayoutParams lp = w.getAttributes();
            // Portrait: over the bottom bar, flush with its lower edge, where the thumb is. Covering
            // the bar whole looks deliberate; a sheet that stops halfway across it does not.
            lp.y = port ? PdUi.dp(a, 8) : 0;
            lp.dimAmount = 0.55f;
            w.setAttributes(lp);
            w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            // Keep the game's full screen: the bars must not pop up because a menu opened.
            w.addFlags(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE);
            d.show();
            // A question that can't be undone gets a heads-up.
            if (confirmDanger) Haptics.play(a, Haptics.WARNING);
            WindowInsetsControllerCompat c = WindowCompat.getInsetsController(w, w.getDecorView());
            c.setSystemBarsBehavior(WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
            c.hide(WindowInsetsCompat.Type.systemBars());
            w.clearFlags(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE);
        } else {
            d.show();
        }
    }

    /** Lets a long list scroll inside the sheet instead of running off the screen. */
    private static final class MaxHeight extends android.widget.FrameLayout {
        private final int max;
        MaxHeight(Activity a, View child, int max) {
            super(a);
            this.max = max;
            addView(child);
        }
        @Override protected void onMeasure(int w, int h) {
            super.onMeasure(w, MeasureSpec.makeMeasureSpec(max, MeasureSpec.AT_MOST));
        }
    }
}
