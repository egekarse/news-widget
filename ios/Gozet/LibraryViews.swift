import SwiftUI

/// Saved stories, the newest save first. Their texts are kept on the phone (Offline.fill).
struct SavedView: View {
    @EnvironmentObject private var model: AppModel

    var body: some View {
        VStack(spacing: 0) {
            TitleBar(title: "tab.saved")
            ScrollViewReader { proxy in
                ScrollView {
                    VStack(spacing: 0) {
                        Color.clear.frame(height: 0).id("top")
                        if model.saved.isEmpty {
                            EmptyNote(icon: "bookmark", title: "saved.empty")
                        } else {
                            StoryList(stories: model.saved.map { Story(items: [$0]) }, here: true)
                        }
                    }
                    .padding(.bottom, 16)
                }
                .onChange(of: model.topTaps) { _, _ in
                    if model.tab == .saved { withAnimation { proxy.scrollTo("top", anchor: .top) } }
                }
            }
        }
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
        ScrollView {
            LazyVStack(alignment: .leading, spacing: 0) {
                if days.isEmpty { EmptyNote(icon: "bell", title: "notices.empty", detail: "notices.empty_detail") }
                ForEach(days, id: \.day) { d in
                    Text(verbatim: name(d.day)).typo(13, 20, .medium).foregroundStyle(Color("Muted"))
                        .padding(.horizontal, 16).padding(.top, 16).padding(.bottom, 4)
                        .accessibilityAddTraits(.isHeader)
                    ForEach(d.list) { n in
                        NoticeRow(notice: n, fresh: n.at > seen)
                        RowLine()
                    }
                }
            }
            .padding(.bottom, 24)
        }
        .background(PageBackground().ignoresSafeArea())
        .navigationTitle(Text("notices.title"))
        .navigationBarTitleDisplayMode(.inline)
        .toolbar {
            ToolbarItem(placement: .topBarTrailing) {
                Menu {
                    Button { model.path.append(.settings(.notifications)) } label: { Label("settings.notifications", systemImage: "gearshape") }
                    if !model.sentNotices.isEmpty {
                        Button(role: .destructive) { model.clearNotices() } label: { Label("notices.clear", systemImage: "trash") }
                    }
                } label: { Image(systemName: "ellipsis") }
                    .accessibilityLabel(Text("common.more"))
            }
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

private struct NoticeRow: View {
    @EnvironmentObject private var model: AppModel
    let notice: Notice
    let fresh: Bool

    private var icon: String {
        switch notice.kind {
        case .breaking: "bolt"
        case .following: "number"
        case .digest: "newspaper"
        case .highlight: "star"
        }
    }

    var body: some View {
        VStack(alignment: .leading, spacing: 2) {
            HStack(spacing: 7) {
                Image(systemName: icon).font(.system(size: 12, weight: .semibold)).accessibilityHidden(true)
                Text(LocalizedStringKey("notices.kind." + notice.kind.rawValue)).typo(12.5, 20, .medium)
                Text(notice.at, format: .dateTime.hour().minute()).typo(12.5, 20).foregroundStyle(Color("Muted"))
                if fresh { Circle().fill(Color("Brand")).frame(width: 7, height: 7).accessibilityLabel(Text("notices.new")) }
            }
            .foregroundStyle(Color("AccentColor"))
            ForEach(Array(notice.lines.enumerated()), id: \.offset) { _, l in
                Button { model.open(Story(items: [l.article])) } label: {
                    Text(verbatim: l.line).typo(16, 22, .medium)
                        .foregroundStyle(model.read.contains(l.article.link) ? Color("ReadTitle") : Color("Ink"))
                        .multilineTextAlignment(.leading)
                        .fixedSize(horizontal: false, vertical: true)
                        .frame(maxWidth: .infinity, minHeight: 40, alignment: .leading)
                        .contentShape(Rectangle())
                }
                .buttonStyle(.plain)
                .accessibilityIdentifier("notice")
            }
        }
        .padding(.horizontal, 16)
        .padding(.vertical, 10)
    }
}
