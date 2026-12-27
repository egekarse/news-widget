import SwiftUI

/// The first steps after the terms, also opened again from Hakkında: categories, sources, how to read, voice and theme.
struct SetupView: View {
    @EnvironmentObject private var model: AppModel
    @State private var step = 0

    private let titles: [LocalizedStringKey] = ["welcome_title", "pick_sources", "pick_style", "pick_voice"]

    var body: some View {
        VStack(spacing: 0) {
            ScrollView {
                VStack(alignment: .leading, spacing: 0) {
                    HStack {
                        Image("Wordmark").resizable().scaledToFit().frame(height: 30).accessibilityHidden(true)
                        Spacer()
                        Text(verbatim: "\(step + 1) / \(titles.count)").typo(14.5, 20, .semibold).foregroundStyle(Color("Muted")).accessibilityIdentifier("setup-step")
                    }
                    .padding(.horizontal, 18)
                    .padding(.top, 16)
                    Text(titles[step]).typo(21.5, 27.5, .bold, tracking: -0.014).foregroundStyle(Color("Ink"))
                        .accessibilityAddTraits(.isHeader)
                        .padding(.horizontal, 18)
                        .padding(.top, 22)
                    page
                }
                .padding(.bottom, 24)
            }
            // Each step starts at its own top.
            .id(step)
            .transition(.opacity)
            VStack(spacing: 6) {
            if nothing {
                Text("setup.pick_one").typo(13, 18).foregroundStyle(Color("Muted")).accessibilityIdentifier("setup-pick")
            }
            HStack(spacing: 4) {
                if step > 0 {
                    Button { go(step - 1) } label: { Text("back").typo(16, 22, .semibold).foregroundStyle(Color("Ink")).frame(minWidth: 84, minHeight: 50).contentShape(Rectangle()) }
                        .buttonStyle(.plain)
                        .accessibilityIdentifier("setup-back")
                }
                Button { if step < titles.count - 1 { go(step + 1) } else { model.finishSetup() } } label: {
                    Text(step < titles.count - 1 ? LocalizedStringKey("next") : LocalizedStringKey("start_reading")).frame(maxWidth: .infinity)
                }
                .buttonStyle(InkButton())
                .disabled(nothing)
                .accessibilityIdentifier("setup-next")
            }
            }
            .padding(.horizontal, 16)
            .padding(.vertical, 8)
            .hairline(.top)
        }
        .background(PageBackground().ignoresSafeArea())
        .tint(Color("AccentColor"))
        #if DEBUG
        .onAppear {
            // -step N, for the pictures.
            let args = ProcessInfo.processInfo.arguments
            if let i = args.firstIndex(of: "-step"), i + 1 < args.count, let n = Int(args[i + 1]), titles.indices.contains(n - 1) { step = n - 1 }
        }
        #endif
    }

    /// The reader may clear every category while choosing; going on asks for one.
    private var nothing: Bool { step == 0 && model.settings.topics.isEmpty }

    private func go(_ n: Int) {
        withAnimation(.easeOut(duration: 0.2)) { step = n }
        AccessibilityNotification.ScreenChanged().post()
    }

    @ViewBuilder private var page: some View {
        switch step {
        case 0:
            hint("setup.topics_hint")
            topics
        case 1:
            hint("pick_sources_hint")
            RowGroup {
                ForEach(model.settings.language.parts, id: \.self) { l in
                    if l != model.settings.language.parts.first { GroupLine() }
                    OutletGroup(title: OutletLists.country(l), outlets: OutletLists.general(l), open: l == model.settings.language.parts.first)
                }
            }
            RowGroup("sources.sectors") {
                let sectors = OutletLists.sectors(model.settings)
                ForEach(sectors) { t in
                    if t.id != sectors.first?.id { GroupLine() }
                    OutletGroup(title: t.label, outlets: OutletLists.outlets(t, model.settings))
                }
            }
        case 2:
            RowGroup { DensityRows() }
            RowGroup("settings.open_in") {
                OpenModeRows()
                if model.settings.openMode == .reader {
                    GroupLine()
                    SwitchRow(Text("reading_default"), on: $model.settings.readerTextOnly)
                }
            }
            RowGroup {
                SwitchRow(Text("breaking_alerts"), icon: "bell", on: $model.settings.breaking)
                GroupLine()
                SwitchRow(Text("digest_title"), detail: "daily_description", icon: "feed", on: $model.settings.digest)
            }
        default:
            hint("pick_voice_hint")
            RowGroup("settings.theme") {
                ForEach(AppTheme.allCases, id: \.self) { t in
                    if t != AppTheme.allCases.first { GroupLine() }
                    ChoiceRow(title: LocalizedStringKey("theme." + t.rawValue), on: model.settings.theme == t) { model.settings.theme = t }
                }
            }
            VoiceRows()
        }
    }

