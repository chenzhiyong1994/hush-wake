import SwiftUI

private extension Sound {
    // RMS of 32 equal windows of each bundled mono mix, scaled per recording from 1 to 9.
    var scene: (image: String, title: String, profile: String) {
        switch id {
        case "gentle_stream": return ("stream", "溪流", "12143446777784893549658338846564")
        case "soft_fireplace": return ("fireplace", "壁炉", "13797876767775676655344133334343")
        case "morning_forest": return ("morning", "晨林", "54332254579445642223459921255331")
        case "night_crickets": return ("crickets", "虫鸣", "56834889654772365764167642465896")
        case "gentle_wind": return ("wind", "微风", "23596434111122225442562596538643")
        case "ocean_waves": return ("ocean", "海浪", "37646899845423142523685923378567")
        case "distant_thunder": return ("thunder", "远雷", "95772119333211842621131211193211")
        default: return ("rain", "夜雨", "79886652132323667988665213232366")
        }
    }
}

/// A decorative sound signature. This does not represent playback progress or live levels.
struct SceneWaveform: View {
    let profile: String
    let audible: Bool
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @Environment(\.scenePhase) private var scenePhase

    var body: some View {
        let animate = audible && !reduceMotion && scenePhase == .active
        let levels = profile.compactMap(\.wholeNumberValue)
        TimelineView(.animation(minimumInterval: 0.05, paused: !animate)) { timeline in
            Canvas { context, size in
                guard !levels.isEmpty else { return }
                let phase = timeline.date.timeIntervalSinceReferenceDate
                    .truncatingRemainder(dividingBy: 3) * .pi / 1.5
                let step = size.width / CGFloat(levels.count)
                let middle = size.height / 2
                let style = StrokeStyle(lineWidth: step / 2, lineCap: .round)
                for (index, value) in levels.enumerated() {
                    let level = Double(value) / 9
                    let breath = animate ? 0.82 + 0.18 * sin(phase * 2 + Double(index) * 0.7) : 1
                    let x = step * (CGFloat(index) + 0.5)
                    let half = (middle - step * 0.25) * CGFloat(level * breath)
                    var path = Path()
                    path.move(to: CGPoint(x: x, y: middle - half))
                    path.addLine(to: CGPoint(x: x, y: middle + half))
                    context.stroke(path, with: .color(Night.apricot.opacity(0.6 + level * 0.4)), style: style)
                }
            }
        }
        .accessibilityHidden(true)
        .allowsHitTesting(false)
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
                        .frame(maxWidth: 680, minHeight: (model.sleepEnd == nil ? 284 : 340) + bounds.safeAreaInsets.top)
                        .frame(maxWidth: .infinity)
                        .background { Panorama(name: current.scene.image) }
                    VStack(alignment: .leading, spacing: 18) {
                        OutputStatus()
                        LazyVGrid(columns: Array(repeating: GridItem(.flexible(), spacing: 10),
                                                 count: typeSize.isAccessibilitySize ? 2 : 4),
                                  spacing: 10) {
                            ForEach(Sound.sleep) { sound in
                                soundButton(sound, height: min(116, max(84, bounds.size.width / 4 - 8)))
                            }
                        }
                        timerPanel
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
            let layout = typeSize.isAccessibilitySize
                ? AnyLayout(VStackLayout(alignment: .leading, spacing: 12))
                : AnyLayout(HStackLayout(spacing: 15))
            layout {
                VStack(alignment: .leading, spacing: 8) {
                    SceneWaveform(profile: current.scene.profile,
                                  audible: model.sleepEnd != nil && model.isPlaying && !model.outputBlocked)
                        .frame(width: 128, height: 24)
                    Text(current.name).font(.largeTitle.weight(.medium))
                    if let end = model.sleepEnd {
                        Text("\(clockTime(end)) 结束 · 还剩 \(max(1, Int(ceil(end.timeIntervalSince(model.now) / 60)))) 分钟")
                            .font(.subheadline).monospacedDigit()
                    } else {
                        Text("离线原声 · 可后台播放").font(.subheadline)
                    }
                }
                .frame(maxWidth: .infinity, alignment: .leading)
                .shadow(color: Night.ink.opacity(0.8), radius: 4, y: 1)
                Button {
                    if model.isPlaying { model.pauseSleep() }
                    else { model.playSleep() }
                } label: {
                    Image(systemName: model.isPlaying ? "pause.fill" : "play.fill")
                        .font(.title2.weight(.bold))
                        .dynamicTypeSize(...DynamicTypeSize.xxxLarge)
                        .foregroundStyle(Night.ink)
                        .frame(width: 60, height: 60)
                        .background(
                            LinearGradient(colors: [Color(red: 1, green: 0.9, blue: 0.78), Night.apricot,
                                                     Color(red: 0.98, green: 0.75, blue: 0.53)],
                                           startPoint: .topLeading, endPoint: .bottomTrailing),
                            in: Circle()
                        )
                        .padding(7)
                        .background(Night.apricot.opacity(0.13), in: Circle())
                        .overlay(Circle().strokeBorder(Night.apricot.opacity(0.56), lineWidth: 1))
                        .contentShape(Circle())
                }
                .buttonStyle(.plain)
                .accessibilityLabel(playLabel)
                .accessibilityIdentifier("sleep-play")
            }
        }
    }

