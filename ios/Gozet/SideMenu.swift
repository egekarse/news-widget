import SwiftUI

/// The look of the side menu, all in one place.
private enum MenuLook {
    /// What stays visible of the feed beside it, and the widest it gets.
    static let beside: CGFloat = 76
    static let widest: CGFloat = 316
    static let corner: CGFloat = 24
    static let margin: CGFloat = 16
    static let row: CGFloat = 46
    static let icon: CGFloat = 22
    /// Under the last card, over the home indicator's area.
    static let end: CGFloat = 12

    /// The drawing before a section's name.
    static func icon(_ id: String) -> String {
        switch id {
        case Topic.forYou: "person"
        case Topic.top: "feed"
        case Topic.mine: "cat_mine"
        case Topic.world: "globe"
        case Topic.kktc: "cat_kktc"
        default:
            if id.hasPrefix("k:") { "cat_keyword" }
            else if let own = Topic.presets.first(where: { $0.id == id }) { "cat_" + own.id.replacingOccurrences(of: "s:", with: "").lowercased() }
            else { "cat_other" }
        }
    }
}

/// The feed's menu over everything, the tab bar too: it comes from the left with its button and closes with a tap beside it,
/// a pull to the left, a chosen section or VoiceOver's escape.
struct SideMenuHost: View {
    @EnvironmentObject private var model: AppModel
    @Environment(\.accessibilityReduceMotion) private var still

    var body: some View {
        GeometryReader { g in
            ZStack(alignment: .leading) {
                if model.menuOpen {
                    Color.black.opacity(0.5).ignoresSafeArea()
                        .onTapGesture { model.menuOpen = false }
                        .accessibilityHidden(true)
                        .transition(.leaving)
                    SideMenu()
                        .frame(width: min(g.size.width - MenuLook.beside, MenuLook.widest))
                        .transition(still ? .opacity : .move(edge: .leading))
                }
            }
            .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .leading)
        }
        .animation(.easeOut(duration: still ? 0.15 : 0.25), value: model.menuOpen)
    }
}

private struct SideMenu: View {
    @EnvironmentObject private var model: AppModel
    @State private var pull: CGFloat = 0
    /// A pull that ends over a row must not choose it.
    @State private var pulled = false

    private var close: some Gesture {
        DragGesture(minimumDistance: 14, coordinateSpace: .global)
            .onChanged { d in
                guard pulled || -d.translation.width > abs(d.translation.height) else { return }
                pulled = true
                pull = min(0, d.translation.width)
            }
            .onEnded { d in
                guard pulled else { return }
                if d.translation.width < -80 || d.predictedEndTranslation.width < -200 { model.menuOpen = false }
                else { withAnimation(.easeOut(duration: 0.2)) { pull = 0 } }
                Task { @MainActor in
                    try? await Task.sleep(for: .milliseconds(100))
                    pulled = false
                }
            }
    }

    var body: some View {
        VStack(spacing: 0) {
            HStack(spacing: 0) {
                Logo(letters: true)
                Spacer(minLength: 8)
                Text(Date.now, format: .dateTime.day().month(.wide).weekday(.wide))
                    .typo(13, 20, .medium).foregroundStyle(Color("Muted")).lineLimit(1).minimumScaleFactor(0.8)
            }
            .padding(.horizontal, MenuLook.margin)
            .frame(minHeight: 50)
            // The logo stays where the strip has it.
            .padding(.top, 5)
            ScrollViewReader { proxy in
                ScrollView {
                    MenuSections { id in if !pulled { model.show(section: id) } } edit: {
                        if !pulled { model.menuOpen = false; model.path.append(.settings(.categories)) }
                    }
                    .padding(.horizontal, MenuLook.margin)
                    .padding(.top, 10)
                    .padding(.bottom, MenuLook.end)
                }
                .scrollBounceBehavior(.basedOnSize)
                .onAppear {
                    var goal = model.section
                    #if DEBUG
                    if ProcessInfo.processInfo.arguments.contains("-menuend") { goal = model.screens.last ?? goal }
                    #endif
                    proxy.scrollTo(goal, anchor: .center)
                }
            }
        }
        .background(PageFill(), ignoresSafeAreaEdges: .all)
        // The last card runs under the round corner too.
        .mask { UnevenRoundedRectangle(bottomTrailingRadius: MenuLook.corner, topTrailingRadius: MenuLook.corner).ignoresSafeArea() }
        .offset(x: pull)
        .simultaneousGesture(close)
        .accessibilityElement(children: .contain)
        .accessibilityAddTraits(.isModal)
        .accessibilityAction(.escape) { model.menuOpen = false }
        .onAppear { AccessibilityNotification.ScreenChanged().post() }
    }
}

/// The screens of its own, then the reader's sections in the order the pages have.
private struct MenuSections: View {
    @EnvironmentObject private var model: AppModel
    let choose: (String) -> Void
    let edit: () -> Void

    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            group(model.ownScreens)
            HStack(spacing: 8) {
                GroupTitle("settings.categories")
                Spacer(minLength: 0)
                Button(action: edit) {
                    Text("feed.edit").typo(13.5, 20, .semibold).foregroundStyle(Color("AccentColor")).padding(.trailing, 2).touch(8, 12)
                }
                .buttonStyle(.plain)
                .accessibilityLabel(Text("menu.edit"))
                .accessibilityIdentifier("menu-edit")
            }
            .padding(.top, 16)
            .padding(.bottom, 7)
            group(Array(model.screens.dropFirst(model.ownScreens.count)))
        }
    }

    @ViewBuilder private func group(_ ids: [String]) -> some View {
        if !ids.isEmpty {
            VStack(spacing: 0) { ForEach(ids, id: \.self) { row($0).id($0) } }
                .padding(4)
                .background(Color("Card"), in: RoundedRectangle(cornerRadius: 16))
        }
    }

    private func row(_ id: String) -> some View {
        let on = model.section == id
        return Button { choose(id) } label: {
            HStack(spacing: 12) {
                Ico(MenuLook.icon(id), MenuLook.icon).foregroundStyle(on ? Color("OnSelected") : Color("Muted"))
                Text(Topic.name(id))
                    .typo(16, 22, on ? .semibold : .medium)
                    .foregroundStyle(on ? Color("OnSelected") : Color("Ink"))
                    .lineLimit(1)
            }
            .padding(.horizontal, 10)
            .frame(maxWidth: .infinity, minHeight: MenuLook.row, alignment: .leading)
            .background(on ? Color("Selected") : .clear, in: RoundedRectangle(cornerRadius: 12))
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
        .accessibilityAddTraits(on ? .isSelected : [])
        .accessibilityIdentifier("section-" + id)
    }
}
