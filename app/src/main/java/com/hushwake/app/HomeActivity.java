package com.hushwake.app;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.media.AudioDeviceCallback;
import android.media.AudioDeviceInfo;
import android.media.AudioManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.WindowInsets;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import com.hushwake.app.alarm.AlarmHomeRefreshPolicy;
import com.hushwake.app.alarm.AlarmRingingService;
import com.hushwake.app.alarm.AlarmScheduler;
import com.hushwake.app.alarm.AlarmSessionStore;
import com.hushwake.app.alarm.AlarmStopPolicy;
import com.hushwake.app.data.AlarmRepository;
import com.hushwake.app.data.AppPreferences;
import com.hushwake.app.domain.Alarm;
import com.hushwake.app.noise.NoiseSessionStore;
import com.hushwake.app.noise.WhiteNoiseService;
import com.hushwake.app.reliability.AlarmWakePermissionPolicy;
import com.hushwake.app.reliability.OemAutostartNavigator;
import com.hushwake.app.reliability.ReadinessChecker;
import com.hushwake.app.ui.BrandLaunchPolicy;
import com.hushwake.app.ui.BrandLaunchView;
import com.hushwake.app.ui.Ui;

public final class HomeActivity extends Activity {
    public static final String EXTRA_SCREEN = "screen";
    public static final String SCREEN_ALARMS = "alarms";
    public static final String SCREEN_NOISE = "noise";

    private static final int REQUEST_NOTIFICATIONS = 1001;
    private static final int REQUEST_BLUETOOTH = 1002;
    private static final String INTERNAL_STATE_PERMISSION =
            "com.hushwake.app.permission.INTERNAL_STATE";

    private AlarmRepository alarms;
    private AppPreferences preferences;
    private FrameLayout appRoot;
    private BrandLaunchView brandLaunch;
    private boolean brandLaunchPlaying;
    private boolean systemSplashExited;
    private FrameLayout content;
    private LinearLayout navigation;
    private String currentScreen = SCREEN_ALARMS;
    private boolean alarmReceiverRegistered;
    private boolean noiseReceiverRegistered;
    private boolean outputDeviceCallbackRegistered;
    private boolean wakePermissionDialogVisible;
    private boolean bluetoothDenied;
    private boolean notificationsDenied;
    private ReadinessChecker.Status readiness;
    private NoiseSessionStore.Snapshot visibleNoise;
    private final Handler screenTimer = new Handler(Looper.getMainLooper());
    private final Handler outputHandler = new Handler(Looper.getMainLooper());

    private final AudioDeviceCallback outputDeviceUpdates =
            new AudioDeviceCallback() {
                @Override
                public void onAudioDevicesAdded(AudioDeviceInfo[] addedDevices) {
                    scheduleOutputRefresh();
                }

                @Override
                public void onAudioDevicesRemoved(AudioDeviceInfo[] removedDevices) {
                    scheduleOutputRefresh();
                }
            };

    private final BroadcastReceiver noiseUpdates =
            new BroadcastReceiver() {
                @Override
                public void onReceive(Context context, Intent intent) {
                    if (SCREEN_NOISE.equals(currentScreen)
                            && !new NoiseSessionStore(context).load().equals(visibleNoise)) {
                        showScreen(SCREEN_NOISE, false);
                    }
                }
            };

