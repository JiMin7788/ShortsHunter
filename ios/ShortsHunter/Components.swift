import SwiftUI

// SwiftUI counterparts of the shared components in 04 §5 (same names, same roles, Theme tokens only).

/// Wraps every screen: brand background and tint.
struct ShortsHunterTheme: ViewModifier {
    func body(content: Content) -> some View {
        content
            .tint(Theme.primary)
            .foregroundStyle(Theme.onSurface)
            .background(Theme.background.ignoresSafeArea())
    }
}

extension View {
    func shortsHunterTheme() -> some View { modifier(ShortsHunterTheme()) }
}

/// Filled primary button: `onPrimary` label on `primary` (04 §2/§8.8 — readable in light and dark, unlike the
/// system prominent style's fixed white label), at least 48 pt high. Used for every prominent action.
struct PrimaryButtonStyle: ButtonStyle {
    @Environment(\.isEnabled) private var isEnabled

    func makeBody(configuration: Configuration) -> some View {
        configuration.label
            .font(Theme.Typography.label)
            .foregroundStyle(Theme.onPrimary)
            .padding(.horizontal, Theme.Space.l)
            .frame(minHeight: Theme.minTouchTarget)
            .background(Theme.primary, in: RoundedRectangle(cornerRadius: Theme.Radius.medium))
            .opacity(isEnabled ? (configuration.isPressed ? 0.8 : 1) : 0.5)
    }
}

/// Rounded `surfaceContainer` card (medium shape, no elevation).
struct Card<Content: View>: View {
    private let content: Content

    init(@ViewBuilder content: () -> Content) {
        self.content = content()
    }

    var body: some View {
        VStack(alignment: .leading, spacing: Theme.Space.m) { content }
            .padding(Theme.Space.l)
            .frame(maxWidth: .infinity, alignment: .leading)
            .background(Theme.surfaceContainer, in: RoundedRectangle(cornerRadius: Theme.Radius.medium))
    }
}

/// Settings / Stats section title (divider + `titleMedium` in `primary`).
struct SectionHeader: View {
    let text: LocalizedStringKey

    var body: some View {
        VStack(alignment: .leading, spacing: Theme.Space.s) {
            Rectangle().fill(Theme.outlineVariant).frame(height: 1)
            Text(text)
                .font(Theme.Typography.section)
                .foregroundStyle(Theme.primary)
                .accessibilityAddTraits(.isHeader)
        }
        .padding(.top, Theme.Space.l)
    }
}

/// Home "am I protected?" card: `primaryContainer` when active, `errorContainer` when off.
struct HeroStatusCard: View {
    let active: Bool
    let title: Text
    let detail: Text
    var onClick: (() -> Void)?

    var body: some View {
        let content = HStack(alignment: .top, spacing: Theme.Space.l) {
            Image(systemName: active ? "checkmark.shield.fill" : "exclamationmark.shield.fill")
                .font(.largeTitle)
                .accessibilityHidden(true)
            VStack(alignment: .leading, spacing: Theme.Space.xs) {
                title.font(Theme.Typography.hero)
                detail.font(Theme.Typography.body)
            }
            Spacer(minLength: 0)
            if onClick != nil {
                Image(systemName: "chevron.right").accessibilityHidden(true)
            }
        }
        .foregroundStyle(active ? Theme.onPrimaryContainer : Theme.onErrorContainer)
        .padding(Theme.Space.xl)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(active ? Theme.primaryContainer : Theme.errorContainer,
                    in: RoundedRectangle(cornerRadius: Theme.Radius.large))

        if let onClick {
            Button(action: onClick) { content }.buttonStyle(.plain)
        } else {
            content.accessibilityElement(children: .combine)
        }
    }
}

/// One number + label (stats grid). `positive` numbers use the success color (04 §1.3).
struct StatTile: View {
    let value: Text
    let label: LocalizedStringKey
    var positive = false

    var body: some View {
        VStack(alignment: .leading, spacing: Theme.Space.xs) {
            value
                .font(Theme.Typography.hero)
                .foregroundStyle(positive ? Theme.secondary : Theme.onSurface)
                .lineLimit(1)
                .minimumScaleFactor(0.6)
            Text(label)
                .font(Theme.Typography.label)
                .foregroundStyle(Theme.onSurfaceVariant)
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .padding(Theme.Space.m)
        .background(Theme.surfaceContainer, in: RoundedRectangle(cornerRadius: Theme.Radius.medium))
        .accessibilityElement(children: .combine)
    }
}

/// Caption text (`bodySmall` in `onSurfaceVariant`).
struct Caption: View {
    let text: LocalizedStringKey

    var body: some View {
        Text(text)
            .font(Theme.Typography.caption)
            .foregroundStyle(Theme.onSurfaceVariant)
            .fixedSize(horizontal: false, vertical: true)
    }
}

/// Boolean setting.
struct SwitchRow: View {
    let label: LocalizedStringKey
    @Binding var isOn: Bool
    var caption: LocalizedStringKey?

    var body: some View {
        Toggle(isOn: $isOn) {
            VStack(alignment: .leading, spacing: Theme.Space.xs) {
                Text(label).font(Theme.Typography.body)
                if let caption {
                    Text(caption).font(Theme.Typography.caption).foregroundStyle(Theme.onSurfaceVariant)
                }
            }
        }
        .frame(minHeight: Theme.minTouchTarget)
    }
}

/// Numeric setting; commits when the slider is released (or on each stepper tap).
struct IntSliderRow: View {
    let label: LocalizedStringKey
    let value: Int
    let range: ClosedRange<Int>
    let step: Int
    let valueText: (Int) -> Text
    let onCommit: (Int) -> Void
    @State private var draft: Double?

