import SwiftUI

/// Shows the open panel over everything, at the full width of the screen as on Android. iOS's own sheets stand in from the edges.
struct PanelHost: View {
    @EnvironmentObject private var model: AppModel
    @Environment(\.accessibilityReduceMotion) private var still

    var body: some View {
        ZStack(alignment: .bottom) {
            if let sheet = model.sheet {
                Color.black.opacity(0.5).ignoresSafeArea()
                    .onTapGesture { model.closeSheet() }
                    .accessibilityHidden(true)
                    .transition(.leaving)
                // A new panel in place of another one starts from its own state.
                Panel(sheet: sheet).id(sheet.id).transition(still ? .opacity : .move(edge: .bottom))
            }
        }
        .animation(.easeOut(duration: still ? 0.15 : 0.25), value: model.sheet?.id)
    }
}

/// The dark beside a panel lets touches through as soon as it starts to fade, so the next tap already reaches the list.
private struct Leaving: ViewModifier {
    let gone: Bool
    func body(content: Content) -> some View { content.opacity(gone ? 0 : 1).allowsHitTesting(!gone) }
}

extension AnyTransition {
    static var leaving: AnyTransition { .modifier(active: Leaving(gone: true), identity: Leaving(gone: false)) }
}

/// A panel from the bottom, as tall as what it holds. Dragging it down, a tap above it or VoiceOver's escape closes it.
private struct Panel: View {
    @EnvironmentObject private var model: AppModel
    let sheet: AppSheet
    @State private var height: CGFloat = 0
    @State private var drag: CGFloat = 0

    private var close: some Gesture {
        DragGesture(minimumDistance: 12, coordinateSpace: .global)
            .onChanged { drag = max(0, $0.translation.height) }
            .onEnded { d in
                if d.translation.height > 90 || d.predictedEndTranslation.height > 260 { model.closeSheet() }
                else { withAnimation(.easeOut(duration: 0.2)) { drag = 0 } }
            }
    }

    /// Panels with something that is dragged itself: the slider and the wheel of hours.
    private var hasDial: Bool { switch sheet { case .reading, .digestTimes, .player, .advancedSearch, .searchOutlets, .searchFrom, .searchTo: true; default: false } }

    var body: some View {
        GeometryReader { g in
            let room = max(200, g.size.height - 46)
            VStack(spacing: 0) {
                Capsule().fill(Color("Line")).frame(width: 40, height: 4)
                    .padding(.top, 10).padding(.bottom, 14)
                    .frame(maxWidth: .infinity)
                    .contentShape(Rectangle())
                    .gesture(close)
                    .accessibilityHidden(true)
                if case .advancedSearch = sheet { AdvancedSearchPanel(room: room - 28) }
                else if case .searchOutlets = sheet { SearchOutletsPanel(room: room - 28) }
                else if case .searchFrom = sheet { SearchDayPanel(first: true) }
                else if case .searchTo = sheet { SearchDayPanel(first: false) }
                else { ScrollView {
                    content.padding(.bottom, 14)
                        .background(GeometryReader { c in
                            Color.clear.onAppear { height = c.size.height }.onChange(of: c.size.height) { _, h in height = h }
                        })
                }
                .scrollDisabled(height <= room)
                .frame(height: min(height, room)) }
            }
            // Not over a dial, nor over a list that scrolls.
            .highPriorityGesture(close, including: hasDial || height > room ? .subviews : .all)
            .background {
                UnevenRoundedRectangle(topLeadingRadius: 24, topTrailingRadius: 24).fill(PageFill()).ignoresSafeArea(edges: .bottom)
            }
            .offset(y: drag)
            .frame(maxHeight: .infinity, alignment: .bottom)
        }
        .accessibilityElement(children: .contain)
        .accessibilityAddTraits(.isModal)
        .accessibilityAction(.escape) { model.closeSheet() }
        .onAppear { AccessibilityNotification.ScreenChanged().post() }
    }

    @ViewBuilder private var content: some View {
        switch sheet {
        case .actions(let s): ActionsPanel(story: s)
        case .more(let s): ActionsPanel(story: s, inReader: true)
        case .outlets(let s): OutletsPanel(story: s)
        case .reading: ReadingPanel()
        case .summaryLanguage(let show): SummaryLanguagePanel(show: show)
        case .follow(let a): FollowPanel(article: a)
        case .alertFrequency: AlertFrequencyPanel()
        case .digestTimes: DigestTimesPanel()
        case .player: PlayerPanel()
        case .listenSpeed: ListenSpeedPanel()
        case .settingsSearch: SettingsSearchPanel()
        case .advancedSearch, .searchOutlets, .searchFrom, .searchTo: EmptyView()
        }
    }
}

