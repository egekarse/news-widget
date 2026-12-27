import SwiftUI

// The parts Gözet draws itself, so they look the same on both phones: pages with their own top row, grouped rows, the switch,
// the slider and the text field. VoiceOver meets them as the system's own controls.

/// The top of a page that opened over a tab: the back arrow at the left, the name in the middle.
struct PageBar<Trailing: View>: View {
    @Environment(\.dismiss) private var dismiss
    let title: Text
    /// What the buttons at the end take from the name's line, on both sides as it stands in the middle.
    var room: CGFloat = 56
    @ViewBuilder let trailing: Trailing

    var body: some View {
        ZStack {
            HStack(spacing: 0) {
                Button { dismiss() } label: { Ico("back", 26).frame(width: 52, height: 48).contentShape(Rectangle()) }
                    .accessibilityLabel(Text("common.back"))
                    .accessibilityIdentifier("back")
                Spacer()
                trailing
            }
            .buttonStyle(.plain)
            .padding(.leading, 3)
            .padding(.trailing, 4)
            title.typo(17, 24, .semibold).lineLimit(1).minimumScaleFactor(0.75).padding(.horizontal, room)
                .accessibilityAddTraits(.isHeader)
                .accessibilityIdentifier("page-title")
        }
        .foregroundStyle(Color("Ink"))
        .frame(minHeight: 50)
        .hairline()
    }
}

/// A page with that top row; its content brings its own scrolling.
struct Page<Content: View, Trailing: View>: View {
    let title: Text
    let room: CGFloat
    let content: Content
    let trailing: Trailing

    init(_ title: Text, room: CGFloat = 56, @ViewBuilder content: () -> Content, @ViewBuilder trailing: () -> Trailing) {
        self.title = title
        self.room = room
        self.content = content()
        self.trailing = trailing()
    }

    var body: some View {
        VStack(spacing: 0) {
            PageBar(title: title, room: room) { trailing }
            content.frame(maxWidth: .infinity, maxHeight: .infinity)
            NowPlayingBar()
        }
        .background(PageBackground().ignoresSafeArea())
        .toolbar(.hidden, for: .navigationBar)
    }
}

extension Page where Trailing == EmptyView {
    init(_ title: Text, @ViewBuilder content: () -> Content) { self.init(title, content: content, trailing: { EmptyView() }) }
}

/// A page of grouped rows.
struct GroupsPage<Content: View>: View {
    let title: LocalizedStringKey
    /// The group the page opens at, when a search found it.
    var start: ReadingPart?
    @ViewBuilder let content: Content

    var body: some View {
        Page(Text(title)) {
            ScrollViewReader { proxy in
                ScrollView {
                    VStack(alignment: .leading, spacing: 0) { content }.padding(.bottom, 18)
                }
                // Also keeps a whole field, not only its text, over the keyboard.
                .safeAreaPadding(.bottom, 14)
                .scrollDismissesKeyboard(.interactively)
                .task {
                    // Once the page has its height.
                    guard let start, (try? await Task.sleep(for: .milliseconds(80))) != nil else { return }
                    proxy.scrollTo(start, anchor: .top)
                }
            }
        }
    }
}

/// Rows on one rounded panel, with a small name above and a note below when they are needed.
struct RowGroup<Rows: View>: View {
    var title: LocalizedStringKey?
    var note: LocalizedStringKey?
    let rows: Rows

    init(_ title: LocalizedStringKey? = nil, note: LocalizedStringKey? = nil, @ViewBuilder rows: () -> Rows) {
        self.title = title
        self.note = note
        self.rows = rows()
    }

    var body: some View {
        VStack(alignment: .leading, spacing: 7) {
            if let title { GroupTitle(title) }
            VStack(spacing: 0) { rows }.background(Color("Card"), in: RoundedRectangle(cornerRadius: 16))
            if let note { Text(note).typo(13, 18).foregroundStyle(Color("Muted")).padding(.horizontal, 2) }
        }
        .padding(.horizontal, 16)
        .padding(.top, 16)
    }
}

struct GroupTitle: View {
    let title: LocalizedStringKey
    init(_ title: LocalizedStringKey) { self.title = title }

