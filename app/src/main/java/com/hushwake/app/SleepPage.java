package com.hushwake.app;

import android.content.Intent;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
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
import com.hushwake.app.ui.AmbientWaveView;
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
        root.addView(player());
        host.addOutputWarning(root);
        LinearLayout body = column();
        body.setPadding(dp(20), dp(12), dp(20), dp(20));
        root.addView(body);
        if (active) addCountdown(body, handler);
        addLibrary(body);
        if (!active) addSettings(body);
    }

    private View player() {
        LinearLayout foreground = column();
        Configuration config = host.getResources().getConfiguration();
        int height = active ? Math.min(374, Math.max(248, config.screenHeightDp * 2 / 5)) : 248;
        foreground.setMinimumHeight(dp(height));
        foreground.setPadding(dp(20), dp(6), dp(20), dp(14));
        foreground.addView(host.outputBanner());
        foreground.addView(Ui.space(host, 88), new LinearLayout.LayoutParams(-1, dp(88), 1));

        LinearLayout copy = column();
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
                active && !paused ? R.drawable.ic_pause : R.drawable.ic_play, 60, true);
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
        int padding = dp(primary ? 15 : 13);
        button.setPadding(padding, padding, padding, padding);
        button.setBackground(Ui.surface(host, primary ? Ui.ACID : Ui.RAISED, size / 2));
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
        return state.remainingLabel() + " · " + state.fadeLabel();
    }

    private void addCountdown(LinearLayout body, Handler handler) {
        LinearLayout line = row();
        TextView remaining = Ui.text(host, countdown(), 14, Ui.ACID, Ui.medium());
        line.addView(remaining, share());
        if (audible) {
            line.addView(new AmbientWaveView(host, true),
                    new LinearLayout.LayoutParams(dp(80), dp(32)));
        }
        body.addView(line);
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
        int height = Math.min(108, Math.max(62, (config.screenWidthDp - 70) * 4 / (5 * columns)));
        LinearLayout line = null;
        int index = 0;
        for (SleepSoundCatalog.Item item : SleepSoundCatalog.all()) {
            if (index % columns == 0) {
                line = row();
                body.addView(Ui.space(host, 14));
                body.addView(line);
            }
            LinearLayout.LayoutParams params = share();
            if (index % columns != 0) params.setMarginStart(dp(10));
            line.addView(thumbnail(item, height), params);
            index++;
        }
    }

    private View thumbnail(SleepSoundCatalog.Item item, int height) {
        boolean selected = item.id().equals(sound.id());
        LinearLayout tile = column();
        tile.setContentDescription(item.label());
        tile.setSelected(selected);
        tile.setOnClickListener(v -> select(item));

        FrameLayout frame = new FrameLayout(host);
        frame.setBackground(Ui.round(host, Ui.PANEL, 16, Color.TRANSPARENT));
        frame.setClipToOutline(true);
        frame.setDuplicateParentStateEnabled(true);
        ImageView art = new ImageView(host);
        art.setImageResource(item.textureResourceId());
        art.setScaleType(ImageView.ScaleType.CENTER_CROP);
        frame.addView(art, new FrameLayout.LayoutParams(-1, -1));
        GradientDrawable outline = Ui.round(host, Color.TRANSPARENT, 16, Color.TRANSPARENT);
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
        tile.addView(frame, new LinearLayout.LayoutParams(-1, dp(height)));
        TextView name = Ui.text(host, item.shortLabel(), 14, selected ? Ui.ACID : Ui.MUTED,
                selected ? Ui.medium() : Typeface.DEFAULT);
        name.setGravity(Gravity.CENTER);
        name.setPadding(0, dp(7), 0, 0);
        name.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        tile.addView(name);
        return tile;
    }

    private void addSettings(LinearLayout body) {
        body.addView(Ui.space(host, 26));
        LinearLayout header = row();
        header.addView(heading("定时关闭"), share());
        TextView duration = Ui.text(host, host.getString(R.string.sleep_minutes, minutes),
                16, Ui.ACID, Ui.medium());
        header.addView(duration);
        body.addView(header);
        SeekBar slider = new SeekBar(host);
        slider.setMax(23);
        slider.setProgress((minutes - 5) / 5);
        slider.setContentDescription("定时关闭");
        slider.setStateDescription(duration.getText());
        slider.setSplitTrack(false);
        slider.setProgressTintList(ColorStateList.valueOf(Ui.ACID));
        slider.setProgressBackgroundTintList(ColorStateList.valueOf(Ui.LINE));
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
        body.addView(slider, new LinearLayout.LayoutParams(-1, dp(48)));
        LinearLayout scale = row();
        scale.addView(Ui.text(host, "5 分钟", 12, Ui.MUTED, Typeface.DEFAULT), share());
        scale.addView(Ui.text(host, "120 分钟", 12, Ui.MUTED, Typeface.DEFAULT));
        body.addView(scale);

        body.addView(Ui.space(host, 22));
        body.addView(heading("结束渐隐"));
        body.addView(Ui.space(host, 12));
        LinearLayout options = row();
        int[] values = {0, 15, 30};
        for (int seconds : values) {
            String label = seconds == 0 ? "不渐隐" : seconds + " 秒";
            TextView option = Ui.choice(host, label, seconds == fadeSeconds);
            option.setContentDescription(seconds == 0 ? "不渐隐" : "渐隐 " + label);
            option.setOnClickListener(v -> {
                fadeSeconds = seconds;
                preferences.saveNoiseDefaults(minutes, fadeSeconds, sound.id());
                for (int i = 0; i < options.getChildCount(); i++) {
                    TextView choice = (TextView) options.getChildAt(i);
                    Ui.setChoiceSelected(choice, choice == v);
                }
            });
            LinearLayout.LayoutParams params = share();
            if (options.getChildCount() > 0) params.setMarginStart(dp(8));
            options.addView(option, params);
        }
        body.addView(options);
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
