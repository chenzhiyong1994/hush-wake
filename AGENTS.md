# 悄醒 HushWake

Android 与 iOS 的闹钟和助眠声应用。产品流程、异常与待决项见 [PRD](docs/hush-wake-prd.md)。工作流、兼容等级、隐私承诺或数据策略变化时同步 PRD。两端分别版本化、分别验收。

## 音频、隐私与发布边界

- 闹钟与白噪音采用智能输出。会话开始时检测到耳机，必须先静音验证本次实际输出。无法确认唯一耳机时保持静音，不降级到扬声器、听筒、投屏或车机。
- 耳机断连或路由不确定时先将应用播放器增益归零，再停止有声播放，仅按用户设置与平台能力提供振动或通知兜底。不得减少路由检查或隐藏阻断结果。
- 数据默认留在本地。未经用户独立同意不上传精确闹钟时间、标签、蓝牙名称或稳定硬件标识。日志、截图与公开反馈须脱敏。
- 不宣称治疗失眠或其他医疗效果，不保证关机、无电、强制停止等情况下能唤醒。两端当前均为 beta，构建、模拟器或 CI 不能替代实体机证据。

## 按平台维护与验证

**Android** 的版本与最低 API 见[构建配置](app/build.gradle.kts)，架构、升级与回归见 [Android 实现](docs/android-implementation.md)。

- 会话开始时无耳机可用系统媒体外放，中途接入耳机先静音再验证。首选设备不能证明实际输出。API 31–35 仅在本次单路由证据匹配唯一耳机时兼容放音，API 36+ 核验全部实际路由。单次放音无需预录人工验收结果。
- 代码变动运行 `.\gradlew.bat :app:testDebugUnitTest :app:lintDebug :app:assembleDebug`。设备脚本会改动设备，先查[脚本副作用](docs/android-implementation.md#自动验证)，仅对已核实且授权的测试目标运行。
- 解除 beta 门禁前按[实体机指南](docs/device-test-guide.md)验收智能外放、耳机闹钟、耳机白噪音、接入与断连竞态、耳机模式零扬声器串音，核对发布记录。

**iOS** 的平台规则、Xcode 构建、集成与 UI 测试、真机门禁见 [iOS 实现](docs/ios-implementation.md)，分发见[下载与签名](docs/ios-install.md)。

- 前台只允许经验证的内置扬声器或唯一有线耳机。蓝牙和 USB 端口类型不能证明唯一耳机。后台和锁屏仅用系统无声通知，不承诺后台有声唤醒。
- 核心测试用 `swift test --package-path ios/Core`。按 iOS 独立清单实机验收。

**闹铃素材**变动须核对[来源与再分发许可](docs/audio-credits.md)，用 `.\scripts\verify-alarm-audio.ps1` 检查连续性，需 `ffmpeg` 和 `ffprobe`。主页与下载链接见[主页维护](docs/project-homepage.md)。
