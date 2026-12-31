package com.hushwake.app.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.view.View;
import com.hushwake.app.R;

/** Frames the live digital clock. The opening in the bezel follows the sun in wake_dawn. */
public final class RingDialView extends View {
    private final Drawable dawn;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float dp;
    private final float maxRadius;
    private final boolean wide;
    private float radius;
    private Shader fade;
    private Shader edge;
    private Shader lens;

    public RingDialView(Context context) {
        this(context, 360, false);
    }

    public RingDialView(Context context, int diameterDp, boolean wide) {
        super(context);
        this.wide = wide;
        dp = getResources().getDisplayMetrics().density;
        maxRadius = diameterDp * dp * .5f;
        dawn = context.getDrawable(R.drawable.wake_dawn);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldWidth, int oldHeight) {
        if (w == 0 || h == 0) return;
        radius = Math.min(maxRadius, Math.min(w, h) * .46f);
        float cx = w * .5f;
        float cy = h * .5f;
        // The sun is at (73.7%, 54.2%) in the original 3:2 illustration. Place it at
        // 42° on the rim at every aspect ratio, keeping the digits over shaded sky.
        float rightCoverage = (cx - radius * .743f) / .3945f;
        int artHeight = Math.round(Math.max(h, Math.max(w * .86f, rightCoverage)));
        int artWidth = Math.round(artHeight * 1.5f);
        int left = Math.round(cx + radius * .743f - artWidth * .737f);
        int top = Math.round(cy + radius * .669f - artHeight * .542f);
        dawn.setBounds(left, top, left + artWidth, top + artHeight);
        float start = Math.max(.01f, top / (float) h + .002f);
        fade = new LinearGradient(0, 0, 0, h,
                new int[] {Ui.INK, Ui.INK, 0x120D1120, 0x000D1120, Ui.INK},
                new float[] {0, start, start + .24f, .78f, 1}, Shader.TileMode.CLAMP);
        if (wide) {
            edge = new LinearGradient(w * .82f, 0, w, 0, 0x000D1120, Ui.INK, Shader.TileMode.CLAMP);
        }
        lens = new RadialGradient(cx, cy, radius,
                new int[] {0xAA0D1120, 0x850D1120, 0x000D1120},
                new float[] {0, .6f, 1}, Shader.TileMode.CLAMP);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        dawn.draw(canvas);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(Ui.INK);
        paint.setShader(fade);
        canvas.drawPaint(paint);
        if (wide) {
            paint.setShader(edge);
            canvas.drawPaint(paint);
        }
        paint.setShader(lens);
        canvas.drawPaint(paint);
        paint.setShader(null);

        canvas.save();
        canvas.translate(getWidth() * .5f, getHeight() * .5f);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setColor(0x66FFD3A0);
        paint.setStrokeWidth(.8f * dp);
        canvas.drawArc(-radius, -radius, radius, radius, 51, 342, false, paint);
        float outer = radius + 6 * dp;
        paint.setColor(0x30FFD3A0);
        canvas.drawArc(-outer, -outer, outer, outer, 55, 334, false, paint);
        for (int i = 0; i < 60; i++) {
            if (i < 6 || i > 8) {
                boolean hour = i % 5 == 0;
                paint.setColor(hour ? 0xE6FFD3A0 : 0x76FFF3E0);
                paint.setStrokeWidth((hour ? 1.7f : 1) * dp);
                canvas.drawLine(radius - 8 * dp, 0, radius - (hour ? 17 : 12) * dp, 0, paint);
            }
            canvas.rotate(6);
        }
        canvas.restore();
    }
}
