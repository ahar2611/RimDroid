package com.rimdroid.premium;

import android.app.Activity;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.View;
import android.widget.LinearLayout;

/**
 * Frosted glass for popups and notices: the page's frosted art, lined up with the screen as if
 * seen through the card, under a dark tint, with a hairline edge and a faint top highlight. A
 * still picture, not a live blur, so it costs nothing per frame (Arsen's rule for the frosted look).
 */
class Glass extends LinearLayout {
    static final int TINT = 0xCC1E2025, TINT_OVER_BLUR = 0xC81E2025, EDGE = 0x24FFFFFF, HIGHLIGHT = 0x1AFFFFFF;

    private static Bitmap art;
    private static int artRes;

    private final Activity host;
    private final float radius;
    // Separate paints: a colour with alpha on the art's paint would draw the art see-through.
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint edge = new Paint(Paint.ANTI_ALIAS_FLAG);
    { edge.setStyle(Paint.Style.STROKE); }
    private final Path clip = new Path();
    private final RectF box = new RectF();
    private final Matrix m = new Matrix();
    private final int[] here = new int[2], screen = new int[2];
    private boolean overBlur;

    /**
     * The window behind is blurred for real (Android 12+, when the phone allows it): no picture,
     * a lighter tint, so the blurred page shows through like frosted glass.
     */
    void overBlur(boolean on) {
        overBlur = on;
        invalidate();
        if (getBackground() != null) getBackground().invalidateSelf();
    }

    Glass(Activity host, float radiusDp) {
        super(host);
        this.host = host;
        this.radius = PdUi.dp(host, radiusDp);
        // Painted as the background, which every view draws; the outline gives the clip and shadow.
        setBackground(new Pane());
        setClipToOutline(true);
    }

    private static Bitmap art(Context c) {
        int res = HomeBackground.frosted(c);
        if (art == null || artRes != res) {
            try {
                art = BitmapFactory.decodeResource(c.getResources(), res);
                artRes = res;
            } catch (Throwable t) {
                art = null;
            }
        }
        return art;
    }

    /** The art lined up with the screen, the tint, the top highlight and the hairline edge. */
    private final class Pane extends android.graphics.drawable.Drawable {
        @Override public void draw(Canvas canvas) {
            android.graphics.Rect r = getBounds();
            int w = r.width(), h = r.height();
            box.set(r);
            clip.reset();
            clip.addRoundRect(box, radius, radius, Path.Direction.CW);
            canvas.save();
            canvas.clipPath(clip);
            Bitmap b = art(getContext());
            View page = host.getWindow().getDecorView();
            int sw = page.getWidth(), sh = page.getHeight();
            if (!overBlur && b != null && sw > 0 && sh > 0) {
                // Centre-crop the art to the screen, the way the pages show it, then shift it so this
                // card shows the part of the screen it covers (without its slide-in movement).
                getLocationOnScreen(here);
                page.getLocationOnScreen(screen);
                float s = Math.max(sw / (float) b.getWidth(), sh / (float) b.getHeight());
                m.setScale(s, s);
                m.postTranslate(r.left + (sw - b.getWidth() * s) / 2f - (here[0] - screen[0]) + getTranslationX(),
                        r.top + (sh - b.getHeight() * s) / 2f - (here[1] - screen[1]) + getTranslationY());
                canvas.drawBitmap(b, m, paint);
            }
            fill.setColor(overBlur ? TINT_OVER_BLUR : TINT);
            canvas.drawRect(box, fill);
            fill.setColor(HIGHLIGHT);
            canvas.drawRect(r.left + radius, r.top, r.right - radius, r.top + PdUi.dp(getContext(), 1), fill);
            canvas.restore();
            edge.setColor(EDGE);
            edge.setStrokeWidth(PdUi.dp(getContext(), 1));
            float in = edge.getStrokeWidth() / 2f;
            box.set(r.left + in, r.top + in, r.right - in, r.bottom - in);
            canvas.drawRoundRect(box, radius - in, radius - in, edge);
        }
        @Override public void getOutline(android.graphics.Outline outline) {
            outline.setRoundRect(getBounds(), radius);
            outline.setAlpha(1f);
        }
        @Override public void setAlpha(int alpha) { }
        @Override public void setColorFilter(android.graphics.ColorFilter cf) { }
        @Override public int getOpacity() { return android.graphics.PixelFormat.TRANSLUCENT; }
    }
}
