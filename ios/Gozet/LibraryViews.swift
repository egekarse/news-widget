import SwiftUI

/// Saved stories, the newest save first, with a search in them. Their texts are kept on the phone (Offline.fill).
struct SavedView: View {
    @EnvironmentObject private var model: AppModel
    @State private var looking = false
    @State private var text = ""
    @FocusState private var focused: Bool

    var body: some View {
        let all = model.saved.map { Story(items: [$0]) }
        let found = NewsQuery.terms(text).isEmpty ? all : all.filter { NewsQuery.matches(text, $0) }
        VStack(spacing: 0) {
            if looking {
                SearchBox(prompt: Text("saved.search"), text: $text, focus: $focused, id: "saved-search", submit: { focused = false }, close: { stop() })
                    .padding(.horizontal, 16)
                    .frame(minHeight: 50)
                    .hairline()
            } else {
                TitleBar(title: "tab.saved")
                    .overlay(alignment: .trailing) {
                        if !model.saved.isEmpty {
                            Button { looking = true; focused = true } label: { Ico("search").foregroundStyle(Color("Ink")).frame(width: 44, height: 44).contentShape(Rectangle()) }
                                .buttonStyle(.plain)
                                .padding(.trailing, 5)
                                .accessibilityLabel(Text("saved.search"))
                                .accessibilityIdentifier("saved-search-button")
                        }
                    }
            }
            ScrollViewReader { proxy in
                ScrollView {
                    VStack(spacing: 0) {
                        Color.clear.frame(height: 0).id("top")
                        if model.saved.isEmpty {
                            EmptyNote(icon: "save", title: "saved.empty")
                        } else if found.isEmpty {
                            EmptyNote(icon: "search", title: "saved.none")
                        } else {
                            StoryList(stories: found, here: true)
                        }
                    }
                    .padding(.bottom, 16)
                }
                .scrollDismissesKeyboard(.immediately)
                .modifier(KeyboardRoom())
                .onChange(of: model.topTaps) { _, _ in
                    if model.tab == .saved { withAnimation { proxy.scrollTo("top", anchor: .top) } }
                }
            }
        }
        .onChange(of: model.saved.isEmpty) { _, empty in if empty { stop() } }
    }

    private func stop() {
        looking = false
        focused = false
        text = ""
    }
}

/// What the phone notified about, newest first (Android's NotificationInbox).
struct NoticesView: View {
    @EnvironmentObject private var model: AppModel
    /// The time of the last visit, so the new ones can be told apart while this one is open.
    @State private var seen = Date()

    private var days: [(day: Date, list: [Notice])] {
        let calendar = Calendar.current
        return Dictionary(grouping: model.sentNotices) { calendar.startOfDay(for: $0.at) }
            .map { (day: $0.key, list: $0.value.sorted { $0.at > $1.at }) }
            .sorted { $0.day > $1.day }
    }

    var body: some View {
        Page(Text("notices.title")) {
            ScrollView {
                LazyVStack(alignment: .leading, spacing: 13) {
                    if days.isEmpty { EmptyNote(icon: "bell", title: "notices.empty", detail: "notices.empty_detail") }
                    ForEach(days, id: \.day) { d in
                        Text(verbatim: name(d.day)).typo(13.5, 20, .semibold).foregroundStyle(Color("Muted"))
                            .padding(.leading, 2).padding(.top, 16).padding(.bottom, -4)
                            .accessibilityAddTraits(.isHeader)
                        ForEach(d.list) { NoticeCard(notice: $0, fresh: $0.at > seen) }
                    }
                }
                .padding(.horizontal, 16)
                .padding(.bottom, 24)
            }
        } trailing: {
            Menu {
                Button("settings.notifications") { model.path.append(.settings(.notifications)) }
                if !model.sentNotices.isEmpty { Button("notices.clear", role: .destructive) { model.clearNotices() } }
            } label: { Ico("dots", 26).frame(width: 52, height: 48).contentShape(Rectangle()) }
                .accessibilityLabel(Text("common.more"))
        }
        .onAppear {
            seen = model.noticesSeen
            model.seeNotices()
        }
    }

