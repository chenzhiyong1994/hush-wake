package com.hushwake.app.ui;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.os.SystemClock;
import android.view.View;

/** Decorative playback feedback. Never inspects audio samples. */
public final class AmbientWaveView extends View {
    private final Paint bar = new Paint(Paint.ANTI_ALIAS_FLAG);
    private boolean active;

    public AmbientWaveView(Context context) {
        this(context, false);
    }

    public AmbientWaveView(Context context, boolean active) {
        super(context);
        this.active = active;
        bar.setStrokeCap(Paint.Cap.ROUND);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    public void setActive(boolean active) {
        if (this.active == active) return;
        this.active = active;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        boolean animate = active && ValueAnimator.areAnimatorsEnabled() && isShown();
        double phase = animate ? (SystemClock.uptimeMillis() % 3600L) * Math.PI / 1800d : 0d;
        int count = Math.max(3, getWidth() / Ui.dp(getContext(), 5));
        float step = (float) getWidth() / count;
        float center = getHeight() * .5f;
        bar.setColor(active ? Ui.ACID : Ui.MUTED);
        bar.setStrokeWidth(step * .48f);
        for (int i = 0; i < count; i++) {
            float x = step * (i + .5f);
            float envelope = (float) Math.sin(Math.PI * (i + .5d) / count);
            double amplitude = .45 + .23 * Math.sin(i * .69 + phase * 2)
                    + .17 * Math.cos(i * 1.43 - phase * 3);
            float half = center * envelope * (active ? (float) amplitude : .1f);
            bar.setAlpha(Math.round((active ? 255f : 155f) * (.44f + .56f * envelope)));
            canvas.drawLine(x, center - half, x, center + half, bar);
        }
        if (animate) postInvalidateDelayed(34L);
    }
}
