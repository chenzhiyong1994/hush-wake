import SwiftUI
import HushWakeCore

struct AlarmListView: View {
    @EnvironmentObject private var model: AppModel
    @Binding var editing: Alarm?

    var body: some View {
        let next = model.nextAlarm
        let others = model.saved.alarms.filter { $0.id != next?.0.id }
        GeometryReader { bounds in
            List {
                header(next, inset: bounds.safeAreaInsets.top)
                    .listRowInsets(EdgeInsets())
                    .listRowSeparator(.hidden)
                    .listRowBackground(Color.clear)
                    .swipeActions {
                        if let (alarm, _) = next { deleteButton(alarm) }
                    }

                alertSettings
                    .listRowSeparator(.hidden)
                    .listRowBackground(Color.clear)

                if !others.isEmpty {
                    HStack {
                        Text(next == nil ? "我的闹钟" : "其他闹钟").font(.headline)
                        Spacer()
                        Text("\(model.saved.alarms.count) / 8").font(.subheadline)
                            .foregroundStyle(Night.muted)
                            .accessibilityLabel("已保存 \(model.saved.alarms.count) 个闹钟，最多 8 个")
                    }
                    .padding(.top, 12)
                    .listRowSeparator(.hidden)
                    .listRowBackground(Color.clear)
                    ForEach(others) { alarm in
                        alarmRow(alarm)
                            .listRowSeparatorTint(Night.line)
                            .listRowBackground(Color.clear)
                            .swipeActions { deleteButton(alarm) }
                    }
                }

                Button { model.testAlarm() } label: {
                    Label("1 分钟测试", systemImage: "timer")
                        .font(.subheadline.weight(.medium))
                        .foregroundStyle(Night.apricot)
                        .frame(maxWidth: .infinity, minHeight: 48)
                }
                .buttonStyle(.plain)
                .accessibilityIdentifier("test-alarm")
                .accessibilityHint("添加一个 1 分钟后提醒的闹钟")
                .listRowSeparator(.hidden)
                .listRowBackground(Color.clear)
            }
            .listStyle(.plain)
            .scrollContentBackground(.hidden)
            .ignoresSafeArea(.container, edges: .top)
            .background(Night.ink.ignoresSafeArea())
            .foregroundStyle(Night.paper)
        }
    }

    private func header(_ next: (Alarm, Date)?, inset: CGFloat) -> some View {
        VStack(alignment: .leading, spacing: 0) {
            HStack {
                Text("悄醒").font(.title2.weight(.semibold)).accessibilityAddTraits(.isHeader)
                Spacer()
                if !model.saved.alarms.isEmpty {
                    addButton(iconOnly: true)
                }
            }
            .frame(minHeight: 48)
            Spacer(minLength: 42)
            if let (alarm, date) = next {
                HStack(alignment: .bottom, spacing: 8) {
                    Button { editing = alarm } label: {
                        VStack(alignment: .leading, spacing: 4) {
                            Text(alarm.snoozedUntil == nil ? "下一次响铃" : "稍后提醒")
                                .font(.subheadline.weight(.medium)).foregroundStyle(Night.apricot)
                            Text(clockTime(date))
                                .font(.system(size: 76, weight: .light)).monospacedDigit()
                                .lineLimit(1).minimumScaleFactor(0.56)
                            Text(dateSummary(date)).font(.subheadline)
                            HStack(spacing: 6) {
                                Text(alarm.label).font(.headline).lineLimit(2)
                                Image(systemName: "chevron.right").font(.caption)
                            }
                            .padding(.top, 12)
                            Text(repeatDescription(alarm)).font(.footnote).foregroundStyle(Night.muted)
                        }
                        .frame(maxWidth: .infinity, alignment: .leading)
                        .contentShape(Rectangle())
                    }
                    .buttonStyle(.plain)
                    .accessibilityHint("编辑闹钟")
                    .accessibilityIdentifier("alarm-\(alarm.label)")
                    enabledSwitch(alarm)
                }
            } else {
                Text(model.saved.alarms.isEmpty ? "还没有闹钟" : "闹钟已关闭")
                    .font(.largeTitle.weight(.light))
                if model.saved.alarms.isEmpty {
                    addButton(iconOnly: false).padding(.top, 24)
                }
            }
        }
        .padding(.horizontal, Night.margin)
        .padding(.top, inset + 8)
        .padding(.bottom, 24)
        .frame(minHeight: 300 + inset, alignment: .top)
        .background { Panorama(name: "dawn") }
    }

