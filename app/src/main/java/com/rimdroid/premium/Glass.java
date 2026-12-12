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
    static final int TINT = 0xCC1E2025, EDGE = 0x24FFFFFF, HIGHLIGHT = 0x1AFFFFFF;

    private static Bitmap art;
    private static int artRes;

    private final Activity host;
    private final float radius;
    // Two paints: the highlight's colour (10% white) on the art's paint would draw the art at 10%.
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint line = new Paint();
    private final Path clip = new Path();
    private final RectF box = new RectF();
    private final Matrix m = new Matrix();
    private final int[] here = new int[2], screen = new int[2];

    Glass(Activity host, float radiusDp) {
        super(host);
        this.host = host;
        this.radius = PdUi.dp(host, radiusDp);
        setWillNotDraw(false);
        // The outline (for the shadow and the clip) and the hairline edge.
        setBackground(PdUi.rounded(0x00000000, EDGE, host, radiusDp));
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

    @Override public void draw(Canvas canvas) {
        int w = getWidth(), h = getHeight();
        box.set(0, 0, w, h);
        clip.reset();
        clip.addRoundRect(box, radius, radius, Path.Direction.CW);
        canvas.save();
        canvas.clipPath(clip);
        Bitmap b = art(getContext());
        View page = host.getWindow().getDecorView();
        int sw = page.getWidth(), sh = page.getHeight();
        if (b != null && sw > 0 && sh > 0) {
            // Centre-crop the art to the screen, the way the pages show it, then shift it so this
            // card shows the part of the screen it covers.
            getLocationOnScreen(here);
            page.getLocationOnScreen(screen);
            float s = Math.max(sw / (float) b.getWidth(), sh / (float) b.getHeight());
            m.setScale(s, s);
            m.postTranslate((sw - b.getWidth() * s) / 2f - (here[0] - screen[0]) - getTranslationX(),
                    (sh - b.getHeight() * s) / 2f - (here[1] - screen[1]) - getTranslationY());
            canvas.drawBitmap(b, m, paint);
        }
        canvas.drawColor(TINT);
        line.setColor(HIGHLIGHT);
        canvas.drawRect(radius, 0, w - radius, PdUi.dp(getContext(), 1), line);
        canvas.restore();
        super.draw(canvas);
    }
}
