# HushWake 项目指南

## 项目目的

本仓库用于独立推进 HushWake（中文名：悄醒）Android 与 iOS App 的产品设计、技术验证、开发、测试与开源分发。

## 不可破坏的核心约束

- 闹钟与白噪音默认使用智能输出：会话开始时无耳机则允许系统媒体外放；检测到耳机则必须进入耳机路由守卫。
- 耳机模式无法验证实际输出路径时必须保持静音，不得自动降级到手机扬声器、听筒、投屏或车机。
- 耳机断连或路由发生不确定变化时，处理顺序必须是先将应用播放器增益归零，再停止播放并执行用户允许的振动或通知兜底。
- 不得把 Android 的首选输出设备等同于已经验证的实际唯一输出设备。
- 默认采用本地数据；未经用户独立同意，不上传精确闹钟时间、标签、蓝牙名称或稳定硬件标识。
- 不得宣称产品能够治疗失眠、提供医疗效果或在关机、无电、强制停止等条件下保证唤醒。

## 事实来源与任务路由

- 产品范围、流程、状态、交互、异常和待决事项以 `docs/hush-wake-prd.md` 为当前事实来源。
- 改变用户工作流、兼容等级、隐私承诺或数据策略时，同步更新 PRD。
- Android 架构、数据升级与自动化验证见 `docs/android-implementation.md`；实体机路由安全验收见 `docs/device-test-guide.md`。
- iOS 平台能力与验证入口见 `docs/ios-implementation.md`，开源下载与签名安装见 `docs/ios-install.md`；不得把 iOS 后台无声通知描述为 Android 精确有声唤醒。

## 当前开发门禁

- Android 版本名与最低 API 查 [应用构建配置](app/build.gradle.kts)。发布级别须核对 [实体机验收](docs/device-test-guide.md) 和发布记录，当前 beta 不得描述为公开稳定版。
- 单次播放是否放行按运行时证据判断，无需预录人工测试结果。API 31–35 仅在本次单路由证据匹配唯一耳机后开放兼容有声，API 36+ 使用全路由强验证。
- 按 `docs/device-test-guide.md` 完成智能外放、耳机闹钟、耳机白噪音、接入/断连竞态和耳机模式零扬声器串音验收，才可解除 beta 发布门禁。
- 验证不得通过减少耳机路径检查、隐藏阻断结果或在耳机会话内启用扬声器降级来通过。
- iOS 首版为独立 beta；蓝牙/USB 端口类型不足以证明唯一耳机时必须阻断，实体机证据不能由模拟器或 CI 替代。

## 最小验证入口

- 状态机单元测试：`.\gradlew.bat :app:testDebugUnitTest`。
- Android 静态检查与测试包：`.\gradlew.bat :app:lintDebug :app:assembleDebug`。
- 闹铃素材连续性：`.\scripts\verify-alarm-audio.ps1`（需要 `ffmpeg`/`ffprobe`）。
- 设备启动回归：`scripts/verify-app-launch.ps1`（需要 ADB 已连接且已有测试 APK）。
- 核心安全结论必须补充实体机证据；本地构建通过不能替代 `docs/device-test-guide.md` 的测试。
- iOS 核心：`swift test --package-path ios/Core`；Xcode 构建、集成/UI 测试与设备门禁见 `docs/ios-implementation.md`。