    var body: some View {
        Text(title).typo(13.5, 20, .semibold).foregroundStyle(Color("Muted")).padding(.leading, 2).accessibilityAddTraits(.isHeader)
    }
}

/// The line between two rows, from the text's own edge.
struct GroupLine: View {
    var leading: CGFloat = 16
    var body: some View { Rectangle().fill(Color("Line")).frame(height: 1).padding(.leading, leading).accessibilityHidden(true) }
}

/// The arrow at the end of a row that opens something.
struct Chevron: View {
    /// Down for a row that opens in place, up once it is open.
    var turned: Double = 0
    var body: some View { Ico("chevron", 18).foregroundStyle(Color("Muted")).rotationEffect(.degrees(turned)) }
}

extension View {
    /// The room every row of a group has.
    func groupRow() -> some View {
        padding(.horizontal, 16).padding(.vertical, 8).frame(maxWidth: .infinity, minHeight: 52, alignment: .leading).contentShape(Rectangle())
    }
}

/// One of several, with a round mark at its end.
struct ChoiceRow: View {
    let title: LocalizedStringKey
    var detail: LocalizedStringKey?
    let on: Bool
    let choose: () -> Void

    var body: some View {
        Button(action: choose) {
            HStack(spacing: 12) {
                VStack(alignment: .leading, spacing: 0) {
                    Text(title).typo(16, 22, .medium).foregroundStyle(Color("Ink"))
                    if let detail { Text(detail).typo(13, 18).foregroundStyle(Color("Muted")) }
                }
                .multilineTextAlignment(.leading)
                Spacer(minLength: 0)
                Circle().strokeBorder(on ? Color("AccentColor") : Color("Muted"), lineWidth: 2)
                    .overlay { if on { Circle().fill(Color("AccentColor")).padding(5) } }
                    .frame(width: 20, height: 20)
            }
            .groupRow()
        }
        .buttonStyle(.plain)
        .accessibilityAddTraits(on ? .isSelected : [])
    }
}

/// A row that turns something on or off, with a drawing before it when the row stands for a whole feature.
struct SwitchRow: View {
    let title: Text
    var detail: LocalizedStringKey?
    var icon: String?
    /// Kept free before the switch.
    let room: CGFloat
    @Binding var on: Bool

    init(_ title: Text, detail: LocalizedStringKey? = nil, icon: String? = nil, on: Binding<Bool>, room: CGFloat = 0) {
        self.room = room
        self.title = title
        self.detail = detail
        self.icon = icon
        _on = on
    }

    var body: some View {
        Toggle(isOn: $on) {
            HStack(spacing: 14) {
                if let icon { Ico(icon, 22).foregroundStyle(Color("Muted")).frame(width: 24) }
                VStack(alignment: .leading, spacing: 0) {
                    title.typo(16, 22, .medium).foregroundStyle(Color("Ink"))
                    if let detail { Text(detail).typo(13, 18).foregroundStyle(Color("Muted")) }
                }
                .multilineTextAlignment(.leading)
            }
            .padding(.trailing, room)
        }
        .toggleStyle(DrawnSwitch())
        .groupRow()
    }
}

/// The switch of the drawings: 52 x 30, white knob, the accent when on. The whole row can be touched.
struct DrawnSwitch: ToggleStyle {
    func makeBody(configuration: Configuration) -> some View { Drawn(configuration: configuration) }

    private struct Drawn: View {
        let configuration: ToggleStyleConfiguration
        @Environment(\.colorScheme) private var scheme

        var body: some View {
            HStack(spacing: 12) {
                configuration.label
                Spacer(minLength: 0)
                Capsule().fill(configuration.isOn ? Color("AccentColor") : scheme == .dark ? Color("Track") : Color("Line"))
                    .frame(width: 52, height: 30)
                    .overlay(alignment: configuration.isOn ? .trailing : .leading) { Circle().fill(.white).frame(width: 24, height: 24).padding(3) }
            }
            .contentShape(Rectangle())
            .onTapGesture {
                UISelectionFeedbackGenerator().selectionChanged()
                withAnimation(.easeOut(duration: 0.15)) { configuration.isOn.toggle() }
            }
            .accessibilityRepresentation { Toggle(isOn: configuration.$isOn) { configuration.label }.toggleStyle(.switch) }
        }
    }
}

