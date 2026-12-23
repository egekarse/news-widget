import SwiftUI

/// Save, follow, share and hide, for a story's menu in the lists and in the reader.
struct StoryActions: View {
    @EnvironmentObject private var model: AppModel
    let story: Story
    var inReader = false

    var body: some View {
        if !inReader {
            Button { model.toggleSaved(story) } label: {
                Label(model.isSaved(story.lead) ? LocalizedStringKey("saved.remove") : LocalizedStringKey("saved.save"),
                      systemImage: model.isSaved(story.lead) ? "bookmark.slash" : "bookmark")
            }
        }
        Button { model.following = story.lead } label: { Label("following.follow", systemImage: "bell") }
        if let url = URL(string: story.lead.link) {
            ShareLink(item: url, subject: Text(story.lead.title)) { Label("common.share", systemImage: "square.and.arrow.up") }
        }
        if !story.lead.source.isEmpty, !model.settings.isMuted(story.lead.source) {
            Button(role: .destructive) { model.hide(story.lead.source) } label: {
                Label(String(format: NSLocalizedString("sources.hide", comment: ""), story.lead.source), systemImage: "eye.slash")
            }
        }
    }
}

/// Saved stories and the last daily download, readable without a connection.
struct SavedView: View {
    @EnvironmentObject private var model: AppModel
    @State private var opened: Story?
    @State private var showDaily = false

    private var daily: [Article] {
        let f = StoryFilter(model.settings)
        return (model.daily?.stories ?? []).filter(f.shows)
    }

    var body: some View {
        NavigationStack {
            let day = showDaily && !daily.isEmpty
            let list = day ? daily : model.saved
            Group {
                if list.isEmpty && daily.isEmpty {
                    ContentUnavailableView("saved.title", systemImage: "bookmark", description: Text("saved.empty"))
                } else {
                    List {
                        if !daily.isEmpty {
                            Picker("saved.title", selection: $showDaily) {
                                Text("saved.title").tag(false)
                                Text("saved.daily").tag(true)
                            }
                            .pickerStyle(.segmented)
                            .plainRow()
                        }
                        Text(list.isEmpty ? LocalizedStringKey("saved.empty") : LocalizedStringKey("saved.hint"))
                            .font(.footnote).foregroundStyle(Color("Ink").opacity(0.65)).plainRow()
                        ForEach(list) { a in
                            let story = Story(items: [a])
                            Button { opened = story } label: {
                                VStack(alignment: .leading, spacing: 6) {
                                    StoryRow(story: story)
                                    if model.ready.contains(a.link) {
                                        HStack(spacing: 5) { Image(systemName: "arrow.down.circle.fill").accessibilityHidden(true); Text("saved.ready") }
                                            .font(.caption).foregroundStyle(Color("AccentColor"))
                                    }
                                }
                            }
                            .buttonStyle(.plain)
                            .contextMenu { StoryActions(story: story) }
                            .alignmentGuide(.listRowSeparatorLeading) { _ in 0 }
                            .listRowBackground(Color.clear)
                        }
                        .onDelete(perform: day ? nil : { model.removeSaved(at: $0) })
                    }
                    .listStyle(.plain)
                    .scrollContentBackground(.hidden)
                }
            }
            .frame(maxWidth: .infinity, maxHeight: .infinity)
            .background(PageBackground().ignoresSafeArea())
            .navigationTitle(Text("saved.title"))
            .navigationBarTitleDisplayMode(.inline)
            .navigationDestination(item: $opened) { ReaderView(story: $0, home: model.settings.home, here: true) }
        }
        .onAppear { model.refreshReady() }
    }
}

/// Android's "Takip ettiklerim": the last week's stories about the reader's own names and topics.
struct FollowingView: View {
    @EnvironmentObject private var model: AppModel
    @State private var opened: Story?
    @State private var stories: [Story]?
    @State private var failed = false
    @State private var loadedFor: [String] = []
    @State private var loadedAt = Date.distantPast

