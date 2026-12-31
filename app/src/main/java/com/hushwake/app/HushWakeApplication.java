package com.hushwake.app;

import android.app.Application;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.media.AudioAttributes;
import com.hushwake.app.alarm.AlarmSessionStore;
import com.hushwake.app.noise.NoiseSessionStore;

public final class HushWakeApplication extends Application {
    public static final String ALARM_CHANNEL = "private_alarm";
    public static final String NOISE_CHANNEL = "white_noise";

    @Override
    public void onCreate() {
        super.onCreate();
        endInterruptedSessions();
        NotificationManager notifications = getSystemService(NotificationManager.class);
        NotificationChannel alarm =
                new NotificationChannel(
                        ALARM_CHANNEL, "私密闹钟", NotificationManager.IMPORTANCE_HIGH);
        alarm.setDescription("到点处置、停止与稍后提醒；系统通知本身永不播放声音");
        alarm.setSound(null, (AudioAttributes) null);
        alarm.enableVibration(false);
        alarm.setLockscreenVisibility(android.app.Notification.VISIBILITY_PUBLIC);
        alarm.setBypassDnd(false);
        notifications.createNotificationChannel(alarm);

        NotificationChannel noise =
                new NotificationChannel(
                        NOISE_CHANNEL, "助眠声", NotificationManager.IMPORTANCE_LOW);
        noise.setDescription("受耳机隐私守卫保护的后台环境音控制");
        noise.setSound(null, (AudioAttributes) null);
        noise.enableVibration(false);
        notifications.createNotificationChannel(noise);
    }

    // Both non-sticky players live in this process. Android can kill them without onDestroy.
    // Only a fresh process invalidates their last snapshot, never an Activity recreation.
    private void endInterruptedSessions() {
        NoiseSessionStore noise = new NoiseSessionStore(this);
        NoiseSessionStore.Snapshot last = noise.load();
        if (!"stopped".equals(last.state())) {
            String message = "blocked".equals(last.state()) ? last.detail() : "上次播放已中断";
            noise.save(new NoiseSessionStore.Snapshot(
                    "stopped", last.soundId(), 0L, last.fadeSeconds(), message));
        }
        AlarmSessionStore alarms = new AlarmSessionStore(this);
        AlarmSessionStore.Snapshot previous = alarms.load();
        if (!"IDLE".equals(previous.state()) && !"STOPPED".equals(previous.state())) {
            String message = "BLOCKED".equals(previous.state())
                    ? previous.detail() : "上次响铃已中断";
            alarms.save(new AlarmSessionStore.Snapshot(
                    previous.alarmId(), "STOPPED", message, "", false));
        }
    }
}
