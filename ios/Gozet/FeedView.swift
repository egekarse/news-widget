import SwiftUI

struct FeedView: View {
    @EnvironmentObject private var model: AppModel
    @Environment(\.scenePhase) private var phase
    let region: Region
    let topic: String

    private var state: AppModel.FeedState? { model.feeds[model.key(region, topic)] }

    var body: some View {
        Group {
            switch state {
            case .stories(let stories) where stories.isEmpty:
                ContentUnavailableView("feed.hidden", systemImage: "eye.slash", description: Text("feed.hidden.detail"))
            case .stories(let stories):
                List {
                    if topic == Topic.top { header }
                    ForEach(Array(stories.enumerated()), id: \.element.id) { i, story in
                        Button { model.open(story, topic: topic) } label: {
                            if i == 0 && !story.picture.isEmpty { HeroCard(story: story) } else { StoryRow(story: story) }
                        }
                        .buttonStyle(.plain)
                        .contextMenu { StoryActions(story: story) }
                        .listRowBackground(Color.clear)
                        .listRowInsets(EdgeInsets(top: 10, leading: 16, bottom: 10, trailing: 16))
                    }
                }
                .listStyle(.plain)
                .scrollContentBackground(.hidden)
                // The pages run under the tab bar, so the last story needs room above it.
                .contentMargins(.bottom, 96, for: .scrollContent)
                .refreshable { await model.load(region, topic, force: true) }
            case .failed:
                ContentUnavailableView {
                    Label("feed.failed", systemImage: "wifi.exclamationmark")
                } description: {
                    Text("feed.failed.detail")
                } actions: {
                    Button("feed.retry") { Task { await model.load(region, topic, force: true) } }.buttonStyle(InkButton())
                }
            default:
                FeedSkeleton()
            }
        }
        .task(id: model.key(region, topic)) {
            await model.load(region, topic)
            // A connection that comes back brings the news without a tap.
            for wait in [5, 10, 20, 40] where state == .failed {
                try? await Task.sleep(for: .seconds(wait))
                if Task.isCancelled { return }
                if state == .failed { await model.load(region, topic) }
            }
        }
        // Changing sections or countries in Settings empties the lists while this screen stays up.
        .onChange(of: state == nil) { _, empty in if empty { Task { await model.load(region, topic) } } }
        .onChange(of: phase) { _, p in if p == .active { Task { await model.load(region, topic) } } }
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

    private var parts: [String] {
        var p = [story.lead.source]
        if story.lead.time > 0 { p.append(timeAgo(story.lead.time)) }
        if story.outletCount > 1 { p.append(String(format: NSLocalizedString("feed.outlets", comment: ""), story.outletCount - 1)) }
        return p.filter { !$0.isEmpty }
    }

    var body: some View {
        Text(parts.joined(separator: " · "))
            .font(.caption)
            .foregroundStyle(Color("Ink").opacity(0.65))
            .multilineTextAlignment(.leading)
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
                    .fixedSize(horizontal: false, vertical: true)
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
            ListImage(url: story.picture)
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

/// AsyncImage gives up after one failure and stays grey; this one tries a few more times (a phone just back online).
struct ListImage: View {
    let url: String
    @State private var attempt = 0

    var body: some View {
        AsyncImage(url: URL(string: url)) { phase in
            if let image = phase.image {
                image.resizable().scaledToFill()
            } else if phase.error != nil && attempt < 4 {
                Color("Ink").opacity(0.06).task {
                    try? await Task.sleep(for: .seconds(2 << attempt))
                    if !Task.isCancelled { attempt += 1 }
                }
            } else {
                Color("Ink").opacity(0.06)
            }
        }
        .id(attempt)
    }
}

struct Thumb: View {
    let url: String
    var icon = false

    var body: some View {
        if url.isEmpty {
            EmptyView()
        } else {
            ListImage(url: url)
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
            .listRowBackground(Color.clear)
        }
        .listStyle(.plain)
        .scrollContentBackground(.hidden)
        .accessibilityLabel(Text("feed.loading"))
    }
}
