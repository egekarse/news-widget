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
    static let strip: CGFloat = 50
    static let gap: CGFloat = 14
    /// Room between the content and the lines.
    static let edge: CGFloat = 13
    static let picture: (width: CGFloat, low: CGFloat, high: CGFloat) = (90, 66, 80)

    private struct Place { var text: CGRect; var picture: CGRect; var height: CGFloat }

    private func place(_ width: CGFloat, _ views: Subviews) -> Place {
        let beside = views.count > 3
        let room = max(0, width - Self.margin - Self.strip - (beside ? Self.picture.width + Self.gap : 0))
        let text = views[0].sizeThatFits(.init(width: room, height: nil))
        let seen = text.height - rise - drop
        let side = beside ? min(Self.picture.high, max(Self.picture.low, seen)) : Self.picture.low
        let height = max(side, seen)
        // Only one line of text stands in the middle; two start with the picture.
        let top = centred && seen < side - 14 ? (side - seen) / 2 : 0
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

    private var lead: Article { story.lead }
    private var isRead: Bool { model.read.contains(lead.link) }
    /// Beside very large text a picture would leave a word a line.
    private var picture: String { textSize.isAccessibilitySize && !hero ? "" : story.picture }

    var body: some View {
        Group {
            if !hero {
                CardLayout(rise: 5 * unit, drop: 4 * unit) {
                    block(17, 22, .semibold, -0.006, lines: 5)
                    more
                    save
                    if !picture.isEmpty { web(300, 12) }
                }
                .padding(.vertical, CardLayout.edge)
            } else if picture.isEmpty {
                CardLayout(rise: 6.5 * unit, drop: 4 * unit, centred: false) { block(25, 31, .bold, -0.014, lines: 4); more; save }
                    .padding(.top, 5)
                    .padding(.bottom, CardLayout.edge)
            } else {
                VStack(spacing: 15) {
                    web(1200, 16).aspectRatio(370 / 204, contentMode: .fit).padding(.horizontal, CardLayout.margin)
                    CardLayout(rise: 6 * unit, drop: 4 * unit, centred: false) { block(22, 27, .bold, -0.014, lines: 4); more; save }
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
    }

    private func block(_ size: CGFloat, _ line: CGFloat, _ weight: Font.Weight, _ tracking: CGFloat, lines: Int) -> some View {
        VStack(alignment: .leading, spacing: 6) {
            Text(verbatim: lead.title)
                .typo(size, line, weight, tracking: tracking)
                .foregroundStyle(isRead ? Color("ReadTitle") : Color("Ink"))
                .multilineTextAlignment(.leading)
                .lineLimit(lines)
                .accessibilityAddTraits(.isButton)
                .accessibilityIdentifier("story")
                .accessibilityAction { model.open(story, here: here) }
            OutletLine(article: story.lead, more: story.outletCount - 1) { model.sheet = .outlets(story) }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
    }

    private func web(_ pixels: Int, _ corner: CGFloat) -> some View {
        WebPicture(url: picture, pixels: pixels).clipShape(RoundedRectangle(cornerRadius: corner)).opacity(isRead ? 0.55 : 1)
    }

    private var more: some View {
        StripButton(icon: "ellipsis", size: CGSize(width: 21, height: 4.5), tone: Color("Muted"), top: 8) { model.sheet = .actions(story) }
            .accessibilityLabel(Text("common.more"))
            .accessibilityIdentifier("more")
    }

    private var save: some View {
        let saved = model.isSaved(lead)
        return StripButton(icon: saved ? "bookmark.fill" : "bookmark", size: CGSize(width: 16, height: 21),
                           tone: saved ? Color("AccentColor") : Color("Muted"), bottom: 10.5) { model.toggleSaved(story) }
            .accessibilityLabel(Text(saved ? LocalizedStringKey("saved.remove") : LocalizedStringKey("saved.save")))
            .accessibilityIdentifier("save")
    }
}

/// A button of the strip: three dots under the picture's top, save on its foot. The area to touch reaches the screen's edge.
private struct StripButton: View {
    let icon: String
    /// The drawing's own size, so both are as large as the strip allows.
    let size: CGSize
    let tone: Color
    /// From the picture's top or foot to the drawing's middle.
    var top: CGFloat?
    var bottom: CGFloat?
    let action: () -> Void

    var body: some View {
        Button(action: action) {
            Image(systemName: icon).resizable().fontWeight(.medium).scaledToFit()
                .frame(width: size.width, height: size.height)
                .foregroundStyle(tone)
                .padding(.top, top.map { CardLayout.edge + $0 - size.height / 2 } ?? 0)
                .padding(.bottom, bottom.map { CardLayout.edge + $0 - size.height / 2 } ?? 0)
                // The drawing's middle is 26.5 points from the screen's edge.
                .offset(x: -1.5)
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
        Text(verbatim: s).typo(large ? 12 : 11.5, large ? 20 : 16, weight).lineLimit(1)
    }

    private func line(long: Bool) -> some View {
        let time = facts ?? shortAgo(article.time)
        return HStack(spacing: 0) {
            if !article.source.isEmpty {
                Button { model.openOutlet(article.source) } label: {
                    HStack(spacing: 6) {
                        OutletBadge(article, size: large ? 16 : 14)
                        small(article.source, .medium).foregroundStyle(Color("AccentColor"))
                    }
                    .touch(4, 9)
                }
                .buttonStyle(.plain)
                .accessibilityIdentifier("outlet")
                .layoutPriority(-1)
            }
            if !time.isEmpty { small((article.source.isEmpty ? "" : " · ") + time).foregroundStyle(muted).fixedSize() }
            if more > 0 {
                Button(action: others) {
                    small(" · " + (long ? String(format: NSLocalizedString("feed.outlets", comment: ""), more) : "+\(more)"))
                        .foregroundStyle(muted).fixedSize().touch(8, 9)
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
    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            RoundedRectangle(cornerRadius: 16).aspectRatio(370 / 204, contentMode: .fit).padding(.horizontal, 16)
            bars.padding(16)
            ForEach(0..<3, id: \.self) { _ in
                HStack(spacing: 14) {
                    bars
                    RoundedRectangle(cornerRadius: 12).frame(width: 90, height: 66)
                }
                .padding(.leading, 16)
                .padding(.trailing, 50)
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
