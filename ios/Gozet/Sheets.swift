import SwiftUI

/// The panels from the bottom, as tall as what they hold.
struct SheetView: View {
    @EnvironmentObject private var model: AppModel
    let sheet: AppSheet
    @State private var height: CGFloat = 380

    var body: some View {
        if case .follow(let a) = sheet {
            FollowSheet(article: a)
        } else {
            ScrollView {
                Group {
                    switch sheet {
                    case .actions(let s): ActionsPanel(story: s)
                    case .more(let s): ActionsPanel(story: s, inReader: true)
                    case .outlets(let s): OutletsPanel(story: s)
                    case .reading: ReadingPanel()
                    case .follow: EmptyView()
                    }
                }
                .padding(.top, 26)
                .padding(.bottom, 8)
                .background(GeometryReader { g in
                    Color.clear.onAppear { height = g.size.height }.onChange(of: g.size.height) { _, h in height = h }
                })
            }
            .scrollBounceBehavior(.basedOnSize)
            .presentationDetents([.height(height)])
            .presentationDragIndicator(.visible)
            .presentationCornerRadius(24)
            .presentationBackground { PageBackground() }
        }
    }
}

private struct PanelRow<Icon: View>: View {
    let title: Text
    var detail: LocalizedStringKey?
    var on = false
    @ViewBuilder let icon: Icon
    let action: () -> Void

    var body: some View {
        Button(action: action) {
            HStack(spacing: 18) {
                icon.frame(width: 24, height: 24).foregroundStyle(on ? Color("AccentColor") : Color("Ink"))
                VStack(alignment: .leading, spacing: 0) {
                    title.typo(16, 22, .medium).foregroundStyle(on ? Color("AccentColor") : Color("Ink"))
                    if let detail { Text(detail).typo(13, 18).foregroundStyle(Color("Muted")) }
                }
                Spacer(minLength: 0)
            }
            .padding(.horizontal, 20)
            .frame(minHeight: 52)
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
        .accessibilityAddTraits(on ? .isSelected : [])
    }
}

/// The three dots and a long press on a card. In the reader only what its own rows don't have.
private struct ActionsPanel: View {
    @EnvironmentObject private var model: AppModel
    let story: Story
    var inReader = false

    private var lead: Article { story.lead }

    var body: some View {
        VStack(spacing: 0) {
            HStack(spacing: 12) {
                if !story.picture.isEmpty {
                    WebPicture(url: story.picture, pixels: 300).frame(width: 52, height: 52).clipShape(RoundedRectangle(cornerRadius: 12))
                }
                VStack(alignment: .leading, spacing: 2) {
                    // The whole headline, also when the card had to cut it.
                    Text(verbatim: lead.title).typo(15, 20, .semibold).foregroundStyle(Color("Ink")).fixedSize(horizontal: false, vertical: true)
                    if !lead.source.isEmpty { Text(verbatim: lead.source).typo(12.5, 18).foregroundStyle(Color("Muted")) }
                }
                Spacer(minLength: 0)
            }
            .padding(.horizontal, 16)
            .padding(.bottom, 16)
            Rectangle().fill(Color("Line")).frame(height: 1).padding(.horizontal, 16).padding(.bottom, 6)

            if !inReader && model.settings.personalize {
                let r = model.interests.rating(lead)
                PanelRow(title: Text("rate.more_like"), on: r == .more) { Image(r == .more ? "MoreFilled" : "More").resizable() } action: {
                    close { model.rate(lead, .more) }
                }
                PanelRow(title: Text("rate.less_like"), on: r == .less) { Image(r == .less ? "LessFilled" : "Less").resizable() } action: {
                    close { model.rate(lead, .less) }
                }
            }
            PanelRow(title: Text("following.follow"), detail: "following.detail") { symbol("number") } action: { model.sheet = .follow(lead) }
            if !inReader {
                PanelRow(title: Text("common.share")) { symbol("square.and.arrow.up") } action: {
                    model.sheet = nil
                    // The system's panel can only rise once this one is gone.
                    Task { try? await Task.sleep(for: .milliseconds(450)); model.share(lead) }
                }
            }
            if !lead.source.isEmpty, !model.settings.isMuted(lead.source) {
                PanelRow(title: Text(verbatim: String(format: NSLocalizedString("sources.hide", comment: ""), lead.source))) { symbol("eye.slash") } action: {
                    close { model.hide(lead.source) }
                }
            }
        }
    }

