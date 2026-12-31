import SwiftUI
import HushWakeCore

struct RingingView: View {
    @EnvironmentObject private var model: AppModel
    @Environment(\.verticalSizeClass) private var verticalSize
    @Environment(\.dynamicTypeSize) private var textSize
    let alarm: Alarm

    var body: some View {
        GeometryReader { bounds in
            let wide = bounds.size.width >= 560 && bounds.size.height < 460
            let statusHeight: CGFloat = model.outputBlocked || textSize > .xLarge || alarm.label.count > 14 ? 245 : 155
            let available = wide ? bounds.size.height : max(220, bounds.size.height - statusHeight)
            let diameter = min(360, bounds.size.width * (wide ? 0.40 : 0.85), available * 0.9)
            ScrollView {
                if wide {
                    HStack(spacing: 0) {
                        clock(diameter: diameter, height: available, wide: true)
                        status(diameter: diameter)
                    }
                } else {
                    VStack(spacing: 0) {
                        clock(diameter: diameter, height: available, wide: false)
                        status(diameter: diameter).frame(minHeight: statusHeight)
                    }
                }
            }
        }
        .background(Night.ink.ignoresSafeArea())
        .safeAreaInset(edge: .bottom, spacing: 0) { actions }
        .foregroundStyle(Night.paper)
    }

    private func clock(diameter: CGFloat, height: CGFloat, wide: Bool) -> some View {
        VStack(spacing: diameter * 0.025) {
            Image(systemName: "alarm")
                .font(.system(size: min(26, diameter * 0.09), weight: .medium))
                .foregroundStyle(Night.apricot)
                .accessibilityLabel("闹钟")
            Text(clockTime(model.now))
                .font(.system(size: diameter * 0.27, weight: .light)).monospacedDigit()
                .lineLimit(1).minimumScaleFactor(0.5)
                .frame(width: diameter * 0.72)
            if !labelBelow(diameter) {
                alarmName.lineLimit(2).minimumScaleFactor(0.75).frame(width: diameter * 0.61)
            }
        }
        .frame(maxWidth: .infinity, minHeight: height)
        .background { RingDawn(diameter: diameter, wide: wide) }
    }

    private func labelBelow(_ diameter: CGFloat) -> Bool {
        diameter < 245 || textSize > .xLarge || alarm.label.count > 14
    }

    private var alarmName: some View {
        Text(alarm.label)
            .font(.title3.weight(.medium))
            .multilineTextAlignment(.center)
    }

    private func status(diameter: CGFloat) -> some View {
        VStack(spacing: 12) {
            if labelBelow(diameter) { alarmName.fixedSize(horizontal: false, vertical: true) }
            if model.isPlaying && !model.outputBlocked {
                SceneWaveform(profile: "1123421346763459875432754234211", audible: true)
                    .frame(width: 148, height: 34)
                    .accessibilityHidden(true)
                OutputStatus().labelStyle(.titleOnly).multilineTextAlignment(.center)
            } else {
                OutputStatus().multilineTextAlignment(.center)
            }
            if !model.isPlaying {
                Button { model.playReminder() } label: {
                    Label("手动播放", systemImage: "play.fill")
                        .frame(minHeight: 44)
                        .padding(.horizontal, 20)
                        .background(Night.raised, in: Capsule())
                }
                .foregroundStyle(Night.apricot)
            }
            Text("本次提醒最多 2 分钟")
                .font(.footnote).foregroundStyle(Night.muted)
        }
        .padding(.horizontal, 24)
        .padding(.vertical, 10)
        .frame(maxWidth: .infinity)
    }

    private var actions: some View {
        let layout = verticalSize == .compact
            ? AnyLayout(HStackLayout(spacing: 12)) : AnyLayout(VStackLayout(spacing: 12))
        return layout {
            Button { model.dismissAlarm() } label: {
                Label("停止提醒", systemImage: "stop.fill")
            }
            .buttonStyle(ActionButton())
            .accessibilityLabel("停止提醒")
            .accessibilityIdentifier("stop-alarm")
            if !alarm.snoozeUsed {
                Button { model.snooze() } label: {
                    Label("稍后 5 分钟", systemImage: "moon.zzz")
                }
                .buttonStyle(ActionButton(primary: false))
                .accessibilityLabel("稍后 5 分钟")
            }
        }
        .frame(maxWidth: 560)
        .padding(.horizontal, 24).padding(.vertical, verticalSize == .compact ? 8 : 16)
        .frame(maxWidth: .infinity)
        .background(Night.ink)
    }
}

private struct RingDawn: View {
    let diameter: CGFloat
    let wide: Bool

    var body: some View {
        GeometryReader { bounds in
            let w = bounds.size.width
            let h = bounds.size.height
            let radius = diameter / 2
            // Keep the real sun (73.7%, 54.2% of the source) in the opening at 42°.
            let sunX = w / 2 + radius * 0.743
            let sunY = h / 2 + radius * 0.669
            let artHeight = max(h, w * 0.86, (w - sunX) / 0.3945)
            let artWidth = artHeight * 1.5
            let top = sunY - artHeight * 0.542
            let start = max(0.01, top / max(h, 1) + 0.002)
            ZStack {
                SceneArtwork(name: "dawn")
                    .frame(width: artWidth, height: artHeight)
                    .position(x: sunX - artWidth * 0.237, y: top + artHeight / 2)
                LinearGradient(stops: [
                    .init(color: Night.ink, location: start),
                    .init(color: Night.ink.opacity(0.07), location: start + 0.24),
                    .init(color: .clear, location: 0.78),
                    .init(color: Night.ink, location: 1)
                ], startPoint: .top, endPoint: .bottom)
                if wide {
                    LinearGradient(colors: [.clear, Night.ink],
                                   startPoint: UnitPoint(x: 0.82, y: 0.5), endPoint: .trailing)
                }
                RadialGradient(stops: [
                    .init(color: Night.ink.opacity(0.67), location: 0),
                    .init(color: Night.ink.opacity(0.52), location: 0.6),
                    .init(color: .clear, location: 1)
                ], center: .center, startRadius: 0, endRadius: radius)
                bezel.frame(width: diameter + 16, height: diameter + 16)
            }
            .frame(width: w, height: h)
            .clipped()
        }
        .allowsHitTesting(false)
        .accessibilityHidden(true)
    }

    private var bezel: some View {
        Canvas { context, size in
            let radius = diameter / 2
            let center = CGPoint(x: size.width / 2, y: size.height / 2)
            for inset: CGFloat in [0, 6] {
                var arc = Path()
                arc.addArc(center: center, radius: radius + inset,
                           startAngle: .degrees(51), endAngle: .degrees(393), clockwise: false)
                context.stroke(arc, with: .color(Night.apricot.opacity(inset == 0 ? 0.4 : 0.19)),
                               lineWidth: 0.8)
            }
            context.translateBy(x: center.x, y: center.y)
            for index in 0..<60 {
                if !(6...8).contains(index) {
                    let major = index.isMultiple(of: 5)
                    var tick = Path()
                    tick.move(to: CGPoint(x: radius - 8, y: 0))
                    tick.addLine(to: CGPoint(x: radius - (major ? 17 : 12), y: 0))
                    let color = major ? Night.apricot.opacity(0.90) : Night.paper.opacity(0.46)
                    context.stroke(tick, with: .color(color),
                                   style: StrokeStyle(lineWidth: major ? 1.7 : 1, lineCap: .round))
                }
                context.rotate(by: .degrees(6))
            }
        }
    }
}
