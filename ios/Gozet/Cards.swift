import SwiftUI

/// The card's one arrangement: the text block, the picture beside it and the two buttons in a strip that reaches the screen's
/// edge. The picture's top is on the capitals' top and its foot on the outlet line's foot; it grows with a third line.
private struct CardLayout: Layout {
    /// From the text block's top to the top of the capitals, and from the outlet line's foot to the block's end.
    let rise: CGFloat
    let drop: CGFloat
    /// The large card keeps a single line at the top.
    var centred = true

    static let margin: CGFloat = 16
    static let strip: CGFloat = 54
    static let gap: CGFloat = 15
    /// Room between the content and the lines.
    static let edge: CGFloat = 14
    static let picture: (width: CGFloat, low: CGFloat, high: CGFloat) = (87, 71, 88)

    private struct Place { var text: CGRect; var picture: CGRect; var height: CGFloat }

    private func place(_ width: CGFloat, _ views: Subviews) -> Place {
        let beside = views.count > 3
        let room = max(0, width - Self.margin - Self.strip - (beside ? Self.picture.width + Self.gap : 0))
        let text = views[0].sizeThatFits(.init(width: room, height: nil))
        let seen = text.height - rise - drop
        let side = beside ? min(Self.picture.high, max(Self.picture.low, seen)) : Self.picture.low
        let height = max(side, seen)
        // Only one line of text stands in the middle; two start with the picture.
        let top = centred && seen < side - 20 ? (side - seen) / 2 : 0
        return Place(text: CGRect(x: Self.margin, y: top - rise, width: room, height: text.height),
                     picture: CGRect(x: width - Self.strip - Self.picture.width, y: 0, width: Self.picture.width, height: side), height: height)
    }

    func sizeThatFits(proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) -> CGSize {
        let width = proposal.width ?? 402
        return CGSize(width: width, height: place(width, subviews).height)
    }

    func placeSubviews(in r: CGRect, proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) {
        let p = place(r.width, subviews)
        func put(_ i: Int, _ f: CGRect) {
            subviews[i].place(at: CGPoint(x: r.minX + f.minX, y: r.minY + f.minY), proposal: .init(f.size))
        }
        put(0, p.text)
        // Each button has half of the strip, up to the lines above and below the card.
        let half = p.picture.height / 2, x = r.width - Self.strip
        put(1, CGRect(x: x, y: -Self.edge, width: Self.strip, height: half + Self.edge))
        put(2, CGRect(x: x, y: half, width: Self.strip, height: half + Self.edge))
        if subviews.count > 3 { put(3, p.picture) }
    }
}

/// One story in any list. A tap opens it, a long press brings the same panel as the three dots.
struct StoryCard: View {
    @EnvironmentObject private var model: AppModel
    @Environment(\.dynamicTypeSize) private var textSize
    @ScaledMetric(relativeTo: .body) private var unit = 1.0
    let story: Story
    var hero = false
    /// Saved stories stay in Gözet also when stories normally open in the browser.
    var here = false
    var choosesTitle = false
    /// The tour shows this card's bookmark.
    var first = false

    /// The story page's own picture, when the feed gave none.
    @State private var found: String?

    private var lead: Article { story.lead }
    private var chosen: String? { choosesTitle ? model.chosenTitle(lead) : nil }
    private var isRead: Bool { model.read.contains(lead.link) }
    /// Beside very large text a picture would leave a word a line.
    private var shows: Bool { model.settings.density == 1 && model.settings.showImages && (hero || !textSize.isAccessibilitySize) }
    private var picture: String {
        if !shows { return "" }
        // The large card would change its shape late, so it doesn't wait for one.
        return story.picture.isEmpty && !hero ? found ?? PagePictures.known(lead.link) ?? "" : story.picture
    }
    private var looks: Bool { shows && !hero && story.picture.isEmpty }

