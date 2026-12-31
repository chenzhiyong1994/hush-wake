import SwiftUI
import HushWakeCore

struct AlarmEditor: View {
    @EnvironmentObject private var model: AppModel
    @Environment(\.dismiss) private var dismiss
    @Environment(\.dynamicTypeSize) private var typeSize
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
                VStack(alignment: .leading, spacing: 22) {
                    DatePicker("响铃时间", selection: $time, displayedComponents: .hourAndMinute)
                        .datePickerStyle(.wheel)
                        .labelsHidden()
                        .frame(maxWidth: .infinity)
                        .environment(\.locale, Locale(identifier: "zh_CN"))
                    TextField("闹钟名称", text: $alarm.label)
                        .padding(.horizontal, 16).padding(.vertical, 14)
                        .background(Night.raised, in: RoundedRectangle(cornerRadius: 14))
                        .accessibilityIdentifier("alarm-label")
                    repeatSelector
                    Divider().overlay(Night.line)
                    soundSelector
                    if currentAlarm?.enabled == false {
                        Text("闹钟已关闭，保存后可在列表中开启。")
                            .font(.footnote).foregroundStyle(Night.muted)
                    } else {
                        ReminderNotice()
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

    private var repeatSelector: some View {
        VStack(alignment: .leading, spacing: 14) {
            HStack {
                Text("重复").font(.headline)
                Spacer()
                Text(repeatDescription(alarm)).font(.subheadline).foregroundStyle(Night.muted)
            }
            LazyVGrid(columns: Array(repeating: GridItem(.flexible(), spacing: 0),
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
                            .padding(6)
                            .frame(minWidth: 38, minHeight: 38)
                            .background(selected ? Night.apricot : Night.raised, in: Circle())
                            .frame(maxWidth: .infinity, minHeight: 44)
                            .contentShape(Rectangle())
                    }
                    .buttonStyle(.plain)
                    .accessibilityLabel("周\(weekday(day))")
                    .accessibilityValue(selected ? "已选择" : "未选择")
                    .accessibilityIdentifier("repeat-\(day)")
                }
            }
            .padding(.horizontal, -6)
            Text("不选日期，只响一次。").font(.footnote).foregroundStyle(Night.muted)
        }
    }

    private var soundSelector: some View {
        VStack(alignment: .leading, spacing: 12) {
            HStack {
                Text("铃声").font(.headline)
                Spacer()
                Picker("铃声", selection: $alarm.sound) {
                    ForEach(Sound.alarms) { Text($0.name).tag($0.id) }
                }
                .labelsHidden()
                .pickerStyle(.menu)
                .onChange(of: alarm.sound) { _, _ in model.stopPreview() }
            }
            Button {
                if model.previewActive { model.stopPreview() }
                else { model.preview(alarm.sound) }
            } label: {
                Label(model.previewActive ? "停止试听" :
                        model.sleepEnd == nil ? "试听 10 秒" : "结束助眠并试听 10 秒",
                      systemImage: model.previewActive ? "stop.fill" : "play.fill")
            }
            .buttonStyle(ActionButton(primary: false))
            OutputStatus()
        }
    }
}

struct RingingView: View {
    @EnvironmentObject private var model: AppModel
    let alarm: Alarm

    var body: some View {
        GeometryReader { bounds in
            ScrollView {
                VStack(alignment: .leading, spacing: 18) {
                    Text("闹钟").font(.title2.weight(.medium)).foregroundStyle(Night.apricot)
                    Text(clockTime(model.now))
                        .font(.system(size: 84, weight: .light)).monospacedDigit()
                        .lineLimit(1).minimumScaleFactor(0.6)
                    Text(alarm.label).font(.title2)
                    OutputStatus()
                    if !model.isPlaying {
                        Button { model.playReminder() } label: {
                            Label("手动播放", systemImage: "play.fill")
                                .frame(minHeight: 44)
                        }
                        .foregroundStyle(Night.apricot)
                    }
                    Spacer(minLength: 36)
                    Text("本次提醒最多 2 分钟").font(.footnote).foregroundStyle(Night.muted)
                }
                .padding(.top, 54)
                .frame(maxWidth: 560, minHeight: bounds.size.height, alignment: .topLeading)
                .padding(.horizontal, 24)
                .padding(.bottom, 12)
            }
            .frame(maxWidth: .infinity)
        }
        .background(alignment: .top) {
            Panorama(name: "dawn").frame(height: 410).ignoresSafeArea(edges: .top)
        }
        .background(Night.ink.ignoresSafeArea())
        .safeAreaInset(edge: .bottom) {
            VStack(spacing: 12) {
                Button("停止提醒") { model.dismissAlarm() }
                    .buttonStyle(ActionButton())
                    .accessibilityIdentifier("stop-alarm")
                if !alarm.snoozeUsed {
                    Button("稍后 5 分钟") { model.snooze() }
                        .buttonStyle(ActionButton(primary: false))
                }
            }
            .frame(maxWidth: 560)
            .padding(.horizontal, 24).padding(.vertical, 16)
            .frame(maxWidth: .infinity)
            .background(Night.ink)
        }
        .foregroundStyle(Night.paper)
    }
}