    init(label: LocalizedStringKey, value: Int, range: ClosedRange<Int>, step: Int,
         valueText: @escaping (Int) -> Text, onCommit: @escaping (Int) -> Void) {
        self.label = label
        self.value = value
        self.range = range
        self.step = step
        self.valueText = valueText
        self.onCommit = onCommit
    }

    var body: some View {
        let shown = draft.map { Int($0.rounded()) } ?? value
        VStack(alignment: .leading, spacing: Theme.Space.s) {
            HStack {
                Text(label).font(Theme.Typography.body)
                Spacer()
                valueText(shown).font(Theme.Typography.label).foregroundStyle(Theme.primary)
            }
            HStack(spacing: Theme.Space.s) {
                Slider(
                    value: Binding(get: { draft ?? Double(value) }, set: { draft = $0 }),
                    in: Double(range.lowerBound)...Double(range.upperBound),
                    step: Double(step),
                    onEditingChanged: { editing in
                        if !editing, let d = draft {
                            onCommit(Int(d.rounded()))
                            draft = nil
                        }
                    }
                )
                .accessibilityValue(valueText(shown))
                Stepper(
                    onIncrement: { onCommit(min(range.upperBound, value + step)) },
                    onDecrement: { onCommit(max(range.lowerBound, value - step)) }
                ) {
                    Text(label)
                }
                .labelsHidden()
            }
        }
    }
}

/// 24 h time row (minute of day).
struct TimeRow: View {
    let label: LocalizedStringKey
    let minuteOfDay: Int
    let onPicked: (Int) -> Void

    var body: some View {
        DatePicker(selection: Binding(get: { Self.date(minuteOfDay) }, set: { onPicked(Self.minute($0)) }),
                   displayedComponents: .hourAndMinute) {
            Text(label).font(Theme.Typography.body)
        }
        .frame(minHeight: Theme.minTouchTarget)
    }

    private static func date(_ minute: Int) -> Date {
        Calendar.current.date(bySettingHour: minute / 60, minute: minute % 60, second: 0, of: Date()) ?? Date()
    }

    private static func minute(_ date: Date) -> Int {
        let c = Calendar.current.dateComponents([.hour, .minute], from: date)
        return (c.hour ?? 0) * 60 + (c.minute ?? 0)
    }
}

/// Row that opens another screen, sheet or system setting (chevron).
struct NavRow: View {
    let label: LocalizedStringKey
    var value: Text?
    let onClick: () -> Void

    var body: some View {
        Button(action: onClick) {
            HStack {
                Text(label).font(Theme.Typography.body).foregroundStyle(Theme.onSurface)
                Spacer()
                if let value {
                    value.font(Theme.Typography.label).foregroundStyle(Theme.onSurfaceVariant)
                }
                Image(systemName: "chevron.right").foregroundStyle(Theme.onSurfaceVariant).accessibilityHidden(true)
            }
            .frame(minHeight: Theme.minTouchTarget)
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
    }
}

/// Lead decision Q4: Motion & Fitness is denied, so steps can't be counted and the shield stays. Explains why,
/// opens Settings and points to emergency unlock (status problem → `errorContainer`, 04 §2).
struct MotionDeniedCard: View {
    let emergencyLeft: Int
    let onOpenSettings: () -> Void

    var body: some View {
        VStack(alignment: .leading, spacing: Theme.Space.s) {
            HStack(alignment: .firstTextBaseline, spacing: Theme.Space.s) {
                Image(systemName: "exclamationmark.triangle.fill").accessibilityHidden(true)
                Text("motion_denied_title").font(Theme.Typography.label)
            }
            Text("motion_denied_body")
                .font(Theme.Typography.body)
                .fixedSize(horizontal: false, vertical: true)
            Button("onb_open_settings", action: onOpenSettings)
                .buttonStyle(PrimaryButtonStyle())
                .frame(minHeight: Theme.minTouchTarget)
            if emergencyLeft > 0 {
                Text("walk_emergency_hint \(emergencyLeft)").font(Theme.Typography.caption)
            } else {
                Text("overlay_emergency_none").font(Theme.Typography.caption)
            }
        }
        .foregroundStyle(Theme.onErrorContainer)
        .padding(Theme.Space.l)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(Theme.errorContainer, in: RoundedRectangle(cornerRadius: Theme.Radius.medium))
    }
}

/// 7-day bars (`primary`); today's bar is `secondary` on a siren-free day (04 §2 usage rules).
struct WeeklyBarChart: View {
    let values: [Int]
    let labels: [String]
    let todayGood: Bool
    let description: Text

    var body: some View {
        let maxValue = max(values.max() ?? 0, 1)
        HStack(alignment: .bottom, spacing: Theme.Space.s) {
            ForEach(values.indices, id: \.self) { i in
                VStack(spacing: Theme.Space.xs) {
                    Text(verbatim: "\(values[i])")
                        .font(Theme.Typography.caption)
                        .foregroundStyle(Theme.onSurfaceVariant)
                    GeometryReader { geo in
                        let h = max(4, geo.size.height * CGFloat(values[i]) / CGFloat(maxValue))
                        VStack {
                            Spacer(minLength: 0)
                            RoundedRectangle(cornerRadius: Theme.Space.xs)
                                .fill(i == values.count - 1 && todayGood ? Theme.secondary : Theme.primary)
                                .frame(height: h)
                        }
                    }
                    .frame(height: 120)
                    Text(verbatim: labels.indices.contains(i) ? labels[i] : "")
                        .font(Theme.Typography.caption)
                        .foregroundStyle(Theme.onSurfaceVariant)
                }
                .frame(maxWidth: .infinity)
            }
        }
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(description)
    }
}
