import AppIntents
import SwiftUI
import WidgetKit

struct NewsEntry: TimelineEntry {
    let date: Date
    let updated: Date?
    let title: String
    let stories: [Story]
    let thumbs: [String: Data]
}

struct RefreshIntent: AppIntent {
    static var title: LocalizedStringResource = "widget.refresh"
    func perform() async throws -> some IntentResult {
        Store.refreshAsked = Date()
        return .result()
    }
}

struct NewsWidgetView: View {
    @Environment(\.widgetFamily) private var envFamily
    let entry: NewsEntry
    /// Lets the app's preview screen draw each size.
    var forced: WidgetFamily? = nil
    private var family: WidgetFamily { forced ?? envFamily }

    var body: some View {
        VStack(alignment: .leading, spacing: family == .systemLarge ? 8 : family == .systemMedium ? 4 : 6) {
            header
            if entry.stories.isEmpty {
                Spacer()
                Text("widget.empty").font(.footnote).foregroundStyle(Color("Ink").opacity(0.6))
                Spacer()
            } else if family == .systemSmall, let st = entry.stories.first {
                VStack(alignment: .leading, spacing: 4) {
                    Text(st.lead.title).font(.headline).foregroundStyle(Color("Ink")).lineLimit(5)
                        .minimumScaleFactor(0.85)
                    Spacer(minLength: 0)
                    Text(st.lead.source).font(.caption2).foregroundStyle(Color("Ink").opacity(0.6)).lineLimit(1)
                }
            } else {
                // As many whole rows as the widget's height and the text size allow, never a cut one.
                ViewThatFits(in: .vertical) {
                    let n = entry.stories.count
                    list(n)
                    list(max(n - 1, 1))
                    list(max(n - 2, 1))
                }
                .frame(maxHeight: .infinity, alignment: .top)
            }
        }
        .multilineTextAlignment(.leading)
        // The small size has a single tap target: links inside it are ignored by iOS.
        .widgetURL(family == .systemSmall ? entry.stories.first?.lead.deepLink : nil)
        .containerBackground(for: .widget) { Color("Paper") }
    }

    private func list(_ count: Int) -> some View {
        VStack(alignment: .leading, spacing: family == .systemMedium ? 2.5 : 8) {
            ForEach(Array(entry.stories.prefix(count).enumerated()), id: \.element.id) { i, st in
                if i > 0 { Divider().opacity(0.5) }
                Link(destination: st.lead.deepLink ?? URL(string: "gozet://")!) { row(st) }
                    // A full large widget shares its spare height between the rows instead of leaving it at the bottom.
                    .frame(maxHeight: family == .systemLarge && count >= 4 && entry.stories.count >= 4 ? .infinity : nil)
            }
        }
    }

    @ViewBuilder private var header: some View {
        if family == .systemSmall { smallHeader } else { wideHeader }
    }

    /// Too narrow for a centred wordmark beside a 12-hour time.
    private var smallHeader: some View {
        HStack {
            Image("Wordmark").resizable().scaledToFit().frame(height: 14).accessibilityLabel("Gözet")
            Spacer(minLength: 4)
            if let u = entry.updated {
                Text(u, style: .time).font(.caption2.monospacedDigit()).foregroundStyle(Color("Ink").opacity(0.6)).lineLimit(1)
            }
        }
    }

    private var wideHeader: some View {
        ZStack {
            HStack {
                if let u = entry.updated {
                    Text(u, style: .time).font(.caption2.monospacedDigit()).foregroundStyle(Color("Ink").opacity(0.6))
                }
                Spacer()
                Button(intent: RefreshIntent()) {
                    Image(systemName: "arrow.clockwise").font(.caption.weight(.semibold)).foregroundStyle(Color("Ink").opacity(0.7))
                }
                .buttonStyle(.plain)
                .accessibilityLabel(Text("widget.refresh"))
            }
            Image("Wordmark").resizable().scaledToFit().frame(height: 16)
                .accessibilityLabel("Gözet")
        }
    }

    private func row(_ st: Story) -> some View {
        HStack(alignment: .center, spacing: 10) {
            VStack(alignment: .leading, spacing: 2) {
                Text(st.lead.title).font((family == .systemMedium ? Font.caption : .footnote).weight(.semibold))
                    .foregroundStyle(Color("Ink")).lineLimit(2).multilineTextAlignment(.leading)
                if family != .systemMedium {
                    Text(st.lead.source).font(.caption2).foregroundStyle(Color("Ink").opacity(0.6)).lineLimit(1)
                }
            }
            Spacer(minLength: 0)
            if let data = entry.thumbs[st.id], let img = UIImage(data: data) {
                Image(uiImage: img).resizable().scaledToFill()
                    .frame(width: family == .systemMedium ? 32 : 44, height: family == .systemMedium ? 32 : 44)
                    .clipShape(RoundedRectangle(cornerRadius: 6))
            }
        }
    }
}

enum WidgetImages {
    /// Small pictures, fetched here because widgets can't load images while drawing.
    static func thumbs(for stories: [Story]) async -> [String: Data] {
        await withTaskGroup(of: (String, Data?).self) { group in
            for st in stories {
                // The story's picture, or the outlet's icon, as on Android.
                let id = st.id
                let url = st.picture.isEmpty ? st.lead.icon : st.picture
                guard !url.isEmpty, let u = URL(string: url) else { continue }
                group.addTask {
                    guard let (data, _) = try? await Feeds.session.data(from: u), let img = UIImage(data: data),
                          let small = img.preparingThumbnail(of: CGSize(width: 140, height: 140 * img.size.height / max(img.size.width, 1))) else {
                        return (id, nil)
                    }
                    return (id, st.picture.isEmpty ? small.pngData() : small.jpegData(compressionQuality: 0.8))
                }
            }
            var out: [String: Data] = [:]
            for await (k, v) in group { if let v { out[k] = v } }
            return out
        }
    }

}
