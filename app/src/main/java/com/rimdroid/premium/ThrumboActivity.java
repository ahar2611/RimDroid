package com.rimdroid.premium;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.PorterDuff;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.graphics.PathParser;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;

import com.rimdroid.Haptics;
import com.rimdroid.R;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * The Thrumbo's page, opened from its icon on Home: the Thrumbo on a hill under the night sky with
 * a berry bush beside it, a speech bubble, and a glass panel with its hearts, happiness, tummy, the
 * news it brings and Feed / Pat. Tapping the Thrumbo pats it; tapping the bush feeds it.
 *
 * <p>Portrait: the hill above, the panel below. Landscape: the hill on the left, the panel on the right.
 */
public class ThrumboActivity extends AppCompatActivity {
    private static final int CREAM = 0xFFF3EFE6, INK = 0xFF15130F, PINK = 0xFFF27D8E, BERRY = 0xFFD04A62;

    private final TouchHaptics[] haptics = new TouchHaptics[1];
    private HomeModel model;
    private FrameLayout root;
    private View sky;
    private PetView pet;
    private TextView bubble, subtitle, happyNote, tummyNote, feedLeft;
    private LinearLayout hearts, newsList;
    private View happyFill, tummyFill;
    private View feed;
    private int talk;

    @Override
    public boolean dispatchTouchEvent(MotionEvent e) {
        if (haptics[0] == null) haptics[0] = new TouchHaptics(getWindow().getDecorView());
        haptics[0].onTouch(e);
        return super.dispatchTouchEvent(e);
    }

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        HomeBackground.applyAccent(this);
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        boolean port = PdUi.portrait(this);

        root = new FrameLayout(this);
        root.setBackgroundColor(0xFF0B0E1A);
        sky = new View(this);
        sky.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        root.addView(sky, new FrameLayout.LayoutParams(-1, -1));
        FrameLayout content = new FrameLayout(this);
        root.addView(content, new FrameLayout.LayoutParams(-1, -1));
        // The glass panel shows the sky and the hill behind it, blurred.
        GlassLook.scene(root, sky);
        ViewCompat.setOnApplyWindowInsetsListener(content, (v, insets) -> {
            Insets safe = insets.getInsets(WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());
            v.setPadding(safe.left, safe.top, safe.right, safe.bottom);
            return insets;
        });

        // The stage: Back, the Thrumbo with its bush, and what it says.
        FrameLayout stage = new FrameLayout(this);
        pet = new PetView(this, port);
        stage.addView(pet, new FrameLayout.LayoutParams(-1, -1));
        bubble = PdUi.text(this, "", 13, 600, INK);
        bubble.setLineSpacing(0, 1.2f);
        bubble.setMaxWidth(PdUi.dp(this, port ? 190 : 180));
        bubble.setPadding(PdUi.dp(this, 13), PdUi.dp(this, 9), PdUi.dp(this, 13), PdUi.dp(this, 9) + PdUi.dp(this, 9));
        bubble.setBackground(new Bubble(this));
        bubble.setElevation(PdUi.dp(this, 6));
        bubble.setVisibility(View.INVISIBLE);
        stage.addView(bubble, new FrameLayout.LayoutParams(-2, -2));
        ImageView back = PdUi.iconButton(this, R.drawable.ic_pd_back, "Back", v -> finish());
        FrameLayout.LayoutParams blp = new FrameLayout.LayoutParams(PdUi.dp(this, 44), PdUi.dp(this, 44), Gravity.TOP | Gravity.START);
        blp.topMargin = PdUi.dp(this, port ? 12 : 16);
        blp.setMarginStart(PdUi.dp(this, port ? 18 : 22));
        stage.addView(back, blp);

        View panel = buildPanel(port);
        if (port) {
            LinearLayout col = new LinearLayout(this);
            col.setOrientation(LinearLayout.VERTICAL);
            col.addView(stage, new LinearLayout.LayoutParams(-1, 0, 1f));
            LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(-1, -2);
            plp.setMargins(PdUi.dp(this, 18), 0, PdUi.dp(this, 18), PdUi.dp(this, 18));
            col.addView(panel, plp);
            content.addView(col, new FrameLayout.LayoutParams(-1, -1));
        } else {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.addView(stage, new LinearLayout.LayoutParams(0, -1, 1f));
            LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(PdUi.dp(this, 300), -1);
            plp.setMargins(0, PdUi.dp(this, 16), PdUi.dp(this, 18), PdUi.dp(this, 16));
            row.addView(panel, plp);
            content.addView(row, new FrameLayout.LayoutParams(-1, -1));
        }
        setContentView(root);
        immersive();

