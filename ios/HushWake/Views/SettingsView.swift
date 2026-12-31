import SwiftUI

struct SettingsView: View {
    @EnvironmentObject private var model: AppModel

    var body: some View {
        NavigationStack {
            List {
                Section {
                    Toggle("提醒时轻触反馈", isOn: Binding(
                        get: { model.saved.haptics }, set: { model.preferences(haptics: $0) }
                    ))
                    .tint(Night.apricot)
                    if model.notificationAllowed {
                        Label("无声通知已开启", systemImage: "checkmark.circle")
                            .foregroundStyle(Night.mint)
                    } else {
                        Button("开启无声通知") { model.requestNotifications() }
                    }
                    Button("系统设置") { openSettings() }
                } header: {
                    Text("提醒")
                } footer: {
                    Text("开启轻触反馈后，前台提醒或播放受阻时会轻振一次。允许通知后，播放受阻时也会收到无声提示。")
                }
                .listRowBackground(Night.raised)

                Section("声音与唤醒") {
                    note("前台才会响铃", "锁屏或切到后台时，仅发送无声通知。专注模式、通知设置和系统调度可能让提醒延迟或不显示。")
                    note("声音从哪里播放？", "跟随系统媒体音量。播放前会检查输出，仅允许内置扬声器或唯一的有线耳机。蓝牙、USB、AirPlay、车载、听筒及未知设备保持静音。")
                    note("播放中断怎么办？", "断连、输出变化或系统中断时，先静音再停止。请确认输出后手动重播。耳机断连时是否会有声音外泄，仍待真机验证。")
                }
                .listRowBackground(Night.raised)

                Section {
                    Text("闹钟和偏好只保存在本机，排除系统备份。卸载即删除。无账号、广告、分析或网络上传，不保存设备名称和硬件标识。")
                        .font(.subheadline)
                    NavigationLink("音频来源与开源许可") { CreditsView() }
                    Link("GitHub 源码与下载", destination: URL(string: "https://github.com/chenzhiyong1994/hush-wake")!)
                } header: {
                    Text("隐私与许可")
                } footer: {
                    VStack(alignment: .leading, spacing: 10) {
                        Text("HushWake · iOS 17 及以上 · 开源测试版")
                        Text("请勿将测试版作为唯一的叫醒方式。关机、无电或强制退出后无法保证唤醒。本应用不提供医疗效果。")
                    }
                }
                .listRowBackground(Night.raised)
            }
            .scrollContentBackground(.hidden)
            .background(Night.ink.ignoresSafeArea())
            .navigationTitle("关于悄醒")
        }
    }

    private func note(_ title: String, _ bodyText: String) -> some View {
        VStack(alignment: .leading, spacing: 6) {
            Text(title).font(.headline).foregroundStyle(Night.paper)
            Text(bodyText).font(.subheadline).foregroundStyle(Night.muted)
        }
        .padding(.vertical, 6)
    }
}

private struct CreditsView: View {
    var body: some View {
        ScrollView {
            Text(credits).font(.footnote).textSelection(.enabled)
                .frame(maxWidth: .infinity, alignment: .leading)
                .padding(Night.margin)
        }
        .background(Night.ink.ignoresSafeArea())
        .navigationTitle("来源与许可")
        .navigationBarTitleDisplayMode(.inline)
    }

    private var credits: String {
        guard let url = Bundle.main.url(forResource: "AudioCredits", withExtension: "txt"),
              let text = try? String(contentsOf: url, encoding: .utf8) else {
            return "许可文件不可用，请查看 GitHub 的 docs/audio-credits.md。"
        }
        return text
    }
}
