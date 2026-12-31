package com.hushwake.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.graphics.drawable.RippleDrawable;
import android.media.AudioManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.view.inputmethod.EditorInfo;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.NumberPicker;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import com.hushwake.app.alarm.AlarmPreviewSelection;
import com.hushwake.app.alarm.AlarmRingingService;
import com.hushwake.app.alarm.AlarmScheduler;
import com.hushwake.app.alarm.AlarmSessionStore;
import com.hushwake.app.alarm.AlarmSoundCatalog;
import com.hushwake.app.alarm.AlarmStopPolicy;
import com.hushwake.app.alarm.AlarmTimeSelection;
import com.hushwake.app.audio.PrivatePlaybackEngine;
import com.hushwake.app.data.AlarmRepository;
import com.hushwake.app.data.AppPreferences;
import com.hushwake.app.domain.Alarm;
import com.hushwake.app.reliability.OemAutostartNavigator;
import com.hushwake.app.ui.Ui;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;

public final class EditAlarmActivity extends Activity {
    public static final String EXTRA_ALARM_ID = "edit_alarm_id";

    private static final String MEDIA_NOTE = "试听和响铃使用系统媒体音量";

    private AlarmRepository repository;
    private AppPreferences preferences;
    private Alarm existing;
    private int hour;
    private int minute;
    private TextView timeValue;
    private EditText label;
    private final TextView[] weekdayChoices = new TextView[7];
    private int repeatMask;
    private TextView repeatSummary;
    private TextView previewHint;
    private TextView previewStatus;
    private TextView stopButton;
    private final List<TextView> soundChoices = new ArrayList<>();
    private String selectedSoundId = "soft_chime";
    private final Handler previewHandler = new Handler(Looper.getMainLooper());
    private PrivatePlaybackEngine previewEngine;
    private View oemAutostartWarning;
    private boolean oemConfirmationDialogVisible;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        repository = new AlarmRepository(this);
        preferences = new AppPreferences(this);
        long id = getIntent().getLongExtra(EXTRA_ALARM_ID, 0L);
        existing = id == 0L ? null : repository.find(id);
        AlarmTimeSelection suggested = AlarmTimeSelection.suggested(LocalTime.now());
        hour = existing == null ? suggested.hour() : existing.hour();
        minute = existing == null ? suggested.minute() : existing.minute();
        configureWindow();
        setContentView(buildScreen());
        bind(existing, state);
    }

    @Override
    protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putInt("hour", hour);
        state.putInt("minute", minute);
        state.putInt("repeat", repeatMask);
        state.putString("label", label.getText().toString());
        state.putString("sound", selectedSoundId);
    }

    private View buildScreen() {
        LinearLayout screen = column();
        screen.setBackgroundColor(Ui.INK);
        screen.setOnApplyWindowInsetsListener(
                (view, insets) -> {
                    android.graphics.Insets bars =
                            insets.getInsets(
                                    WindowInsets.Type.systemBars()
                                            | WindowInsets.Type.displayCutout()
                                            | WindowInsets.Type.ime());
                    int width = getWindowManager().getCurrentWindowMetrics().getBounds().width();
                    int side = Math.max(0, (width - Ui.dp(this, 640)) / 2);
                    view.setPadding(Math.max(side, bars.left), bars.top,
                            Math.max(side, bars.right), bars.bottom);
                    return insets;
                });
        ScrollView scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        screen.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        LinearLayout root = column();
        scroll.addView(root, new ScrollView.LayoutParams(-1, -2));
        root.addView(timeHeader());

        int gutter = Ui.dp(this, 20);
        LinearLayout form = column();
        form.setPadding(gutter, 0, gutter, Ui.dp(this, 14));
        root.addView(form);
        if (!preferences.oemAutostartConfirmed(Build.MANUFACTURER)) {
            oemAutostartWarning = buildOemAutostartWarning();
            form.addView(oemAutostartWarning);
        }
        addSchedule(form);
        form.addView(Ui.space(this, 12));
        addSounds(form);

        LinearLayout dock = column();
        dock.setPadding(gutter, Ui.dp(this, 10), gutter, Ui.dp(this, 14));
        Button save = Ui.button(this,
                existing != null && !existing.enabled() ? "保存并开启" : "保存闹钟", true);
        save.setOnClickListener(v -> save());
        dock.addView(save);
        screen.addView(dock);
        return screen;
    }

    private LinearLayout column() {
        LinearLayout column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        return column;
    }

    private View timeHeader() {
        LinearLayout header = column();
        int side = Ui.dp(this, 20);
        header.setPadding(side, Ui.dp(this, 4), side, Ui.dp(this, 12));
        LinearLayout toolbar = new LinearLayout(this);
        toolbar.setGravity(Gravity.CENTER_VERTICAL);
        TextView cancel = textAction("取消", Ui.PAPER);
        cancel.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        cancel.setOnClickListener(v -> finish());
        toolbar.addView(cancel, new LinearLayout.LayoutParams(0, -2, 1));
        TextView title = Ui.text(this, existing == null ? "新闹钟" : "编辑闹钟", 18, Ui.PAPER, Ui.medium());
        title.setAccessibilityHeading(true);
        title.setGravity(Gravity.CENTER);
        toolbar.addView(title, new LinearLayout.LayoutParams(0, -2, 2));
        TextView delete = textAction("删除", Ui.DANGER);
        delete.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        delete.setContentDescription("删除闹钟");
        delete.setVisibility(existing == null ? View.INVISIBLE : View.VISIBLE);
        delete.setOnClickListener(v -> confirmDelete());
        toolbar.addView(delete, new LinearLayout.LayoutParams(0, -2, 1));
        header.addView(toolbar);

        LinearLayout time = column();
        time.setPadding(0, Ui.dp(this, 18), 0, Ui.dp(this, 8));
        time.addView(Ui.text(this, "唤醒时间", 14, Ui.PAPER, Ui.medium()));
        timeValue = Ui.text(this, "", 64, Ui.PAPER, Ui.display());
        timeValue.setIncludeFontPadding(false);
        timeValue.setLetterSpacing(-.035f);
        timeValue.setFontFeatureSettings("tnum");
        timeValue.setMaxLines(1);
        timeValue.setAutoSizeTextTypeUniformWithConfiguration(
                32, 68, 1, TypedValue.COMPLEX_UNIT_DIP);
        time.addView(timeValue, new LinearLayout.LayoutParams(-1, Ui.dp(this, 84)));
        TextView change = Ui.text(this, "调整时间", 14, Ui.ACID, Ui.medium());
        change.setCompoundDrawablesRelativeWithIntrinsicBounds(0, 0, R.drawable.ic_edit_time, 0);
        change.setCompoundDrawableTintList(ColorStateList.valueOf(Ui.ACID));
        change.setCompoundDrawablePadding(Ui.dp(this, 5));
        change.setPadding(Ui.dp(this, 12), Ui.dp(this, 7), Ui.dp(this, 12), Ui.dp(this, 7));
        change.setBackground(Ui.round(this, 0xAD141827, 24, 0x52FFD3A0));
        time.addView(change, new LinearLayout.LayoutParams(-2, -2));
        time.setBackground(new RippleDrawable(
                ColorStateList.valueOf(0x17FFD3A0), null, Ui.round(this, Ui.PAPER, 24, Ui.PAPER)));
        time.setOnClickListener(v -> showTimePicker());
        header.addView(time);
        return Ui.landscape(this, R.drawable.wake_dawn, header, 248, 0);
    }

    private TextView textAction(String value, int color) {
        TextView action = Ui.text(this, value, 15, color, Ui.medium());
        action.setMinHeight(Ui.dp(this, 48));
        action.setMinWidth(Ui.dp(this, 48));
        action.setGravity(Gravity.CENTER);
        action.setBackground(new RippleDrawable(
                ColorStateList.valueOf(0x22FFFFFF), null, Ui.round(this, Ui.PAPER, 14, Ui.PAPER)));
        return action;
    }

    private void addSchedule(LinearLayout form) {
        LinearLayout field = new LinearLayout(this);
        field.setGravity(Gravity.CENTER_VERTICAL);
        field.setBackground(Ui.round(this, Ui.PANEL, 16, Ui.LINE));
        field.setPadding(Ui.dp(this, 16), 0, Ui.dp(this, 16), 0);
        TextView caption = Ui.text(this, "标签", 15, Ui.PAPER, Ui.medium());
        caption.setCompoundDrawablesRelativeWithIntrinsicBounds(R.drawable.ic_edit_tag, 0, 0, 0);
        caption.setCompoundDrawableTintList(ColorStateList.valueOf(Ui.MUTED));
        caption.setCompoundDrawablePadding(Ui.dp(this, 10));
        field.addView(caption);
        label = new EditText(this);
        label.setId(View.generateViewId());
        caption.setLabelFor(label.getId());
        label.setHint("选填");
        label.setHintTextColor(Ui.MUTED);
        label.setTextColor(Ui.PAPER);
        label.setTextSize(15);
        label.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        label.setSingleLine(true);
        label.setImeOptions(EditorInfo.IME_ACTION_DONE);
        label.setBackground(null);
        label.setMinHeight(Ui.dp(this, 54));
        label.setPadding(Ui.dp(this, 12), Ui.dp(this, 8), 0, Ui.dp(this, 8));
        field.addView(label, new LinearLayout.LayoutParams(0, -2, 1));
        form.addView(field);

        LinearLayout heading = new LinearLayout(this);
        heading.setPadding(0, Ui.dp(this, 22), 0, Ui.dp(this, 12));
        heading.setGravity(Gravity.CENTER_VERTICAL);
        TextView repeat = Ui.text(this, "重复", 16, Ui.PAPER, Ui.medium());
        repeat.setAccessibilityHeading(true);
        heading.addView(repeat);
        repeatSummary = Ui.text(this, "", 13, Ui.MUTED, Typeface.DEFAULT);
        repeatSummary.setGravity(Gravity.END);
        repeatSummary.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        heading.addView(repeatSummary, new LinearLayout.LayoutParams(0, -2, 1));
        form.addView(heading);

        Configuration config = getResources().getConfiguration();
        int perRow = config.screenWidthDp >= 340 && config.fontScale <= 1.5f ? 7 : 4;
        LinearLayout days = null;
        for (int i = 0; i < weekdayChoices.length; i++) {
            if (i % perRow == 0) {
                days = new LinearLayout(this);
                days.setBaselineAligned(false);
                days.setWeightSum(perRow);
                if (i > 0) days.setPadding(0, Ui.dp(this, 8), 0, 0);
                form.addView(days);
            }
            String name = "一二三四五六日".substring(i, i + 1);
            TextView choice = Ui.choice(this, name, false);
            choice.setPadding(0, Ui.dp(this, 7), 0, Ui.dp(this, 7));
            choice.setMinHeight(Ui.dp(this, 48));
            choice.setTextSize(15);
            choice.setContentDescription("周" + name);
            int dayIndex = i;
            choice.setOnClickListener(v -> toggleWeekday(dayIndex));
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, -2, 1);
            if (i % perRow != 0) params.leftMargin = Ui.dp(this, 6);
            days.addView(choice, params);
            weekdayChoices[i] = choice;
        }
    }

    private void addSounds(LinearLayout form) {
        LinearLayout heading = new LinearLayout(this);
        heading.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = Ui.text(this, "铃声", 16, Ui.PAPER, Ui.medium());
        title.setAccessibilityHeading(true);
        heading.addView(title, new LinearLayout.LayoutParams(0, -2, 1));
        previewHint = Ui.text(this, "点选试听 5 秒", 13, Ui.MUTED, Typeface.DEFAULT);
        previewHint.setGravity(Gravity.CENTER_VERTICAL);
        previewHint.setMinHeight(Ui.dp(this, 48));
        heading.addView(previewHint);
        stopButton = textAction("停止试听", Ui.ACID);
        stopButton.setOnClickListener(v -> stopPreview());
        stopButton.setVisibility(View.GONE);
        heading.addView(stopButton);
        form.addView(heading);

        List<AlarmSoundCatalog.Item> items = AlarmSoundCatalog.all();
        Configuration config = getResources().getConfiguration();
        // Leave room for both the illustrated sound and the action at large font sizes.
        int columns = config.screenWidthDp >= 224 + 120 * config.fontScale ? 2 : 1;
        for (int i = 0; i < items.size(); i += columns) {
            LinearLayout row = new LinearLayout(this);
            row.setBaselineAligned(false);
            if (i > 0) row.setPadding(0, Ui.dp(this, 10), 0, 0);
            for (int j = 0; j < columns && i + j < items.size(); j++) {
                AlarmSoundCatalog.Item item = items.get(i + j);
                TextView sound = Ui.text(this, item.label(), 15, Ui.PAPER, Ui.medium());
                sound.setMinHeight(Ui.dp(this, 62));
                sound.setGravity(Gravity.CENTER_VERTICAL);
                sound.setPadding(Ui.dp(this, 10), Ui.dp(this, 8), Ui.dp(this, 10), Ui.dp(this, 8));
                sound.setCompoundDrawablePadding(Ui.dp(this, 7));
                sound.setContentDescription(item.label() + "，" + item.note() + "，选择并试听");
                sound.setOnClickListener(v -> selectSound(item.id(), true));
                LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, -2, 1);
                if (j > 0) params.leftMargin = Ui.dp(this, 10);
                row.addView(sound, params);
                soundChoices.add(sound);
            }
            form.addView(row);
        }
        previewStatus = Ui.text(this, MEDIA_NOTE, 13, Ui.MUTED, Typeface.DEFAULT);
        previewStatus.setPadding(0, Ui.dp(this, 16), 0, 0);
        previewStatus.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        form.addView(previewStatus);
    }

    private View buildOemAutostartWarning() {
        LinearLayout warning = new LinearLayout(this);
        warning.setGravity(Gravity.CENTER_VERTICAL);
        warning.setPadding(Ui.dp(this, 14), Ui.dp(this, 12), Ui.dp(this, 14), Ui.dp(this, 12));
        warning.setBackground(Ui.round(this, Ui.ACID_SOFT, 16, Color.TRANSPARENT));
        LinearLayout copy = column();
        copy.addView(Ui.text(this, "自启动待确认", 14, Ui.ACID, Ui.medium()));
        TextView detail = Ui.text(this, "未开启时，后台闹钟可能不响", 13, Ui.PAPER, Typeface.DEFAULT);
        detail.setPadding(0, Ui.dp(this, 4), 0, 0);
        copy.addView(detail);
        warning.addView(copy, new LinearLayout.LayoutParams(0, -2, 1));
        TextView action = Ui.text(this, "去设置", 14, Ui.ACID, Ui.medium());
        action.setPadding(Ui.dp(this, 8), 0, 0, 0);
        warning.addView(action);
        warning.setOnClickListener(v -> requestOemAutostart());
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.bottomMargin = Ui.dp(this, 14);
        warning.setLayoutParams(params);
        return warning;
    }

    private void bind(Alarm alarm, Bundle state) {
        Alarm source = alarm == null ? Alarm.newDefault(hour, minute, System.currentTimeMillis()) : alarm;
        if (state != null) {
            hour = state.getInt("hour", hour);
            minute = state.getInt("minute", minute);
        }
        updateTime();
        label.setText(state == null ? source.label() : state.getString("label", source.label()));
        repeatMask = state == null ? source.repeatMask() : state.getInt("repeat", source.repeatMask());
        updateWeekdayChoices();
        selectSound(state == null ? source.soundId() : state.getString("sound", source.soundId()), false);
    }

    private void save() {
        String alarmLabel = label.getText().toString().trim();
        if (alarmLabel.codePointCount(0, alarmLabel.length()) > 30) {
            label.requestFocus();
            label.setError("标签最多 30 个字符");
            return;
        }
        long now = System.currentTimeMillis();
        Alarm alarm =
                Alarm.savedFromEditor(
                        existing,
                        hour,
                        minute,
                        repeatMask,
                        alarmLabel,
                        selectedSoundId,
                        now);
        Alarm saved = repository.save(alarm);
        AlarmScheduler scheduler = new AlarmScheduler(this);
        scheduler.cancel(saved.id());
        AlarmScheduler.ScheduleResult result = scheduler.schedule(saved);
        preferences.setLastScheduleIssue(
                result.result() == AlarmScheduler.Result.SCHEDULED
                                || result.result() == AlarmScheduler.Result.DISABLED
                        ? ""
                        : result.detail());
        String message = switch (result.result()) {
            case SCHEDULED -> "闹钟已开启";
            case FAILED -> "闹钟已保存，未能安排响铃";
            default -> result.detail();
        };
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
        setResult(RESULT_OK);
        finish();
    }

    @Override
    protected void onResume() {
        super.onResume();
        showPendingOemAutostartConfirmation();
    }

    private void requestOemAutostart() {
        preferences.beginOemAutostartConfirmation(Build.MANUFACTURER);
        if (OemAutostartNavigator.open(this)) return;
        preferences.finishOemAutostartConfirmation(Build.MANUFACTURER, false);
        Toast.makeText(this, "请在系统设置中检查自启动或电池选项", Toast.LENGTH_LONG).show();
    }

    private void showPendingOemAutostartConfirmation() {
        if (oemConfirmationDialogVisible
                || preferences == null
                || !preferences.oemAutostartConfirmationPending(Build.MANUFACTURER)) {
            return;
        }
        oemConfirmationDialogVisible = true;
        Ui.showAutostartConfirmation(
                this,
                () -> {
                    oemConfirmationDialogVisible = false;
                    preferences.finishOemAutostartConfirmation(Build.MANUFACTURER, true);
                    if (oemAutostartWarning != null) {
                        oemAutostartWarning.setVisibility(View.GONE);
                    }
                },
                () -> {
                    oemConfirmationDialogVisible = false;
                    preferences.finishOemAutostartConfirmation(Build.MANUFACTURER, false);
                });
    }

    private void confirmDelete() {
        stopPreview();
        AlertDialog dialog =
                new AlertDialog.Builder(this)
                        .setTitle("删除这个闹钟？")
                        .setMessage("删除后不再提醒，正在响铃时会立即停止。")
                        .setPositiveButton(
                                "删除",
                                (d, w) -> {
                                    new AlarmScheduler(this).cancel(existing.id());
                                    stopIfRinging(existing.id());
                                    repository.delete(existing.id());
                                    setResult(RESULT_OK);
                                    finish();
                                })
                        .setNegativeButton("取消", null)
                        .show();
        Ui.styleDialog(dialog);
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setTextColor(Ui.DANGER);
    }

    private void stopIfRinging(long alarmId) {
        AlarmSessionStore.Snapshot active = new AlarmSessionStore(this).load();
        if (!AlarmStopPolicy.shouldStop(
                alarmId, false, active.alarmId(), active.state())) return;
        startService(
                new Intent(this, AlarmRingingService.class)
                        .setAction(AlarmRingingService.ACTION_STOP)
                        .putExtra(AlarmRingingService.EXTRA_STOP_ALARM_ID, alarmId));
    }

    private void updateTime() {
        timeValue.setText(AlarmTimeSelection.of(hour, minute).display());
    }

    private void showTimePicker() {
        stopPreview();
        LinearLayout content = column();
        content.setPadding(Ui.dp(this, 16), Ui.dp(this, 14), Ui.dp(this, 16), Ui.dp(this, 8));
        NumberPicker hours = timeWheel(23, hour, "小时");
        NumberPicker minutes = timeWheel(59, minute, "分钟");
        LinearLayout wheels = new LinearLayout(this);
        wheels.setGravity(Gravity.CENTER);
        wheels.setBackground(Ui.round(this, Ui.INK, 20, Ui.LINE));
        wheels.addView(hours, new LinearLayout.LayoutParams(0, Ui.dp(this, 154), 1));
        TextView colon = Ui.text(this, ":", 32, Ui.ACID, Ui.display());
        colon.setGravity(Gravity.CENTER);
        colon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        wheels.addView(colon, new LinearLayout.LayoutParams(Ui.dp(this, 32), -1));
        wheels.addView(minutes, new LinearLayout.LayoutParams(0, Ui.dp(this, 154), 1));
        content.addView(wheels);
        content.addView(Ui.space(this, 16));

        LinearLayout shortcuts = new LinearLayout(this);
        shortcuts.setBaselineAligned(false);
        Configuration config = getResources().getConfiguration();
        boolean stack = config.fontScale > 1.3f || config.screenWidthDp < 320;
        shortcuts.setOrientation(stack ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL);
        int[] offsets = {15, 30, 60};
        String[] labels = {"15 分钟后", "30 分钟后", "1 小时后"};
        for (int i = 0; i < offsets.length; i++) {
            TextView choice = Ui.choice(this, labels[i], false);
            choice.setBackground(Ui.surface(this, Ui.RAISED, 24));
            choice.setMinHeight(Ui.dp(this, 48));
            choice.setPadding(Ui.dp(this, 2), Ui.dp(this, 6), Ui.dp(this, 2), Ui.dp(this, 6));
            int offset = offsets[i];
            choice.setOnClickListener(
                    v -> {
                        AlarmTimeSelection quick = AlarmTimeSelection.after(LocalTime.now(), offset);
                        hours.setValue(quick.hour());
                        minutes.setValue(quick.minute());
                    });
            LinearLayout.LayoutParams params =
                    stack ? new LinearLayout.LayoutParams(-1, -2) : new LinearLayout.LayoutParams(0, -2, 1);
            if (i > 0) {
                if (stack) params.topMargin = Ui.dp(this, 6);
                else params.leftMargin = Ui.dp(this, 6);
            }
            shortcuts.addView(choice, params);
        }
        content.addView(shortcuts);

        ScrollView scroll = new ScrollView(this);
        scroll.addView(content);
        AlertDialog dialog =
                new AlertDialog.Builder(this)
                        .setTitle("设置唤醒时间")
                        .setView(scroll)
                        .setNegativeButton("取消", null)
                        .setPositiveButton(
                                "完成",
                                (ignored, which) -> {
                                    hour = hours.getValue();
                                    minute = minutes.getValue();
                                    updateTime();
                                })
                        .show();
        Ui.styleDialog(dialog);
    }

    private NumberPicker timeWheel(int max, int value, String name) {
        NumberPicker picker = new NumberPicker(this);
        picker.setMinValue(0);
        picker.setMaxValue(max);
        picker.setValue(value);
        picker.setWrapSelectorWheel(true);
        picker.setDescendantFocusability(NumberPicker.FOCUS_BLOCK_DESCENDANTS);
        picker.setContentDescription(name);
        picker.setTextColor(Ui.PAPER);
        float size = TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_SP, 24, getResources().getDisplayMetrics());
        picker.setTextSize(Math.min(size, Ui.dp(this, 34)));
        String[] displayed = new String[max + 1];
        for (int i = 0; i < displayed.length; i++) {
            displayed[i] = String.format(java.util.Locale.ROOT, "%02d", i);
        }
        picker.setDisplayedValues(displayed);
        picker.setSelectionDividerHeight(Ui.dp(this, 1));
        return picker;
    }

    private record SoundMark(int icon, int tint) {}

    private Drawable soundMark(String soundId) {
        SoundMark mark = switch (soundId) {
            case "bright_chime" -> new SoundMark(R.drawable.ic_edit_bell, 0xFFBCD5FF);
            case "horizon" -> new SoundMark(R.drawable.ic_edit_wind, Ui.WARM);
            case "deep_bell" -> new SoundMark(R.drawable.ic_edit_pulse, 0xFFC4B8FD);
            case "wind_chimes" -> new SoundMark(R.drawable.ic_edit_sparkles, 0xFFFFBEB0);
            case "morning_birds" -> new SoundMark(R.drawable.ic_edit_bird, 0xFFBDDCB2);
            default -> new SoundMark(R.drawable.ic_edit_dawn, Ui.ACID);
        };
        GradientDrawable halo = new GradientDrawable();
        halo.setShape(GradientDrawable.OVAL);
        halo.setColor(Color.argb(26, Color.red(mark.tint()), Color.green(mark.tint()), Color.blue(mark.tint())));
        Drawable icon = getDrawable(mark.icon()).mutate();
        icon.setTint(mark.tint());
        LayerDrawable badge = new LayerDrawable(new Drawable[]{halo, icon});
        int inset = Ui.dp(this, 7);
        badge.setLayerInset(1, inset, inset, inset, inset);
        badge.setBounds(0, 0, Ui.dp(this, 34), Ui.dp(this, 34));
        return badge;
    }

    private void selectSound(String soundId, boolean userInitiated) {
        AlarmPreviewSelection.Decision decision =
                AlarmPreviewSelection.select(selectedSoundId, soundId, userInitiated);
        selectedSoundId = decision.soundId();
        List<AlarmSoundCatalog.Item> items = AlarmSoundCatalog.all();
        for (int i = 0; i < items.size(); i++) {
            boolean selected = items.get(i).id().equals(selectedSoundId);
            TextView choice = soundChoices.get(i);
            choice.setSelected(selected);
            Drawable action = getDrawable(selected ? R.drawable.ic_check : R.drawable.ic_play).mutate();
            action.setBounds(0, 0, Ui.dp(this, 17), Ui.dp(this, 17));
            action.setTint(selected ? Ui.ACID : Ui.MUTED);
            choice.setCompoundDrawablesRelative(soundMark(items.get(i).id()), null, action, null);
            choice.setTextColor(selected ? Ui.ACID : Ui.PAPER);
            choice.setBackground(
                    new RippleDrawable(
                            ColorStateList.valueOf(0x21FFFFFF),
                            Ui.round(this, selected ? Ui.ACID_SOFT : Ui.PANEL, 16,
                                    selected ? Ui.ACID : Color.TRANSPARENT),
                            null));
        }
        if (decision.previewNow()) startPreview();
    }

    private void toggleWeekday(int index) {
        repeatMask ^= Alarm.weekdayBit(index + 1);
        updateWeekdayChoices();
    }

    private void updateWeekdayChoices() {
        for (int i = 0; i < weekdayChoices.length; i++) {
            boolean checked = (repeatMask & Alarm.weekdayBit(i + 1)) != 0;
            weekdayChoices[i].setSelected(checked);
            weekdayChoices[i].setTextColor(checked ? Ui.INK : Ui.PAPER);
            weekdayChoices[i].setBackground(new RippleDrawable(
                    ColorStateList.valueOf(checked ? 0x300D1120 : 0x26FFFFFF),
                    Ui.round(this, checked ? Ui.ACID : Ui.PANEL, 28, checked ? Ui.ACID : Ui.LINE),
                    null));
        }
        repeatSummary.setTextColor(repeatMask == 0 ? Ui.MUTED : Ui.ACID);
        repeatSummary.setText(switch (repeatMask) {
            case 0 -> "仅一次";
            case 31 -> "周一至周五";
            case 96 -> "周末";
            case 127 -> "每天";
            default -> "每周 " + Integer.bitCount(repeatMask) + " 天";
        });
    }

    @Override
    protected void onStop() {
        super.onStop();
        stopPreview();
    }

    private void startPreview() {
        stopPreview();
        showPreviewControls(true);
        previewEngine =
                new PrivatePlaybackEngine(
                        this,
                        new PrivatePlaybackEngine.Config(
                                PrivatePlaybackEngine.Purpose.ALARM,
                                selectedSoundId,
                                35,
                                0),
                        (state, detail, verification, muteLatencyMs) -> {
                            switch (state) {
                                case PREPARING_SILENT, VERIFYING_ROUTE ->
                                        previewStatus.setText("正在检查声音输出…");
                                case AUDIBLE ->
                                        previewStatus.setText(getString(R.string.preview_playing,
                                                AlarmSoundCatalog.find(selectedSoundId).label()));
                                case BLOCKED -> {
                                    showPreviewControls(false);
                                    String reason = Ui.detail(detail);
                                    previewStatus.setTextColor(Ui.DANGER);
                                    previewStatus.setText(getString(R.string.preview_blocked, reason));
                                    Toast.makeText(this, reason, Toast.LENGTH_LONG).show();
                                }
                                default -> { }
                            }
                        });
        previewEngine.start();
        previewHandler.postDelayed(this::stopPreview, 5_000L);
    }

    private void showPreviewControls(boolean active) {
        previewHint.setVisibility(active ? View.GONE : View.VISIBLE);
        stopButton.setVisibility(active ? View.VISIBLE : View.GONE);
        previewStatus.setTextColor(Ui.MUTED);
        previewStatus.setText(MEDIA_NOTE);
    }

    private void stopPreview() {
        previewHandler.removeCallbacksAndMessages(null);
        PrivatePlaybackEngine current = previewEngine;
        previewEngine = null;
        if (current != null) {
            // Leave the reason visible after a blocked preview, even when its timer expires.
            if (current.state() != PrivatePlaybackEngine.State.BLOCKED) showPreviewControls(false);
            current.release();
        }
    }

    private void configureWindow() {
        setVolumeControlStream(AudioManager.STREAM_MUSIC);
        getWindow().setDecorFitsSystemWindows(false);
        getWindow().setStatusBarColor(Ui.INK);
        getWindow().setNavigationBarColor(Ui.INK);
        getWindow().setNavigationBarContrastEnforced(false);
    }
}