    private func symbol(_ name: String) -> some View { Image(systemName: name).font(.system(size: 18, weight: .medium)) }

    private func close(_ act: () -> Void) {
        model.sheet = nil
        act()
    }
}

/// Every outlet with the story; a tap reads it from that one.
private struct OutletsPanel: View {
    @EnvironmentObject private var model: AppModel
    let story: Story

    private var items: [Article] {
        var seen = Set<String>()
        return story.items.filter { seen.insert(Gundem.sourceKey($0)).inserted }
    }

    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            Text(verbatim: String(format: NSLocalizedString("outlets.title", comment: ""), items.count))
                .typo(17, 24, .semibold).foregroundStyle(Color("Ink")).padding(.horizontal, 16).padding(.bottom, 8)
                .accessibilityAddTraits(.isHeader)
            ForEach(items, id: \.link) { a in
                Rectangle().fill(Color("RowLine")).frame(height: 1).padding(.horizontal, 16)
                Button {
                    model.sheet = nil
                    model.open(Story(items: [a] + story.items.filter { $0.link != a.link }))
                } label: {
                    VStack(alignment: .leading, spacing: 5) {
                        HStack(spacing: 7) {
                            OutletBadge(a)
                            Text(verbatim: a.source).typo(12.5, 20, .medium).foregroundStyle(Color("AccentColor")).lineLimit(1)
                            if a.time > 0 { Text(verbatim: shortAgo(a.time)).typo(12.5, 20).foregroundStyle(Color("Muted")).fixedSize() }
                        }
                        Text(verbatim: a.title).typo(15.5, 21, .medium).foregroundStyle(Color("Ink")).multilineTextAlignment(.leading)
                            .fixedSize(horizontal: false, vertical: true)
                    }
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .padding(.horizontal, 16)
                    .padding(.vertical, 12)
                    .contentShape(Rectangle())
                }
                .buttonStyle(.plain)
            }
        }
    }
}

/// "Aa": size, typeface, colours and reading mode.
private struct ReadingPanel: View {
    @EnvironmentObject private var model: AppModel

    var body: some View {
        VStack(alignment: .leading, spacing: 18) {
            Text("reader.settings").typo(18, 24, .bold).foregroundStyle(Color("Ink")).accessibilityAddTraits(.isHeader)
            TextSizeSlider()
            HStack(spacing: 16) {
                name("reader.font")
                Spacer(minLength: 0)
                HStack(spacing: 0) {
                    face("reader.font.plain", serif: false)
                    face("reader.font.serif", serif: true)
                }
                .padding(2)
                .background(Color("Card"), in: Capsule())
                .frame(maxWidth: 216)
            }
            HStack(alignment: .center, spacing: 16) {
                name("reader.colors")
                Spacer(minLength: 0)
                HStack(alignment: .top, spacing: 0) { ForEach(ReaderTheme.allCases, id: \.self) { circle($0) } }
            }
            VStack(spacing: 14) {
                Rectangle().fill(Color("Line")).frame(height: 1)
                Toggle(isOn: $model.settings.readerTextOnly) {
                    VStack(alignment: .leading, spacing: 0) {
                        name("reader.mode")
                        Text("reader.mode_detail").typo(13, 18).foregroundStyle(Color("Muted"))
                    }
                }
                .tint(Color("AccentColor"))
            }
        }
        .padding(.horizontal, 20)
    }

    private func name(_ key: LocalizedStringKey) -> some View { Text(key).typo(15.5, 22, .medium).foregroundStyle(Color("Ink")) }

    private func face(_ key: LocalizedStringKey, serif: Bool) -> some View {
        let on = model.settings.readerSerif == serif
        return Button { model.settings.readerSerif = serif } label: {
            Text(key).font(.system(size: 14.5, weight: on ? .semibold : .medium))
                .foregroundStyle(on ? Color("AccentColor") : Color("Ink"))
                .frame(maxWidth: .infinity)
                .frame(height: 32)
                .background(on ? Color("Selected") : .clear, in: Capsule())
                .touch(0, 6)
        }
        .buttonStyle(.plain)
        .accessibilityAddTraits(on ? .isSelected : [])
    }

