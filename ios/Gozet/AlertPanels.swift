import SwiftUI

extension AlertSensitivity {
    var label: String { "sens_" + rawValue }
}

extension Int {
    /// A minute of the day as Android writes it: 21:00.
    var clock: String { String(format: "%02d:%02d", self / 60, self % 60) }
}

/// A few short choices side by side, one of them chosen (Android's ChoiceChips).
struct ChoiceChips<Value: Hashable>: View {
    let options: [Value]
    @Binding var chosen: Value
    /// On a group's own colour the others take the page's.
    var page = false
    /// As in Gelişmiş arama's drawing: four stand side by side.
    var tight = false
    let name: (Value) -> String

    var body: some View {
        FlowRows(spacing: 8) {
            ForEach(options, id: \.self) { o in
                let on = o == chosen
                Button { chosen = o } label: {
                    Text(verbatim: name(o)).typo(tight ? 14 : 14.5, 20, on && !tight ? .semibold : .medium).monospacedDigit()
                        .foregroundStyle(on ? Color("OnSelected") : Color("Ink"))
                        .padding(.horizontal, tight ? 13 : 16)
                        .frame(minWidth: 48, minHeight: tight ? 40 : 38)
                        .background(on ? AnyShapeStyle(Color("Selected")) : page ? AnyShapeStyle(PageFill()) : AnyShapeStyle(Color("Card")), in: Capsule())
                        .touch(0, 4)
                }
                .buttonStyle(.plain)
                .accessibilityAddTraits(on ? .isSelected : [])
            }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
    }
}

/// How sure an alert has to be, how many may come in an hour, and whether one outlet is enough.
struct AlertFrequencyPanel: View {
    @EnvironmentObject private var model: AppModel

    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            PanelTitle(text: Text("alert_sensitivity"))
            ChoiceChips(options: AlertSensitivity.allCases, chosen: $model.settings.sensitivity) { NSLocalizedString($0.label, comment: "") }
                .padding(.top, 14)
            GroupTitle("alerts_per_hour").padding(.top, 20)
            ChoiceChips(options: [1, 2, 3, 5, 10], chosen: $model.settings.alertsPerHour) { String($0) }
                .padding(.top, 8)
            SwitchRow(Text("single_breaking"), on: $model.settings.singleBreaking)
                .padding(.horizontal, -16)
                .padding(.top, 12)
        }
        .padding(.horizontal, 20)
    }
}

/// Günün Özeti's times: a tap changes one, the cross removes it while another is left.
struct DigestTimesPanel: View {
    @EnvironmentObject private var model: AppModel
    /// What the wheel is open for: one of the times, or a new one.
    private enum Edit: Equatable { case none, new, time(Int) }
    @State private var edit = Edit.none
    @State private var date = Date()

    private var times: [Int] { model.settings.digestTimes }

    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            PanelTitle(text: Text("digest_times")).padding(.bottom, 6)
            if edit == .none { list } else { wheel }
        }
        .padding(.horizontal, 20)
    }

    private var list: some View {
        VStack(alignment: .leading, spacing: 0) {
            ForEach(times, id: \.self) { t in
                HStack(spacing: 0) {
                    Button { open(.time(t), at: t) } label: {
                        HStack(spacing: 12) {
                            Ico("timer", 20).foregroundStyle(Color("Muted"))
                            Text(verbatim: t.clock).typo(17, 24, .semibold).monospacedDigit()
                            Ico("edit", 16).foregroundStyle(Color("Muted"))
                            Spacer(minLength: 0)
                        }
                        .foregroundStyle(Color("Ink"))
                        .frame(minHeight: 52)
                        .contentShape(Rectangle())
                    }
                    .accessibilityLabel(Text(verbatim: t.clock))
                    .accessibilityHint(Text("common.change"))
                    if times.count > 1 {
                        Button { withAnimation { model.settings.digestTimes = AppSettings.times(times.filter { $0 != t }) } } label: {
                            Ico("close", 20).foregroundStyle(Color("Muted")).frame(width: 48, height: 52).contentShape(Rectangle())
                        }
                        .accessibilityLabel(Text(verbatim: String(format: NSLocalizedString("remove_time", comment: ""), t.clock)))
                    }
                }
                .buttonStyle(.plain)
                GroupLine(leading: 0)
            }
            Button { open(.new, at: 9 * 60) } label: {
                HStack(spacing: 8) {
                    Ico("add", 18)
                    Text("add_time").typo(15.5, 22, .semibold)
                }
                .foregroundStyle(Color("AccentColor"))
                .frame(minHeight: 52)
                .contentShape(Rectangle())
            }
            .buttonStyle(.plain)
        }
    }

    private var wheel: some View {
        VStack(spacing: 6) {
            DatePicker("digest_times", selection: $date, displayedComponents: .hourAndMinute)
                .datePickerStyle(.wheel)
                .labelsHidden()
                // Android's clock and the list above count to 24.
                .environment(\.locale, Locale(identifier: "tr_TR"))
                .frame(maxWidth: .infinity)
            HStack(spacing: 8) {
                Spacer(minLength: 0)
                button("cancel") { edit = .none }
                button("common.ok") {
                    let c = Calendar.current.dateComponents([.hour, .minute], from: date)
                    let new = (c.hour ?? 0) * 60 + (c.minute ?? 0)
                    if case .time(let old) = edit { model.settings.setDigestTime(old, new) } else { model.settings.setDigestTime(nil, new) }
                    edit = .none
                }
            }
        }
    }

    private func button(_ title: LocalizedStringKey, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            Text(title).typo(15.5, 22, .semibold).foregroundStyle(Color("AccentColor")).padding(.horizontal, 14).frame(minHeight: 46).contentShape(Rectangle())
        }
        .buttonStyle(.plain)
    }

    private func open(_ what: Edit, at minute: Int) {
        date = Calendar.current.date(bySettingHour: minute / 60, minute: minute % 60, second: 0, of: Date()) ?? Date()
        edit = what
    }
}