    private func addButton(iconOnly: Bool) -> some View {
        Button { editing = Alarm() } label: {
            if iconOnly {
                Image(systemName: "plus").font(.title2)
                    .frame(width: 46, height: 46)
                    .background(Night.raised.opacity(0.8), in: Circle())
            } else {
                Label("添加闹钟", systemImage: "plus")
                    .font(.headline).foregroundStyle(Night.ink)
                    .padding(.horizontal, 22).padding(.vertical, 14)
                    .background(Night.apricot, in: Capsule())
            }
        }
        .buttonStyle(.plain)
        .accessibilityLabel("添加闹钟").accessibilityIdentifier("add-alarm")
    }

    private func enabledSwitch(_ alarm: Alarm) -> some View {
        Toggle("启用 \(alarm.label)", isOn: Binding(
            get: { alarm.enabled }, set: { _ in model.toggle(alarm) }
        ))
        .labelsHidden()
        .tint(Night.apricot)
        .fixedSize()
        .frame(minHeight: 44)
    }

    private func deleteButton(_ alarm: Alarm) -> some View {
        Button(role: .destructive) { model.delete(alarm) } label: {
            Label("删除", systemImage: "trash")
        }
    }

    private func alarmRow(_ alarm: Alarm) -> some View {
        HStack(spacing: 12) {
            Button { editing = alarm } label: {
                VStack(alignment: .leading, spacing: 5) {
                    Text(String(format: "%02d:%02d", alarm.hour, alarm.minute))
                        .font(.largeTitle.weight(.light)).monospacedDigit()
                        .foregroundStyle(alarm.enabled ? Night.paper : Night.muted)
                    Text("\(alarm.label) · \(repeatDescription(alarm))")
                        .font(.subheadline).foregroundStyle(Night.muted)
                    if let date = alarm.snoozedUntil {
                        Text("稍后提醒 · \(clockTime(date))").font(.footnote).foregroundStyle(Night.apricot)
                    }
                }
                .frame(maxWidth: .infinity, alignment: .leading)
                .contentShape(Rectangle())
            }
            .buttonStyle(.plain)
            .accessibilityHint("编辑闹钟")
            .accessibilityIdentifier("alarm-\(alarm.label)")
            enabledSwitch(alarm)
        }
        .padding(.vertical, 8)
    }

    private var alertSettings: some View {
        VStack(alignment: .leading, spacing: 12) {
            OutputStatus()
            ReminderNotice()
            if !model.notificationAllowed {
                ViewThatFits(in: .horizontal) {
                    HStack(spacing: 20) { notificationOptions }
                    VStack(alignment: .leading, spacing: 0) { notificationOptions }
                }
                .font(.subheadline.weight(.medium))
                .buttonStyle(.plain)
                .foregroundStyle(Night.apricot)
            }
        }
    }

    @ViewBuilder private var notificationOptions: some View {
        Button("开启无声通知") { model.requestNotifications() }.frame(minHeight: 44)
        Button("系统设置") { openSettings() }.frame(minHeight: 44)
    }

    private func dateSummary(_ date: Date) -> String {
        let calendar = Calendar.current
        let day: String
        if calendar.isDateInToday(date) { day = "今天" }
        else if calendar.isDateInTomorrow(date) { day = "明天" }
        else { day = date.formatted(.dateTime.month().day().weekday().locale(Locale(identifier: "zh_CN"))) }
        let minutes = max(1, Int(ceil(date.timeIntervalSince(model.now) / 60)))
        if minutes >= 24 * 60 { return day }
        let remaining: String
        if minutes < 60 { remaining = "\(minutes) 分钟后" }
        else if minutes.isMultiple(of: 60) { remaining = "\(minutes / 60) 小时后" }
        else { remaining = "\(minutes / 60) 小时 \(minutes % 60) 分钟后" }
        return "\(day) · \(remaining)"
    }
}

func clockTime(_ date: Date) -> String {
    let fields = Calendar.current.dateComponents([.hour, .minute], from: date)
    return String(format: "%02d:%02d", fields.hour ?? 0, fields.minute ?? 0)
}

let weekdays = [2, 3, 4, 5, 6, 7, 1]
func weekday(_ day: Int) -> String { ["日", "一", "二", "三", "四", "五", "六"][day - 1] }

func repeatDescription(_ alarm: Alarm) -> String {
    if alarm.weekdays.isEmpty { return "单次" }
    if alarm.weekdays.count == 7 { return "每天" }
    if alarm.weekdays == [2, 3, 4, 5, 6] { return "周一至周五" }
    if alarm.weekdays == [1, 7] { return "周末" }
    return "周" + weekdays.filter { alarm.weekdays.contains($0) }.map(weekday).joined(separator: "、")
}