    private final BroadcastReceiver alarmUpdates =
            new BroadcastReceiver() {
                @Override
                public void onReceive(Context context, Intent intent) {
                    String state = intent.getStringExtra(AlarmRingingService.EXTRA_STATE);
                    if (preferences.outputPolicyAcknowledged()
                            && AlarmHomeRefreshPolicy.shouldRefresh(currentScreen, state)) {
                        showScreen(SCREEN_ALARMS, false);
                    }
                }
            };

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        getSplashScreen()
                .setOnExitAnimationListener(
                        splash -> {
                            systemSplashExited = true;
                            splash.remove();
                            playBrandLaunch();
                        });
        alarms = new AlarmRepository(this);
        preferences = new AppPreferences(this);
        new AlarmScheduler(this).reconcileOnAppOpen();
        configureWindow();
        attachShell(state);
        if (!preferences.outputPolicyAcknowledged()) {
            showOnboarding();
        } else {
            currentScreen = sanitizeScreen(state == null
                    ? getIntent().getStringExtra(EXTRA_SCREEN) : state.getString(EXTRA_SCREEN));
        }
        playBrandLaunch();
    }

    @Override
    protected void onSaveInstanceState(Bundle state) {
        state.putString(EXTRA_SCREEN, currentScreen);
        super.onSaveInstanceState(state);
    }

    private void attachShell(Bundle state) {
        appRoot = new FrameLayout(this);
        appRoot.addView(buildShell(), new FrameLayout.LayoutParams(-1, -1));
        AlarmSessionStore.Snapshot alarmSession = new AlarmSessionStore(this).load();
        Intent intent = getIntent();
        boolean launcherIntent =
                Intent.ACTION_MAIN.equals(intent.getAction())
                        && intent.hasCategory(Intent.CATEGORY_LAUNCHER);
        if (BrandLaunchPolicy.shouldShow(state != null, launcherIntent, alarmSession.state())) {
            brandLaunch = new BrandLaunchView(this);
            appRoot.addView(brandLaunch, new FrameLayout.LayoutParams(-1, -1));
        }
        setContentView(appRoot);
    }

    private void playBrandLaunch() {
        BrandLaunchView launch = brandLaunch;
        if (launch == null || brandLaunchPlaying || !systemSplashExited) return;
        brandLaunchPlaying = true;
        launch.play(
                () ->
                        launch.animate()
                                .alpha(0f)
                                .setDuration(240L)
                                .withEndAction(
                                        () -> {
                                            if (launch.getParent() == appRoot) {
                                                appRoot.removeView(launch);
                                            }
                                            if (brandLaunch == launch) brandLaunch = null;
                                        })
                                .start());
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (preferences.outputPolicyAcknowledged()) {
            if (SCREEN_ALARMS.equals(currentScreen) && content.getChildCount() > 0) {
                content.getChildAt(0).scrollTo(0, 0);
            }
            showScreen(currentScreen, false);
            content.post(this::showPendingOemAutostartConfirmation);
        }
        if (!alarmReceiverRegistered) {
            registerAlarmReceiver();
            alarmReceiverRegistered = true;
        }
        if (!noiseReceiverRegistered) {
            registerNoiseReceiver();
            noiseReceiverRegistered = true;
        }
        if (!outputDeviceCallbackRegistered) {
            getSystemService(AudioManager.class)
                    .registerAudioDeviceCallback(outputDeviceUpdates, outputHandler);
            outputDeviceCallbackRegistered = true;
        }
    }

    @Override
    protected void onPause() {
        if (outputDeviceCallbackRegistered) {
            getSystemService(AudioManager.class).unregisterAudioDeviceCallback(outputDeviceUpdates);
            outputDeviceCallbackRegistered = false;
        }
        outputHandler.removeCallbacksAndMessages(null);
        screenTimer.removeCallbacksAndMessages(null);
        super.onPause();
    }

    private void scheduleOutputRefresh() {
        outputHandler.postDelayed(
                () -> {
                    if (!isFinishing()
                            && preferences != null
                            && preferences.outputPolicyAcknowledged()
                            && !ReadinessChecker.inspect(this).equals(readiness)) {
                        showScreen(currentScreen, false);
                    }
                },
                180L);
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        boolean handled = super.dispatchKeyEvent(event);
        int code = event.getKeyCode();
        if (event.getAction() == KeyEvent.ACTION_UP
                && (code == KeyEvent.KEYCODE_VOLUME_UP || code == KeyEvent.KEYCODE_VOLUME_DOWN
                        || code == KeyEvent.KEYCODE_VOLUME_MUTE)) {
            scheduleOutputRefresh();
        }
        return handled;
    }

    @Override
    public void onRequestPermissionsResult(
            int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (grantResults.length > 0) {
            boolean denied = grantResults[0] != PackageManager.PERMISSION_GRANTED;
            if (requestCode == REQUEST_BLUETOOTH) bluetoothDenied = denied;
            if (requestCode == REQUEST_NOTIFICATIONS) notificationsDenied = denied;
        }
        if (preferences.outputPolicyAcknowledged()) {
            showScreen(currentScreen, false);
        }
    }

    @SuppressLint("UnspecifiedRegisterReceiverFlag")
    private void registerAlarmReceiver() {
        IntentFilter filter = new IntentFilter(AlarmRingingService.ACTION_STATE);
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(
                    alarmUpdates,
                    filter,
                    INTERNAL_STATE_PERMISSION,
                    null,
                    Context.RECEIVER_NOT_EXPORTED);
        } else {
            registerReceiver(alarmUpdates, filter, INTERNAL_STATE_PERMISSION, null);
        }
    }

    @SuppressLint("UnspecifiedRegisterReceiverFlag")
    private void registerNoiseReceiver() {
        IntentFilter filter = new IntentFilter(WhiteNoiseService.ACTION_STATE);
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(
                    noiseUpdates,
                    filter,
                    INTERNAL_STATE_PERMISSION,
                    null,
                    Context.RECEIVER_NOT_EXPORTED);
        } else {
            registerReceiver(noiseUpdates, filter, INTERNAL_STATE_PERMISSION, null);
        }
    }

    @Override
    protected void onDestroy() {
        outputHandler.removeCallbacksAndMessages(null);
        screenTimer.removeCallbacksAndMessages(null);
        if (alarmReceiverRegistered) {
            try {
                unregisterReceiver(alarmUpdates);
            } catch (IllegalArgumentException ignored) {
                // Receiver already gone.
            }
        }
        if (noiseReceiverRegistered) {
            try {
                unregisterReceiver(noiseUpdates);
            } catch (IllegalArgumentException ignored) {
                // Receiver already gone.
            }
        }
        super.onDestroy();
    }

    private View buildShell() {
        LinearLayout shell = column();
        shell.setBackgroundColor(Ui.INK);
        shell.setOnApplyWindowInsetsListener((view, insets) -> {
            android.graphics.Insets bars = insets.getInsets(
                    WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            int side = Math.max(0, (view.getWidth() - dp(640)) / 2);
            view.setPadding(Math.max(side, bars.left), bars.top,
                    Math.max(side, bars.right), bars.bottom);
            return insets;
        });
        content = new FrameLayout(this);
        shell.addView(content, new LinearLayout.LayoutParams(-1, 0, 1));
        navigation = new LinearLayout(this);
        navigation.setGravity(Gravity.CENTER);
        navigation.setPadding(dp(14), dp(6), dp(14), dp(6));
        navigation.setBackgroundColor(0xFF13192A);
        addNav("闹钟", SCREEN_ALARMS, R.drawable.ic_nav_alarm);
        addNav("助眠声", SCREEN_NOISE, R.drawable.ic_nav_moon);
        shell.addView(navigation, new LinearLayout.LayoutParams(-1, -2));
        return shell;
    }

    private void addNav(String label, String screen, int iconResource) {
        TextView tab = Ui.text(this, label, 13, Ui.MUTED, Ui.medium());
        tab.setGravity(Gravity.CENTER);
        tab.setPadding(0, dp(6), 0, dp(6));
        tab.setCompoundDrawablesRelativeWithIntrinsicBounds(0, iconResource, 0, 0);
        tab.setCompoundDrawablePadding(dp(4));
        tab.setTag(screen);
        tab.setBackground(Ui.surface(this, Color.TRANSPARENT, 24));
        tab.setOnClickListener(v -> {
            if (screen.equals(currentScreen)) {
                ((ScrollView) content.getChildAt(0)).smoothScrollTo(0, 0);
            } else {
                showScreen(screen, true);
            }
        });
        navigation.addView(tab, new LinearLayout.LayoutParams(0, -2, 1));
    }

    private void showScreen(String screen, boolean animate) {
        screenTimer.removeCallbacksAndMessages(null);
        boolean sameScreen = screen.equals(currentScreen);
        int position = sameScreen && content.getChildCount() > 0
                ? content.getChildAt(0).getScrollY() : 0;
        currentScreen = screen;
        readiness = ReadinessChecker.inspect(this);
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        LinearLayout root = column();
        root.setPadding(0, 0, 0, dp(24));
        scroll.addView(root, new ScrollView.LayoutParams(-1, -2));
        if (SCREEN_NOISE.equals(screen)) {
            visibleNoise = new NoiseSessionStore(this).load();
            if ("blocked".equals(visibleNoise.state())) position = 0;
            SleepPage.populate(this, root, preferences, visibleNoise, screenTimer,
                    () -> showScreen(SCREEN_NOISE, false));
        } else {
            AlarmSessionStore.Snapshot active = new AlarmSessionStore(this).load();
            if (!"IDLE".equals(active.state()) && !"STOPPED".equals(active.state())) position = 0;
            new AlarmPage(this, screenTimer).populate(root, alarms.listAll(), active);
        }
        content.removeAllViews();
        content.addView(scroll, new FrameLayout.LayoutParams(-1, -1));
        if (position > 0 && !animate) {
            int offset = position;
            scroll.post(() -> scroll.scrollTo(0, offset));
        }
        if (animate && android.animation.ValueAnimator.areAnimatorsEnabled()) {
            scroll.setAlpha(.55f);
            scroll.animate().alpha(1f).setDuration(190L).start();
        }
        for (int i = 0; i < navigation.getChildCount(); i++) {
            TextView tab = (TextView) navigation.getChildAt(i);
            boolean selected = screen.equals(tab.getTag());
            int tint = selected ? Ui.ACID : Ui.MUTED;
            tab.setSelected(selected);
            tab.setTextColor(tint);
            tab.setCompoundDrawableTintList(ColorStateList.valueOf(tint));
        }
    }

    private static String sanitizeScreen(String screen) {
        return SCREEN_NOISE.equals(screen) ? SCREEN_NOISE : SCREEN_ALARMS;
    }

    private void showOnboarding() {
        navigation.setVisibility(View.GONE);
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        LinearLayout body = column();
        scroll.addView(body, new ScrollView.LayoutParams(-1, -2));
        LinearLayout brand = column();
        brand.setGravity(Gravity.CENTER_VERTICAL);
        brand.setPadding(dp(26), dp(16), dp(20), dp(16));
        TextView title = Ui.text(this, "悄醒", 40, Ui.PAPER, Ui.medium());
        title.setLetterSpacing(.08f);
        title.setAccessibilityHeading(true);
        brand.addView(title);
        TextView wordmark = Ui.text(this, getString(R.string.launch_wordmark), 12, Ui.ACID, Ui.medium());
        wordmark.setLetterSpacing(.22f);
        wordmark.setPadding(dp(2), dp(10), 0, 0);
        brand.addView(wordmark);
        int height = Math.max(184,
                Math.min(326, Math.round(getResources().getConfiguration().screenHeightDp * .34f)));
        body.addView(Ui.landscape(this, R.drawable.wake_dawn, brand, height, 0));
        LinearLayout copy = column();
        copy.setPadding(dp(24), dp(12), dp(24), dp(24));
        body.addView(copy, new LinearLayout.LayoutParams(-1, -2, 1));
        copy.addView(Ui.text(this, "声音从哪里播放？", 24, Ui.PAPER, Ui.medium()));
        copy.addView(Ui.space(this, 24));
        copy.addView(principle(R.drawable.ic_output_speaker, "未接耳机", "手机外放，使用系统媒体音量。"));
        copy.addView(Ui.space(this, 20));
        copy.addView(principle(R.drawable.ic_output_headphones, "已接耳机",
                "确认声音只到耳机后才播放。断开或无法确认时立即静音，不转外放。"));
        copy.addView(Ui.space(this, 24), new LinearLayout.LayoutParams(-1, dp(24), 1));
        CheckBox acknowledge = new CheckBox(this);
        acknowledge.setText("我已了解播放方式");
        acknowledge.setMinHeight(dp(48));
        acknowledge.setTextColor(Ui.PAPER);
        acknowledge.setTextSize(15);
        acknowledge.setButtonTintList(new ColorStateList(
                new int[][] {new int[] {android.R.attr.state_checked}, new int[] {}},
                new int[] {Ui.ACID, Ui.MUTED}));
        copy.addView(acknowledge);
        Button start = Ui.button(this, "开始使用", true);
        start.setEnabled(false);
        start.setAlpha(.45f);
        acknowledge.setOnCheckedChangeListener((button, checked) -> {
            start.setEnabled(checked);
            start.setAlpha(checked ? 1f : .45f);
        });
        start.setOnClickListener(v -> {
            preferences.acknowledgeOutputPolicy();
            navigation.setVisibility(View.VISIBLE);
            showScreen(SCREEN_ALARMS, true);
        });
        Ui.marginTop(start, 12);
        copy.addView(start);
        content.addView(scroll, new FrameLayout.LayoutParams(-1, -1));
    }

    private View principle(int resource, String title, String detail) {
        LinearLayout row = new LinearLayout(this);
        ImageView icon = new ImageView(this);
        icon.setImageResource(resource);
        icon.setImageTintList(ColorStateList.valueOf(Ui.ACID));
        icon.setBackground(Ui.round(this, Ui.PANEL, 22, Color.TRANSPARENT));
        icon.setPadding(dp(10), dp(10), dp(10), dp(10));
        row.addView(icon, new LinearLayout.LayoutParams(dp(44), dp(44)));
        LinearLayout text = column();
        text.setPadding(dp(14), 0, 0, 0);
        text.addView(Ui.text(this, title, 17, Ui.PAPER, Ui.medium()));
        text.addView(Ui.space(this, 4));
        text.addView(Ui.text(this, detail, 15, Ui.MUTED, Typeface.DEFAULT));
        row.addView(text, new LinearLayout.LayoutParams(0, -2, 1));
        return row;
    }

    void setAlarmEnabled(Alarm alarm, boolean checked) {
        Alarm changed = alarm.withEnabled(checked, System.currentTimeMillis());
        alarms.save(changed);
        AlarmScheduler scheduler = new AlarmScheduler(this);
        scheduler.cancel(changed.id());
        AlarmScheduler.ScheduleResult result = scheduler.schedule(changed);
        preferences.setLastScheduleIssue(
                result.result() == AlarmScheduler.Result.SCHEDULED
                                || result.result() == AlarmScheduler.Result.DISABLED
                        ? ""
                        : result.detail());
        if (!checked) stopIfRinging(changed.id());
        if (checked && result.result() != AlarmScheduler.Result.SCHEDULED) {
            Toast.makeText(this, result.detail(), Toast.LENGTH_LONG).show();
        }
        showScreen(SCREEN_ALARMS, true);
    }

    void stopIfRinging(long alarmId) {
        AlarmSessionStore.Snapshot active = new AlarmSessionStore(this).load();
        if (!AlarmStopPolicy.shouldStop(
                alarmId, false, active.alarmId(), active.state())) return;
        startService(
                new Intent(this, AlarmRingingService.class)
                        .setAction(AlarmRingingService.ACTION_STOP)
                        .putExtra(AlarmRingingService.EXTRA_STOP_ALARM_ID, alarmId));
    }

    View outputBanner() {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(dp(48));
        boolean headphones = readiness.headsetConnected();
        boolean unknown = !readiness.bluetoothPermission() || !readiness.outputSelectable();
        boolean compact = getResources().getConfiguration().screenWidthDp
                < 130 + getResources().getConfiguration().fontScale * 150;
        String output = unknown ? "未确认" : headphones ? (compact ? "耳机" : "耳机已连接") : "扬声器";
        TextView device = Ui.text(this, output, 13, Ui.PAPER, Ui.medium());
        device.setCompoundDrawablesRelativeWithIntrinsicBounds(
                unknown ? R.drawable.ic_notice
                        : headphones ? R.drawable.ic_output_headphones : R.drawable.ic_output_speaker,
                0, 0, 0);
        device.setCompoundDrawableTintList(ColorStateList.valueOf(unknown ? Ui.ACID : Ui.PAPER));
        device.setCompoundDrawablePadding(dp(7));
        device.setShadowLayer(dp(4), 0, dp(1), 0xEE080C1C);
        device.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        row.addView(device, new LinearLayout.LayoutParams(0, -2, 1));

        boolean confirmed = readiness.oemAutostartConfirmed();
        int color = confirmed ? Ui.WARM : Ui.ACID;
        TextView settings = Ui.text(this, confirmed ? "自启动已确认" : "自启动待确认",
                13, color, Ui.medium());
        settings.setGravity(Gravity.CENTER);
        settings.setPadding(dp(12), dp(8), dp(7), dp(8));
        settings.setCompoundDrawablesRelativeWithIntrinsicBounds(0, 0, R.drawable.ic_chevron, 0);
        settings.setCompoundDrawableTintList(ColorStateList.valueOf(color));
        settings.setBackground(Ui.round(this, 0xAC11182B, 20, Color.TRANSPARENT));
        FrameLayout action = new FrameLayout(this);
        action.setMinimumHeight(dp(48));
        action.setForeground(Ui.surface(this, Color.TRANSPARENT, 20));
        action.addView(settings, new FrameLayout.LayoutParams(-2, -2, Gravity.END | Gravity.CENTER_VERTICAL));
        action.setOnClickListener(v -> requestOemAutostart());
        row.addView(action, new LinearLayout.LayoutParams(0, -2, compact ? 1.55f : 1.15f));
        return row;
    }

    void addOutputWarning(LinearLayout root) {
        if (!readiness.bluetoothPermission()) {
            warning(root, "缺少蓝牙权限，无法出声", "用于识别耳机，不保存设备名称。",
                    needsSettings(bluetoothDenied, Manifest.permission.BLUETOOTH_CONNECT)
                            ? "去设置" : "去允许",
                    this::requestBluetooth);
        }
        if (!readiness.outputSelectable()) {
            warning(root, "连接了多个耳机", "只保留一副耳机后再播放。", null, null);
        }
        if (!readiness.mediaVolume()) {
            warning(root, "媒体音量为零", "请用音量键调高媒体音量。", null, null);
        }
    }

    boolean scheduleReady() {
        return readiness.exactAlarm() && readiness.scheduleIssue().isBlank();
    }

    void addAlarmWarning(LinearLayout root) {
        AlarmWakePermissionPolicy.Issue issue = AlarmWakePermissionPolicy.firstIssue(
                readiness.exactAlarm(), readiness.notifications(), readiness.fullScreen(),
                readiness.backgroundAllowed(), readiness.standbyAllowed(),
                readiness.batteryOptimizationExempt(), readiness.oemAutostartConfirmed());
        switch (issue) {
            case EXACT_ALARM -> warning(root, "未允许精确闹钟", "开启后才能安排响铃。",
                    "去允许", this::requestExactAlarm);
            case NOTIFICATIONS -> warning(root, "闹钟通知未开启", "开启后可从通知栏停止响铃。",
                    Build.VERSION.SDK_INT < 33 || needsSettings(notificationsDenied,
                            Manifest.permission.POST_NOTIFICATIONS) ? "去设置" : "去允许",
                    this::requestNotifications);
            case FULL_SCREEN -> warning(root, "锁屏提醒未开启", "允许全屏显示，方便锁屏时停止响铃。",
                    "去设置", this::requestFullScreen);
            case BACKGROUND_RESTRICTED, STANDBY_RESTRICTED -> warning(root,
                    "后台运行受限，可能错过闹钟", "将电池用量设为“不受限制”。强行停止后闹钟无法响起。",
                    "去设置", this::requestBackgroundSettings);
            case BATTERY_OPTIMIZATION -> warning(root, "电池优化可能延误闹钟",
                    "允许悄醒在后台运行。", "去设置", this::requestBatteryOptimization);
            case OEM_AUTOSTART_UNCONFIRMED, NONE -> { /* Always available in the header. */ }
        }
        if (readiness.exactAlarm() && !readiness.scheduleIssue().isBlank()) {
            warning(root, "有闹钟未能安排响铃", "请重新检查闹钟时间。", "重新检查", () -> {
                new AlarmScheduler(this).reconcileOnAppOpen();
                showScreen(SCREEN_ALARMS, false);
            });
        }
    }

    private void warning(LinearLayout root, String title, String detail, String action,
            Runnable onClick) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(14), dp(12), dp(14), dp(12));
        row.setBackground(Ui.surface(this, Ui.ACID_SOFT, 16));
        ImageView mark = new ImageView(this);
        mark.setImageResource(R.drawable.ic_notice);
        mark.setImageTintList(ColorStateList.valueOf(Ui.ACID));
        row.addView(mark, new LinearLayout.LayoutParams(dp(20), dp(20)));
        LinearLayout copy = column();
        copy.setPadding(dp(10), 0, dp(8), 0);
        copy.addView(Ui.text(this, title, 14, Ui.PAPER, Ui.medium()));
        copy.addView(Ui.space(this, 3));
        copy.addView(Ui.text(this, detail, 13, 0xFFD0C2BE, Typeface.DEFAULT));
        row.addView(copy, new LinearLayout.LayoutParams(0, -2, 1));
        if (onClick != null) {
            TextView button = Ui.text(this, action, 14, Ui.ACID, Ui.medium());
            row.addView(button);
            row.setOnClickListener(v -> onClick.run());
        }
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.setMargins(dp(20), dp(10), dp(20), 0);
        root.addView(row, params);
    }

    private void showPendingOemAutostartConfirmation() {
        if (isFinishing() || wakePermissionDialogVisible
                || !preferences.oemAutostartConfirmationPending(Build.MANUFACTURER)) return;
        wakePermissionDialogVisible = true;
        Ui.showAutostartConfirmation(this,
                () -> finishAutostartConfirmation(true), () -> finishAutostartConfirmation(false));
    }

    private void finishAutostartConfirmation(boolean confirmed) {
        wakePermissionDialogVisible = false;
        preferences.finishOemAutostartConfirmation(Build.MANUFACTURER, confirmed);
        showScreen(currentScreen, false);
    }

    private LinearLayout column() {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        return layout;
    }

    private int dp(float dp) {
        return Ui.dp(this, dp);
    }

    private void requestExactAlarm() {
        startActivity(
                new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM)
                        .setData(android.net.Uri.parse("package:" + getPackageName())));
    }

    private void requestNotifications() {
        if (Build.VERSION.SDK_INT >= 33
                && !needsSettings(notificationsDenied, Manifest.permission.POST_NOTIFICATIONS)
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                        != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(
                    new String[] {Manifest.permission.POST_NOTIFICATIONS}, REQUEST_NOTIFICATIONS);
        } else {
            startActivity(
                    new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                            .putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName()));
        }
    }

    private void requestFullScreen() {
        if (Build.VERSION.SDK_INT >= 34) {
            startActivity(
                    new Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT)
                            .setData(android.net.Uri.parse("package:" + getPackageName())));
        }
    }

    private void requestBackgroundSettings() {
        startActivity(
                new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                        .setData(android.net.Uri.parse("package:" + getPackageName())));
    }

    private void requestBatteryOptimization() {
        Intent request =
                new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS)
                        .setData(android.net.Uri.parse("package:" + getPackageName()));
        try {
            startActivity(request);
        } catch (RuntimeException unavailable) {
            try {
                startActivity(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));
            } catch (RuntimeException missingSettings) {
                Toast.makeText(this, "系统没有提供电池优化设置入口。", Toast.LENGTH_LONG).show();
            }
        }
    }

    private void requestOemAutostart() {
        preferences.beginOemAutostartConfirmation(Build.MANUFACTURER);
        if (OemAutostartNavigator.open(this)) return;
        preferences.finishOemAutostartConfirmation(Build.MANUFACTURER, false);
        Toast.makeText(this, "系统没有提供可打开的自启动或电池设置入口。", Toast.LENGTH_LONG).show();
    }

    private void requestBluetooth() {
        if (needsSettings(bluetoothDenied, Manifest.permission.BLUETOOTH_CONNECT)) {
            requestBackgroundSettings();
        } else if (checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT)
                != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(
                    new String[] {Manifest.permission.BLUETOOTH_CONNECT}, REQUEST_BLUETOOTH);
        }
    }

    private boolean needsSettings(boolean denied, String permission) {
        return denied && !shouldShowRequestPermissionRationale(permission);
    }

    private void configureWindow() {
        setVolumeControlStream(AudioManager.STREAM_MUSIC);
        getWindow().setStatusBarColor(Ui.INK);
        getWindow().setNavigationBarColor(Ui.INK);
        getWindow().setNavigationBarContrastEnforced(false);
    }
}