    private func hint(_ text: LocalizedStringKey) -> some View {
        Text(text).typo(14.5, 20).foregroundStyle(Color("Muted")).padding(.horizontal, 18).padding(.top, 8)
    }

    /// In the alphabet's order, as nobody has put them in their own yet.
    private var choices: [Topic] {
        Topic.choosable.sorted { $0.label.compare($1.label, locale: Locale(identifier: Bundle.main.preferredLocalizations.first ?? "tr")) == .orderedAscending }
    }

    private var topics: some View {
        let chosen = model.settings.topics
        return VStack(alignment: .leading, spacing: 14) {
            HStack {
                Text("topics").foregroundStyle(Color("Muted"))
                Spacer()
                Text(verbatim: String(format: NSLocalizedString("selected_count", comment: ""), choices.filter { chosen.contains($0.id) }.count)).foregroundStyle(Color("AccentColor"))
            }
            .typo(13.5, 20, .semibold)
            FlowRows(spacing: 8) {
                ForEach(choices) { t in
                    let on = chosen.contains(t.id)
                    Button {
                        if on { model.settings.topics.removeAll { $0 == t.id } } else { model.settings.topics.append(t.id) }
                    } label: {
                        HStack(spacing: 6) {
                            Ico(on ? "check" : "add", 16)
                            Text(verbatim: t.label).typo(14.5, 20, on ? .semibold : .medium).lineLimit(1)
                        }
                        .foregroundStyle(on ? Color("OnSelected") : Color("Ink"))
                        .padding(.horizontal, 13)
                        .frame(minHeight: 40)
                        .background(on ? Color("Selected") : Color("Card"), in: Capsule())
                        .touch(0, 4)
                    }
                    .buttonStyle(.plain)
                    .accessibilityAddTraits(on ? .isSelected : [])
                    .accessibilityIdentifier("topic-" + t.id)
                }
            }
        }
        .padding(.horizontal, 18)
        .padding(.top, 18)
    }
}

// MARK: The tour of the feed

/// Three things on the feed, each lit in turn on the dimmed screen.
enum TourStep: Int, CaseIterable {
    case menu, save, library

    var title: LocalizedStringKey {
        switch self {
        case .menu: "topics"
        case .save: "save_article"
        case .library: "nav_saved"
        }
    }
    var hint: LocalizedStringKey {
        switch self {
        case .menu: "tour.menu"
        case .save: "tour_save"
        case .library: "tour_library"
        }
    }
}

extension View {
    /// What the tour lights in this step.
    func tourTarget(_ step: TourStep, if on: Bool = true) -> some View { modifier(TourTarget(step: step, on: on)) }
}

private struct TourTarget: ViewModifier {
    @EnvironmentObject private var model: AppModel
    let step: TourStep
    let on: Bool

    func body(content: Content) -> some View {
        content.background {
            if on, model.tour == step {
                GeometryReader { g in
                    // The pages beside the open one have a first card too.
                    let frame = g.frame(in: .global)
                    Color.clear.onChange(of: frame, initial: true) { _, f in
                        if f.midX > 0, f.midX < UIScreen.main.bounds.width { model.tourFrame = f }
                    }
                }
            }
        }
    }
}

/// The dark with a hole over what is explained. A touch in the hole reaches the thing itself, and using it goes on with the tour.
struct TourHost: View {
    @EnvironmentObject private var model: AppModel
    @Environment(\.accessibilityReduceMotion) private var still

    private var open: Bool { model.path.isEmpty && model.sheet == nil && !model.menuOpen }