    private var words: [String] { model.settings.followed }

    var body: some View {
        NavigationStack {
            List {
                Section {
                    if words.isEmpty {
                        Text("words.followed_footer").font(.footnote).foregroundStyle(Color("Ink").opacity(0.65)).plainRow()
                    }
                    WordField(kind: .followed).plainRow()
                    if !words.isEmpty {
                        ScrollView(.horizontal, showsIndicators: false) {
                            HStack(spacing: 8) {
                                ForEach(words, id: \.self) { w in
                                    Button { model.settings.followed.removeAll { $0 == w } } label: {
                                        HStack(spacing: 6) { Text(w); Image(systemName: "xmark").font(.caption2.weight(.bold)) }
                                            .font(.subheadline)
                                            .foregroundStyle(Color("Ink"))
                                            .padding(.horizontal, 12)
                                            .frame(minHeight: 36)
                                            .background(Color("Card"), in: Capsule())
                                    }
                                    .buttonStyle(.plain)
                                    .accessibilityLabel(Text(String(format: NSLocalizedString("words.remove", comment: ""), w)))
                                }
                            }
                        }
                        .plainRow()
                    }
                }
                if !words.isEmpty {
                    if let shown = stories.map({ StoryFilter(model.settings).apply($0, categories: false) }) {
                        if shown.isEmpty { Text("following.none").foregroundStyle(Color("Ink").opacity(0.65)).plainRow() }
                        ForEach(shown) { st in
                            Button { opened = st } label: { StoryRow(story: st) }
                                .buttonStyle(.plain)
                                .contextMenu { StoryActions(story: st) }
                                .listRowBackground(Color.clear)
                        }
                    } else if failed {
                        VStack(spacing: 12) {
                            Text("feed.failed").font(.headline)
                            Text("feed.failed.detail").font(.subheadline).foregroundStyle(.secondary).multilineTextAlignment(.center)
                            Button("feed.retry") { Task { await load(force: true) } }.buttonStyle(InkButton())
                        }
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 24)
                        .plainRow()
                    } else {
                        ProgressView().frame(maxWidth: .infinity).plainRow()
                    }
                }
            }
            .listStyle(.plain)
            .scrollContentBackground(.hidden)
            .refreshable { await load(force: true) }
            .background(PageBackground().ignoresSafeArea())
            .navigationTitle(Text("following.title"))
            .navigationBarTitleDisplayMode(.inline)
            .navigationDestination(item: $opened) { ReaderView(story: $0, home: model.settings.home) }
        }
        .task(id: words) { await load() }
    }

    private func load(force: Bool = false) async {
        guard !words.isEmpty else { stories = nil; return }
        if !force, loadedFor == words, stories != nil, Date().timeIntervalSince(loadedAt) < 600 { return }
        let asked = words
        if loadedFor != asked { stories = nil }
        failed = false
        let list = try? await Feeds.following(asked, model.settings.home)
        guard asked == words, !Task.isCancelled else { return }
        guard let list else { failed = stories == nil; return }
        // The same event from several outlets is one card.
        stories = AppModel.group(list)
        (loadedFor, loadedAt) = (asked, Date())
    }
}

/// Asks for the name or topic to follow, with the headline in view (Android's FollowDialog).
struct FollowSheet: View {
    @EnvironmentObject private var model: AppModel
    @Environment(\.dismiss) private var dismiss
    let article: Article
    @State private var word = ""
    @FocusState private var focused: Bool

    var body: some View {
        NavigationStack {
            Form {
                Section {
                    Text(article.title).font(.headline)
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
        .tint(Color("AccentColor"))
    }

    private func add() {
        guard AppSettings.cleanWord(word).count >= 2 else { return }
        model.settings.followed = AppSettings.adding(word, to: model.settings.followed)
        dismiss()
        model.say("following.done")
    }
}

extension View {
    fileprivate func plainRow() -> some View { listRowBackground(Color.clear).listRowSeparator(.hidden) }
}