    private func circle(_ t: ReaderTheme) -> some View {
        let on = model.settings.readerTheme == t
        let (page, ink): (Color, Color) = switch t {
        case .app: (Color("Paper"), Color("Ink"))
        case .paper: (Color(red: 0.957, green: 0.925, blue: 0.847), Color(red: 0.231, green: 0.184, blue: 0.184))
        case .dark: (Color(red: 0.067, green: 0.075, blue: 0.090), Color(red: 0.957, green: 0.945, blue: 0.918))
        case .black: (.black, Color(red: 0.957, green: 0.945, blue: 0.918))
        }
        return Button { model.settings.readerTheme = t } label: {
            VStack(spacing: 5) {
                Text(verbatim: "Aa").font(.system(size: 14, weight: .semibold)).foregroundStyle(ink)
                    .frame(width: 36, height: 36)
                    .background(page, in: Circle())
                    .overlay(Circle().strokeBorder(on ? Color("AccentColor") : Color("Muted").opacity(0.5), lineWidth: on ? 2 : 1))
                Text(LocalizedStringKey("reader.theme." + t.rawValue)).font(.system(size: 11, weight: on ? .semibold : .regular))
                    .foregroundStyle(on ? Color("AccentColor") : Color("Muted"))
                    .fixedSize()
            }
            .frame(width: 54)
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
        .accessibilityAddTraits(on ? .isSelected : [])
    }
}

/// From 70 to 180 per cent of the phone's own text size. Also on the Yazı boyutu page.
struct TextSizeSlider: View {
    @EnvironmentObject private var model: AppModel

    var body: some View {
        VStack(spacing: 6) {
            HStack {
                Text("reader.text_size").typo(15.5, 22, .medium).foregroundStyle(Color("Ink"))
                Spacer()
                Text(verbatim: model.settings.textScale.percent).typo(14, 20).foregroundStyle(Color("Muted")).monospacedDigit()
            }
            HStack(spacing: 14) {
                Text(verbatim: "A").font(.system(size: 13, weight: .semibold)).foregroundStyle(Color("Muted")).accessibilityHidden(true)
                // Steps of five without the system's row of dots.
                Slider(value: Binding(get: { model.settings.textScale }, set: { model.settings.textScale = ($0 * 20).rounded() / 20 }), in: 0.7...1.8) { Text("reader.text_size") }
                    .tint(Color("AccentColor"))
                    .accessibilityValue(Text(verbatim: model.settings.textScale.percent))
                Text(verbatim: "A").font(.system(size: 22, weight: .semibold)).foregroundStyle(Color("Muted")).accessibilityHidden(true)
            }
        }
    }
}

extension Double {
    var percent: String { formatted(.percent.precision(.fractionLength(0))) }
}

/// Asks for the name or topic to follow, with the headline in view (Android's FollowDialog).
struct FollowSheet: View {
    @EnvironmentObject private var model: AppModel
    @Environment(\.dismiss) private var dismiss
    let article: Article?
    @State private var word = ""
    @FocusState private var focused: Bool

    var body: some View {
        NavigationStack {
            Form {
                Section {
                    if let article { Text(verbatim: article.title).font(.headline) }
                    TextField("following.word", text: $word).focused($focused).submitLabel(.done).onSubmit(add)
                } footer: { Text("following.hint") }
                .listRowBackground(Color("Card"))
            }
            .paperList()
            .navigationTitle(Text("following.follow"))
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button("common.cancel") { dismiss() } }
                ToolbarItem(placement: .confirmationAction) { Button("common.add", action: add).disabled(AppSettings.cleanWord(word).count < 2) }
            }
            .onAppear { focused = true }
        }
        .presentationDetents([.medium, .large])
        .presentationCornerRadius(24)
        .tint(Color("AccentColor"))
    }

    private func add() {
        guard AppSettings.cleanWord(word).count >= 2 else { return }
        model.settings.followed = AppSettings.adding(word, to: model.settings.followed)
        dismiss()
        model.say("following.done")
    }
}
