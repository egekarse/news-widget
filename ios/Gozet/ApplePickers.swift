#if DEBUG
import SwiftUI

/// Apple's own date and time pickers for pictures (-applepicker calendar | time), as the system draws them: only the tint and the
/// page behind them are Gözet's. Not part of the app.
struct ApplePickers: View {
    static var asked: String? {
        let a = ProcessInfo.processInfo.arguments
        guard let i = a.firstIndex(of: "-applepicker"), i + 1 < a.count else { return nil }
        return a[i + 1]
    }

    private static func day(_ y: Int, _ m: Int, _ d: Int) -> Date { Calendar(identifier: .gregorian).date(from: DateComponents(year: y, month: m, day: d, hour: 21, minute: 0))! }
    @State private var date = ProcessInfo.processInfo.arguments.contains("-in2010") ? Self.day(2010, 6, 14) : Date()
    @State private var time = Self.day(2026, 12, 27)

    var body: some View {
        VStack {
            if Self.asked == "time" {
                DatePicker(selection: $time, displayedComponents: .hourAndMinute) { EmptyView() }.datePickerStyle(.wheel).labelsHidden()
            } else {
                DatePicker(selection: $date, in: Self.day(2005, 1, 1)...Date(), displayedComponents: .date) { EmptyView() }.datePickerStyle(.graphical)
            }
            Spacer(minLength: 0)
        }
        .padding(.horizontal, 16)
        .padding(.top, 40)
        .frame(maxWidth: .infinity, maxHeight: .infinity)
        .tint(Color("AccentColor"))
        .background(Color("Paper").ignoresSafeArea())
    }
}
#endif
