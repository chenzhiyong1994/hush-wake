import SwiftUI
import HushWakeCore

/// Read-only detail for the focus alarm. The date and repeat rule are spoken above.
struct AlarmWeek: View {
    let alarm: Alarm
    let now: Date
    let next: Date

    private let calendar = Calendar.current

    private var dates: [Date] {
        let today = calendar.startOfDay(for: now)
        let lastStart = calendar.date(byAdding: .day, value: -6,
                                      to: calendar.startOfDay(for: next)) ?? today
        let start = max(today, lastStart)
        return (0..<7).compactMap { calendar.date(byAdding: .day, value: $0, to: start) }
    }

    var body: some View {
        HStack(spacing: 2) {
            ForEach(dates, id: \.self) { date in
                day(date)
            }
        }
        .accessibilityHidden(true)
    }

    private func day(_ date: Date) -> some View {
        let number = calendar.component(.weekday, from: date)
        let focus = calendar.isDate(date, inSameDayAs: next)
        let repeats = date > next && alarm.weekdays.contains(number)
        let tint = focus ? Night.ink : repeats ? Night.apricot : Night.muted
        return VStack(spacing: 5) {
            Text(weekday(number)).font(.system(size: 12, weight: .medium))
            Text(String(calendar.component(.day, from: date)))
                .font(.system(size: 18, weight: .medium)).monospacedDigit()
            Circle().fill(focus || repeats ? tint : Color.clear).frame(width: 4, height: 4)
        }
        .foregroundStyle(tint)
        .frame(maxWidth: .infinity)
        .padding(.vertical, 8)
        .background(focus ? Night.apricot : Color.clear, in: RoundedRectangle(cornerRadius: 18))
    }
}

/// Match the center of the sun in the 1536 × 1024 dawn artwork, including its off-center crop.
struct DawnHalo: View {
    var body: some View {
        Canvas { context, size in
            let scale = max(size.width / 1536, size.height / 1024)
            let x = (size.width - 1536 * scale) * 0.68 + 1132 * scale
            let y = (size.height - 1024 * scale) / 2 + 555 * scale
            let radius = min(size.width * 0.21, size.height * 0.24)
            context.translateBy(x: x, y: y)
            for factor: CGFloat in [1, 0.55] {
                var arc = Path()
                arc.addArc(center: .zero, radius: radius * factor, startAngle: .degrees(180),
                           endAngle: .degrees(360), clockwise: false)
                context.stroke(arc, with: .linearGradient(
                    Gradient(colors: [.clear, Night.paper.opacity(0.63), .clear]),
                    startPoint: CGPoint(x: -radius * factor, y: 0),
                    endPoint: CGPoint(x: radius * factor, y: 0)), lineWidth: 0.7)
            }
            for i in -14...14 {
                var tick = Path()
                let length: CGFloat = i.isMultiple(of: 5) ? 0.84 : 0.905
                tick.move(to: CGPoint(x: 0, y: -radius * 0.95))
                tick.addLine(to: CGPoint(x: 0, y: -radius * length))
                var rotated = context
                rotated.rotate(by: .degrees(Double(i * 6)))
                let opacity = 0.62 * (1 - Double(abs(i)) / 15)
                rotated.stroke(tick, with: .color(Night.paper.opacity(opacity)), lineWidth: 0.8)
            }
            var star = Path()
            star.move(to: CGPoint(x: 0, y: -radius * 1.08))
            star.addLine(to: CGPoint(x: 0, y: -radius * 0.92))
            star.move(to: CGPoint(x: -radius * 0.05, y: -radius))
            star.addLine(to: CGPoint(x: radius * 0.05, y: -radius))
            context.stroke(star, with: .color(Night.paper), lineWidth: 1.1)
        }
        .accessibilityHidden(true)
        .allowsHitTesting(false)
    }
}
