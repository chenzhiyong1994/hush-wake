package com.hushwake.app;

import static org.junit.Assert.assertEquals;

import com.hushwake.app.ui.Ui;
import org.junit.Test;

public final class PresentationTest {
    @Test
    public void countdownDistinguishesElapsedAndImminentAndRoundsUp() {
        assertEquals("已到时间", AlarmPage.countdown(0));
        assertEquals("不到 1 分钟", AlarmPage.countdown(59_999));
        assertEquals("1 分钟后", AlarmPage.countdown(60_000));
        assertEquals("1 小时后", AlarmPage.countdown(3_599_999));
        assertEquals("1 小时 1 分钟后", AlarmPage.countdown(3_600_001));
        assertEquals("1 天后", AlarmPage.countdown(86_400_000));
        assertEquals("约 1 天 2 小时后", AlarmPage.countdown(26 * 3_600_000L + 30 * 60_000));
    }

    @Test
    public void outputWarningPreservesExplanationAndVerificationLevel() {
        assertEquals("耳机已断开，声音已阻断", Ui.detail("HEADSET_DISCONNECTED · 耳机已断开，声音已阻断"));
        assertEquals("仅耳机播放中 · 有线耳机 · 兼容验证", Ui.detail("仅耳机播放中 · 有线耳机 · 兼容验证"));
        assertEquals("未知原因 · 验证失败", Ui.detail("UNKNOWN · 未知原因 · 验证失败"));
        assertEquals("ROUTE_TIMEOUT", Ui.detail("ROUTE_TIMEOUT"));
    }
}
