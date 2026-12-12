package com.rimdroid.premium;

import android.app.Activity;
import android.content.Context;
import android.content.ContextWrapper;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.widget.ImageView;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.view.ViewTreeObserver;

import java.util.Random;
import java.util.WeakHashMap;

/**
 * The one glass every launcher surface uses (cards, buttons, pills, the rail, sheets, notices), the same
 * as the game's (Arsen, Dec 11: "apply the settings everywhere please, from now on and always"): the
 * art behind, blurred as strongly as the game's Strong setting (down to 1/64 and back), under black at
 * 50 %, with a fine grain fixed to the screen and a hairline edge that catches light at the top.
 *
 * <p>The blur is of the page's background only (the art, its scrim and dim), never of other cards, the way
 * the game blurs the map and not its own UI. It is worked out once per background, not per frame. Where no
 * background is known, the glass is the same 50 % black without the blur.
 */
final class GlassLook {
    private GlassLook() {}

    /** Black at 0.50, the game's tint and opacity (Look tuner: rgb 0,0,0, over blur 0.50). */
    static final int TINT = 0x80000000;
    /** The game's grain 0.40, of a noise that is itself 0-14 % white. */
    private static final float GRAIN = 0.40f;
    /** The game's border (0x1C) and the light the top edge catches (14 % at the top, 6 % low down). */
    private static final int EDGE = 0x1CFFFFFF, EDGE_TOP = 0x24FFFFFF, EDGE_LOW = 0x0FFFFFFF;

    /** A glass background with the edge. Radius in dp; 100 makes a pill. */
    static Drawable of(Context c, float radiusDp) {
        return new Pane(PdUi.dp(c, radiusDp), true);
    }

    /** A glass background without the edge, for views that draw their own (Colonies' newest card). */
    static Drawable plain(Context c, float radiusDp) {
        return new Pane(PdUi.dp(c, radiusDp), false);
    }

    /** A glass button: the glass under the press ripple. */
    static Drawable pressable(Context c, float radiusDp) {
        return PdUi.pressable(c, of(c, radiusDp), radiusDp);
    }

    /**
     * Names the views a container's glass sits on: full-size layers in their drawing order (art, scrim,
     * dim). Glass inside the container shows them blurred. The blur follows changes by itself (another
     * picture, the dim shown or hidden, a new size).
     */
    static void scene(ViewGroup container, View... layers) {
        container.setTag(com.rimdroid.R.id.pd_glass_scene, new Scene(container, layers));
    }

    /**
     * After a layout is inflated: the root's layers under its content (art, scrim, dim) become the
     * scene, and every view drawn with the layout glass (@drawable/pd_glass*) gets this glass instead.
     */
    static void inflated(Activity a) {
        View rootView = a.findViewById(com.rimdroid.R.id.pd_root);
        View content = a.findViewById(com.rimdroid.R.id.pd_content);
        if (rootView instanceof ViewGroup && content != null && content.getParent() == rootView) {
            ViewGroup root = (ViewGroup) rootView;
            int n = root.indexOfChild(content);
            View[] layers = new View[n];
            for (int i = 0; i < n; i++) layers[i] = root.getChildAt(i);
            scene(root, layers);
        }
        int glass = a.getColor(com.rimdroid.R.color.pd_glass);
        swap(a.getWindow().getDecorView(), glass);
    }