    var body: some View {
        GeometryReader { g in
            if let step = model.tour, open {
                let origin = g.frame(in: .global).origin
                let hole = model.tourFrame.offsetBy(dx: -origin.x, dy: -origin.y).insetBy(dx: 1, dy: 1)
                let full = CGRect(origin: .zero, size: g.size)
                if !model.tourFrame.isEmpty {
                    let dark = Path { p in
                        p.addRect(full)
                        p.addRoundedRect(in: hole, cornerSize: CGSize(width: 16, height: 16))
                    }
                    dark.fill(Color.black.opacity(0.65), style: FillStyle(eoFill: true))
                        .contentShape(dark, eoFill: true)
                        .onTapGesture {}
                        .accessibilityHidden(true)
                    RoundedRectangle(cornerRadius: 16).stroke(Color("Brand"), lineWidth: 2)
                        .frame(width: hole.width, height: hole.height)
                        .position(x: hole.midX, y: hole.midY)
                        .allowsHitTesting(false)
                        .accessibilityHidden(true)
                    let below = hole.midY < full.midY
                    card(step)
                        .padding(.horizontal, 12)
                        .frame(maxWidth: 520)
                        .frame(maxWidth: .infinity)
                        .padding(.top, below ? hole.maxY + 12 : 0)
                        .padding(.bottom, below ? 0 : full.maxY - hole.minY + 12)
                        .frame(maxHeight: .infinity, alignment: below ? .top : .bottom)
                }
            }
        }
        .ignoresSafeArea()
        .animation(still ? nil : .easeOut(duration: 0.2), value: model.tour)
        .onChange(of: model.tour) { _, t in
            model.tourFrame = .zero
            if t == .save { model.topTaps += 1 }
            if t != nil { AccessibilityNotification.ScreenChanged().post() }
        }
        // Using the thing itself goes on too.
        .onChange(of: model.menuOpen) { _, now in if !now, model.tour == .menu { model.tour = .save } }
        .onChange(of: model.saved.count) { was, now in if now > was, model.tour == .save { model.tour = .library } }
        .onChange(of: model.tab) { _, t in if model.tour == .library, t == .saved { model.tour = nil } }
    }

    private func card(_ step: TourStep) -> some View {
        let last = step == TourStep.allCases.last
        return VStack(alignment: .leading, spacing: 6) {
            HStack {
                Text(step.title).typo(14.5, 20, .semibold).foregroundStyle(Color("AccentColor")).accessibilityAddTraits(.isHeader)
                Spacer()
                Text(verbatim: "\(step.rawValue + 1) / \(TourStep.allCases.count)").typo(13, 18).foregroundStyle(Color("Muted"))
            }
            Text(step.hint).typo(16, 22).foregroundStyle(Color("Ink")).fixedSize(horizontal: false, vertical: true)
            HStack(spacing: 4) {
                if !last { plain("skip_tour") { model.tour = nil } }
                Spacer(minLength: 0)
                if step != .menu { plain("back") { model.tour = TourStep(rawValue: step.rawValue - 1) } }
                Button { model.tour = TourStep(rawValue: step.rawValue + 1) } label: {
                    Text(last ? LocalizedStringKey("start_reading") : LocalizedStringKey("next")).typo(14.5, 20, .semibold).foregroundStyle(Color("Paper"))
                        .padding(.horizontal, 18).frame(minHeight: 42).background(Color("Ink"), in: Capsule())
                }
                .accessibilityIdentifier("tour-next")
            }
            .buttonStyle(.plain)
            .padding(.top, 6)
        }
        .padding(16)
        .background(Color("Paper"), in: RoundedRectangle(cornerRadius: 18))
        .overlay { RoundedRectangle(cornerRadius: 18).stroke(Color("Line"), lineWidth: 1) }
        .accessibilityElement(children: .contain)
        .accessibilityIdentifier("tour")
    }

    private func plain(_ name: LocalizedStringKey, _ act: @escaping () -> Void) -> some View {
        Button(action: act) { Text(name).typo(14.5, 20, .semibold).foregroundStyle(Color("Ink")).padding(.horizontal, 10).frame(minHeight: 42).contentShape(Rectangle()) }
    }
}
