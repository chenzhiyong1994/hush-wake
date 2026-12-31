package com.hushwake.app;

import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.TextView;
import com.hushwake.app.alarm.AlarmHomeLayoutPolicy;
import com.hushwake.app.alarm.AlarmSessionStore;
import com.hushwake.app.alarm.AlarmSoundCatalog;
import com.hushwake.app.domain.Alarm;
import com.hushwake.app.ui.DawnDial;
import com.hushwake.app.ui.Ui;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

/** The next alarm has a single home, even when a one-time occurrence is already ringing. */
final class AlarmPage {
    private final HomeActivity host;
    private final Handler timer;

    AlarmPage(HomeActivity host, Handler timer) {
        this.host = host;
        this.timer = timer;
    }

    void populate(LinearLayout root, List<Alarm> alarms, AlarmSessionStore.Snapshot active) {
        AlarmHomeLayoutPolicy.Layout layout = AlarmHomeLayoutPolicy.arrange(
                alarms, active.alarmId(), active.state(), Instant.now(), ZoneId.systemDefault());
        // Expand a single scenic header into spare viewport height. Never push a list or
        // a warning off screen just to grow the artwork.
        boolean expand = layout.others().isEmpty() && !layout.focusRinging()
                && host.getResources().getConfiguration().screenHeightDp <= 1024;
        root.setWeightSum(1f);
        root.addView(heading(layout, active), new LinearLayout.LayoutParams(-1, -2, expand ? .65f : 0));
        root.addView(Ui.space(host, 6));
        host.addOutputWarning(root);
        host.addAlarmWarning(root);

        LinearLayout list = column();
        list.setPadding(dp(20), dp(22), dp(20), 0);
        root.addView(list);
        if (layout.others().isEmpty()) {
            LinearLayout action = new LinearLayout(host) {
                @Override public CharSequence getAccessibilityClassName() {
                    return Button.class.getName();
                }
            };
            action.setGravity(Gravity.CENTER);
            action.setBackground(Ui.surface(host, Ui.ACID, 32));
            TextView add = Ui.text(host, "添加闹钟", 17, Ui.INK, Ui.medium());
            add.setCompoundDrawablesRelativeWithIntrinsicBounds(R.drawable.ic_plus, 0, 0, 0);
            add.setCompoundDrawableTintList(ColorStateList.valueOf(Ui.INK));
            add.setCompoundDrawablePadding(dp(6));
            add.setPadding(0, dp(15), 0, dp(15));
            action.addView(add, new LinearLayout.LayoutParams(-2, -2));
            action.setOnClickListener(v -> create());
            list.addView(action);
            return;
        }

        LinearLayout bar = row();
        TextView title = Ui.text(host, layout.focus() == null ? "我的闹钟" : "其他闹钟",
                19, Ui.PAPER, Ui.medium());
        title.setAccessibilityHeading(true);
        bar.addView(title, share());
        TextView add = Ui.text(host, "添加闹钟", 14, Ui.ACID, Ui.medium());
        add.setCompoundDrawablesRelativeWithIntrinsicBounds(R.drawable.ic_plus, 0, 0, 0);
        add.setCompoundDrawableTintList(ColorStateList.valueOf(Ui.ACID));
        add.setCompoundDrawablePadding(dp(3));
        add.setGravity(Gravity.CENTER);
        add.setMinHeight(dp(48));
        add.setOnClickListener(v -> create());
        bar.addView(add, new LinearLayout.LayoutParams(-2, -2));
        list.addView(bar);
        LinearLayout group = Ui.card(host, Ui.PANEL);
        group.setPadding(dp(18), 0, dp(18), 0);
        for (Alarm alarm : layout.others()) {
            if (group.getChildCount() > 0) group.addView(Ui.divider(host));
            group.addView(alarmRow(alarm));
        }
        list.addView(Ui.space(host, 8));
        list.addView(group);
    }