    private static void swap(View v, int glass) {
        Drawable bg = v.getBackground();
        boolean ripple = bg instanceof android.graphics.drawable.RippleDrawable
                && ((android.graphics.drawable.RippleDrawable) bg).getNumberOfLayers() > 0;
        Drawable shape = ripple ? ((android.graphics.drawable.RippleDrawable) bg).getDrawable(0) : bg;
        if (shape instanceof android.graphics.drawable.GradientDrawable) {
            android.graphics.drawable.GradientDrawable g = (android.graphics.drawable.GradientDrawable) shape;
            android.content.res.ColorStateList fill = g.getColor();
            if (fill != null && fill.getDefaultColor() == glass) {
                float density = v.getResources().getDisplayMetrics().density;
                float radiusDp = g.getCornerRadius() / density;
                v.setBackground(ripple ? pressable(v.getContext(), radiusDp) : of(v.getContext(), radiusDp));
            }
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) swap(g.getChildAt(i), glass);
        }
    }

    // ---- the blurred background ----

    private static final WeakHashMap<Activity, Scene> MAIN = new WeakHashMap<>();

    /** A container's background, blurred, and when it last changed. */
    private static final class Scene implements ViewTreeObserver.OnPreDrawListener, View.OnAttachStateChangeListener {
        final ViewGroup container;
        final View[] layers;
        Bitmap blurred;
        int version;
        private long signature = Long.MIN_VALUE;

        Scene(ViewGroup container, View[] layers) {
            this.container = container;
            this.layers = layers;
            Activity a = activity(container.getContext());
            if (a != null && !MAIN.containsKey(a)) MAIN.put(a, this);
            container.addOnAttachStateChangeListener(this);
            if (container.isAttachedToWindow()) onViewAttachedToWindow(container);
        }

        @Override public void onViewAttachedToWindow(View v) {
            // Before any glass registers, so the glass sees the new blur in the same frame.
            v.getViewTreeObserver().addOnPreDrawListener(this);
        }

        @Override public void onViewDetachedFromWindow(View v) {
            v.getViewTreeObserver().removeOnPreDrawListener(this);
        }

        @Override public boolean onPreDraw() {
            long s = signature();
            if (s != signature) {
                signature = s;
                rebuild();
            }
            return true;
        }

        /** What the background shows: the size, each layer's visibility, picture and colour. */
        private long signature() {
            long s = container.getWidth() * 31L + container.getHeight();
            for (View l : layers) {
                s = s * 31 + l.getVisibility();
                s = s * 31 + System.identityHashCode(l.getBackground());
                if (l.getBackground() instanceof ColorDrawable) s = s * 31 + ((ColorDrawable) l.getBackground()).getColor();
                if (l instanceof ImageView) s = s * 31 + System.identityHashCode(((ImageView) l).getDrawable());
                s = s * 31 + Float.floatToIntBits(l.getAlpha());
            }
            return s;
        }

        private void rebuild() {
            int w = container.getWidth(), h = container.getHeight();
            Bitmap result = null;
            if (w > 0 && h > 0) {
                try {
                    // The background at 1/8 of the screen, then down to 1/64 and back up to 1/8: the game's
                    // Strong blur. Drawn stretched over the screen, the last step's filtering smooths it.
                    int bw = Math.max(8, w / 8), bh = Math.max(8, h / 8);
                    Bitmap base = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888);
                    Canvas cv = new Canvas(base);
                    cv.scale(bw / (float) w, bh / (float) h);
                    Drawable under = container.getBackground();
                    if (under != null) {
                        under.setBounds(0, 0, w, h);
                        under.draw(cv);
                    }
                    for (View l : layers) {
                        if (l.getVisibility() != View.VISIBLE || l.getWidth() == 0) continue;
                        int save = cv.save();
                        cv.translate(l.getLeft(), l.getTop());
                        if (l.getAlpha() < 1f) cv.saveLayerAlpha(0, 0, l.getWidth(), l.getHeight(), Math.round(l.getAlpha() * 255));
                        l.draw(cv);
                        cv.restoreToCount(save);
                    }
                    result = strongBlur(base);
                } catch (Throwable t) {
                    // A picture that can't be drawn in software (a hardware bitmap): plain 50 % black.
                    result = null;
                }
            }
            blurred = result;
            version++;
        }
    }

    /** Halve to 1/8 of the input three times (1/64 of the screen), then double back twice. */
    private static Bitmap strongBlur(Bitmap b) {
        int w = b.getWidth(), h = b.getHeight();
        Bitmap cur = b;
        int[] ws = new int[4], hs = new int[4];
        ws[0] = w; hs[0] = h;
        for (int i = 1; i < 4; i++) {
            ws[i] = Math.max(2, ws[i - 1] / 2);
            hs[i] = Math.max(2, hs[i - 1] / 2);
            cur = step(cur, ws[i], hs[i]);
        }
        for (int i = 2; i >= 0; i--) cur = step(cur, ws[i], hs[i]);
        return cur;
    }

    private static Bitmap step(Bitmap from, int w, int h) {
        Bitmap to = Bitmap.createScaledBitmap(from, w, h, true);
        if (to != from) from.recycle();
        return to;
    }

    // ---- the grain ----

    private static Bitmap grain;

    /** White noise, 0-14 % per pixel like the game's, shown at 40 %; one grain per screen pixel. */
    private static Bitmap grain() {
        if (grain == null) {
            int n = 256;
            Bitmap g = Bitmap.createBitmap(n, n, Bitmap.Config.ALPHA_8);
            byte[] px = new byte[n * n];
            Random rnd = new Random(7);
            for (int i = 0; i < px.length; i++) px[i] = (byte) Math.round(rnd.nextFloat() * 0.14f * 255f);
            g.copyPixelsFromBuffer(java.nio.ByteBuffer.wrap(px));
            grain = g;
        }
        return grain;
    }

    static Activity activity(Context c) {
        while (c instanceof ContextWrapper) {
            if (c instanceof Activity) return (Activity) c;
            c = ((ContextWrapper) c).getBaseContext();
        }
        return null;
    }

    // ---- the glass itself ----

    /** The glass, drawn as a view's background (or inside its press ripple). */
    static final class Pane extends Drawable implements ViewTreeObserver.OnPreDrawListener, View.OnAttachStateChangeListener {
        private final float radius;
        private final boolean edge;
        private boolean overBlur;

        private final Paint art = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint noise = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path clip = new Path();
        private final RectF box = new RectF();
        private final Matrix m = new Matrix(), nm = new Matrix();
        private final int[] here = new int[2], there = new int[2];
        private BitmapShader noiseShader;
        private int lineH = -1;

        private View host;
        private Scene scene;
        private int drawnX = Integer.MIN_VALUE, drawnY, drawnVersion;

        Pane(float radius, boolean edge) {
            this.radius = radius;
            this.edge = edge;
            line.setStyle(Paint.Style.STROKE);
        }

        /** The window behind is already blurred for real (sheets on Android 12+): only the tint and grain. */
        void overBlur(boolean on) {
            overBlur = on;
            invalidateSelf();
        }

        private View hostView() {
            Callback cb = getCallback();
            while (cb instanceof Drawable) cb = ((Drawable) cb).getCallback();
            return cb instanceof View ? (View) cb : null;
        }

        /** The scene of the nearest container that names one; else the activity's main one. */
        private Scene findScene(View v) {
            for (ViewParent p = v.getParent(); p instanceof View; p = p.getParent()) {
                Object t = ((View) p).getTag(com.rimdroid.R.id.pd_glass_scene);
                if (t instanceof Scene) return (Scene) t;
            }
            Activity a = activity(v.getContext());
            return a == null ? null : MAIN.get(a);
        }

        private void follow(View v) {
            if (v == host) return;
            if (host != null) {
                host.removeOnAttachStateChangeListener(this);
                host.getViewTreeObserver().removeOnPreDrawListener(this);
            }
            host = v;
            scene = null;
            if (v != null) {
                v.addOnAttachStateChangeListener(this);
                if (v.isAttachedToWindow()) v.getViewTreeObserver().addOnPreDrawListener(this);
            }
        }

        @Override public void onViewAttachedToWindow(View v) {
            v.getViewTreeObserver().addOnPreDrawListener(this);
            scene = null;
        }

        @Override public void onViewDetachedFromWindow(View v) {
            v.getViewTreeObserver().removeOnPreDrawListener(this);
        }

        /** Fixed to the screen: redraw when the view moved (scrolling, sliding in) or the background changed. */
        @Override public boolean onPreDraw() {
            if (host == null) return true;
            host.getLocationOnScreen(here);
            Scene s = scene;
            if (here[0] != drawnX || here[1] != drawnY || (s != null && s.version != drawnVersion)) invalidateSelf();
            return true;
        }

        @Override public void draw(Canvas canvas) {
            Rect r = getBounds();
            if (r.isEmpty()) return;
            View v = hostView();
            follow(v);
            float rad = Math.min(radius, Math.min(r.width(), r.height()) / 2f);
            box.set(r);
            clip.reset();
            clip.addRoundRect(box, rad, rad, Path.Direction.CW);
            int save = canvas.save();
            canvas.clipPath(clip);

            int sx = 0, sy = 0;
            if (v != null) {
                v.getLocationOnScreen(here);
                drawnX = here[0];
                drawnY = here[1];
                // The drawable's own place inside the view (a ripple's content fills it, so usually 0).
                sx = here[0] + r.left;
                sy = here[1] + r.top;
                if (scene == null) scene = findScene(v);
            }
            Scene s = scene;
            if (!overBlur && s != null && s.blurred != null && s.container.getWidth() > 0) {
                s.container.getLocationOnScreen(there);
                Bitmap b = s.blurred;
                m.setScale(s.container.getWidth() / (float) b.getWidth(), s.container.getHeight() / (float) b.getHeight());
                m.postTranslate(r.left - (sx - there[0]), r.top - (sy - there[1]));
                canvas.drawBitmap(b, m, art);
                drawnVersion = s.version;
            } else if (s != null) {
                drawnVersion = s.version;
            }

            fill.setColor(TINT);
            canvas.drawRect(box, fill);

            if (noiseShader == null) {
                noiseShader = new BitmapShader(grain(), Shader.TileMode.REPEAT, Shader.TileMode.REPEAT);
                noise.setShader(noiseShader);
                noise.setColor(0xFFFFFFFF);
                noise.setAlpha(Math.round(GRAIN * 255));
                noise.setFilterBitmap(false);
            }
            nm.setTranslate(r.left - sx, r.top - sy);
            noiseShader.setLocalMatrix(nm);
            canvas.drawRect(box, noise);
            canvas.restoreToCount(save);

            if (edge) {
                float w = Math.max(1f, Math.round(android.content.res.Resources.getSystem().getDisplayMetrics().density));
                if (lineH != r.height()) {
                    lineH = r.height();
                    float k = Math.min(1f, 2f * rad / Math.max(1, r.height()));
                    line.setShader(new LinearGradient(0, 0, 0, r.height(), new int[]{EDGE_TOP, EDGE, EDGE_LOW},
                            new float[]{0f, k, 1f}, Shader.TileMode.CLAMP));
                }
                line.setStrokeWidth(w);
                nm.setTranslate(0, r.top);
                line.getShader().setLocalMatrix(nm);
                float in = w / 2f;
                box.set(r.left + in, r.top + in, r.right - in, r.bottom - in);
                canvas.drawRoundRect(box, rad - in, rad - in, line);
            }
        }

        @Override public void getOutline(Outline outline) {
            Rect r = getBounds();
            outline.setRoundRect(r, Math.min(radius, Math.min(r.width(), r.height()) / 2f));
            outline.setAlpha(1f);
        }

        @Override public void setAlpha(int alpha) { }
        @Override public void setColorFilter(ColorFilter cf) { }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }
}
