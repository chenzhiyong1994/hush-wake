package com.hushwake.app.ui;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.Space;
import android.widget.Switch;
import android.widget.TextView;

public final class Ui {
    public static final int INK = 0xFF0D1120;
    public static final int PANEL = 0xFF191F32;
    public static final int GLASS = 0xFF1D253C;
    public static final int RAISED = 0xFF29324B;
    public static final int LINE = 0xFF2B3349;
    public static final int PAPER = 0xFFFCF6EE;
    public static final int MUTED = 0xFFABB4CC;
    public static final int ACID = 0xFFFFD3A0;
    public static final int ACID_SOFT = 0xFF302931;
    public static final int WARM = 0xFF94DAC9;
    public static final int DANGER = 0xFFFFA79D;

    private Ui() {}

    public static TextView text(Context context, String value, int sp, int color, Typeface face) {
        TextView view = new TextView(context);
        view.setText(value);
        view.setTextSize(sp);
        view.setTextColor(color);
        view.setTypeface(face);
        view.setIncludeFontPadding(false);
        view.setLineSpacing(dp(context, 3), 1f);
        return view;
    }

    public static Typeface display() {
        return Typeface.create("sans-serif-light", Typeface.NORMAL);
    }

    public static Typeface medium() {
        return Typeface.create("sans-serif-medium", Typeface.NORMAL);
    }

    public static Typeface bold() {
        return Typeface.create("sans-serif", Typeface.BOLD);
    }

    public static LinearLayout card(Context context, int color) {
        LinearLayout card = new LinearLayout(context);
        card.setOrientation(LinearLayout.VERTICAL);
        int inset = dp(context, 16);
        card.setPadding(inset, inset, inset, inset);
        card.setBackground(round(context, color, 20, Color.TRANSPARENT));
        card.setLayoutParams(new LinearLayout.LayoutParams(-1, -2));
        return card;
    }

    public static Button button(Context context, String label, boolean primary) {
        Button button = new Button(context);
        button.setText(label);
        button.setAllCaps(false);
        button.setTextSize(16);
        button.setTypeface(medium());
        button.setLetterSpacing(.025f);
        button.setGravity(Gravity.CENTER);
        button.setMinHeight(dp(context, 54));
        button.setTextColor(primary ? INK : PAPER);
        button.setStateListAnimator(null);
        button.setElevation(0);
        button.setBackground(surface(context, primary ? ACID : RAISED, 28));
        button.setPadding(dp(context, 14), dp(context, 10), dp(context, 14), dp(context, 10));
        button.setLayoutParams(new LinearLayout.LayoutParams(-1, -2));
        return button;
    }

    public static RippleDrawable surface(Context context, int color, int radiusDp) {
        return new RippleDrawable(
                ColorStateList.valueOf(color == ACID ? 0x330D1120 : 0x26FFFFFF),
                round(context, color, radiusDp, Color.TRANSPARENT), null);
    }

    public static TextView choice(Context context, String label, boolean selected) {
        TextView choice = text(context, label, 14, PAPER, medium());
        choice.setGravity(Gravity.CENTER);
        choice.setMinHeight(dp(context, 48));
        choice.setPadding(dp(context, 6), dp(context, 8), dp(context, 6), dp(context, 8));
        setChoiceSelected(choice, selected);
        return choice;
    }

    public static void setChoiceSelected(TextView choice, boolean selected) {
        choice.setSelected(selected);
        choice.setTextColor(selected ? INK : PAPER);
        choice.setBackground(surface(choice.getContext(), selected ? ACID : PANEL, 16));
    }

    public static void styleSwitch(Context context, Switch toggle) {
        int[][] states = {new int[] {android.R.attr.state_checked}, new int[] {}};
        GradientDrawable track = round(context, PAPER, 20, Color.TRANSPARENT);
        track.setSize(dp(context, 48), dp(context, 28));
        toggle.setTrackDrawable(track);
        toggle.setTrackTintList(new ColorStateList(states, new int[] {ACID, 0xFF49546F}));
        // A circle inside a larger intrinsic box leaves breathing room at both ends
        // without adding optical insets that Android subtracts from the track itself.
        GradientDrawable thumb = new GradientDrawable() {
            @Override public void draw(Canvas canvas) {
                int saved = canvas.save();
                canvas.scale(.8f, .72f, getBounds().exactCenterX(), getBounds().exactCenterY());
                super.draw(canvas);
                canvas.restoreToCount(saved);
            }
        };
        thumb.setColor(PAPER);
        thumb.setShape(GradientDrawable.OVAL);
        thumb.setSize(dp(context, 25), dp(context, 28));
        toggle.setThumbDrawable(thumb);
        toggle.setThumbTintList(new ColorStateList(states, new int[] {INK, PAPER}));
        toggle.setShowText(false);
        toggle.setSplitTrack(false);
        toggle.setSwitchMinWidth(dp(context, 48));
        toggle.setMinimumHeight(dp(context, 48));
        toggle.setMinimumWidth(dp(context, 52));
    }