    private View heading(AlarmHomeLayoutPolicy.Layout layout, AlarmSessionStore.Snapshot active) {
        Alarm alarm = layout.focus();
        boolean ringing = layout.focusRinging();
        boolean empty = alarm == null;
        int screenHeight = host.getResources().getConfiguration().screenHeightDp;
        float portion = empty ? (layout.others().isEmpty() ? .61f : .44f)
                : ringing ? .37f : layout.others().isEmpty() ? .48f : .42f;
        int height = Math.min(empty ? 552 : 456, Math.max(280, Math.round(screenHeight * portion)));
        LinearLayout scene = column();
        scene.setPadding(dp(20), dp(8), dp(20), dp(12));
        scene.addView(host.outputBanner());
        FrameLayout panorama = Ui.landscape(host, R.drawable.wake_dawn, scene, height, 0);
        panorama.addView(new DawnDial(host), 0, new FrameLayout.LayoutParams(-1, -1));
        scene.addView(Ui.space(host, 12), new LinearLayout.LayoutParams(-1, dp(12), 1));
        if (empty) {
            TextView title = Ui.text(host, layout.others().isEmpty()
                    ? "还没有闹钟" : "闹钟已关闭", 30, Ui.PAPER, Ui.medium());
            title.setAccessibilityHeading(true);
            title.setShadowLayer(dp(6), 0, dp(1), 0x88000000);
            scene.addView(title);
            scene.addView(Ui.space(host, 92), new LinearLayout.LayoutParams(-1, dp(92), 1));
            return panorama;
        }

        Instant target = layout.focusAt();
        ZoneId zone = ZoneId.systemDefault();
        String time = DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT).format(target.atZone(zone));
        String heading = ringing ? activeTitle(active) : !host.scheduleReady() ? "计划时间"
                : alarm.isSnoozed() ? "稍后提醒" : "下一次响铃";
        TextView caption = Ui.text(host, heading, 16, Ui.ACID, Ui.medium());
        caption.setAccessibilityHeading(true);
        caption.setCompoundDrawablesRelativeWithIntrinsicBounds(R.drawable.ic_daybreak, 0, 0, 0);
        caption.setCompoundDrawablePadding(dp(7));
        caption.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout main = column();
        main.addView(caption);
        TextView digits = clock(time, 92);
        main.addView(digits, new LinearLayout.LayoutParams(-1, dp(108)));
        String date = DateTimeFormatter.ofPattern("M月d日 E", Locale.SIMPLIFIED_CHINESE)
                .format(target.atZone(zone));
        TextView when = Ui.text(host, date, 15, Ui.PAPER, Ui.medium());
        when.setShadowLayer(dp(6), 0, dp(1), 0xDD070A10);
        main.addView(when);
        if (!ringing && host.scheduleReady()) updateCountdown(when, target, date);
        main.setOnClickListener(v -> edit(alarm));
        LinearLayout focus = row();
        focus.setWeightSum(1f);
        focus.addView(main, new LinearLayout.LayoutParams(0, -2, .72f));
        scene.addView(focus);
        scene.addView(Ui.space(host, 96), new LinearLayout.LayoutParams(-1, dp(96), 1));

