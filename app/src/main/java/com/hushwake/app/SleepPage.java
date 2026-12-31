package com.hushwake.app;

import android.content.Intent;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Handler;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;
import com.hushwake.app.data.AppPreferences;
import com.hushwake.app.noise.NoiseSessionStore;
import com.hushwake.app.noise.NoiseTimerPresentation;
import com.hushwake.app.noise.SleepSoundCatalog;
import com.hushwake.app.noise.WhiteNoiseService;
import com.hushwake.app.ui.SleepWaveView;
import com.hushwake.app.ui.Ui;

/** A snapshot drives the player. Only the service can report verified, audible playback. */
final class SleepPage {
    private final HomeActivity host;
    private final AppPreferences preferences;
    private final NoiseSessionStore.Snapshot session;
    private final SleepSoundCatalog.Item sound;
    private final Runnable refresh;
    private final boolean active;
    private final boolean paused;
    private final boolean audible;
    private int minutes;
    private int fadeSeconds;

    static void populate(
            HomeActivity host, LinearLayout root, AppPreferences preferences,
            NoiseSessionStore.Snapshot session, Handler timerHandler, Runnable refresh) {
        new SleepPage(host, preferences, session, refresh).render(root, timerHandler);
    }

    private SleepPage(
            HomeActivity host, AppPreferences preferences, NoiseSessionStore.Snapshot session,
            Runnable refresh) {
        this.host = host;
        this.preferences = preferences;
        this.session = session;
        this.refresh = refresh;
        int saved = preferences.noiseTimerMinutes();
        minutes = saved < 5 || saved > 120 ? 30 : Math.round(saved / 5f) * 5;
        int fade = preferences.noiseFadeSeconds();
        fadeSeconds = fade == 0 || fade == 30 ? fade : 15;
        active = timer().active();
        paused = "paused".equals(session.state());
        audible = "playing".equals(session.state()) || "fading".equals(session.state());
        sound = SleepSoundCatalog.find(active ? session.soundId() : preferences.noiseSoundId());
    }

    private void render(LinearLayout root, Handler handler) {
        // The host's fillViewport supplies the exact space between the system insets and tabs.
        // Give the scene only the surplus after the controls, leaving compact screens scrollable.
        root.setPadding(0, 0, 0, dp(16));
        boolean phone = host.getResources().getConfiguration().screenHeightDp <= 1024;
        root.addView(player(phone), new LinearLayout.LayoutParams(-1, -2, phone ? 1f : 0f));
        host.addOutputWarning(root);
        LinearLayout body = column();
        body.setPadding(dp(20), dp(12), dp(20), 0);
        root.addView(body);
        if (active) addCountdown(body, handler);
        addLibrary(body);
        if (!active) addSettings(body);
    }

    private View player(boolean phone) {
        LinearLayout foreground = column();
        Configuration config = host.getResources().getConfiguration();
        int height = active ? (phone ? 310 : 426) : (phone ? 248 : 340);
        foreground.setMinimumHeight(dp(height));
        foreground.setPadding(dp(20), dp(6), dp(20), dp(14));
        foreground.addView(host.outputBanner());
        foreground.addView(Ui.space(host, 72), new LinearLayout.LayoutParams(-1, dp(72), 1));

        LinearLayout copy = column();
        copy.addView(new SleepWaveView(host, sound.id(), audible),
                new LinearLayout.LayoutParams(dp(128), dp(24)));
        copy.addView(Ui.space(host, 8));
        TextView title = Ui.text(host, sound.label(), 32, Ui.PAPER, Ui.medium());
        title.setAccessibilityHeading(true);
        title.setShadowLayer(dp(6), 0, dp(1), 0x66000000);
        copy.addView(title);
        String detail = switch (session.detail()) {
            case "尚未播放", "用户停止", "播放已停止" -> "离线原声 · 可后台播放";
            default -> Ui.detail(session.detail());
        };
        boolean blocked = "blocked".equals(session.state()) || detail.startsWith("播放受阻");
        if (blocked && "stopped".equals(session.state())) detail = "上次" + detail;
        TextView status = Ui.text(host, detail, 13, blocked ? Ui.ACID : Ui.PAPER, Typeface.DEFAULT);
        status.setShadowLayer(dp(4), 0, dp(1), 0xBB000000);
        status.setPadding(0, dp(4), dp(8), 0);
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        copy.addView(status);

        LinearLayout controls = row();
        if (active) {
            ImageButton stop = control("停止", R.drawable.ic_stop, 48, false);
            stop.setOnClickListener(v -> host.startService(command(WhiteNoiseService.ACTION_STOP)));
            controls.addView(stop);
            controls.addView(Ui.space(host, 1), new LinearLayout.LayoutParams(dp(12), 1));
        }
        ImageButton primary = control(
                !active ? "播放助眠声" : paused ? "继续播放" : "暂停助眠声",
                active && !paused ? R.drawable.ic_pause : R.drawable.ic_play, 74, true);
        primary.setOnClickListener(v -> playOrPause());
        controls.addView(primary);

        if (config.screenWidthDp < 175 + 140 * config.fontScale || blocked) {
            foreground.addView(copy);
            foreground.addView(Ui.space(host, 12));
            foreground.addView(controls);
        } else {
            LinearLayout bottom = row();
            bottom.addView(copy, share());
            bottom.addView(controls, new LinearLayout.LayoutParams(-2, -2));
            foreground.addView(bottom);
        }
        return Ui.landscape(host, sound.textureResourceId(), foreground, height, 0);
    }

