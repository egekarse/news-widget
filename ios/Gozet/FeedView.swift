import SwiftUI

struct FeedView: View {
    @EnvironmentObject private var model: AppModel
    let region: Region
    let topic: String

    private var state: AppModel.FeedState? { model.feeds[model.key(region, topic)] }

    var body: some View {
        Group {
            switch state {
            case .stories(let stories):
                List {
                    if topic == Topic.top { header }
                    ForEach(Array(stories.enumerated()), id: \.element.id) { i, story in
                        Button { model.open(story, topic: topic) } label: {
                            if i == 0 && !story.picture.isEmpty { HeroCard(story: story) } else { StoryRow(story: story) }
                        }
                        .buttonStyle(.plain)
                        .listRowBackground(Color("Card"))
                        .listRowInsets(EdgeInsets(top: 10, leading: 16, bottom: 10, trailing: 16))
                    }
                }
                .listStyle(.plain)
                .scrollContentBackground(.hidden)
                .refreshable { await model.load(region, topic, force: true) }
            case .failed:
                ContentUnavailableView {
                    Label("feed.failed", systemImage: "wifi.exclamationmark")
                } description: {
                    Text("feed.failed.detail")
                } actions: {
                    Button("feed.retry") { Task { await model.load(region, topic, force: true) } }.buttonStyle(.borderedProminent)
                }
            default:
                FeedSkeleton()
            }
        }
        .task(id: model.key(region, topic)) { await model.load(region, topic) }
    }

    private var header: some View {
        Text(Date.now, format: .dateTime.weekday(.wide).day().month(.wide))
            .font(.footnote.weight(.semibold))
            .foregroundStyle(Color("Ink").opacity(0.6))
            .textCase(.uppercase)
            .listRowBackground(Color.clear)
            .listRowSeparator(.hidden)
    }
}

struct StoryMeta: View {
    let story: Story

    var body: some View {
        HStack(spacing: 6) {
            Text(story.lead.source).lineLimit(1)
            if story.lead.time > 0 { Text("·"); Text(timeAgo(story.lead.time)) }
            if story.outletCount > 1 {
                Text("·")
                Text(String(format: NSLocalizedString("feed.outlets", comment: ""), story.outletCount - 1)).lineLimit(1)
            }
        }
        .font(.caption)
        .foregroundStyle(Color("Ink").opacity(0.6))
    }
}

struct StoryRow: View {
    let story: Story

    var body: some View {
        HStack(alignment: .top, spacing: 12) {
            VStack(alignment: .leading, spacing: 6) {
                Text(story.lead.title)
                    .font(.body.weight(.semibold))
                    .foregroundStyle(Color("Ink"))
                    .lineLimit(4)
                    .multilineTextAlignment(.leading)
                StoryMeta(story: story)
            }
            Spacer(minLength: 0)
            Thumb(url: story.picture.isEmpty ? story.lead.icon : story.picture, icon: story.picture.isEmpty)
        }
        .contentShape(Rectangle())
    }
}

struct HeroCard: View {
    let story: Story

    var body: some View {
        VStack(alignment: .leading, spacing: 10) {
            AsyncImage(url: URL(string: story.picture)) { phase in
                if let image = phase.image { image.resizable().scaledToFill() } else { Color("Ink").opacity(0.08) }
            }
            .frame(maxWidth: .infinity)
            .frame(height: 200)
            .clipShape(RoundedRectangle(cornerRadius: 12))
            Text(story.lead.title)
                .font(.title3.weight(.bold))
                .foregroundStyle(Color("Ink"))
                .multilineTextAlignment(.leading)
            StoryMeta(story: story)
        }
        .contentShape(Rectangle())
    }
}

struct Thumb: View {
    let url: String
    var icon = false

    var body: some View {
        if url.isEmpty {
            EmptyView()
        } else {
            AsyncImage(url: URL(string: url)) { phase in
                if let image = phase.image {
                    image.resizable().scaledToFill()
                } else {
                    Color("Ink").opacity(0.06)
                }
            }
            .frame(width: icon ? 32 : 84, height: icon ? 32 : 84)
            .clipShape(RoundedRectangle(cornerRadius: icon ? 6 : 10))
            .accessibilityHidden(true)
        }
    }
}

struct FeedSkeleton: View {
    var body: some View {
        List(0..<6, id: \.self) { _ in
            HStack(alignment: .top, spacing: 12) {
                VStack(alignment: .leading, spacing: 8) {
                    RoundedRectangle(cornerRadius: 4).frame(height: 14)
                    RoundedRectangle(cornerRadius: 4).frame(width: 180, height: 14)
                    RoundedRectangle(cornerRadius: 4).frame(width: 90, height: 10)
                }
                RoundedRectangle(cornerRadius: 10).frame(width: 84, height: 84)
            }
            .foregroundStyle(Color("Ink").opacity(0.07))
            .listRowBackground(Color("Card"))
        }
        .listStyle(.plain)
        .scrollContentBackground(.hidden)
        .accessibilityLabel(Text("feed.loading"))
    }
}