struct PanelTitle: View {
    let text: Text
    var body: some View { text.typo(17.5, 24, .bold).foregroundStyle(Color("Ink")).accessibilityAddTraits(.isHeader) }
}

private struct PanelRow<Icon: View>: View {
    let title: Text
    var detail: LocalizedStringKey?
    var on = false
    @ViewBuilder let icon: Icon
    let action: () -> Void

    var body: some View {
        Button(action: action) {
            HStack(spacing: 19) {
                icon.frame(width: 26, height: 26).foregroundStyle(on ? Color("AccentColor") : Color("Ink"))
                VStack(alignment: .leading, spacing: 0) {
                    title.typo(16, 22, .medium).foregroundStyle(on ? Color("AccentColor") : Color("Ink"))
                    if let detail { Text(detail).typo(13, 18).foregroundStyle(Color("Muted")) }
                }
                Spacer(minLength: 0)
            }
            .padding(.horizontal, 20)
            .frame(minHeight: detail == nil ? 58 : 66)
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
            HStack(spacing: 13) {
                if !story.picture.isEmpty {
                    WebPicture(url: story.picture, pixels: 300).frame(width: 58, height: 58).clipShape(RoundedRectangle(cornerRadius: 11))
                }
                VStack(alignment: .leading, spacing: 1) {
                    // The whole headline, also when the card had to cut it.
                    Text(verbatim: lead.title).typo(15.5, 21, .semibold).foregroundStyle(Color("Ink")).fixedSize(horizontal: false, vertical: true)
                    if !lead.source.isEmpty { Text(verbatim: lead.source).typo(13, 18).foregroundStyle(Color("Muted")) }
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
            PanelRow(title: Text("following.follow"), detail: "following.detail") { Ico("tag", 26) } action: { model.sheet = .follow(lead) }
            if !inReader {
                PanelRow(title: Text("common.share")) { Ico("share", 26) } action: {
                    model.sheet = nil
                    // The system's panel can only rise once this one is gone.
                    Task { try? await Task.sleep(for: .milliseconds(450)); model.share(lead) }
                }
            }
            if !lead.source.isEmpty, !model.settings.isMuted(lead.source) {
                PanelRow(title: Text(verbatim: String(format: NSLocalizedString("sources.hide", comment: ""), lead.source))) { Ico("eyeoff", 26) } action: {
                    close { model.hide(lead.source) }
                }
            }
            if !inReader, model.settings.aiSummary, model.chosen[lead.link] != nil {
                let own = model.ownTitles.contains(lead.link)
                PanelRow(title: Text(own ? LocalizedStringKey("ai.sentence") : LocalizedStringKey("ai.headline"))) { Ico("info", 26) } action: {
                    close { if own { model.ownTitles.remove(lead.link) } else { model.ownTitles.insert(lead.link) } }
                }
            }
        }
    }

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
                .typo(17.5, 24, .bold).foregroundStyle(Color("Ink")).padding(.horizontal, 20).padding(.bottom, 10)
                .accessibilityAddTraits(.isHeader)
            ForEach(items, id: \.link) { a in
                Rectangle().fill(Color("RowLine")).frame(height: 1).padding(.horizontal, 20)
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
                    .padding(.horizontal, 20)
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
        VStack(alignment: .leading, spacing: 0) {
            PanelTitle(text: Text("reader.settings")).padding(.bottom, 20)
            TextSizeSlider().padding(.bottom, 16)
            HStack(spacing: 16) {
                name("reader.font")
                Spacer(minLength: 0)
                HStack(spacing: 0) {
                    face("reader.font.plain", serif: false)
                    face("reader.font.serif", serif: true)
                }
                .background(Color("Card"), in: Capsule())
                .frame(width: 219)
            }
            .padding(.bottom, 20)
            HStack(alignment: .top, spacing: 0) {
                name("reader.colors").padding(.top, 9)
                Spacer(minLength: 0)
                ForEach(ReaderTheme.allCases, id: \.self) { circle($0) }
            }
            .padding(.bottom, 18)
            Rectangle().fill(Color("Line")).frame(height: 1).padding(.bottom, 12)
            Toggle(isOn: $model.settings.readerTextOnly) {
                VStack(alignment: .leading, spacing: 1) {
                    name("reader.mode")
                    Text("reader.mode_detail").typo(13, 18).foregroundStyle(Color("Muted"))
                }
            }
            .toggleStyle(DrawnSwitch())
            .padding(.bottom, 14)
        }
        .padding(.horizontal, 20)
    }

    private func name(_ key: LocalizedStringKey) -> some View { Text(key).typo(15.5, 22, .medium).foregroundStyle(Color("Ink")) }

    private func face(_ key: LocalizedStringKey, serif: Bool) -> some View {
        let on = model.settings.readerSerif == serif
        return Button { model.settings.readerSerif = serif } label: {
            Text(key).font(.inter(14, on ? .semibold : .medium)).lineLimit(1).minimumScaleFactor(0.8)
                .foregroundStyle(on ? Color("OnSelected") : Color("Ink"))
                .frame(maxWidth: .infinity)
                .frame(height: 34)
                .background(on ? Color("Selected") : .clear, in: Capsule())
                .padding(3)
                .touch(0, 2)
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
                Text(verbatim: "Aa").font(.inter(14.5, .semibold)).foregroundStyle(ink)
                    .frame(width: 40, height: 40)
                    .background(page, in: Circle())
                    .overlay(Circle().strokeBorder(on ? Color("AccentColor") : Color("Muted"), lineWidth: on ? 2 : 1))
                Text(LocalizedStringKey("reader.theme." + t.rawValue)).font(.inter(12, on ? .semibold : .medium))
                    .foregroundStyle(on ? Color("AccentColor") : Color("Muted"))
                    .fixedSize()
            }
            .frame(width: 54.75)
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
        .accessibilityAddTraits(on ? .isSelected : [])
    }
}

/// From 70 to 180 per cent of the phone's own text size. Also on the Yazı boyutu page.
struct TextSizeSlider: View {
    @EnvironmentObject private var model: AppModel
    /// Without its name where a group's title has it.
    var named = true

    private var percent: some View {
        Text(verbatim: model.settings.textScale.percent).typo(14, 22, .medium).foregroundStyle(Color("Muted")).monospacedDigit()
    }

    var body: some View {
        VStack(spacing: 0) {
            if named {
                HStack {
                    Text("reader.text_size").typo(15.5, 22, .medium).foregroundStyle(Color("Ink"))
                    Spacer()
                    percent
                }
            }
            HStack(spacing: 14) {
                Text(verbatim: "A").font(.inter(15, .semibold)).foregroundStyle(Color("Muted")).accessibilityHidden(true)
                DrawnSlider(value: $model.settings.textScale, range: 0.7...1.8, step: 0.05, name: "reader.text_size")
                Text(verbatim: "A").font(.inter(24, .semibold)).foregroundStyle(Color("Muted")).accessibilityHidden(true)
                if !named { percent.frame(minWidth: 46, alignment: .trailing) }
            }
        }
    }
}

extension Double {
    var percent: String { formatted(.percent.precision(.fractionLength(0))) }
}

/// Asks for the name or topic to follow, with the headline in view (Android's FollowDialog).
private struct FollowPanel: View {
    @EnvironmentObject private var model: AppModel
    let article: Article?
    @State private var word = ""

    var body: some View {
        VStack(alignment: .leading, spacing: 12) {
            PanelTitle(text: Text("following.follow"))
            if let article { Text(verbatim: article.title).typo(15.5, 21, .medium).foregroundStyle(Color("Ink")).fixedSize(horizontal: false, vertical: true) }
            AddField(prompt: "following.word", button: "common.add", text: $word, ready: AppSettings.cleanWord(word).count >= 2, starts: true, add: add)
            Text("following.hint").typo(13, 18).foregroundStyle(Color("Muted")).fixedSize(horizontal: false, vertical: true)
        }
        .padding(.horizontal, 20)
    }

    private func add() {
        guard AppSettings.cleanWord(word).count >= 2 else { return }
        model.settings.followed = AppSettings.adding(word, to: model.settings.followed)
        model.sheet = nil
        model.say("following.done")
    }
}