    private func soundButton(_ sound: Sound, height: CGFloat) -> some View {
        let selected = model.selectedSleep == sound.id
        return Button {
            guard !selected else { return }
            model.selectedSleep = sound.id
            if model.isPlaying { model.playSleep(sound.id) }
        } label: {
            Text(sound.scene.title)
                .font(.subheadline.weight(.medium))
                .foregroundStyle(selected ? Night.apricot : Night.paper)
                .padding(.top, 28).padding(.bottom, 9)
                .frame(maxWidth: .infinity)
                .background(
                    LinearGradient(colors: [.clear, Night.ink.opacity(0.7), Night.ink.opacity(0.96)],
                                   startPoint: .top, endPoint: .bottom)
                )
                .frame(minHeight: height, alignment: .bottom)
                .background { SceneArtwork(name: sound.scene.image) }
                .clipShape(RoundedRectangle(cornerRadius: 15))
                .overlay {
                    RoundedRectangle(cornerRadius: 15).strokeBorder(
                        selected ? Night.apricot : Color.white.opacity(0.14),
                        lineWidth: selected ? 2 : 1)
                }
                .overlay(alignment: .topTrailing) {
                    if selected {
                        Image(systemName: "checkmark.circle.fill")
                            .symbolRenderingMode(.palette)
                            .foregroundStyle(Night.ink, Night.apricot)
                            .font(.system(size: 18)).padding(6)
                    }
                }
                .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
        .accessibilityLabel(sound.name)
        .accessibilityValue(selected ? "已选择" : "")
        .accessibilityIdentifier("sleep-sound-\(sound.id)")
    }

    private var timerPanel: some View {
        VStack(alignment: .leading, spacing: 8) {
            if model.sleepEnd == nil {
                timerControls
            } else {
                let fade = model.saved.fadeSeconds
                Label(fade == 0 ? "到点停止" : "结束前 \(fade) 秒渐弱", systemImage: "timer")
                    .font(.headline).foregroundStyle(Night.apricot)
                Text("暂停或换声，结束时间不变。")
                    .font(.footnote).foregroundStyle(Night.muted)
            }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .padding(.horizontal, 16).padding(.vertical, 14)
        .background(
            LinearGradient(colors: [Night.raised, Night.ink.opacity(0.4)],
                           startPoint: .topLeading, endPoint: .bottomTrailing),
            in: RoundedRectangle(cornerRadius: 22)
        )
        .overlay(RoundedRectangle(cornerRadius: 22).strokeBorder(Night.muted.opacity(0.2), lineWidth: 0.8))
    }

    private var timerControls: some View {
        VStack(alignment: .leading, spacing: 6) {
            HStack {
                Label {
                    Text("定时关闭")
                } icon: {
                    Image(systemName: "timer").foregroundStyle(Night.apricot)
                }
                .font(.headline)
                Spacer()
                Text("\(model.saved.sleepMinutes) 分钟").font(.headline).monospacedDigit()
                    .foregroundStyle(Night.apricot)
            }
            Slider(value: Binding(get: { Double(model.saved.sleepMinutes) },
                                  set: { model.preferences(minutes: Int($0)) }),
                   in: 5...120, step: 5)
                .accessibilityLabel("定时")
                .accessibilityValue("\(model.saved.sleepMinutes) 分钟")
            minuteTicks.padding(.horizontal, 13).padding(.bottom, 6)
            let layout = typeSize >= .xLarge
                ? AnyLayout(VStackLayout(alignment: .leading, spacing: 8))
                : AnyLayout(HStackLayout(spacing: 14))
            layout {
                Text("结束时渐弱").font(.subheadline.weight(.medium))
                    .fixedSize(horizontal: !typeSize.isAccessibilitySize, vertical: true)
                fadeOptions
            }
        }
    }

    private var minuteTicks: some View {
        let minutes = model.saved.sleepMinutes
        return Canvas { context, size in
            for step in 0...23 {
                let x = size.width * CGFloat(step) / 23
                let major = step == 0 || (step + 1).isMultiple(of: 6)
                let color = (step + 1) * 5 <= minutes
                    ? Night.apricot : Night.muted.opacity(0.58)
                var path = Path()
                path.move(to: CGPoint(x: x, y: size.height))
                path.addLine(to: CGPoint(x: x, y: major ? 0 : 4))
                context.stroke(path, with: .color(color), style: StrokeStyle(lineWidth: 1, lineCap: .round))
            }
        }
        .frame(height: 6)
        .accessibilityHidden(true)
    }

    @ViewBuilder private var fadeOptions: some View {
        let options = [0, 15, 30]
        let selection = Binding(get: { model.saved.fadeSeconds },
                                set: { model.preferences(fade: $0) })
        if typeSize.isAccessibilitySize {
            Picker("结束时渐弱", selection: selection) {
                ForEach(options, id: \.self) { seconds in
                    Text(seconds == 0 ? "直接停止" : "\(seconds) 秒").tag(seconds)
                }
            }
            .pickerStyle(.menu)
            .labelsHidden()
        } else {
            HStack(spacing: 0) {
                ForEach(options, id: \.self) { seconds in
                    let selected = selection.wrappedValue == seconds
                    Button { selection.wrappedValue = seconds } label: {
                        Text(seconds == 0 ? "不渐隐" : "\(seconds) 秒")
                            .font(.footnote.weight(.medium))
                            .foregroundStyle(selected ? Night.ink : Night.muted)
                            .frame(maxWidth: .infinity, minHeight: 44)
                            .background(selected ? Night.apricot : .clear, in: RoundedRectangle(cornerRadius: 11))
                            .contentShape(Rectangle())
                    }
                    .buttonStyle(.plain)
                    .accessibilityLabel(seconds == 0 ? "直接停止" : "渐弱 \(seconds) 秒")
                    .accessibilityAddTraits(selected ? .isSelected : [])
                }
            }
            .padding(3)
            .background(Night.ink, in: RoundedRectangle(cornerRadius: 14))
        }
    }
}