/// The slider of the drawings: a thin line, filled in the accent up to a round knob.
struct DrawnSlider: View {
    @Binding var value: Double
    let range: ClosedRange<Double>
    let step: Double
    let name: LocalizedStringKey
    private let knob: CGFloat = 24

    var body: some View {
        GeometryReader { g in
            let room = max(1, g.size.width - knob)
            let x = (value - range.lowerBound) / (range.upperBound - range.lowerBound) * room
            ZStack(alignment: .leading) {
                Capsule().fill(Color("Track")).frame(height: 4)
                Capsule().fill(Color("AccentColor")).frame(width: x + knob / 2, height: 4)
                Circle().fill(Color("AccentColor")).frame(width: knob, height: knob).offset(x: x)
            }
            .frame(maxHeight: .infinity)
            .contentShape(Rectangle())
            .gesture(DragGesture(minimumDistance: 0).onChanged { d in
                let raw = range.lowerBound + min(1, max(0, (d.location.x - knob / 2) / room)) * (range.upperBound - range.lowerBound)
                let new = (raw / step).rounded() * step
                if abs(new - value) > step / 2 {
                    UISelectionFeedbackGenerator().selectionChanged()
                    value = new
                }
            })
        }
        .frame(height: 44)
        .accessibilityRepresentation {
            Slider(value: Binding(get: { value }, set: { value = ($0 / step).rounded() * step }), in: range, step: step) { Text(name) }
                .accessibilityValue(Text(verbatim: value.percent))
        }
    }
}

/// A field on the panel colour with its button beside it. `page` is for a field that stands on a panel already.
struct AddField: View {
    let prompt: LocalizedStringKey
    let button: LocalizedStringKey
    @Binding var text: String
    var ready = true
    var busy = false
    var page = false
    /// A web address is typed without capitals and corrections.
    var address = false
    /// Brings the keyboard by itself.
    var starts = false
    let add: () -> Void
    @FocusState private var focused: Bool

    var body: some View {
        HStack(spacing: 4) {
            TextField(text: $text, prompt: Text(prompt).foregroundColor(Color("Muted"))) { Text(prompt) }
                .font(.inter(16))
                .foregroundStyle(Color("Ink"))
                .textInputAutocapitalization(address ? .never : .sentences)
                .autocorrectionDisabled(address)
                .keyboardType(address ? .URL : .default)
                .submitLabel(.done)
                .focused($focused)
                .onSubmit(add)
                .padding(.horizontal, 14)
                .frame(minHeight: 46)
                .background(page ? AnyShapeStyle(PageFill()) : AnyShapeStyle(Color("Card")), in: RoundedRectangle(cornerRadius: 14))
            Button(action: add) {
                Group {
                    if busy { ProgressView() } else { Text(button).typo(14.5, 20, .semibold) }
                }
                .foregroundStyle(Color("AccentColor").opacity(ready ? 1 : 0.45))
                .padding(.horizontal, 10)
                .frame(minHeight: 46)
                .contentShape(Rectangle())
            }
            .buttonStyle(.plain)
            .disabled(!ready || busy)
        }
        .task {
            guard starts else { return }
            // Once its panel stands, so the keyboard doesn't race it.
            try? await Task.sleep(for: .milliseconds(300))
            focused = true
        }
    }
}

/// The page's own colour as a fill, black in the Black theme.
struct PageFill: ShapeStyle {
    func resolve(in environment: EnvironmentValues) -> some ShapeStyle { environment.blackPage ? Color.black : Color("Paper") }
}

/// Words or outlets as rounded chips that wrap; a tap does what the mark on them says.
struct Chips: View {
    let names: [String]
    /// "add" before the name, or "close" after it.
    let mark: String
    let hint: LocalizedStringKey
    /// The outlet's own mark before its name.
    var icon: ((String) -> String)?
    let tap: (String) -> Void

