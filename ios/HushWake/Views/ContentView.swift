import SwiftUI
import UIKit
import HushWakeCore

struct ContentView: View {
    @State private var editing: Alarm?

    var body: some View {
        TabView {
            AlarmListView(editing: $editing)
                .tabItem { Label("闹钟", systemImage: "alarm") }
            SleepView()
                .tabItem { Label("助眠", systemImage: "moon.stars") }
            SettingsView()
                .tabItem { Label("说明", systemImage: "info.circle") }
        }
        .tint(Night.apricot)
        .modifier(ReminderHost(enabled: editing == nil))
        .sheet(item: $editing) { alarm in
            AlarmEditor(alarm: alarm)
                .modifier(ReminderHost(enabled: true))
                .tint(Night.apricot)
        }
    }
}

// Present from the visible sheet when an alarm fires during editing.
// The current editor and its unsaved draft stay underneath the reminder.
private struct ReminderHost: ViewModifier {
    @EnvironmentObject private var model: AppModel
    let enabled: Bool

    func body(content: Content) -> some View {
        content
            .modifier(AppErrorAlert(enabled: enabled && model.ringing == nil))
            .fullScreenCover(item: Binding(
                get: { enabled ? model.ringing : nil },
                set: { if $0 == nil && enabled && model.ringing != nil { model.dismissAlarm() } }
            )) { alarm in
                RingingView(alarm: alarm)
                    .interactiveDismissDisabled()
                    .modifier(AppErrorAlert(enabled: true))
                    .tint(Night.apricot)
            }
    }
}

private struct AppErrorAlert: ViewModifier {
    @EnvironmentObject private var model: AppModel
    let enabled: Bool

    func body(content: Content) -> some View {
        content.alert("请留意", isPresented: Binding(
            get: { enabled && model.error != nil },
            set: { if !$0 && enabled { model.error = nil } }
        )) {
            Button("知道了", role: .cancel) { model.error = nil }
        } message: { Text(model.error ?? "") }
    }
}

enum Night {
    static let ink = Color(red: 13/255, green: 17/255, blue: 32/255)
    static let raised = Color(red: 25/255, green: 31/255, blue: 50/255)
    static let line = Color(red: 43/255, green: 51/255, blue: 73/255)
    static let paper = Color(red: 252/255, green: 246/255, blue: 238/255)
    static let muted = Color(red: 171/255, green: 180/255, blue: 204/255)
    static let apricot = Color(red: 255/255, green: 211/255, blue: 160/255)
    static let mint = Color(red: 148/255, green: 218/255, blue: 201/255)
    static let margin: CGFloat = 20
}

/// The shared JPEGs are bundle files, not asset-catalog image sets.
struct SceneArtwork: View {
    let name: String

    static func image(_ name: String) -> UIImage? {
        UIImage(named: "wake_\(name).jpg", in: .main, compatibleWith: nil)
    }

    var body: some View {
        if let bitmap = Self.image(name) {
            Image(uiImage: bitmap)
                .renderingMode(.original)
                .resizable()
                .scaledToFill()
                .accessibilityHidden(true)
                .allowsHitTesting(false)
        }
    }
}

struct Panorama: View {
    let name: String
    var alignSun = false
    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    var body: some View {
        GeometryReader { bounds in
            SceneArtwork(name: name)
                .frame(width: bounds.size.width, height: bounds.size.height)
                .offset(x: alignSun ? -max(0, bounds.size.height * 1.5 - bounds.size.width) * 0.18 : 0)
                .clipped()
                .id(name)
                .transition(.opacity)
                .animation(reduceMotion ? nil : .easeInOut(duration: 0.45), value: name)
                .overlay {
                    LinearGradient(colors: [Night.ink.opacity(0.63), .clear],
                                   startPoint: .leading, endPoint: .trailing)
                }
                .overlay {
                    LinearGradient(stops: [
                        .init(color: Night.ink.opacity(0.38), location: 0),
                        .init(color: .clear, location: 0.52),
                        .init(color: Night.ink.opacity(0.65), location: 0.8),
                        .init(color: Night.ink, location: 1)
                    ], startPoint: .top, endPoint: .bottom)
                }
        }
        .allowsHitTesting(false)
    }
}

struct OutputStatus: View {
    @EnvironmentObject private var model: AppModel

    private var message: String {
        if model.outputBlocked { return model.audioStatus + " 重新播放时，未接耳机可能外放。" }
        if model.isPlaying { return model.audioStatus }
        if model.ringing != nil { return "当前无声，可手动播放" }
        if model.sleepEnd != nil { return "已暂停，定时继续" }
        return "仅支持内置扬声器或有线耳机"
    }

    var body: some View {
        Label {
            Text(message).fixedSize(horizontal: false, vertical: true)
        } icon: {
            Image(systemName: model.outputBlocked ? "speaker.slash.fill" :
                    model.isPlaying ? "waveform" : "headphones")
        }
        .font(.subheadline)
        .foregroundStyle(model.outputBlocked ? Night.apricot : model.isPlaying ? Night.mint : Night.muted)
        .accessibilityElement(children: .combine)
    }
}

struct ReminderNotice: View {
    @EnvironmentObject private var model: AppModel

    var body: some View {
        Label {
            Text(model.notificationAllowed
                 ? "仅在前台响铃，锁屏和后台只发无声通知。"
                 : "仅在前台响铃。通知未开启，锁屏和后台无提醒。")
                .fixedSize(horizontal: false, vertical: true)
        } icon: { Image(systemName: "bell.slash") }
        .font(.subheadline)
        .foregroundStyle(model.notificationAllowed ? Night.muted : Night.apricot)
    }
}

struct ActionButton: ButtonStyle {
    var primary = true
    func makeBody(configuration: Configuration) -> some View {
        configuration.label
            .font(.headline)
            .foregroundStyle(primary ? Night.ink : Night.paper)
            .padding(.horizontal, 16).padding(.vertical, 13)
            .frame(maxWidth: .infinity, minHeight: 54)
            .background(primary ? Night.apricot : Night.raised, in: Capsule())
            .opacity(configuration.isPressed ? 0.7 : 1)
    }
}

func openSettings() {
    if let url = URL(string: UIApplication.openSettingsURLString) { UIApplication.shared.open(url) }
}