    private func name(_ day: Date) -> String {
        let f = DateFormatter()
        f.dateStyle = .long
        f.timeStyle = .none
        f.doesRelativeDateFormatting = true
        return f.string(from: day)
    }
}

/// One notification on its own panel, as on Android: what kind and when, then its stories.
private struct NoticeCard: View {
    @EnvironmentObject private var model: AppModel
    let notice: Notice
    let fresh: Bool

    private var digest: Bool { notice.kind == .digest }

    private var icon: String {
        switch notice.kind {
        case .breaking: "bell"
        case .following: "tag"
        case .digest, .highlight: "feed"
        }
    }

    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            HStack(spacing: 8) {
                Ico(icon, 20)
                Text(LocalizedStringKey("notices.kind." + notice.kind.rawValue)).typo(14, 20, .semibold)
                if fresh { Circle().fill(Color("Brand")).frame(width: 7, height: 7).accessibilityLabel(Text("notices.new")) }
                Spacer(minLength: 0)
                Text(notice.at, format: .dateTime.hour().minute()).typo(12.5, 20, .medium).foregroundStyle(digest ? Color("OnSelected") : Color("Muted"))
            }
            .foregroundStyle(digest ? Color("OnSelected") : Color("AccentColor"))
            .padding(.horizontal, 16)
            .padding(.vertical, 12)
            .background(digest ? Color("Selected") : .clear)
            ForEach(Array(notice.lines.enumerated()), id: \.offset) { i, l in
                if i > 0 { Rectangle().fill(Color("Line")).frame(height: 1).padding(.horizontal, 16) }
                story(l.article, l.line).padding(.top, i == 0 && !digest ? -8 : 0)
            }
        }
        .background(Color("Card"))
        .clipShape(RoundedRectangle(cornerRadius: 16))
    }

    private func story(_ a: Article, _ line: String) -> some View {
        VStack(alignment: .leading, spacing: 0) {
            Button { model.open(Story(items: [a])) } label: {
                Text(verbatim: line).typo(16, 22, .semibold)
                    .foregroundStyle(model.read.contains(a.link) ? Color("ReadTitle") : Color("Ink"))
                    .multilineTextAlignment(.leading)
                    .fixedSize(horizontal: false, vertical: true)
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .padding(.horizontal, 16)
                    .padding(.top, 12)
                    .padding(.bottom, 4)
                    .contentShape(Rectangle())
            }
            .buttonStyle(.plain)
            .accessibilityIdentifier("notice")
            HStack(spacing: 6) {
                OutletBadge(a, size: 14)
                Text(verbatim: a.source).typo(12.5, 18, .medium).foregroundStyle(Color("Muted")).lineLimit(1)
                Spacer(minLength: 0)
                if model.settings.personalize {
                    vote(a, .more, "rate.more_like", "More")
                    vote(a, .less, "rate.less_like", "Less")
                }
            }
            .padding(.leading, 16)
            .padding(.trailing, 8)
            .frame(minHeight: model.settings.personalize ? 46 : 34)
        }
    }

    private func vote(_ a: Article, _ r: Interests.Rating, _ name: LocalizedStringKey, _ image: String) -> some View {
        let on = model.interests.rating(a) == r
        return Button { model.rate(a, r) } label: {
            Image(on ? image + "Filled" : image).resizable().frame(width: 21, height: 21)
                .foregroundStyle(on ? Color("OnSelected") : Color("Muted"))
                .frame(width: 36, height: 36)
                .background(on ? Color("Selected") : .clear, in: Circle())
                .frame(width: 46, height: 46)
                .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
        .accessibilityLabel(Text(name))
        .accessibilityAddTraits(on ? .isSelected : [])
    }
}