    var body: some View {
        Group {
            if !hero {
                CardLayout(rise: 5 * unit, drop: 3.6 * unit) {
                    block(16.5, 22, .semibold, -0.006, lines: 5)
                    more
                    save
                    if !picture.isEmpty { web(Pictures.row, 12) }
                }
                .padding(.vertical, CardLayout.edge)
            } else if picture.isEmpty {
                CardLayout(rise: 6.8 * unit, drop: 3.6 * unit, centred: false) { block(24, 31, .bold, -0.014, lines: 4); more; save }
                    .padding(.top, 5)
                    .padding(.bottom, CardLayout.edge)
            } else {
                VStack(spacing: 15) {
                    web(Pictures.hero, 16).aspectRatio(328 / 178, contentMode: .fit).padding(.horizontal, CardLayout.margin)
                    CardLayout(rise: 6 * unit, drop: 3.6 * unit, centred: false) { block(21.5, 27.5, .bold, -0.014, lines: 4); more; save }
                }
                .padding(.bottom, CardLayout.edge)
            }
        }
        .contentShape(Rectangle())
        .onTapGesture { model.open(story, here: here) }
        .onLongPressGesture(minimumDuration: 0.4) {
            UIImpactFeedbackGenerator(style: .medium).impactOccurred()
            model.sheet = .actions(story)
        }
        .accessibilityElement(children: .contain)
        .task(id: choosesTitle ? lead.link : "") { if choosesTitle { await model.chooseTitle(lead) } }
        .task(id: looks ? lead.link : "") {
            // Only for a row that stays on the screen a moment.
            guard looks, found == nil, PagePictures.known(lead.link) == nil, (try? await Task.sleep(for: .milliseconds(400))) != nil else { return }
            found = await PagePictures.find(lead.link)
        }
    }

    private func block(_ size: CGFloat, _ line: CGFloat, _ weight: Font.Weight, _ tracking: CGFloat, lines: Int) -> some View {
        VStack(alignment: .leading, spacing: 7.5) {
            Text(verbatim: chosen ?? lead.title)
                .typo(size, line, weight, tracking: tracking)
                .foregroundStyle(isRead ? Color("ReadTitle") : Color("Ink"))
                .multilineTextAlignment(.leading)
                .lineLimit(lines)
                .accessibilityAddTraits(.isButton)
                .accessibilityIdentifier("story")
                .accessibilityAction { model.open(story, here: here) }
            OutletLine(article: story.lead, more: story.outletCount - 1,
                       facts: chosen == nil ? nil : shortAgo(lead.time) + " · " + NSLocalizedString("ai.mark", comment: "")) { model.sheet = .outlets(story) }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
    }

    private func web(_ pixels: Int, _ corner: CGFloat) -> some View {
        WebPicture(url: picture, pixels: pixels).clipShape(RoundedRectangle(cornerRadius: corner)).opacity(isRead ? 0.55 : 1)
            // Cut to its frame only for the eye: a wide picture would take the taps on the buttons beside it. The card has them all.
            .allowsHitTesting(false)
    }

    private var more: some View {
        StripButton(icon: "more", tone: Color("Muted"), top: 10) { model.sheet = .actions(story) }
            .accessibilityLabel(Text("common.more"))
            .accessibilityIdentifier("more")
    }

    private var save: some View {
        let saved = model.isSaved(lead)
        return StripButton(icon: saved ? "saved" : "save", tone: saved ? Color("AccentColor") : Color("Muted"), bottom: 11.25) { model.toggleSaved(story) }
            .accessibilityLabel(Text(saved ? LocalizedStringKey("saved.remove") : LocalizedStringKey("saved.save")))
            .accessibilityIdentifier("save")
            .tourTarget(.save, if: first)
    }
}

/// A button of the strip: three dots under the picture's top, save on its foot. The area to touch reaches the screen's edge.
private struct StripButton: View {
    let icon: String
    let tone: Color
    /// From the picture's top or foot to the drawing's middle.
    var top: CGFloat?
    var bottom: CGFloat?
    let action: () -> Void
    /// As large as the strip allows.
    private static let size: CGFloat = 30