        LinearLayout column = column();
        column.addView(panorama, new LinearLayout.LayoutParams(-1, -2, 1));
        LinearLayout panel = Ui.card(host, Ui.PANEL);
        GradientDrawable surface = Ui.round(host, Ui.PANEL, 26, 0x35FFE4CB);
        surface.setOrientation(GradientDrawable.Orientation.TL_BR);
        surface.setColors(new int[] {0xF02E2D40, 0xF21E253B, 0xF0151B2D});
        panel.setBackground(surface);
        panel.setPadding(dp(16), dp(14), dp(16), dp(14));
        panel.addView(focusRow(alarm, time));
        if (ringing) {
            TextView status = Ui.text(host, Ui.detail(active.detail()), 14,
                    "BLOCKED".equals(active.state()) ? Ui.DANGER : Ui.PAPER, Ui.medium());
            status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
            panel.addView(status);
            Button stop = Ui.button(host, "停止响铃", true);
            stop.setOnClickListener(v -> host.stopIfRinging(alarm.id()));
            Ui.marginTop(stop, 14);
            panel.addView(stop);
        } else {
            panel.addView(Ui.space(host, 12));
            panel.addView(Ui.divider(host));
            panel.addView(Ui.space(host, 14));
            LinearLayout calendar = row();
            calendar.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
            showWeek(calendar, alarm, target.atZone(zone).toLocalDate());
            panel.addView(calendar);
        }
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.setMargins(dp(20), -dp(76), dp(20), 0);
        column.addView(panel, params);
        return column;
    }

    private LinearLayout focusRow(Alarm alarm, String time) {
        LinearLayout line = row();
        LinearLayout edit = row();
        edit.setBackground(Ui.surface(host, 0, 20));
        ImageView bell = new ImageView(host);
        bell.setImageResource(R.drawable.ic_nav_alarm);
        bell.setImageTintList(ColorStateList.valueOf(Ui.ACID));
        bell.setBackground(Ui.round(host, 0x19FFD3A0, 24, 0x28FFD3A0));
        bell.setScaleType(ImageView.ScaleType.CENTER);
        edit.addView(bell, new LinearLayout.LayoutParams(dp(46), dp(46)));
        LinearLayout copy = column();
        copy.setPadding(dp(12), 0, dp(8), 0);
        String sound = AlarmSoundCatalog.find(alarm.soundId()).label();
        String label = alarm.label().isBlank() ? sound : alarm.label();
        String subtitle = repeatSummary(alarm.repeatMask()) + (alarm.label().isBlank() ? "" : " · " + sound);
        TextView title = Ui.text(host, label, 17, Ui.PAPER, Ui.medium());
        title.setMaxLines(2);
        title.setEllipsize(TextUtils.TruncateAt.END);
        title.setCompoundDrawablesRelativeWithIntrinsicBounds(0, 0, R.drawable.ic_chevron, 0);
        title.setCompoundDrawableTintList(ColorStateList.valueOf(Ui.MUTED));
        title.setCompoundDrawablePadding(dp(4));
        copy.addView(title, new LinearLayout.LayoutParams(-2, -2));
        copy.addView(Ui.space(host, 4));
        copy.addView(Ui.text(host, subtitle, 13, Ui.MUTED, Typeface.DEFAULT));
        edit.addView(copy, share());
        edit.setMinimumHeight(dp(52));
        edit.setOnClickListener(v -> edit(alarm));
        line.addView(edit, share());
        line.addView(toggle(alarm, time, true));
        return line;
    }

    // Read-only overview. The accessible date and repeat rule are already present above.
    private void showWeek(LinearLayout calendar, Alarm alarm, LocalDate nextDate) {
        ZoneId zone = ZoneId.systemDefault();
        LocalDate today = LocalDate.now(zone);
        calendar.removeAllViews();
        for (AlarmHomeLayoutPolicy.Day day : AlarmHomeLayoutPolicy.week(alarm, today, nextDate)) {
            LinearLayout cell = column();
            cell.setGravity(Gravity.CENTER);
            cell.setPadding(0, dp(8), 0, dp(8));
            if (day.next()) cell.setBackground(Ui.round(host, Ui.ACID, 18, 0));
            int tint = day.next() ? Ui.INK : day.repeats() ? Ui.ACID : Ui.MUTED;
            String week = String.valueOf("一二三四五六日".charAt(day.date().getDayOfWeek().getValue() - 1));
            cell.addView(calendarText(week, 12, tint));
            cell.addView(Ui.space(host, 5));
            cell.addView(calendarText(String.valueOf(day.date().getDayOfMonth()), 18, tint));
            cell.addView(Ui.space(host, 5));
            View dot = new View(host);
            if (day.next() || day.repeats()) dot.setBackground(Ui.round(host, tint, 2, 0));
            cell.addView(dot, new LinearLayout.LayoutParams(dp(4), dp(4)));
            LinearLayout.LayoutParams params = share();
            params.setMargins(dp(1), 0, dp(1), 0);
            calendar.addView(cell, params);
        }
        long midnight = today.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli();
        timer.postDelayed(() -> showWeek(calendar, alarm, nextDate), Math.max(1000, midnight - System.currentTimeMillis()));
    }

    private TextView calendarText(String text, int size, int color) {
        TextView view = Ui.text(host, text, size, color, Ui.medium());
        view.setGravity(Gravity.CENTER);
        view.setMaxLines(1);
        view.setAutoSizeTextTypeUniformWithConfiguration(10, size, 1, TypedValue.COMPLEX_UNIT_DIP);
        return view;
    }

    private static String activeTitle(AlarmSessionStore.Snapshot active) {
        return switch (active.state()) {
            case "AUDIBLE" -> "正在响铃";
            case "BLOCKED" -> active.detail().contains("稍后提醒") ? "稍后提醒失败" : "响铃已阻断";
            default -> "正在确认输出";
        };
    }

    private View alarmRow(Alarm alarm) {
        String time = String.format(Locale.ROOT, "%02d:%02d", alarm.hour(), alarm.minute());
        LinearLayout row = row();
        LinearLayout copy = column();
        copy.setPadding(0, dp(15), dp(10), dp(15));
        TextView digits = clock(time, 36);
        digits.setTextColor(alarm.enabled() ? Ui.PAPER : Ui.MUTED);
        copy.addView(digits, new LinearLayout.LayoutParams(-1, dp(44)));
        TextView label = Ui.text(host, description(alarm), 14, Ui.MUTED, Typeface.DEFAULT);
        label.setPadding(0, dp(4), 0, 0);
        label.setMaxLines(2);
        label.setEllipsize(TextUtils.TruncateAt.END);
        copy.addView(label);
        copy.setOnClickListener(v -> edit(alarm));
        row.addView(copy, share());
        row.addView(toggle(alarm, time, alarm.enabled()));
        return row;
    }

    private TextView clock(String time, int max) {
        TextView view = Ui.text(host, time, max, Ui.PAPER, Ui.display());
        view.setFontFeatureSettings("tnum");
        if (max > 48) view.setShadowLayer(dp(8), 0, dp(1), 0x77090C18);
        view.setLetterSpacing(-.035f);
        view.setMaxLines(1);
        view.setAutoSizeTextTypeUniformWithConfiguration(24, max, 1, TypedValue.COMPLEX_UNIT_DIP);
        view.setGravity(Gravity.CENTER_VERTICAL);
        return view;
    }

    private Switch toggle(Alarm alarm, String time, boolean checked) {
        Switch toggle = new Switch(host);
        toggle.setContentDescription(time + " " + alarm.label() + " 闹钟");
        toggle.setChecked(checked);
        Ui.styleSwitch(host, toggle);
        toggle.setOnCheckedChangeListener((button, enabled) -> host.setAlarmEnabled(alarm, enabled));
        return toggle;
    }

    private void updateCountdown(TextView view, Instant target, String date) {
        Runnable tick = new Runnable() {
            @Override public void run() {
                long millis = Duration.between(Instant.now(), target).toMillis();
                view.setText(host.getString(R.string.next_alarm_detail, date, countdown(millis)));
                if (millis > 0) timer.postDelayed(this, Math.max(1000L, (millis - 1) % 60000L + 1));
            }
        };
        tick.run();
    }

    static String countdown(long millis) {
        if (millis <= 0) return "已到时间";
        if (millis < 60_000L) return "不到 1 分钟";
        long minutes = (millis + 59_999L) / 60_000L;
        long hours = minutes / 60;
        if (hours >= 24) return (minutes % 60 == 0 ? "" : "约 ") + hours / 24 + " 天"
                + part(hours % 24, " 小时") + "后";
        if (hours > 0) return hours + " 小时" + part(minutes % 60, " 分钟") + "后";
        return minutes + " 分钟后";
    }

    private static String part(long value, String unit) {
        return value == 0 ? "" : " " + value + unit;
    }

    private String description(Alarm alarm) {
        String label = alarm.label().isBlank() ? "" : alarm.label() + " · ";
        return label + repeatSummary(alarm.repeatMask()) + " · "
                + AlarmSoundCatalog.find(alarm.soundId()).label();
    }

    private static String repeatSummary(int mask) {
        if (mask == 0) return "仅一次";
        if (mask == 31) return "周一至周五";
        if (mask == 96) return "周末";
        if (mask == 127) return "每天";
        StringBuilder text = new StringBuilder("周");
        for (int i = 0; i < 7; i++) {
            if ((mask & (1 << i)) == 0) continue;
            if (text.length() > 1) text.append("、");
            text.append("一二三四五六日".charAt(i));
        }
        return text.toString();
    }

    private void create() {
        host.startActivity(new Intent(host, EditAlarmActivity.class));
    }

    private void edit(Alarm alarm) {
        host.startActivity(new Intent(host, EditAlarmActivity.class)
                .putExtra(EditAlarmActivity.EXTRA_ALARM_ID, alarm.id()));
    }

    private LinearLayout row() {
        LinearLayout layout = new LinearLayout(host);
        layout.setGravity(Gravity.CENTER_VERTICAL);
        return layout;
    }

    private LinearLayout column() {
        LinearLayout layout = new LinearLayout(host);
        layout.setOrientation(LinearLayout.VERTICAL);
        return layout;
    }

    private LinearLayout.LayoutParams share() {
        return new LinearLayout.LayoutParams(0, -2, 1);
    }

    private int dp(float value) {
        return Ui.dp(host, value);
    }
}
