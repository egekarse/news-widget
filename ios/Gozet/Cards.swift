import SwiftUI

/// Sizes of the card (OLCULER.md, iPhone column). The buttons sit in a strip at the right, on the same line in every form.
private enum Card {
    static let margin: CGFloat = 16
    /// From the picture or the title to the screen's edge: the strip and the margin together.
    static let strip: CGFloat = 50
    static let picture = CGSize(width: 90, height: 66)
}

/// One story in any list. A tap opens it, a long press brings the same panel as the three dots.
struct StoryCard: View {
    @EnvironmentObject private var model: AppModel
    @Environment(\.dynamicTypeSize) private var textSize
    let story: Story
    var hero = false
    /// Saved stories stay in Gözet also when stories normally open in the browser.
    var here = false

    private var lead: Article { story.lead }
    private var isRead: Bool { model.read.contains(lead.link) }
    private var title: Color { isRead ? Color("ReadTitle") : Color("Ink") }
    /// Beside very large text a picture leaves a word a line.
    private var picture: String { textSize.isAccessibilitySize && !hero ? "" : story.picture }

    var body: some View {
        Group {
            if hero { featured } else if picture.isEmpty { plain } else { row }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .contentShape(Rectangle())
        .onTapGesture { model.open(story, here: here) }
        .onLongPressGesture(minimumDuration: 0.4) {
            UIImpactFeedbackGenerator(style: .medium).impactOccurred()
            model.sheet = .actions(story)
        }
        .accessibilityElement(children: .contain)
    }

    private var row: some View {
        VStack(alignment: .leading, spacing: 8) {
            HStack(alignment: .center, spacing: 14) {
                headline.typo(17, 22, .semibold, tracking: -0.006).lineLimit(5).frame(maxWidth: .infinity, alignment: .leading)
                shade(WebPicture(url: picture, pixels: 300).frame(width: Card.picture.width, height: Card.picture.height)
                    .clipShape(RoundedRectangle(cornerRadius: 12)))
            }
            .frame(minHeight: Card.picture.height)
            .padding(.trailing, Card.strip)
            .overlay(alignment: .trailing) { StripButtons(story: story) }
            StoryMeta(story: story).padding(.trailing, Card.margin)
        }
        .padding(.leading, Card.margin)
        .padding(.top, 12)
        .padding(.bottom, 10)
    }

    private var plain: some View {
        VStack(alignment: .leading, spacing: 8) {
            headline.typo(17, 22, .semibold, tracking: -0.006).lineLimit(5)
            StoryMeta(story: story)
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .padding(.vertical, 12)
        .frame(minHeight: 88)
        .padding(.leading, Card.margin)
        .padding(.trailing, Card.strip)
        .overlay(alignment: .trailing) { StripButtons(story: story) }
    }

    private var featured: some View {
        VStack(alignment: .leading, spacing: 12) {
            if !picture.isEmpty {
                shade(WebPicture(url: picture, pixels: 1200).aspectRatio(370 / 204, contentMode: .fit)
                    .clipShape(RoundedRectangle(cornerRadius: 16)))
                    .padding(.horizontal, Card.margin)
            }
            VStack(alignment: .leading, spacing: 8) {
                if picture.isEmpty {
                    headline.typo(25, 31, .bold, tracking: -0.014).lineLimit(4)
                } else {
                    headline.typo(22, 27, .bold, tracking: -0.014).lineLimit(4)
                }
                StoryMeta(story: story)
            }
            .frame(maxWidth: .infinity, minHeight: 72, alignment: .leading)
            .padding(.leading, Card.margin)
            .padding(.trailing, Card.strip)
            .overlay(alignment: .trailing) { StripButtons(story: story) }
        }
        .padding(.bottom, 12)
    }

    private var headline: some View {
        Text(verbatim: lead.title)
            .foregroundStyle(title)
            .multilineTextAlignment(.leading)
            .fixedSize(horizontal: false, vertical: true)
            .accessibilityAddTraits(.isButton)
            .accessibilityIdentifier("story")
            .accessibilityAction { model.open(story, here: here) }
    }

    private func shade(_ v: some View) -> some View { v.opacity(isRead ? 0.55 : 1) }
}

/// Save above, three dots below; each reaches the screen's edge.
private struct StripButtons: View {
    @EnvironmentObject private var model: AppModel
    let story: Story

    var body: some View {
        let saved = model.isSaved(story.lead)
        VStack(spacing: 0) {
            Button { model.toggleSaved(story) } label: {
                icon(saved ? "bookmark.fill" : "bookmark").foregroundStyle(saved ? Color("AccentColor") : Color("Muted"))
            }
            .accessibilityLabel(Text(saved ? LocalizedStringKey("saved.remove") : LocalizedStringKey("saved.save")))
            .accessibilityIdentifier("save")
            Button { model.sheet = .actions(story) } label: { icon("ellipsis").foregroundStyle(Color("Muted")) }
                .accessibilityLabel(Text("common.more"))
                .accessibilityIdentifier("more")
        }
        .buttonStyle(.plain)
    }

    private func icon(_ name: String) -> some View {
        Image(systemName: name).font(.system(size: 18, weight: .medium)).frame(width: 50, height: 44).contentShape(Rectangle())
    }
}

/// Outlet, time and how many more outlets have it. When room runs out "+2 kaynak" becomes "+2", then the name is cut.
struct StoryMeta: View {
    @EnvironmentObject private var model: AppModel
    let story: Story

    private var more: Int { story.outletCount - 1 }

    var body: some View {
        ViewThatFits(in: .horizontal) {
            line(long: true).fixedSize()
            line(long: false).fixedSize()
            line(long: false)
        }
        .frame(minHeight: 20)
    }

    private func line(long: Bool) -> some View {
        HStack(spacing: 8) {
            OutletName(article: story.lead).layoutPriority(-1)
            if story.lead.time > 0 {
                Text(verbatim: shortAgo(story.lead.time)).typo(12.5, 20).foregroundStyle(Color("Muted")).fixedSize()
            }
            if more > 0 { MoreOutlets(count: more, long: long) { model.sheet = .outlets(story) } }
        }
    }
}

/// The outlet's mark and name; a tap lists its own stories.
struct OutletName: View {
    @EnvironmentObject private var model: AppModel
    let article: Article

    var body: some View {
        if !article.source.isEmpty {
            Button { model.openOutlet(article.source) } label: {
                HStack(spacing: 7) {
                    OutletBadge(article)
                    Text(verbatim: article.source).typo(12.5, 20, .medium).foregroundStyle(Color("AccentColor")).lineLimit(1)
                }
                .touch(4, 6)
            }
            .buttonStyle(.plain)
            .accessibilityIdentifier("outlet")
        }
    }
}

struct MoreOutlets: View {
    let count: Int
    var long = true
    let open: () -> Void

    var body: some View {
        Button(action: open) {
            Text(verbatim: long ? String(format: NSLocalizedString("feed.outlets", comment: ""), count) : "+\(count)")
                .typo(11, 17, .semibold)
                .foregroundStyle(Color("AccentColor"))
                .padding(.horizontal, 6)
                .background(Color("Chip"), in: RoundedRectangle(cornerRadius: 6))
                .fixedSize()
                .touch(4, 8)
        }
        .buttonStyle(.plain)
        .accessibilityLabel(Text(verbatim: String(format: NSLocalizedString("feed.outlets", comment: ""), count)))
        .accessibilityIdentifier("outlets")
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
