package com.hushwake.app.alarm;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.res.Configuration;
import android.graphics.Insets;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextClock;
import android.widget.TextView;
import android.widget.Toast;
import com.hushwake.app.R;
import com.hushwake.app.ui.AmbientWaveView;
import com.hushwake.app.ui.RingDialView;
import com.hushwake.app.ui.Ui;

public final class RingingActivity extends Activity {
    private TextView name;
    private TextView status;
    private TextView reason;
    private AmbientWaveView wave;
    private Button snooze;
    private AlarmSessionStore sessions;

    private final BroadcastReceiver updates =
            new BroadcastReceiver() {
                @Override
                public void onReceive(Context context, Intent intent) {
                    // The service writes a complete snapshot before each broadcast, including
                    // the label if a new alarm takes over this singleTask activity.
                    render(sessions.load());
                }
            };

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        setShowWhenLocked(true);
        setTurnScreenOn(true);
        getWindow()
                .addFlags(
                        WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
                                | WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD);
        getWindow().setStatusBarColor(Ui.INK);
        getWindow().setNavigationBarColor(Ui.INK);
        sessions = new AlarmSessionStore(this);
        setContentView(build());
    }

    @Override
    protected void onStart() {
        super.onStart();
        registerStateReceiver();
        render(sessions.load());
    }

    @SuppressLint("UnspecifiedRegisterReceiverFlag")
    private void registerStateReceiver() {
        IntentFilter filter = new IntentFilter(AlarmRingingService.ACTION_STATE);
        if (android.os.Build.VERSION.SDK_INT >= 33) {
            registerReceiver(
                    updates,
                    filter,
                    AlarmRingingService.INTERNAL_STATE_PERMISSION,
                    null,
                    Context.RECEIVER_NOT_EXPORTED);
        } else {
            // API 31–32 has no receiver flag overload; the signature permission is the boundary.
            registerReceiver(
                    updates, filter, AlarmRingingService.INTERNAL_STATE_PERMISSION, null);
        }
    }

    @Override
    protected void onStop() {
        unregisterReceiver(updates);
        super.onStop();
    }

    private View build() {
        Configuration config = getResources().getConfiguration();
        boolean wide = config.screenWidthDp >= 560 && config.screenHeightDp < 560;
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Ui.INK);

        // Keep both actions within reach even with a large font or a long output warning.
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(wide ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
        body.setGravity(Gravity.CENTER_VERTICAL);
        scroll.addView(body, new ScrollView.LayoutParams(-1, -2));
        int statusSpace = config.fontScale > 1.3f ? 416 : 346;
        int diameter = Math.min(360, Math.round(Math.min(
                config.screenWidthDp * (wide ? .4f : .85f),
                Math.max(206, config.screenHeightDp - (wide ? 160 : statusSpace)) * .9f)));
        boolean labelBelow = diameter < 245 || config.fontScale > 1.3f;
        name = Ui.text(this, getString(R.string.app_name), 18, Ui.PAPER, Ui.medium());
        if (!labelBelow) name.setMaxLines(2);
        name.setGravity(Gravity.CENTER);
        name.setEllipsize(TextUtils.TruncateAt.END);
        body.addView(
                clockFace(diameter, wide, labelBelow),
                wide ? new LinearLayout.LayoutParams(0, -1, 1) : new LinearLayout.LayoutParams(-1, -2, 1));
        body.addView(
                outputStatus(labelBelow),
                wide ? new LinearLayout.LayoutParams(0, -2, 1) : new LinearLayout.LayoutParams(-1, -2));
        root.addView(actions(wide));
        root.setOnApplyWindowInsetsListener((view, insets) -> {
            Insets safe = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            view.setPadding(safe.left, safe.top, safe.right, safe.bottom);
            return insets;
        });
        return root;
    }

    private View clockFace(int diameter, boolean wide, boolean labelBelow) {
        FrameLayout scene = new FrameLayout(this);
        scene.setMinimumHeight(Ui.dp(this, diameter * 1.11f));
        scene.addView(new RingDialView(this, diameter, wide), new FrameLayout.LayoutParams(-1, -1));
        LinearLayout face = new LinearLayout(this);
        face.setOrientation(LinearLayout.VERTICAL);
        face.setGravity(Gravity.CENTER);
        ImageView alarm = new ImageView(this);
        alarm.setImageResource(R.drawable.ic_nav_alarm);
        alarm.setColorFilter(Ui.ACID);
        alarm.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        int icon = Ui.dp(this, diameter < 246 ? 20 : 26);
        face.addView(alarm, new LinearLayout.LayoutParams(icon, icon));

        TextClock time = new TextClock(this);
        time.setFormat12Hour("HH:mm");
        time.setFormat24Hour("HH:mm");
        time.setTypeface(Ui.display());
        time.setTextColor(Ui.PAPER);
        time.setLetterSpacing(-.035f);
        time.setFontFeatureSettings("tnum");
        time.setMaxLines(1);
        time.setIncludeFontPadding(false);
        time.setGravity(Gravity.CENTER);
        time.setAutoSizeTextTypeUniformWithConfiguration(28, 92, 1, TypedValue.COMPLEX_UNIT_DIP);
        face.addView(time, new LinearLayout.LayoutParams(-1, Ui.dp(this, diameter * .34f)));

        if (!labelBelow) {
            face.addView(name, new LinearLayout.LayoutParams(Ui.dp(this, diameter * .61f), -2));
        }
        scene.addView(face, new FrameLayout.LayoutParams(Ui.dp(this, diameter * .72f), -2, Gravity.CENTER));
        return scene;
    }

    private View outputStatus(boolean labelBelow) {
        LinearLayout column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        column.setGravity(Gravity.CENTER);
        int margin = Ui.dp(this, 24);
        boolean compact = getResources().getConfiguration().screenHeightDp < 730;
        column.setPadding(margin, Ui.dp(this, compact ? 4 : 12), margin, Ui.dp(this, compact ? 12 : 30));
        column.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        if (labelBelow) column.addView(name, new LinearLayout.LayoutParams(-1, -2));
        wave = new AmbientWaveView(this, false);
        column.addView(wave, new LinearLayout.LayoutParams(Ui.dp(this, 148), Ui.dp(this, compact ? 28 : 40)));
        status = Ui.text(this, "", 21, Ui.PAPER, Ui.medium());
        status.setGravity(Gravity.CENTER);
        status.setPadding(0, Ui.dp(this, 12), 0, Ui.dp(this, 6));
        column.addView(status);
        reason = Ui.text(this, "", 15, Ui.MUTED, Typeface.DEFAULT);
        reason.setGravity(Gravity.CENTER);
        // On very short screens show the route or warning before the decorative sky.
        reason.addOnLayoutChangeListener((view, l, t, r, b, oldL, oldT, oldR, oldB) ->
                view.post(() -> view.requestRectangleOnScreen(new Rect(0, 0, r - l, b - t), true)));
        column.addView(reason);
        return column;
    }

    private View actions(boolean wide) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(wide ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
        int side = Ui.dp(this, 24);
        row.setPadding(side, Ui.dp(this, 8), side, wide ? Ui.dp(this, 12) : side);
        Button stop = Ui.button(this, "停止", true);
        actionIcon(stop, R.drawable.ic_stop, Ui.INK);
        stop.setMinHeight(Ui.dp(this, 60));
        stop.setTextSize(18);
        stop.setOnClickListener(v -> send(AlarmRingingService.ACTION_STOP));
        row.addView(stop, new LinearLayout.LayoutParams(wide ? 0 : -1, -2, wide ? 1 : 0));
        snooze = Ui.button(this, snoozeLabel(), false);
        actionIcon(snooze, R.drawable.ic_nav_moon, Ui.ACID);
        snooze.setMinHeight(Ui.dp(this, 60));
        snooze.setTextSize(16);
        snooze.setOnClickListener(v -> {
            snooze.setEnabled(false);
            snooze.setText("正在设置…");
            send(AlarmRingingService.ACTION_SNOOZE);
        });
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(wide ? 0 : -1, -2, wide ? 1 : 0);
        if (wide) params.setMarginStart(Ui.dp(this, 12));
        else params.topMargin = Ui.dp(this, 12);
        row.addView(snooze, params);
        return row;
    }

    private void actionIcon(Button button, int icon, int tint) {
        if (getResources().getConfiguration().fontScale > 1.5f) return;
        Drawable mark = getDrawable(icon).mutate();
        mark.setTint(tint);
        Drawable balance = new ColorDrawable(android.graphics.Color.TRANSPARENT);
        int size = Ui.dp(this, 24);
        mark.setBounds(0, 0, size, size);
        balance.setBounds(0, 0, size, size);
        button.setCompoundDrawablesRelative(mark, null, balance, null);
        button.setPaddingRelative(Ui.dp(this, 20), Ui.dp(this, 10), Ui.dp(this, 20), Ui.dp(this, 10));
    }

    private void render(AlarmSessionStore.Snapshot snapshot) {
        String state = snapshot.state();
        String detail = snapshot.detail();
        if ("STOPPED".equals(state)) {
            if (detail.startsWith("闹钟已改为")) {
                Toast.makeText(this, detail, Toast.LENGTH_LONG).show();
            }
            finishAndRemoveTask();
            return;
        }
        name.setText(snapshot.label().isBlank() ? getString(R.string.app_name) : snapshot.label());
        snooze.setVisibility(snapshot.canSnooze() ? View.VISIBLE : View.GONE);
        snooze.setEnabled(snapshot.canSnooze());
        snooze.setText(snoozeLabel());
        boolean audible = "AUDIBLE".equals(state);
        wave.setActive(audible);
        wave.setVisibility(audible ? View.VISIBLE : View.GONE);
        status.setTextColor("BLOCKED".equals(state) ? Ui.ACID : Ui.PAPER);
        switch (state) {
            case "AUDIBLE" -> {
                status.setText("正在响铃");
                reason.setText("智能输出 · 当前使用系统媒体外放".equals(detail) ? "智能外放" : detail);
            }
            case "BLOCKED" -> {
                // A failed snooze is reported through BLOCKED even if audio is still running.
                boolean failedSnooze = "无法精确安排稍后提醒".equals(detail);
                status.setText(failedSnooze ? detail : "声音已阻断");
                reason.setText(
                        failedSnooze
                                ? "请重试或停止闹钟"
                                : Ui.detail(detail).replace("，声音已阻断", ""));
            }
            default -> {
                status.setText("正在检查输出");
                reason.setText("确认前保持静音");
            }
        }
    }

    private String snoozeLabel() {
        return "稍后 " + UnifiedAlarmPolicy.SNOOZE_MINUTES + " 分钟";
    }

    private void send(String action) {
        startService(new Intent(this, AlarmRingingService.class).setAction(action));
    }
}
