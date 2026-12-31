package com.hushwake.app.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.SweepGradient;
import android.view.View;

/** Quiet compass-like marks over the sun in the dawn panorama. No time or progress implied. */
public final class DawnDial extends View {
    private final Paint ink = new Paint(Paint.ANTI_ALIAS_FLAG);
    private float sunX;
    private float sunY;
    private float radius;
    private SweepGradient glint;

    public DawnDial(Context context) {
        super(context);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        ink.setStrokeCap(Paint.Cap.ROUND);
    }

    @Override protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        // An overlay follows the measured panorama. Do not expand it to fill the ScrollView.
        setMeasuredDimension(resolveSize(0, widthMeasureSpec), resolveSize(0, heightMeasureSpec));
    }

    @Override protected void onSizeChanged(int w, int h, int oldW, int oldH) {
        // The sun is at (1132, 555) in wake_dawn. Match Ui.landscape's crop.
        float scale = Math.max(w / 1536f, h / 1024f);
        sunX = (w - 1536 * scale) * .68f + 1132 * scale;
        sunY = (h - 1024 * scale) * .5f + 555 * scale;
        radius = Math.min(w * .21f, h * .24f);
        glint = new SweepGradient(sunX, sunY,
                new int[] {0x00FFDEB6, 0x00FFDEB6, 0x2AFFDEB6, 0xAEFFE8C9, 0x00FFDEB6},
                new float[] {0, .43f, .57f, .74f, 1f});
    }

    @Override protected void onDraw(Canvas canvas) {
        float r = radius;
        ink.setStyle(Paint.Style.STROKE);
        ink.setStrokeWidth(Math.max(1, r * .008f));
        ink.setShader(glint);
        canvas.drawCircle(sunX, sunY, r, ink);
        canvas.drawCircle(sunX, sunY, r * .55f, ink);
        ink.setShader(null);
        canvas.save();
        canvas.translate(sunX, sunY);
        canvas.rotate(-84);
        for (int i = -14; i <= 14; i++) {
            int alpha = (int) (156 * (1 - Math.abs(i) / 15f));
            boolean major = i % 5 == 0;
            ink.setColor(0x00FFE5C6 | (alpha << 24));
            ink.setStrokeWidth(Math.max(1, r * (major ? .013f : .008f)));
            canvas.drawLine(0, -.95f * r, 0, -(major ? .84f : .905f) * r, ink);
            canvas.rotate(6);
        }
        canvas.restore();
        ink.setColor(0xEEFFF0D4);
        float top = sunY - r;
        canvas.drawLine(sunX, top - .08f * r, sunX, top + .08f * r, ink);
        canvas.drawLine(sunX - .05f * r, top, sunX + .05f * r, top, ink);
        ink.setStyle(Paint.Style.FILL);
        canvas.drawCircle(sunX, top, .018f * r, ink);
    }
}
