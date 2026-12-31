package com.hushwake.app;

import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.os.Handler;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.TextView;
import com.hushwake.app.alarm.AlarmHomeLayoutPolicy;
import com.hushwake.app.alarm.AlarmSessionStore;
import com.hushwake.app.alarm.AlarmSoundCatalog;
import com.hushwake.app.domain.Alarm;
import com.hushwake.app.ui.Ui;
import java.time.Duration;
import java.time.Instant;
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
        root.addView(heading(layout, active));
        host.addOutputWarning(root);
        host.addAlarmWarning(root);

        LinearLayout list = column();
        list.setPadding(dp(20), dp(22), dp(20), 0);
        root.addView(list);
        if (layout.others().isEmpty()) {
            Button add = Ui.button(host, "添加闹钟", alarms.isEmpty());
            add.setOnClickListener(v -> create());
            list.addView(add);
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
        LinearLayout scene = column();
        scene.setPadding(dp(20), dp(6), dp(20), dp(12));
        scene.addView(host.outputBanner());
        Alarm alarm = layout.focus();
        boolean empty = alarm == null;
        int height = Math.min(empty ? 396 : 336, Math.round(
                host.getResources().getConfiguration().screenWidthDp * (empty ? .95f : .8f)));
        if (empty) {
            scene.addView(Ui.space(host, 72), new LinearLayout.LayoutParams(-1, dp(72), 1));
            TextView title = Ui.text(host, layout.others().isEmpty()
                    ? "还没有闹钟" : "闹钟已关闭", 29, Ui.PAPER, Ui.medium());
            title.setAccessibilityHeading(true);
            title.setShadowLayer(dp(6), 0, dp(1), 0x88000000);
            scene.addView(title);
            scene.addView(Ui.space(host, 14));
        } else {
            boolean ringing = layout.focusRinging();
            Instant target = layout.focusAt();
            String time = DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT)
                    .format(target.atZone(ZoneId.systemDefault()));
            String heading = ringing ? activeTitle(active) : !host.scheduleReady() ? "计划时间"
                    : alarm.isSnoozed() ? "稍后提醒" : "下一次响铃";

            scene.addView(Ui.space(host, 18), new LinearLayout.LayoutParams(-1, dp(18), 1));
            LinearLayout main = column();
            TextView caption = Ui.text(host, heading, 16, Ui.ACID, Ui.medium());
            caption.setAccessibilityHeading(true);
            main.addView(caption);
            TextView digits = clock(time, 84);
            main.addView(digits, new LinearLayout.LayoutParams(-1, dp(96)));
            String date = DateTimeFormatter.ofPattern("M月d日 E", Locale.SIMPLIFIED_CHINESE)
                    .format(target.atZone(ZoneId.systemDefault()));
            TextView when = Ui.text(host, date, 14, Ui.PAPER, Ui.medium());
            when.setShadowLayer(dp(6), 0, dp(1), 0xDD070A10);
            main.addView(when);
            if (!ringing && host.scheduleReady()) updateCountdown(when, target, date);
            LinearLayout focus = row();
            focus.setWeightSum(1f);
            focus.addView(main, new LinearLayout.LayoutParams(0, -2, .72f));
            focus.setOnClickListener(v -> edit(alarm));
            scene.addView(focus);
            scene.addView(Ui.space(host, 20), new LinearLayout.LayoutParams(-1, dp(20), 1));
            LinearLayout footer = row();
            TextView summary = Ui.text(host, description(alarm), 15, Ui.PAPER, Ui.medium());
            summary.setMaxLines(2);
            summary.setEllipsize(TextUtils.TruncateAt.END);
            summary.setMinHeight(dp(48));
            summary.setGravity(Gravity.CENTER_VERTICAL);
            summary.setCompoundDrawablesRelativeWithIntrinsicBounds(R.drawable.ic_edit_time, 0, 0, 0);
            summary.setCompoundDrawablePadding(dp(8));
            summary.setCompoundDrawableTintList(ColorStateList.valueOf(Ui.ACID));
            summary.setPadding(0, 0, dp(16), 0);
            summary.setOnClickListener(v -> edit(alarm));
            footer.addView(summary, share());
            footer.addView(toggle(alarm, time, true));
            scene.addView(footer);
            if (ringing) {
                TextView status = Ui.text(host, Ui.detail(active.detail()), 14,
                        "BLOCKED".equals(active.state()) ? Ui.DANGER : Ui.PAPER, Ui.medium());
                status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
                scene.addView(status);
                Button stop = Ui.button(host, "停止响铃", true);
                stop.setOnClickListener(v -> host.stopIfRinging(alarm.id()));
                Ui.marginTop(stop, 14);
                scene.addView(stop);
            }
        }
        return Ui.landscape(host, R.drawable.wake_dawn, scene, height, 0);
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