    private ImageButton control(String label, int icon, int size, boolean primary) {
        ImageButton button = new ImageButton(host);
        button.setLayoutParams(new LinearLayout.LayoutParams(dp(size), dp(size)));
        button.setContentDescription(label);
        button.setImageResource(icon);
        button.setImageTintList(ColorStateList.valueOf(primary ? Ui.INK : Ui.PAPER));
        button.setScaleType(ImageView.ScaleType.FIT_CENTER);
        int padding = dp(primary ? 22 : 13);
        button.setPadding(padding, padding, padding, padding);
        if (primary) {
            GradientDrawable fill = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                    new int[] {0xFFFFE6C6, Ui.ACID, 0xFFFABF88});
            fill.setShape(GradientDrawable.OVAL);
            Drawable halo = Ui.round(host, 0x20FFD3A0, size / 2, 0x8AFFD3A0);
            LayerDrawable disc = new LayerDrawable(new Drawable[] {halo, fill});
            int inset = dp(7);
            disc.setLayerInset(1, inset, inset, inset, inset);
            button.setBackground(new RippleDrawable(ColorStateList.valueOf(0x330D1120), disc, null));
        } else {
            button.setBackground(Ui.surface(host, Ui.RAISED, size / 2));
        }
        return button;
    }

    private void playOrPause() {
        if (active) {
            host.startService(command(
                    paused ? WhiteNoiseService.ACTION_RESUME : WhiteNoiseService.ACTION_PAUSE));
        } else {
            preferences.saveNoiseDefaults(minutes, fadeSeconds, sound.id());
            host.startForegroundService(command(WhiteNoiseService.ACTION_START)
                    .putExtra(WhiteNoiseService.EXTRA_SOUND_ID, sound.id())
                    .putExtra(WhiteNoiseService.EXTRA_TIMER_MINUTES, minutes)
                    .putExtra(WhiteNoiseService.EXTRA_FADE_SECONDS, fadeSeconds));
        }
    }

    private void select(SleepSoundCatalog.Item item) {
        if (item.id().equals(sound.id())) return;
        preferences.saveNoiseDefaults(minutes, fadeSeconds, item.id());
        if (active) {
            host.startService(command(WhiteNoiseService.ACTION_SWITCH_SOUND)
                    .putExtra(WhiteNoiseService.EXTRA_SOUND_ID, item.id()));
        } else {
            // Keep the last failure visible until playback is explicitly retried.
            refresh.run();
        }
    }

    private Intent command(String action) {
        return new Intent(host, WhiteNoiseService.class).setAction(action);
    }

    private NoiseTimerPresentation.ViewState timer() {
        return NoiseTimerPresentation.resolve(session.state(), session.endsAtEpochMs(),
                System.currentTimeMillis(), minutes, session.fadeSeconds());
    }

    private String countdown() {
        NoiseTimerPresentation.ViewState state = timer();
        Configuration config = host.getResources().getConfiguration();
        String separator = config.screenWidthDp < 124 + 184 * config.fontScale ? "\n" : " · ";
        return state.remainingLabel() + separator + state.fadeLabel();
    }

    private void addCountdown(LinearLayout body, Handler handler) {
        LinearLayout panel = timerPanel();
        TextView remaining = Ui.text(host, countdown(), 16, Ui.ACID, Ui.medium());
        timerIcon(remaining);
        panel.addView(remaining);
        panel.addView(Ui.space(host, 7));
        panel.addView(Ui.text(host, "暂停或换声，结束时间不变。", 13, Ui.MUTED, Typeface.DEFAULT));
        body.addView(panel);
        body.addView(Ui.space(host, 20));
        handler.postDelayed(new Runnable() {
            @Override public void run() {
                if (!remaining.isAttachedToWindow()) return;
                remaining.setText(countdown());
                handler.postDelayed(this, 15_000L);
            }
        }, 15_000L);
    }

    private void addLibrary(LinearLayout body) {
        body.addView(heading("声音库"));
        Configuration config = host.getResources().getConfiguration();
        int columns = config.screenWidthDp < 102 + 112 * config.fontScale ? 2 : 4;
        int height = Math.min(112, Math.max(78, (config.screenWidthDp - 70) / columns));
        LinearLayout line = null;
        int index = 0;
        for (SleepSoundCatalog.Item item : SleepSoundCatalog.all()) {
            if (index % columns == 0) {
                line = row();
                body.addView(Ui.space(host, index == 0 ? 13 : 10));
                body.addView(line);
            }
            LinearLayout.LayoutParams params = share();
            params.height = dp(Math.max(height, 54 + Math.round(20 * config.fontScale)));
            if (index % columns != 0) params.setMarginStart(dp(10));
            line.addView(thumbnail(item), params);
            index++;
        }
    }

    private View thumbnail(SleepSoundCatalog.Item item) {
        boolean selected = item.id().equals(sound.id());
        FrameLayout frame = new FrameLayout(host);
        frame.setContentDescription(item.label());
        frame.setSelected(selected);
        frame.setOnClickListener(v -> select(item));
        frame.setBackground(Ui.round(host, Ui.PANEL, 16, Color.TRANSPARENT));
        frame.setClipToOutline(true);
        ImageView art = new ImageView(host);
        art.setImageResource(item.textureResourceId());
        art.setScaleType(ImageView.ScaleType.CENTER_CROP);
        frame.addView(art, new FrameLayout.LayoutParams(-1, -1));
        TextView name = Ui.text(host, item.shortLabel(), 14, selected ? Ui.ACID : Ui.PAPER,
                Ui.medium());
        name.setGravity(Gravity.CENTER);
        name.setPadding(dp(3), dp(24), dp(3), dp(9));
        name.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[] {0x00060B18, 0xB3060B18, 0xF2060B18}));
        name.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        frame.addView(name, new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM));
        GradientDrawable outline = Ui.round(host, Color.TRANSPARENT, 16, 0x24FFFFFF);
        if (selected) {
            outline.setStroke(dp(2), Ui.ACID);
            ImageView check = new ImageView(host);
            check.setImageResource(R.drawable.ic_check);
            check.setImageTintList(ColorStateList.valueOf(Ui.INK));
            check.setBackground(Ui.round(host, Ui.ACID, 10, Color.TRANSPARENT));
            check.setPadding(dp(2), dp(2), dp(2), dp(2));
            FrameLayout.LayoutParams mark =
                    new FrameLayout.LayoutParams(dp(18), dp(18), Gravity.TOP | Gravity.END);
            mark.setMarginEnd(dp(7));
            mark.topMargin = dp(7);
            frame.addView(check, mark);
        }
        frame.setForeground(new RippleDrawable(ColorStateList.valueOf(0x45FFFFFF), outline,
                Ui.round(host, Color.WHITE, 16, Color.TRANSPARENT)));
        return frame;
    }

    private LinearLayout timerPanel() {
        LinearLayout panel = column();
        GradientDrawable fill = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[] {0xFF1C243A, 0xFF141A2C});
        fill.setCornerRadius(dp(22));
        fill.setStroke(Ui.dp(host, .75f), 0x28C5D5FA);
        panel.setBackground(fill);
        panel.setPadding(dp(16), dp(16), dp(16), dp(14));
        return panel;
    }

    private void timerIcon(TextView title) {
        title.setCompoundDrawablesRelativeWithIntrinsicBounds(R.drawable.ic_sleep_timer, 0, 0, 0);
        title.setCompoundDrawablePadding(dp(8));
    }

    private void addSettings(LinearLayout body) {
        body.addView(Ui.space(host, 20));
        LinearLayout panel = timerPanel();
        body.addView(panel);
        LinearLayout header = row();
        TextView title = heading("定时关闭");
        timerIcon(title);
        header.addView(title, share());
        TextView duration = Ui.text(host, host.getString(R.string.sleep_minutes, minutes),
                18, Ui.ACID, Ui.medium());
        duration.setFontFeatureSettings("tnum");
        header.addView(duration);
        panel.addView(header);
        SeekBar slider = new SeekBar(host) {
            private final Paint tick = new Paint(Paint.ANTI_ALIAS_FLAG);
            @Override protected synchronized void onDraw(Canvas canvas) {
                super.onDraw(canvas);
                float left = getPaddingLeft();
                float right = getWidth() - getPaddingRight();
                boolean reversed = getLayoutDirection() == LAYOUT_DIRECTION_RTL;
                tick.setStrokeWidth(dp(1));
                tick.setStrokeCap(Paint.Cap.ROUND);
                for (int step = 0; step <= getMax(); step++) {
                    float offset = (right - left) * step / getMax();
                    float x = reversed ? right - offset : left + offset;
                    float y = getHeight() - dp(3);
                    tick.setColor(step <= getProgress() ? Ui.ACID : 0xFF6C7895);
                    boolean major = step == 0 || (step + 1) % 6 == 0;
                    canvas.drawLine(x, y, x, y - dp(major ? 6 : 2), tick);
                }
            }
        };
        slider.setMax(23);
        slider.setProgress((minutes - 5) / 5);
        slider.setContentDescription("定时关闭");
        slider.setStateDescription(duration.getText());
        slider.setSplitTrack(false);
        slider.setProgressTintList(ColorStateList.valueOf(Ui.ACID));
        slider.setProgressBackgroundTintList(ColorStateList.valueOf(0xFF46526E));
        slider.setThumbTintList(ColorStateList.valueOf(Ui.ACID));
        slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar bar, int step, boolean fromUser) {
                minutes = 5 + step * 5;
                duration.setText(host.getString(R.string.sleep_minutes, minutes));
                bar.setStateDescription(duration.getText());
                if (fromUser) preferences.saveNoiseDefaults(minutes, fadeSeconds, sound.id());
            }

            @Override public void onStartTrackingTouch(SeekBar bar) {}
            @Override public void onStopTrackingTouch(SeekBar bar) {}
        });
        panel.addView(slider, new LinearLayout.LayoutParams(-1, dp(48)));
        LinearLayout scale = row();
        scale.setPadding(0, dp(3), 0, dp(12));
        scale.addView(Ui.text(host, "5 分钟", 12, Ui.MUTED, Typeface.DEFAULT), share());
        scale.addView(Ui.text(host, "120 分钟", 12, Ui.MUTED, Typeface.DEFAULT));
        panel.addView(scale);
        Configuration config = host.getResources().getConfiguration();
        boolean stack = config.screenWidthDp < 128 + 230 * config.fontScale;
        LinearLayout fade = stack ? column() : row();
        TextView fadeTitle = Ui.text(host, "结束渐隐", 15, Ui.PAPER, Ui.medium());
        fadeTitle.setAccessibilityHeading(true);
        fade.addView(fadeTitle);
        fade.addView(Ui.space(host, 8), new LinearLayout.LayoutParams(dp(14), dp(8)));
        LinearLayout options = row();
        options.setBackground(Ui.round(host, Ui.INK, 15, Color.TRANSPARENT));
        options.setPadding(dp(3), dp(3), dp(3), dp(3));
        int[] values = {0, 15, 30};
        for (int seconds : values) {
            String label = seconds == 0 ? "不渐隐" : seconds + " 秒";
            TextView option = Ui.text(host, label, 14, Ui.PAPER, Ui.medium());
            option.setGravity(Gravity.CENTER);
            option.setMinHeight(dp(48));
            setFadeChoice(option, seconds == fadeSeconds);
            option.setContentDescription(seconds == 0 ? "不渐隐" : "渐隐 " + label);
            option.setOnClickListener(v -> {
                fadeSeconds = seconds;
                preferences.saveNoiseDefaults(minutes, fadeSeconds, sound.id());
                for (int i = 0; i < options.getChildCount(); i++) {
                    TextView choice = (TextView) options.getChildAt(i);
                    setFadeChoice(choice, choice == v);
                }
            });
            options.addView(option, share());
        }
        fade.addView(options, stack ? new LinearLayout.LayoutParams(-1, -2) : share());
        panel.addView(fade);
    }

    private void setFadeChoice(TextView choice, boolean selected) {
        choice.setSelected(selected);
        choice.setTextColor(selected ? Ui.INK : Ui.MUTED);
        choice.setBackground(Ui.surface(host, selected ? Ui.ACID : Color.TRANSPARENT, 12));
    }

    private TextView heading(String label) {
        TextView view = Ui.text(host, label, 17, Ui.PAPER, Ui.medium());
        view.setAccessibilityHeading(true);
        return view;
    }

    private int dp(int value) {
        return Ui.dp(host, value);
    }

    private LinearLayout column() {
        LinearLayout layout = new LinearLayout(host);
        layout.setOrientation(LinearLayout.VERTICAL);
        return layout;
    }

    private LinearLayout row() {
        LinearLayout layout = new LinearLayout(host);
        layout.setGravity(Gravity.CENTER_VERTICAL);
        return layout;
    }

    private static LinearLayout.LayoutParams share() {
        return new LinearLayout.LayoutParams(0, -2, 1);
    }
}