    public static View divider(Context context) {
        View view = new View(context);
        view.setBackgroundColor(LINE);
        view.setLayoutParams(new LinearLayout.LayoutParams(-1, dp(context, .5f)));
        return view;
    }

    public static Space space(Context context, int dp) {
        Space space = new Space(context);
        space.setLayoutParams(new LinearLayout.LayoutParams(1, dp(context, dp)));
        return space;
    }

    public static GradientDrawable round(
            Context context, int color, int radiusDp, int strokeColor) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(color);
        drawable.setCornerRadius(dp(context, radiusDp));
        if (strokeColor != Color.TRANSPARENT) drawable.setStroke(dp(context, 1), strokeColor);
        return drawable;
    }

    /** A full-bleed scene sized by its content, not by the intrinsic size of the artwork. */
    public static FrameLayout landscape(
            Context context, int resId, View foreground, int minHeightDp, int radiusDp) {
        FrameLayout scene = new FrameLayout(context) {
            private final Drawable art = context.getDrawable(resId);
            private final GradientDrawable shade = new GradientDrawable(
                    GradientDrawable.Orientation.LEFT_RIGHT,
                    new int[] {0x8F091021, 0x62091021, 0x00091021, 0x00091021});
            private final GradientDrawable edge = new GradientDrawable(
                    GradientDrawable.Orientation.TOP_BOTTOM,
                    new int[] {INK, 0x610D1120, 0x120D1120, 0x000D1120, 0x100D1120, 0xA00D1120, INK});

            @Override
            protected void onSizeChanged(int w, int h, int oldWidth, int oldHeight) {
                float scale = Math.max((float) w / art.getIntrinsicWidth(),
                        (float) h / art.getIntrinsicHeight());
                int width = Math.round(art.getIntrinsicWidth() * scale);
                int height = Math.round(art.getIntrinsicHeight() * scale);
                int x = Math.round((w - width) * .68f);
                int y = (h - height) / 2;
                art.setBounds(x, y, x + width, y + height);
                shade.setBounds(0, 0, w, h);
                edge.setBounds(0, 0, w, h);
            }

            @Override
            protected void onDraw(Canvas canvas) {
                art.draw(canvas);
                shade.draw(canvas);
                edge.draw(canvas);
            }
        };
        scene.setMinimumHeight(dp(context, minHeightDp));
        scene.setBackground(round(context, INK, radiusDp, Color.TRANSPARENT));
        scene.setClipToOutline(radiusDp > 0);
        scene.setWillNotDraw(false);
        scene.addView(foreground, new FrameLayout.LayoutParams(-1, -1));
        return scene;
    }

    /** Only omit the internal reason code. Always keep the complete user-facing explanation. */
    public static String detail(String raw) {
        if (raw == null) return "";
        return raw.replaceFirst("^[A-Z][A-Z0-9_]+ · (?=.+)", "");
    }

    public static void showAutostartConfirmation(
            Activity context, Runnable confirm, Runnable later) {
        AlertDialog dialog = new AlertDialog.Builder(context)
                .setTitle("已允许自启动吗？")
                .setMessage("请在系统设置中允许悄醒自启动和后台启动，以免错过闹钟。")
                .setCancelable(false)
                .setPositiveButton("已开启", (ignored, which) -> confirm.run())
                .setNegativeButton("还没有", (ignored, which) -> later.run())
                .show();
        styleDialog(dialog);
    }

    public static void styleDialog(AlertDialog dialog) {
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawable(round(dialog.getContext(), PANEL, 24, LINE));
        }
        if (dialog.getButton(AlertDialog.BUTTON_POSITIVE) != null) {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setTextColor(ACID);
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setTypeface(bold());
        }
        if (dialog.getButton(AlertDialog.BUTTON_NEGATIVE) != null) {
            dialog.getButton(AlertDialog.BUTTON_NEGATIVE).setTextColor(MUTED);
        }
        if (dialog.getButton(AlertDialog.BUTTON_NEUTRAL) != null) {
            dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setTextColor(MUTED);
        }
    }

    public static int dp(Context context, float value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }

    public static void marginTop(View view, int dp) {
        ViewGroup.LayoutParams raw = view.getLayoutParams();
        LinearLayout.LayoutParams params =
                raw instanceof LinearLayout.LayoutParams
                        ? (LinearLayout.LayoutParams) raw
                        : new LinearLayout.LayoutParams(-1, -2);
        params.topMargin = dp(view.getContext(), dp);
        view.setLayoutParams(params);
    }
}
