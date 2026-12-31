package com.hushwake.app.ui;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.view.View;
import android.view.animation.PathInterpolator;
import com.hushwake.app.R;

/** Continues the system splash with the same mark and one quiet ripple. */
public final class BrandLaunchView extends View {
    private static final long INTRO_DURATION_MS = 1_250L;

    private final Paint glow = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ripple = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint title = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);
    private final Paint wordmark = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);
    private final Drawable mark;
    private final String name;
    private final String english;
    private float progress;
    private ValueAnimator animator;

    public BrandLaunchView(Context context) {
        super(context);
        setBackgroundColor(Ui.INK);
        setClickable(true);
        setFocusable(true);
        setContentDescription(context.getString(R.string.launch_accessibility));
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
        mark = context.getDrawable(R.drawable.ic_splash_mark);
        name = context.getString(R.string.app_name);
        english = context.getString(R.string.launch_wordmark);
        ripple.setStyle(Paint.Style.STROKE);
        ripple.setColor(Ui.ACID);
        ripple.setStrokeWidth(Ui.dp(context, 1) * .6f);
        title.setTextAlign(Paint.Align.CENTER);
        title.setTypeface(Ui.medium());
        title.setLetterSpacing(.1f);
        title.setColor(Ui.PAPER);
        wordmark.setTextAlign(Paint.Align.CENTER);
        wordmark.setLetterSpacing(.24f);
        wordmark.setColor(Ui.MUTED);
    }

    public void play(Runnable onFinished) {
        if (!ValueAnimator.areAnimatorsEnabled()) {
            progress = 1f;
            invalidate();
            postDelayed(onFinished, 420L);
            return;
        }
        animator = ValueAnimator.ofFloat(0f, 1f);
        animator.setDuration(INTRO_DURATION_MS);
        animator.setInterpolator(new PathInterpolator(.22f, .66f, .32f, 1f));
        animator.addUpdateListener(animation -> {
            progress = (float) animation.getAnimatedValue();
            invalidate();
        });
        animator.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                if (isAttachedToWindow()) onFinished.run();
            }
        });
        animator.start();
    }

    @Override
    protected void onDetachedFromWindow() {
        if (animator != null) {
            animator.removeAllListeners();
            animator.cancel();
        }
        super.onDetachedFromWindow();
    }

    @Override
    protected void onSizeChanged(int width, int height, int oldWidth, int oldHeight) {
        float size = Math.min(width, height);
        if (size == 0f) return;
        glow.setShader(new RadialGradient(
                0f, 0f, size * .68f,
                new int[] {0xff3b3040, 0xff202541, Ui.INK},
                new float[] {0f, .48f, 1f},
                Shader.TileMode.CLAMP));
        title.setTextSize(Math.min(Ui.dp(getContext(), 34), size * .1f));
        wordmark.setTextSize(Math.min(Ui.dp(getContext(), 11), size * .032f));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float size = Math.min(Math.min(getWidth(), getHeight()), Ui.dp(getContext(), 420));
        canvas.save();
        canvas.translate(getWidth() * .5f, getHeight() * .5f - size * .115f * progress);

        glow.setAlpha(Math.round(255f * progress));
        canvas.drawPaint(glow);
        for (int i = 0; i < 3; i++) {
            float radius = size * (.17f + progress * (.14f + i * .11f));
            ripple.setAlpha(Math.round((30 - i * 9) * progress));
            canvas.drawCircle(0f, 0f, radius, ripple);
        }

        int half = Math.round(size * (.23f - .075f * progress));
        mark.setBounds(-half, -half, half, half);
        mark.draw(canvas);

        title.setAlpha(Math.round(255f * Math.max(0f, (progress - .24f) / .76f)));
        wordmark.setAlpha(Math.round(255f * Math.max(0f, (progress - .4f) / .6f)));
        canvas.drawText(name, 0f, size * .225f, title);
        canvas.drawText(english, 0f, size * .305f, wordmark);
        canvas.restore();
    }
}
