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
                header(next, inset: bounds.safeAreaInsets.top, height: bounds.size.height)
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
                        .frame(maxWidth: .infinity, minHeight: 50)
                        .background(Night.apricot.opacity(0.07), in: Capsule())
                        .overlay(Capsule().strokeBorder(Night.apricot.opacity(0.24)))
                }
                .buttonStyle(.plain)
                .padding(.vertical, 6)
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

    private func header(_ next: (Alarm, Date)?, inset: CGFloat, height: CGFloat) -> some View {
        let sceneHeight = min(468, max(274, height * (next == nil ? 0.52 : 0.43))) + inset
        return VStack(spacing: 0) {
            VStack(alignment: .leading, spacing: 0) {
                HStack {
                    Text("悄醒").font(.title2.weight(.semibold)).accessibilityAddTraits(.isHeader)
                    Spacer()
                    if !model.saved.alarms.isEmpty { addButton(iconOnly: true) }
                }
                .frame(minHeight: 48)
                Spacer(minLength: 18)
                if let (alarm, date) = next {
                    Button { editing = alarm } label: {
                        VStack(alignment: .leading, spacing: 5) {
                            Label(alarm.snoozedUntil == nil ? "下一次响铃" : "稍后提醒",
                                  systemImage: "sunrise")
                                .font(.subheadline.weight(.medium)).foregroundStyle(Night.apricot)
                            Text(clockTime(date))
                                .font(.system(size: 84, weight: .light)).monospacedDigit()
                                .lineLimit(1).minimumScaleFactor(0.52)
                            Text(dateSummary(date)).font(.subheadline.weight(.medium))
                        }
                        .shadow(color: Night.ink.opacity(0.55), radius: 5, y: 1)
                        .frame(maxWidth: .infinity, alignment: .leading)
                        .contentShape(Rectangle())
                    }
                    .buttonStyle(.plain)
                    .accessibilityHint("编辑闹钟")
                    Spacer(minLength: 98)
                } else {
                    Text(model.saved.alarms.isEmpty ? "还没有闹钟" : "闹钟已关闭")
                        .font(.largeTitle.weight(.light))
                    Spacer(minLength: 92)
                    if model.saved.alarms.isEmpty { addButton(iconOnly: false) }
                }
            }
            .padding(.horizontal, Night.margin)
            .padding(.top, inset + 8)
            .padding(.bottom, 14)
            .frame(minHeight: sceneHeight)
            .background {
                Panorama(name: "dawn", alignSun: true)
                    .overlay { DawnHalo() }
            }
            if let (alarm, date) = next {
                focusPanel(alarm, date)
                    .padding(.horizontal, Night.margin)
                    .padding(.top, -70)
            }
        }
        .padding(.bottom, 12)
    }

    private func focusPanel(_ alarm: Alarm, _ date: Date) -> some View {
        let sound = Sound.alarms.first { $0.id == alarm.sound }?.name
        let detail = [repeatDescription(alarm), sound].compactMap { $0 }.joined(separator: " · ")
        let shape = RoundedRectangle(cornerRadius: 26, style: .continuous)
        return VStack(spacing: 13) {
            HStack(spacing: 8) {
                Button { editing = alarm } label: {
                    HStack(spacing: 12) {
                        Image(systemName: "alarm")
                            .font(.title3).foregroundStyle(Night.apricot)
                            .frame(width: 44, height: 44)
                            .background(Night.apricot.opacity(0.10), in: Circle())
                            .overlay(Circle().strokeBorder(Night.apricot.opacity(0.18)))
                        VStack(alignment: .leading, spacing: 4) {
                            HStack(spacing: 5) {
                                Text(alarm.label).font(.headline).lineLimit(2)
                                Image(systemName: "chevron.right").font(.caption2.bold())
                                    .foregroundStyle(Night.muted)
                            }
                            Text(detail).font(.footnote).foregroundStyle(Night.muted)
                        }
                    }
                    .frame(maxWidth: .infinity, minHeight: 50, alignment: .leading)
                    .contentShape(Rectangle())
                }
                .buttonStyle(.plain)
                .accessibilityHint("编辑闹钟")
                .accessibilityIdentifier("alarm-\(alarm.label)")
                enabledSwitch(alarm)
            }
            Rectangle().fill(Night.paper.opacity(0.1)).frame(height: 1)
            AlarmWeek(alarm: alarm, now: model.now, next: date)
        }
        .padding(15)
        .background(LinearGradient(colors: [Color(red: 0.18, green: 0.18, blue: 0.25).opacity(0.94),
                                             Night.raised, Night.raised.opacity(0.84)],
                                   startPoint: .topLeading, endPoint: .bottomTrailing), in: shape)
        .overlay(shape.strokeBorder(Night.apricot.opacity(0.22)))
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
                    .frame(maxWidth: .infinity, minHeight: 54)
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
        .frame(maxWidth: .infinity, alignment: .leading)
        .padding(.horizontal, 16)
        .padding(.top, 16)
        .padding(.bottom, model.notificationAllowed ? 16 : 6)
        .background(Night.raised.opacity(0.64), in: RoundedRectangle(cornerRadius: 20))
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