    var body: some View {
        Button(action: action) {
            Ico(icon, Self.size)
                .foregroundStyle(tone)
                .padding(.top, top.map { CardLayout.edge + $0 - Self.size / 2 } ?? 0)
                .padding(.bottom, bottom.map { CardLayout.edge + $0 - Self.size / 2 } ?? 0)
                // The bookmark's right edge stands on the lists' own, 24.75 points from the screen's edge to its middle.
                .offset(x: 2.25)
                .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: top == nil ? .bottom : .top)
                .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
    }
}

/// "Kent Postası · 12 dk · +2 kaynak" in plain small text. The name lists the outlet's own stories, "+2 kaynak" the others with
/// this one. When room runs out "+2 kaynak" becomes "+2", then the name is cut; the time never is.
struct OutletLine: View {
    @EnvironmentObject private var model: AppModel
    let article: Article
    /// Outlets besides this one.
    let more: Int
    /// The reader's is a little larger, with the reading time.
    var large = false
    var facts: String?
    var muted = Color("Muted")
    let others: () -> Void

    var body: some View {
        ViewThatFits(in: .horizontal) {
            line(long: true).fixedSize()
            line(long: false).fixedSize()
            line(long: false)
        }
        .frame(minHeight: large ? 20 : 16)
    }

    private func small(_ s: String, _ weight: Font.Weight = .regular) -> some View {
        Text(verbatim: s).typo(large ? 12.5 : 12, large ? 20 : 16, weight).lineLimit(1)
    }

    private func line(long: Bool) -> some View {
        let time = facts ?? shortAgo(article.time)
        return HStack(spacing: 0) {
            if !article.source.isEmpty {
                Button { model.openOutlet(article.source) } label: {
                    HStack(spacing: 6) {
                        OutletBadge(article, size: large ? 18 : 15.5, letter: !large && !model.settings.showImages)
                        small(article.source, .medium).foregroundStyle(Color("AccentColor"))
                    }
                    .touch(4, large ? 12 : 9)
                }
                .buttonStyle(.plain)
                .accessibilityIdentifier("outlet")
                .layoutPriority(-1)
            }
            if !time.isEmpty { small((article.source.isEmpty ? "" : " · ") + time).foregroundStyle(muted).fixedSize() }
            if more > 0 {
                Button(action: others) {
                    small(" · " + (long ? String(format: NSLocalizedString("feed.outlets", comment: ""), more) : "+\(more)"))
                        .foregroundStyle(muted).fixedSize().touch(8, large ? 12 : 9)
                }
                .buttonStyle(.plain)
                .accessibilityLabel(Text(verbatim: String(format: NSLocalizedString("outlets.more", comment: ""), more)))
                .accessibilityIdentifier("outlets")
            }
        }
    }
}

/// Grey shapes where the cards will be.
struct FeedSkeleton: View {
    @EnvironmentObject private var model: AppModel
    private var pictures: Bool { model.settings.density == 1 && model.settings.showImages }

    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            if pictures { RoundedRectangle(cornerRadius: 16).aspectRatio(328 / 178, contentMode: .fit).padding(.horizontal, 16) }
            bars.padding(16)
            ForEach(0..<3, id: \.self) { _ in
                HStack(spacing: 15) {
                    bars
                    if pictures { RoundedRectangle(cornerRadius: 12).frame(width: 87, height: 71) }
                }
                .padding(.leading, 16)
                .padding(.trailing, 54)
                .padding(.vertical, 18)
            }
        }
        .foregroundStyle(Color("Card"))
        .accessibilityElement()
        .accessibilityLabel(Text("feed.loading"))
    }

    private var bars: some View {
        VStack(alignment: .leading, spacing: 9) {
            RoundedRectangle(cornerRadius: 4).frame(height: 14)
            RoundedRectangle(cornerRadius: 4).frame(width: 150, height: 14)
            RoundedRectangle(cornerRadius: 4).frame(width: 90, height: 10)
        }
        .frame(maxWidth: .infinity, alignment: .leading)
    }
}
