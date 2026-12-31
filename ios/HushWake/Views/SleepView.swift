import SwiftUI

private extension Sound {
    var scene: (image: String, title: String) {
        switch id {
        case "gentle_stream": return ("stream", "溪流")
        case "soft_fireplace": return ("fireplace", "壁炉")
        case "morning_forest": return ("morning", "晨林")
        case "night_crickets": return ("crickets", "虫鸣")
        case "gentle_wind": return ("wind", "微风")
        case "ocean_waves": return ("ocean", "海浪")
        case "distant_thunder": return ("thunder", "远雷")
        default: return ("rain", "夜雨")
        }
    }
}

struct SleepView: View {
    @EnvironmentObject private var model: AppModel
    @Environment(\.dynamicTypeSize) private var typeSize

    private var current: Sound {
        Sound.sleep.first { $0.id == model.selectedSleep } ?? Sound.sleep[0]
    }

    private var playLabel: String {
        if model.isPlaying { return "暂停助眠声" }
        if model.outputBlocked { return "重新检查输出并播放" }
        return model.sleepEnd == nil ? "播放助眠声" : "继续播放"
    }

    var body: some View {
        GeometryReader { bounds in
            ScrollView {
                VStack(spacing: 0) {
                    player
                        .padding(.top, bounds.safeAreaInsets.top + 8)
                        .padding(.horizontal, Night.margin)
                        .padding(.bottom, 20)
                        .frame(maxWidth: 680, minHeight: 288 + bounds.safeAreaInsets.top)
                        .frame(maxWidth: .infinity)
                        .background { Panorama(name: current.scene.image) }
                    VStack(alignment: .leading, spacing: 22) {
                        OutputStatus()
                        LazyVGrid(columns: Array(repeating: GridItem(.flexible(), spacing: 10),
                                                 count: typeSize.isAccessibilitySize ? 2 : 4),
                                  spacing: 14) {
                            ForEach(Sound.sleep) { sound in soundButton(sound) }
                        }
                        Divider().overlay(Night.line)
                        if model.sleepEnd == nil {
                            timerControls
                        } else {
                            let fade = model.saved.fadeSeconds
                            Label(fade == 0 ? "到点停止" : "结束前 \(fade) 秒渐弱", systemImage: "timer")
                                .font(.subheadline)
                            Text("暂停或换声，结束时间不变。")
                                .font(.footnote).foregroundStyle(Night.muted)
                        }
                    }
                    .frame(maxWidth: 640, alignment: .leading)
                    .padding(.horizontal, Night.margin)
                    .padding(.bottom, 30)
                }
            }
            .ignoresSafeArea(.container, edges: .top)
            .background(Night.ink.ignoresSafeArea())
            .foregroundStyle(Night.paper)
        }
    }

    private var player: some View {
        VStack(alignment: .leading, spacing: 0) {
            HStack {
                Text("助眠").font(.title2.weight(.semibold))
                    .accessibilityAddTraits(.isHeader)
                    .accessibilityIdentifier("sleep-title")
                Spacer()
                if model.sleepEnd != nil {
                    Button { model.stopAudio() } label: {
                        Label("结束", systemImage: "stop.fill")
                            .font(.subheadline.weight(.medium))
                            .padding(.horizontal, 14).frame(minHeight: 44)
                            .background(Night.ink.opacity(0.6), in: Capsule())
                    }
                    .buttonStyle(.plain)
                    .accessibilityLabel("结束本次助眠")
                    .accessibilityIdentifier("sleep-stop")
                }
            }
            .frame(minHeight: 48)

            Spacer(minLength: 62)
            HStack(spacing: 15) {
                VStack(alignment: .leading, spacing: 10) {
                    Text(current.name).font(.largeTitle.weight(.medium))
                    if let end = model.sleepEnd {
                        Text("\(clockTime(end)) 结束 · 还剩 \(max(1, Int(ceil(end.timeIntervalSince(model.now) / 60)))) 分钟")
                            .font(.subheadline).monospacedDigit()
                    } else {
                        Text("离线原声 · 可后台播放").font(.subheadline)
                    }
                }
                Spacer(minLength: 0)
                Button {
                    if model.isPlaying { model.pauseSleep() }
                    else { model.playSleep() }
                } label: {
                    Image(systemName: model.isPlaying ? "pause.fill" : "play.fill")
                        .font(.title2.weight(.bold))
                        .foregroundStyle(Night.ink)
                        .frame(width: 64, height: 64)
                        .background(Night.apricot, in: Circle())
                }
                .buttonStyle(.plain)
                .accessibilityLabel(playLabel)
                .accessibilityIdentifier("sleep-play")
            }
        }
    }

    private func soundButton(_ sound: Sound) -> some View {
        let selected = model.selectedSleep == sound.id
        return Button {
            guard !selected else { return }
            model.selectedSleep = sound.id
            if model.isPlaying { model.playSleep(sound.id) }
        } label: {
            VStack(spacing: 7) {
                Color.clear
                    .frame(height: 70)
                    .background { SceneArtwork(name: sound.scene.image) }
                    .clipShape(RoundedRectangle(cornerRadius: 15))
                    .overlay {
                        if selected {
                            RoundedRectangle(cornerRadius: 15).strokeBorder(Night.apricot, lineWidth: 2)
                        }
                    }
                    .overlay(alignment: .topTrailing) {
                        if selected {
                            Image(systemName: "checkmark.circle.fill")
                                .symbolRenderingMode(.palette)
                                .foregroundStyle(Night.ink, Night.apricot)
                                .font(.system(size: 18)).padding(6)
                        }
                    }
                Text(sound.scene.title)
                    .font(.subheadline.weight(selected ? .semibold : .regular))
                    .foregroundStyle(selected ? Night.apricot : Night.muted)
            }
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
        .accessibilityLabel(sound.name)
        .accessibilityValue(selected ? "已选择" : "")
        .accessibilityIdentifier("sleep-sound-\(sound.id)")
    }

    private var timerControls: some View {
        VStack(alignment: .leading, spacing: 12) {
            HStack {
                Label("定时", systemImage: "timer").font(.headline)
                Spacer()
                Text("\(model.saved.sleepMinutes) 分钟").monospacedDigit()
                    .foregroundStyle(Night.apricot)
            }
            Slider(value: Binding(get: { Double(model.saved.sleepMinutes) },
                                  set: { model.preferences(minutes: Int($0)) }),
                   in: 5...120, step: 5)
                .accessibilityLabel("定时")
                .accessibilityValue("\(model.saved.sleepMinutes) 分钟")
            Text("结束时渐弱").font(.headline)
            if typeSize.isAccessibilitySize {
                fadeOptions.pickerStyle(.menu)
            } else {
                fadeOptions.pickerStyle(.segmented)
            }
        }
    }

    private var fadeOptions: some View {
        Picker("结束时渐弱", selection: Binding(get: { model.saved.fadeSeconds },
                                          set: { model.preferences(fade: $0) })) {
            Text("直接停止").tag(0)
            Text("15 秒").tag(15)
            Text("30 秒").tag(30)
        }
        .labelsHidden()
    }
}
