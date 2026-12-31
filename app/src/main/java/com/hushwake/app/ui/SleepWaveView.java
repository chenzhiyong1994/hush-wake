package com.hushwake.app.ui;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.os.SystemClock;
import android.view.View;

/** A recording's silhouette, independent of playback position or current output level. */
public final class SleepWaveView extends View {
    private final String profile;
    private final boolean audible;
    private final Paint bars = new Paint(Paint.ANTI_ALIAS_FLAG);

    public SleepWaveView(Context context) {
        this(context, "rain", false);
    }

    public SleepWaveView(Context context, String soundId, boolean audible) {
        super(context);
        this.audible = audible;
        // RMS of 32 equal windows of each bundled mono mix, scaled per recording from 1 to 9.
        profile = switch (soundId) {
            case "stream" -> "12143446777784893549658338846564";
            case "fireplace" -> "13797876767775676655344133334343";
            case "morning" -> "54332254579445642223459921255331";
            case "crickets" -> "56834889654772365764167642465896";
            case "wind" -> "23596434111122225442562596538643";
            case "ocean" -> "37646899845423142523685923378567";
            case "thunder" -> "95772119333211842621131211193211";
            default -> "79886652132323667988665213232366";
        };
        bars.setStrokeCap(Paint.Cap.ROUND);
        bars.setColor(Ui.ACID);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        boolean animate = audible && ValueAnimator.areAnimatorsEnabled() && isShown()
                && getWindowVisibility() == VISIBLE;
        double phase = animate ? (SystemClock.uptimeMillis() % 3000L) * Math.PI / 1500d : 0;
        float step = getWidth() / (float) profile.length();
        float middle = getHeight() / 2f;
        bars.setStrokeWidth(step * .5f);
        for (int i = 0; i < profile.length(); i++) {
            float x = step * (i + .5f);
            float level = (profile.charAt(i) - '0') / 9f;
            float breath = animate ? (float) (.82 + .18 * Math.sin(phase * 2 + i * .7)) : 1f;
            float half = (middle - step * .25f) * level * breath;
            bars.setAlpha(Math.round(155f + 100f * level));
            canvas.drawLine(x, middle - half, x, middle + half, bars);
        }
        if (animate) postInvalidateDelayed(50L);
    }
}
