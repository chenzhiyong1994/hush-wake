import SwiftUI
import HushWakeCore

struct AlarmEditor: View {
    @EnvironmentObject private var model: AppModel
    @Environment(\.dismiss) private var dismiss
    @Environment(\.dynamicTypeSize) private var typeSize
    @ScaledMetric(relativeTo: .body) private var tileWidth: CGFloat = 152
    @State private var alarm: Alarm
    @State private var time: Date
    @State private var confirmingDelete = false
    @State private var confirmingSnoozeChange = false

    init(alarm: Alarm) {
        _alarm = State(initialValue: alarm)
        let date = Calendar.current.date(bySettingHour: alarm.hour, minute: alarm.minute, second: 0, of: Date())
        _time = State(initialValue: date ?? Date())
    }

    private var currentAlarm: Alarm? { model.saved.alarms.first { $0.id == alarm.id } }
    private var isEditing: Bool { currentAlarm != nil }

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 18) {
                    timeSelector
                    HStack(spacing: 12) {
                        Image(systemName: "tag").foregroundStyle(Night.muted).accessibilityHidden(true)
                        TextField("闹钟名称", text: $alarm.label)
                            .accessibilityIdentifier("alarm-label")
                    }
                    .padding(.horizontal, 16).padding(.vertical, 14)
                    .background(Night.raised, in: RoundedRectangle(cornerRadius: 16))
                    .overlay(RoundedRectangle(cornerRadius: 16).strokeBorder(Night.line))
                    repeatSelector
                    soundSelector
                    VStack(alignment: .leading, spacing: 10) {
                        OutputStatus()
                        if currentAlarm?.enabled == false {
                            Text("闹钟已关闭，保存后可在列表中开启。")
                                .font(.footnote).foregroundStyle(Night.muted)
                        } else {
                            ReminderNotice()
                        }
                    }
                    if isEditing {
                        Button("删除闹钟", role: .destructive) { confirmingDelete = true }
                            .frame(maxWidth: .infinity, minHeight: 48)
                            .confirmationDialog("删除这个闹钟？", isPresented: $confirmingDelete, titleVisibility: .visible) {
                                Button("删除", role: .destructive) {
                                    model.delete(alarm)
                                    if !isEditing { dismiss() }
                                }
                                Button("取消", role: .cancel) {}
                            }
                    }
                }
                .frame(maxWidth: 560)
                .padding(.horizontal, Night.margin)
                .padding(.bottom, 32)
            }
            .foregroundStyle(Night.paper)
            .scrollDismissesKeyboard(.interactively)
            .background(Night.ink.ignoresSafeArea())
            .navigationTitle(isEditing ? "编辑闹钟" : "新闹钟")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button("取消") { dismiss() } }
                ToolbarItem(placement: .confirmationAction) {
                    Button("保存") {
                        if currentAlarm?.snoozedUntil != nil { confirmingSnoozeChange = true }
                        else { save() }
                    }
                    .accessibilityIdentifier("save-alarm")
                    .confirmationDialog("保存后将取消本次稍后提醒", isPresented: $confirmingSnoozeChange,
                                        titleVisibility: .visible) {
                        Button("保存修改") { save() }
                        Button("取消", role: .cancel) {}
                    }
                }
            }
            .onDisappear { model.stopPreview() }
        }
    }

    private func save() {
        let parts = Calendar.current.dateComponents([.hour, .minute], from: time)
        guard let hour = parts.hour, let minute = parts.minute else { return }
        alarm.hour = hour
        alarm.minute = minute
        // A one-time reminder may have fired while this draft was open.
        if let currentAlarm { alarm.enabled = currentAlarm.enabled }
        if model.save(alarm) { dismiss() }
    }

    private var timeSelector: some View {
        DatePicker("响铃时间", selection: $time, displayedComponents: .hourAndMinute)
            .datePickerStyle(.wheel)
            .labelsHidden()
            .environment(\.locale, Locale(identifier: "zh_CN"))
            .frame(maxWidth: .infinity)
            .background {
                Panorama(name: "dawn")
                    .overlay {
                        LinearGradient(colors: [Night.ink, .clear, .clear],
                                       startPoint: .top, endPoint: .bottom)
                    }
                    .overlay {
                        LinearGradient(stops: [
                            .init(color: .clear, location: 0),
                            .init(color: Night.ink.opacity(0.62), location: 0.36),
                            .init(color: Night.ink.opacity(0.65), location: 0.59),
                            .init(color: .clear, location: 0.78)
                        ], startPoint: .leading, endPoint: .trailing)
                    }
                    .allowsHitTesting(false)
            }
            .padding(.horizontal, -Night.margin)
    }

    private var repeatSelector: some View {
        VStack(alignment: .leading, spacing: 10) {
            HStack {
                Text("重复").font(.headline)
                Spacer()
                Text(repeatDescription(alarm))
                    .font(.subheadline)
                    .multilineTextAlignment(.trailing)
                    .foregroundStyle(alarm.weekdays.isEmpty ? Night.muted : Night.apricot)
            }
            LazyVGrid(columns: Array(repeating: GridItem(.flexible(), spacing: 6),
                                     count: typeSize.isAccessibilitySize ? 4 : 7), spacing: 8) {
                ForEach(weekdays, id: \.self) { day in
                    let selected = alarm.weekdays.contains(day)
                    Button {
                        if selected { alarm.weekdays.remove(day) }
                        else { alarm.weekdays.insert(day) }
                    } label: {
                        Text(weekday(day))
                            .font(.body.weight(.medium))
                            .foregroundStyle(selected ? Night.ink : Night.paper)
                            .padding(.vertical, 6)
                            .frame(maxWidth: .infinity, minHeight: 46)
                            .background(selected ? Night.apricot : Night.raised, in: Capsule())
                            .overlay(Capsule().strokeBorder(selected ? Night.apricot : Night.line))
                            .contentShape(Capsule())
                    }
                    .buttonStyle(.plain)
                    .accessibilityLabel("周\(weekday(day))")
                    .accessibilityValue(selected ? "已选择" : "未选择")
                    .accessibilityIdentifier("repeat-\(day)")
                }
            }
        }
    }

    private var soundSelector: some View {
        VStack(alignment: .leading, spacing: 8) {
            HStack(spacing: 12) {
                Text("铃声").font(.headline)
                    .fixedSize(horizontal: true, vertical: false)
                Spacer()
                Button {
                    if model.previewActive { model.stopPreview() }
                    else { model.preview(alarm.sound) }
                } label: {
                    Label(model.previewActive ? "停止试听" :
                            model.sleepEnd == nil ? "试听 10 秒" : "结束助眠并试听 10 秒",
                          systemImage: model.previewActive ? "stop.fill" : "play.fill")
                        .font(.subheadline.weight(.medium))
                        .multilineTextAlignment(.trailing)
                        .fixedSize(horizontal: false, vertical: true)
                        .padding(.horizontal, 12).padding(.vertical, 8)
                        .background(Night.apricot.opacity(0.1), in: RoundedRectangle(cornerRadius: 18))
                        .frame(minHeight: 44)
                        .contentShape(Rectangle())
                }
                .foregroundStyle(Night.apricot)
            }
            LazyVGrid(columns: [GridItem(typeSize.isAccessibilitySize ? .flexible() : .adaptive(minimum: tileWidth),
                                         spacing: 10)], spacing: 10) {
                ForEach(Sound.alarms) { sound in
                    soundTile(sound)
                }
            }
            .onChange(of: alarm.sound) { _, _ in model.stopPreview() }
        }
    }

    private func soundTile(_ sound: Sound) -> some View {
        let selected = alarm.sound == sound.id
        let tint = soundTint(sound)
        return Button {
            alarm.sound = sound.id
        } label: {
            HStack(spacing: 8) {
                Image(systemName: sound.symbol)
                    .font(.system(size: 17, weight: .medium))
                    .foregroundStyle(tint)
                    .frame(width: 34, height: 34)
                    .background(tint.opacity(0.1), in: Circle())
                Text(sound.name)
                    .font(.subheadline.weight(.medium))
                    .multilineTextAlignment(.leading)
                    .fixedSize(horizontal: false, vertical: true)
                Spacer(minLength: 0)
                if selected { Image(systemName: "checkmark").font(.system(size: 14, weight: .bold)) }
            }
            .foregroundStyle(selected ? Night.apricot : Night.paper)
            .padding(.horizontal, 10).padding(.vertical, 10)
            .frame(maxWidth: .infinity, minHeight: 58)
            .background(selected ? Night.apricot.opacity(0.12) : Night.raised, in: RoundedRectangle(cornerRadius: 16))
            .overlay(RoundedRectangle(cornerRadius: 16).strokeBorder(selected ? Night.apricot : .clear))
            .contentShape(RoundedRectangle(cornerRadius: 16))
        }
        .buttonStyle(.plain)
        .accessibilityLabel(sound.name)
        .accessibilityValue(selected ? "已选择" : "未选择")
        .accessibilityIdentifier("alarm-sound-\(sound.id)")
    }

    private func soundTint(_ sound: Sound) -> Color {
        switch sound.symbol {
        case "bell": Color(red: 188/255, green: 213/255, blue: 1)
        case "wind": Night.mint
        case "waveform": Color(red: 196/255, green: 184/255, blue: 253/255)
        case "sparkles": Color(red: 1, green: 190/255, blue: 176/255)
        case "bird": Color(red: 189/255, green: 220/255, blue: 178/255)
        default: Night.apricot
        }
    }
}