    var body: some View {
        FlowRows(spacing: 8) {
            ForEach(names, id: \.self) { name in
                let removes = mark == "close"
                Button { tap(name) } label: {
                    HStack(spacing: 6) {
                        if !removes { Ico(mark, 16) }
                        if let icon { OutletBadge(name: name, icon: icon(name), size: 18) }
                        Text(verbatim: name).typo(13.5, 20, removes ? .semibold : .medium).lineLimit(1)
                        if removes { Ico(mark, 16) }
                    }
                    .foregroundStyle(removes ? Color("OnSelected") : Color("Ink"))
                    .padding(.horizontal, 13)
                    .frame(minHeight: 36)
                    .background(removes ? Color("Selected") : Color("Card"), in: Capsule())
                    .touch(0, 4)
                }
                .buttonStyle(.plain)
                .accessibilityLabel(Text(verbatim: name))
                .accessibilityHint(Text(hint))
            }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
    }
}

/// Views side by side that continue on the next line.
struct FlowRows: Layout {
    var spacing: CGFloat = 8

    private func rows(_ width: CGFloat, _ views: Subviews) -> [[(Int, CGSize)]] {
        var out: [[(Int, CGSize)]] = [], x: CGFloat = 0
        for i in views.indices {
            var size = views[i].sizeThatFits(.unspecified)
            size.width = min(size.width, width)
            if out.isEmpty || x + size.width > width { out.append([]); x = 0 }
            out[out.count - 1].append((i, size))
            x += size.width + spacing
        }
        return out
    }

    func sizeThatFits(proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) -> CGSize {
        let all = rows(proposal.width ?? .infinity, subviews)
        let heights = all.map { $0.map(\.1.height).max() ?? 0 }
        let widths = all.map { $0.map(\.1.width).reduce(0, +) + spacing * CGFloat($0.count - 1) }
        return CGSize(width: widths.max() ?? 0, height: heights.reduce(0, +) + spacing * CGFloat(max(0, all.count - 1)))
    }

    func placeSubviews(in r: CGRect, proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) {
        var y = r.minY
        for row in rows(r.width, subviews) {
            var x = r.minX
            for (i, size) in row {
                subviews[i].place(at: CGPoint(x: x, y: y), proposal: .init(size))
                x += size.width + spacing
            }
            y += (row.map(\.1.height).max() ?? 0) + spacing
        }
    }
}

/// The rounded field that looks something up, with a cross that empties it.
struct SearchBox: View {
    let prompt: Text
    @Binding var text: String
    var focus: FocusState<Bool>.Binding
    var id = "search-box"
    var submit: () -> Void = {}
    /// The cross on an empty field, where it closes the field itself.
    var close: (() -> Void)?

    var body: some View {
        HStack(spacing: 8) {
            Ico("search", 22).foregroundStyle(Color("Muted"))
            TextField(text: $text, prompt: prompt.foregroundColor(Color("Muted"))) { prompt }
                .font(.inter(16, .medium))
                .foregroundStyle(Color("Ink"))
                .focused(focus)
                .autocorrectionDisabled()
                .submitLabel(.search)
                .onSubmit(submit)
                .accessibilityIdentifier(id)
            if !text.isEmpty || close != nil {
                Button {
                    if let close { close() } else { text = ""; focus.wrappedValue = true }
                } label: {
                    Ico("close", 20).foregroundStyle(Color("Muted")).frame(width: 32, height: 40).contentShape(Rectangle())
                }
                .buttonStyle(.plain)
                .accessibilityLabel(Text(close == nil ? LocalizedStringKey("search.clear") : LocalizedStringKey("search.close")))
                .accessibilityIdentifier(id + "-close")
            }
        }
        .padding(.leading, 12)
        .padding(.trailing, text.isEmpty && close == nil ? 12 : 6)
        .frame(minHeight: 40)
        .background(Color("Card"), in: RoundedRectangle(cornerRadius: 14))
        .onTapGesture { focus.wrappedValue = true }
        // One that was just opened is typed in at once.
        .task { if close != nil { focus.wrappedValue = true } }
    }
}

/// "Tümünü seç" while something in the list is off, else "Tümünü kaldır".
struct AllButton: View {
    let all: Bool
    let change: (Bool) -> Void

    var body: some View {
        Button { change(!all) } label: {
            Text(all ? LocalizedStringKey("select.none") : LocalizedStringKey("select.all"))
                .typo(13.5, 20, .semibold).foregroundStyle(Color("AccentColor")).lineLimit(1).fixedSize().touch(8, 12)
        }
        .buttonStyle(.plain)
        .accessibilityIdentifier("select-all")
    }
}