        pet.onPat = this::pat;
        pet.onFeed = this::feed;
        // The hill sits under the Thrumbo's feet, wherever the layout puts it; the bubble above its head.
        root.getViewTreeObserver().addOnGlobalLayoutListener(this::placeScene);
    }

    @Override
    protected void onResume() {
        super.onResume();
        immersive();
        bind();
        new Thread(() -> {
            HomeModel m = HomeModel.load();
            runOnUiThread(() -> {
                if (isFinishing()) return;
                model = m;
                ThrumboPet.meet(m);
                ThrumboPet.markSeen(m);
                bind();
                say(ThrumboPet.greeting(m));
            });
        }, "rd-thrumbo").start();
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) immersive();
    }

    private void immersive() {
        WindowInsetsControllerCompat c = WindowCompat.getInsetsController(getWindow(), getWindow().getDecorView());
        c.setSystemBarsBehavior(WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
        c.hide(WindowInsetsCompat.Type.systemBars());
    }

    // ---- the panel ----

    private View buildPanel(boolean port) {
        Context c = this;
        LinearLayout p = new LinearLayout(c);
        p.setOrientation(LinearLayout.VERTICAL);
        p.setPadding(PdUi.dp(c, 16), PdUi.dp(c, 14), PdUi.dp(c, 16), PdUi.dp(c, 16));
        p.setBackground(GlassLook.of(c, PdUi.CARD_RADIUS));

        // Name, hearts, mood; the gear opens Settings (where it can be hidden from Home).
        LinearLayout head = new LinearLayout(c);
        head.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout names = new LinearLayout(c);
        names.setOrientation(LinearLayout.VERTICAL);
        LinearLayout nameRow = new LinearLayout(c);
        nameRow.setOrientation(LinearLayout.HORIZONTAL);
        nameRow.setGravity(Gravity.CENTER_VERTICAL);
        nameRow.addView(PdUi.text(c, "Thrumbo", 17, 800, PdUi.TEXT));
        hearts = new LinearLayout(c);
        hearts.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(-2, -2);
        hlp.setMarginStart(PdUi.dp(c, 8));
        nameRow.addView(hearts, hlp);
        names.addView(nameRow);
        subtitle = PdUi.text(c, "", 12, 400, PdUi.MUTED);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(-2, -2);
        slp.topMargin = PdUi.dp(c, 2);
        names.addView(subtitle, slp);
        head.addView(names, new LinearLayout.LayoutParams(0, -2, 1f));
        ImageView gear = new ImageView(c);
        gear.setImageResource(R.drawable.ic_pd_settings);
        gear.setColorFilter(0xFFC9C3BA);
        gear.setScaleType(ImageView.ScaleType.CENTER);
        gear.setBackground(PdUi.pressable(c, null, PdUi.BUTTON_RADIUS));
        gear.setContentDescription("Thrumbo settings");
        gear.setOnClickListener(v -> {
            PremiumActivity.openPageOnReturn(PremiumActivity.PAGE_SETTINGS);
            finish();
        });
        LinearLayout.LayoutParams glp = new LinearLayout.LayoutParams(PdUi.dp(c, 44), PdUi.dp(c, 44));
        glp.topMargin = -PdUi.dp(c, 8);
        glp.setMarginEnd(-PdUi.dp(c, 8));
        head.addView(gear, glp);
        p.addView(head);

        View[] h = bar(p, "Happiness", PINK, 10);
        happyNote = (TextView) h[0];
        happyFill = h[1];
        View[] t = bar(p, "Tummy", BERRY, 10);
        tummyNote = (TextView) t[0];
        tummyFill = t[1];

        View div = new View(c);
        div.setBackgroundColor(PdUi.DIVIDER);
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(-1, PdUi.dp(c, 1));
        dlp.topMargin = PdUi.dp(c, 12);
        dlp.bottomMargin = PdUi.dp(c, 4);
        p.addView(div, dlp);
        newsList = new LinearLayout(c);
        newsList.setOrientation(LinearLayout.VERTICAL);
        p.addView(newsList, new LinearLayout.LayoutParams(-1, -2));
        if (!port) p.addView(new View(c), new LinearLayout.LayoutParams(-1, 0, 1f));

        // Feed and Pat, where the thumb rests.
        LinearLayout actions = new LinearLayout(c);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout f = new LinearLayout(c);
        f.setOrientation(LinearLayout.HORIZONTAL);
        f.setGravity(Gravity.CENTER);
        f.setBackground(c.getDrawable(R.drawable.pd_play));
        f.setElevation(PdUi.dp(c, 6));
        ImageView berry = new ImageView(c);
        berry.setImageResource(R.drawable.ic_pd_berry);
        f.addView(berry, new LinearLayout.LayoutParams(PdUi.dp(c, 22), PdUi.dp(c, 22)));
        LinearLayout.LayoutParams flp = new LinearLayout.LayoutParams(-2, -2);
        flp.setMarginStart(PdUi.dp(c, 8));
        f.addView(PdUi.oneLine(PdUi.text(c, "Feed", 15, 700, PdUi.ON_PRIMARY)), flp);
        feedLeft = PdUi.oneLine(PdUi.text(c, "", 12, 600, 0xFF6B655C));
        LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(-2, -2);
        llp.setMarginStart(PdUi.dp(c, 8));
        f.addView(feedLeft, llp);
        f.setClickable(true);
        f.setFocusable(true);
        f.setOnClickListener(v -> feed());
        feed = f;
        actions.addView(f, new LinearLayout.LayoutParams(0, PdUi.dp(c, 56), 1.25f));
        LinearLayout pt = new LinearLayout(c);
        pt.setOrientation(LinearLayout.HORIZONTAL);
        pt.setGravity(Gravity.CENTER);
        pt.setBackground(PdUi.pressable(c, PdUi.rounded(PdUi.GHOST, PdUi.GHOST_STROKE, c, PdUi.BUTTON_RADIUS), PdUi.BUTTON_RADIUS));
        ImageView heart = new ImageView(c);
        heart.setImageResource(R.drawable.ic_pd_heart);
        pt.addView(heart, new LinearLayout.LayoutParams(PdUi.dp(c, 16), PdUi.dp(c, 16)));
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(-2, -2);
        tlp.setMarginStart(PdUi.dp(c, 8));
        pt.addView(PdUi.oneLine(PdUi.text(c, "Pat", 15, 700, PdUi.TEXT)), tlp);
        pt.setClickable(true);
        pt.setFocusable(true);
        pt.setOnClickListener(v -> pat());
        LinearLayout.LayoutParams plp2 = new LinearLayout.LayoutParams(0, PdUi.dp(c, 56), 1f);
        plp2.setMarginStart(PdUi.dp(c, 10));
        actions.addView(pt, plp2);
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(-1, -2);
        alp.topMargin = PdUi.dp(c, 12);
        p.addView(actions, alp);
        return p;
    }

    /** A labelled bar: returns its note (right of the label) and its fill. */
    private View[] bar(LinearLayout p, String label, int color, int topDp) {
        Context c = this;
        LinearLayout row = new LinearLayout(c);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.addView(PdUi.text(c, label, 12, 700, PdUi.TEXT), new LinearLayout.LayoutParams(0, -2, 1f));
        TextView note = PdUi.text(c, "", 12, 400, PdUi.MUTED);
        row.addView(note);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(-1, -2);
        rlp.topMargin = PdUi.dp(c, topDp);
        p.addView(row, rlp);
        LinearLayout track = new LinearLayout(c);
        track.setOrientation(LinearLayout.HORIZONTAL);
        track.setBackground(PdUi.rounded(0x14FFFFFF, 0, c, 4));
        track.setClipToOutline(true);
        View fill = new View(c);
        fill.setBackground(PdUi.rounded(color, 0, c, 4));
        track.addView(fill, new LinearLayout.LayoutParams(0, -1, 0.5f));
        track.addView(new View(c), new LinearLayout.LayoutParams(0, -1, 0.5f));
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(-1, PdUi.dp(c, 8));
        tlp.topMargin = PdUi.dp(c, 6);
        p.addView(track, tlp);
        return new View[]{note, fill};
    }

    private static void setFill(View fill, float f) {
        f = Math.max(0f, Math.min(1f, f));
        fill.setVisibility(f > 0.001f ? View.VISIBLE : View.INVISIBLE);
        f = Math.max(0.02f, f);
        ((LinearLayout.LayoutParams) fill.getLayoutParams()).weight = f;
        View rest = ((ViewGroup) fill.getParent()).getChildAt(1);
        ((LinearLayout.LayoutParams) rest.getLayoutParams()).weight = 1f - f;
        fill.getParent().requestLayout();
    }

    private void bind() {
        int n = ThrumboPet.hearts();
        hearts.removeAllViews();
        for (int i = 0; i < 5; i++) {
            ImageView h = new ImageView(this);
            h.setImageResource(R.drawable.ic_pd_heart);
            if (i >= n) h.setColorFilter(0x40F3EFE6, PorterDuff.Mode.SRC_IN);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(PdUi.dp(this, 10), PdUi.dp(this, 10));
            if (i > 0) lp.setMarginStart(PdUi.dp(this, 3));
            hearts.addView(h, lp);
        }
        int days = ThrumboPet.friendDays();
        subtitle.setText(ThrumboPet.moodWord() + " · friends for " + days + (days == 1 ? " day" : " days"));
        float happy = ThrumboPet.happiness();
        setFill(happyFill, happy);
        happyNote.setText(happy >= 0.7f ? "Loves pats" : "Wants a pat");
        int fed = ThrumboPet.berriesToday();
        setFill(tummyFill, fed / (float) ThrumboPet.BERRIES_PER_DAY);
        tummyNote.setText(fed + " of " + ThrumboPet.BERRIES_PER_DAY + " berries");
        int left = ThrumboPet.berriesLeft();
        feedLeft.setText(left > 0 ? left + " left" : "full");
        feed.setAlpha(left > 0 ? 1f : 0.6f);
        pet.berries = left;
        pet.nap = ThrumboPet.napping();
        pet.invalidate();
        bindNews();
    }

    private void bindNews() {
        newsList.removeAllViews();
        for (ThrumboPet.News n : ThrumboPet.news(this, model)) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setMinimumHeight(PdUi.dp(this, 40));
            ImageView dot = new ImageView(this);
            int color = n.kind == ThrumboPet.SYNC ? 0xFF9FD3B0 : n.kind == ThrumboPet.UPDATE ? 0xFFF2B347 : 0xFFB9A7F2;
            dot.setBackground(PdUi.rounded(color, 0, this, 11));
            dot.setImageResource(n.kind == ThrumboPet.SYNC ? R.drawable.ic_pd_s_check
                    : n.kind == ThrumboPet.UPDATE ? R.drawable.ic_pd_s_download : R.drawable.ic_pd_s_sparkle);
            dot.setColorFilter(INK);
            int pad = PdUi.dp(this, 4);
            dot.setPadding(pad, pad, pad, pad);
            dot.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            row.addView(dot, new LinearLayout.LayoutParams(PdUi.dp(this, 22), PdUi.dp(this, 22)));
            TextView text = PdUi.text(this, n.text, 12.5f, 500, PdUi.TEXT);
            LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, -2, 1f);
            tlp.setMarginStart(PdUi.dp(this, 10));
            row.addView(text, tlp);
            if (n.kind == ThrumboPet.UPDATE) {
                TextView up = PdUi.oneLine(PdUi.text(this, "Update", 12, 700, PdUi.ON_PRIMARY));
                up.setGravity(Gravity.CENTER);
                up.setPadding(PdUi.dp(this, 14), 0, PdUi.dp(this, 14), 0);
                up.setBackground(getDrawable(R.drawable.pd_play));
                up.setOnClickListener(v -> {
                    PremiumActivity.openUpdateOnReturn();
                    finish();
                });
                row.addView(up, new LinearLayout.LayoutParams(-2, PdUi.dp(this, 36)));
            }
            newsList.addView(row, new LinearLayout.LayoutParams(-1, -2));
        }
        if (newsList.getChildCount() == 0) {
            TextView quiet = PdUi.text(this, "No news today. All quiet on the rim.", 12.5f, 400, PdUi.MUTED);
            quiet.setMinHeight(PdUi.dp(this, 40));
            quiet.setGravity(Gravity.CENTER_VERTICAL);
            newsList.addView(quiet, new LinearLayout.LayoutParams(-1, -2));
        }
    }

    // ---- actions ----

    private void feed() {
        if (ThrumboPet.feed()) {
            Haptics.play(pet, Haptics.SELECT);
            pet.feed();
            String[] lines = {"Yum! Thank you!", "Mmm, the juicy kind!", "Best berry ever."};
            say(lines[talk++ % lines.length]);
            bind();
        } else {
            say("I'm full! More berries tomorrow.");
        }
    }

    private void pat() {
        ThrumboPet.pat();
        Haptics.play(pet, Haptics.SELECT);
        pet.pat();
        String[] lines = {"Hehe, that tickles!", "More, please!", "You're the best."};
        say(lines[talk++ % lines.length]);
        bind();
    }

    private void say(String s) {
        bubble.setText(s);
        bubble.requestLayout();
        bubble.post(this::placeBubble);
        if (bubble.getVisibility() != View.VISIBLE || ValueAnimator.areAnimatorsEnabled()) {
            bubble.setVisibility(View.VISIBLE);
            bubble.setScaleX(0.88f);
            bubble.setScaleY(0.88f);
            bubble.setAlpha(0f);
            bubble.animate().scaleX(1f).scaleY(1f).alpha(1f).setDuration(220)
                    .setInterpolator(new android.view.animation.OvershootInterpolator(2f)).start();
        }
    }

    // ---- placing the hill and the bubble ----

    private float hillX = -1, hillY = -1;

    private void placeScene() {
        if (pet.getWidth() == 0 || root.getWidth() == 0) return;
        int[] a = new int[2], b = new int[2];
        pet.getLocationInWindow(a);
        root.getLocationInWindow(b);
        float x = a[0] - b[0] + pet.img.centerX();
        float y = a[1] - b[1] + pet.feetY() - PdUi.dp(this, 6);
        if (Math.abs(x - hillX) > 0.5f || Math.abs(y - hillY) > 0.5f) {
            hillX = x;
            hillY = y;
            // A new drawable each time, so the glass re-blurs the sky with the hill in its new place.
            sky.setBackground(new Sky(this, x, y, PdUi.portrait(this)));
        }
        placeBubble();
    }

    private void placeBubble() {
        if (bubble.getWidth() == 0 || pet.getWidth() == 0) return;
        // The tail points at the Thrumbo's mouth; the bubble sits up and to its right.
        float mouthX = pet.img.left + pet.img.width() * 0.28f;
        float x = mouthX - PdUi.dp(this, 22);
        float y = pet.img.top + pet.img.height() * 0.08f - bubble.getHeight();
        x = Math.max(PdUi.dp(this, 74), Math.min(x, pet.getWidth() - bubble.getWidth() - PdUi.dp(this, 12)));
        y = Math.max(PdUi.dp(this, 64), y);
        bubble.setX(x);
        bubble.setY(y);
        bubble.setPivotX(PdUi.dp(this, 22));
        bubble.setPivotY(bubble.getHeight());
        ((Bubble) bubble.getBackground()).tailX = mouthX - x;
        bubble.invalidate();
    }

    // ---- drawing ----

    /** The speech bubble: cream, 16 dp corners, a small tail at the bottom pointing down-left. */
    private static final class Bubble extends Drawable {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path tail = new Path();
        private final float r, tailH, tailW;
        float tailX;

        Bubble(Context c) {
            p.setColor(0xF5F3EFE6);
            r = PdUi.dp(c, 16);
            tailH = PdUi.dp(c, 9);
            tailW = PdUi.dp(c, 16);
            tailX = PdUi.dp(c, 30);
        }

        @Override public void draw(Canvas c) {
            android.graphics.Rect b = getBounds();
            float bottom = b.bottom - tailH;
            c.drawRoundRect(b.left, b.top, b.right, bottom, r, r, p);
            float x = Math.max(r, Math.min(tailX, b.width() - r - tailW));
            tail.reset();
            tail.moveTo(b.left + x, bottom - 1);
            tail.lineTo(b.left + x + tailW, bottom - 1);
            tail.lineTo(b.left + x + tailW * 0.25f, b.bottom);
            tail.close();
            c.drawPath(tail, p);
        }

        @Override public void getOutline(android.graphics.Outline o) {
            android.graphics.Rect b = getBounds();
            o.setRoundRect(b.left, b.top, b.right, (int) (b.bottom - tailH), r);
        }

        @Override public void setAlpha(int a) {}
        @Override public void setColorFilter(ColorFilter f) {}
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    /** Night sky with stars, and the amber hill the Thrumbo stands on (its crest at x, y). */
    private static final class Sky extends Drawable {
        private final float hx, hy, dp;
        private final boolean port;
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path hill = new Path();

        Sky(Context c, float x, float y, boolean port) {
            hx = x;
            hy = y;
            this.port = port;
            dp = c.getResources().getDisplayMetrics().density;
        }

        @Override public void draw(Canvas c) {
            android.graphics.Rect b = getBounds();
            int w = b.width(), h = b.height();
            p.setShader(new LinearGradient(0, 0, 0, h, new int[]{0xFF0B0E1A, 0xFF151327, 0xFF2A1D12},
                    new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP));
            c.drawRect(b, p);
            p.setShader(null);
            // Stars: the same sky every time.
            Random r = new Random(60);
            int n = (int) (w * h / (dp * dp * 2200));
            for (int i = 0; i < n; i++) {
                float sx = r.nextFloat() * w, sy = r.nextFloat() * h;
                float[] sizes = {0.7f, 0.9f, 1.2f, 1.6f};
                float[] alphas = {0.35f, 0.5f, 0.7f, 0.9f};
                p.setColor(0xFFE8E4FF);
                p.setAlpha(Math.round(255 * alphas[r.nextInt(4)]));
                c.drawCircle(sx, sy, sizes[r.nextInt(4)] * dp, p);
            }
            p.setAlpha(255);
            // The hill: a wide dome from the crest down to the bottom edge.
            float rx = port ? w * 0.9f : Math.max(w * 0.42f, 300 * dp), ry = port ? 120 * dp : 110 * dp;
            hill.reset();
            hill.addOval(hx - rx, hy, hx + rx, hy + 2 * ry, Path.Direction.CW);
            hill.addRect(hx - rx, hy + ry, hx + rx, Math.max(h, hy + ry) + 1, Path.Direction.CW);
            hill.setFillType(Path.FillType.WINDING);
            p.setShader(new LinearGradient(0, hy, 0, Math.max(h, hy + ry), new int[]{0xFF6B4A26, 0xFF3E2A16, 0xFF1C130A},
                    new float[]{0f, 0.35f, 1f}, Shader.TileMode.CLAMP));
            c.drawPath(hill, p);
            p.setShader(null);
            // The light catches the crest.
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(2 * dp);
            p.setColor(0xCCB07A3C);
            c.drawArc(hx - rx, hy, hx + rx, hy + 2 * ry, 200, 140, false, p);
            // Grass tufts along the top.
            p.setColor(0xFF4C6338);
            p.setStrokeCap(Paint.Cap.ROUND);
            p.setStrokeWidth(2.2f * dp);
            float[] at = {-0.62f, -0.4f, -0.18f, 0.3f, 0.52f, 0.7f};
            for (float f : at) {
                float tx = hx + f * rx;
                double k = (tx - hx) / rx;
                float ty = hy + ry - (float) (ry * Math.sqrt(Math.max(0, 1 - k * k))) + 2 * dp;
                c.drawLine(tx, ty, tx - 3 * dp, ty - 6 * dp, p);
                c.drawLine(tx, ty, tx + 1 * dp, ty - 7 * dp, p);
                c.drawLine(tx, ty, tx + 4 * dp, ty - 5 * dp, p);
            }
            p.setStyle(Paint.Style.FILL);
        }

        @Override public void setAlpha(int a) {}
        @Override public void setColorFilter(ColorFilter f) {}
        @Override public int getOpacity() { return PixelFormat.OPAQUE; }
    }

    /**
     * The Thrumbo standing on its hill, and the berry bush beside it. It breathes and blinks; a pat
     * shuts its eyes happily and sends hearts up; a berry drops into its mouth and it chews; late at
     * night it naps.
     */
    static final class PetView extends View {
        private static final float IW = 728f, IH = 1184f;
        private final Bitmap body;
        private final boolean port;
        private final float dp;
        private final Paint art = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG);
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG), line = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path patEyes, napEyes, bushShape, bushLeaves;
        private final Drawable heart;
        private final Matrix m = new Matrix();
        final RectF img = new RectF();
        private final RectF bush = new RectF(), tmp = new RectF();
        private final long start = SystemClock.uptimeMillis();
        private long patAt = -1, eatAt = -1, berryAt = -1;
        private final List<long[]> hearts = new ArrayList<>();   // {start, x·100, y·100}
        int berries = 3;
        boolean nap;
        Runnable onPat, onFeed;
        private int downOn;   // 1 Thrumbo, 2 bush

        PetView(Context c, boolean port) {
            super(c);
            this.port = port;
            dp = c.getResources().getDisplayMetrics().density;
            body = BitmapFactory.decodeResource(getResources(), R.drawable.pd_thrumbo_stand);
            patEyes = PathParser.createPathFromPathData("M106,362 Q123,330 140,360 M224,360 Q246,326 268,358");
            napEyes = PathParser.createPathFromPathData("M106,348 Q123,368 140,350 M224,346 Q246,372 268,348");
            bushShape = PathParser.createPathFromPathData("M6,46 C-2,40 2,26 12,26 C12,14 26,8 34,16 C42,8 58,14 54,28 C62,32 60,46 52,46 Z");
            bushLeaves = PathParser.createPathFromPathData("M14,30 q6,-6 12,-2 M34,22 q6,-4 12,2");
            heart = c.getDrawable(R.drawable.ic_pd_heart);
            line.setStyle(Paint.Style.STROKE);
            line.setStrokeCap(Paint.Cap.ROUND);
            line.setStrokeJoin(Paint.Join.ROUND);
            setContentDescription("Thrumbo. Tap to pat it, tap the bush to feed it.");
            setClickable(true);
        }

        float feetY() { return img.bottom; }

        @Override protected void onSizeChanged(int w, int h, int ow, int oh) {
            float ih = Math.min(h * (port ? 0.6f : 0.58f), 250 * dp);
            float iw = ih * IW / IH;
            float cx = w * (port ? 0.42f : 0.46f);
            float feet = h - (port ? 46 : 62) * dp;
            img.set(cx - iw / 2, feet - ih, cx + iw / 2, feet);
            float bw = 62 * dp, bh = 50 * dp;
            bush.set(img.right + 18 * dp, feet - bh + 6 * dp, img.right + 18 * dp + bw, feet + 6 * dp);
        }

        void pat() {
            patAt = SystemClock.uptimeMillis();
            for (int i = 0; i < 2; i++) {
                float x = img.left + img.width() * (0.25f + 0.22f * i);
                float y = img.top + img.height() * 0.2f;
                hearts.add(new long[]{patAt + i * 180L, (long) (x * 100), (long) (y * 100)});
            }
            invalidate();
        }

        void feed() {
            berryAt = SystemClock.uptimeMillis();
            invalidate();
        }

        @Override public boolean onTouchEvent(MotionEvent e) {
            if (e.getAction() == MotionEvent.ACTION_DOWN) {
                tmp.set(bush);
                tmp.inset(-10 * dp, -10 * dp);
                downOn = tmp.contains(e.getX(), e.getY()) ? 2 : img.contains(e.getX(), e.getY()) ? 1 : 0;
                return downOn != 0;
            }
            if (e.getAction() == MotionEvent.ACTION_UP && downOn != 0) {
                Runnable r = downOn == 2 ? onFeed : onPat;
                downOn = 0;
                if (r != null) r.run();
                performClick();
                return true;
            }
            if (e.getAction() == MotionEvent.ACTION_CANCEL) downOn = 0;
            return downOn != 0;
        }

        @Override public boolean performClick() { return super.performClick(); }

        @Override protected void onDraw(Canvas c) {
            if (img.isEmpty() || body == null) return;
            boolean moving = ValueAnimator.areAnimatorsEnabled() && isShown();
            long now = SystemClock.uptimeMillis();
            float t = moving ? (now - start) / 1000f : 0f;
            boolean patting = patAt > 0 && now - patAt < 1600;
            boolean eating = eatAt > 0 && now - eatAt < 1400;

            drawBush(c);
            // Shadow under the feet.
            fill.setColor(0x4D000000);
            tmp.set(img.centerX() - img.width() * 0.62f, img.bottom - 5 * dp, img.centerX() + img.width() * 0.62f, img.bottom + 5 * dp);
            c.drawOval(tmp, fill);

            c.save();
            if (patting && moving) {
                float k = (now - patAt) / 1600f;
                c.translate(0, (float) -Math.sin(Math.min(1f, k * 3.5f) * Math.PI) * 10 * dp);
            }
            c.rotate(patting ? -4f : 0f, img.centerX(), img.bottom);
            c.scale(1f, 1f + 0.03f * ThrumboIcon.wave(t, nap ? 5.5f : 3.2f), img.centerX(), img.bottom);
            if (eating && moving) c.translate(0, 2 * dp * ThrumboIcon.wave((now - eatAt) / 1000f, 0.28f));
            c.drawBitmap(body, null, img, art);
            boolean shut = patting || nap;
            float lids = shut ? 1f : ThrumboIcon.blink(t);
            if (lids > 0.01f) {
                drawLid(c, 0.132f, 0.269f, 0.074f, 0.056f, lids, !shut);
                drawLid(c, 0.291f, 0.262f, 0.093f, 0.066f, lids, !shut);
            }
            c.save();
            m.setRectToRect(new RectF(0, 0, IW, IH), img, Matrix.ScaleToFit.FILL);
            c.concat(m);
            line.setColor(0xFF141826);
            line.setStrokeWidth(14);
            if (patting) c.drawPath(patEyes, line);
            else if (nap) {
                c.drawPath(napEyes, line);
                fill.setColor(0xFFFDF6F4);
                c.drawRoundRect(96, 418, 220, 532, 46, 46, fill);
                fill.setColor(0xFF8E2A2A);
                c.drawOval(144, 461, 172, 495, fill);
                line.setStrokeWidth(10);
                c.drawOval(144, 461, 172, 495, line);
            }
            c.restore();
            c.restore();

            // A berry drops into the mouth, then the chewing starts.
            if (berryAt > 0) {
                float k = (now - berryAt) / 500f;
                if (k >= 1f || !moving) { berryAt = -1; eatAt = now; }
                else {
                    float mx = img.left + img.width() * 0.215f, my = img.top + img.height() * 0.40f;
                    fill.setColor(BERRY);
                    fill.setAlpha(Math.round(255 * Math.min(1f, k / 0.3f)));
                    c.drawCircle(mx, my - 46 * dp * (1 - k * k), 6 * dp, fill);
                    fill.setAlpha(255);
                }
            }
            // Hearts float up and fade.
            for (int i = hearts.size() - 1; i >= 0; i--) {
                long[] hh = hearts.get(i);
                float k = (now - hh[0]) / 1300f;
                if (k >= 1f || !moving) { hearts.remove(i); continue; }
                if (k < 0) continue;
                float s = (0.5f + 0.65f * k) * 18 * dp;
                float x = hh[1] / 100f, y = hh[2] / 100f - 64 * dp * k;
                heart.setBounds((int) (x - s / 2), (int) (y - s / 2), (int) (x + s / 2), (int) (y + s / 2));
                heart.setAlpha(Math.round(255 * (k < 0.2f ? k / 0.2f : 1f - (k - 0.2f) / 0.8f)));
                heart.draw(c);
            }
            if (nap && moving) {
                fill.setColor(CREAM);
                fill.setTypeface(PdUi.inter(getContext(), 800));
                for (int i = 0; i < 2; i++) {
                    float k = ((t + 2.6f - i * 1.3f) % 2.6f) / 2.6f;
                    fill.setTextSize((14 - i * 3) * dp);
                    fill.setAlpha(Math.round(255 * Math.max(0, k < 0.3f ? k / 0.3f : 1f - (k - 0.3f) / 0.7f)));
                    c.drawText("z", img.left + img.width() * 0.55f + k * 14 * dp + i * 8 * dp,
                            img.top + img.height() * 0.12f - k * 30 * dp - i * 10 * dp, fill);
                }
                fill.setAlpha(255);
            }
            if (moving) postInvalidateOnAnimation();
        }

        private void drawLid(Canvas c, float x, float y, float w, float h, float shut, boolean edge) {
            float l = img.left + img.width() * x, tp = img.top + img.height() * y;
            float r = l + img.width() * w, b = tp + img.height() * h * shut;
            fill.setColor(0xFFFDF6F4);
            tmp.set(l, tp, r, b);
            c.drawOval(tmp, fill);
            if (edge && shut > 0.6f) {
                line.setColor(0xFF141826);
                line.setStrokeWidth(1.6f * dp);
                c.drawArc(tmp, 20, 140, false, line);
            }
        }

        private void drawBush(Canvas c) {
            c.save();
            c.translate(bush.left, bush.top);
            c.scale(bush.width() / 62f, bush.height() / 50f);
            fill.setColor(0xFF33452A);
            c.drawPath(bushShape, fill);
            line.setColor(0xFF1A2414);
            line.setStrokeWidth(2.5f);
            c.drawPath(bushShape, line);
            line.setColor(0xFF4C6338);
            c.drawPath(bushLeaves, line);
            // The berries still left today.
            float[][] at = {{20, 36}, {34, 30}, {45, 38}};
            for (int i = 0; i < Math.min(berries, at.length); i++) {
                fill.setColor(BERRY);
                c.drawCircle(at[i][0], at[i][1], 5, fill);
                fill.setColor(0xFFF7B3BE);
                c.drawCircle(at[i][0] - 1.5f, at[i][1] - 1.5f, 1.4f, fill);
            }
            c.restore();
        }
    }
}
