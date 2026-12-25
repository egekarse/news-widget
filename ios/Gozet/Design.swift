import ImageIO
import SwiftUI

// The look shared with Android (ortak tasarım): text sizes, the logo, pictures and small parts.

/// The system's typeface at the design's size and line height, both following the phone's text size.
struct Typo: ViewModifier {
    @ScaledMetric private var size: CGFloat
    @ScaledMetric private var line: CGFloat
    private let weight: Font.Weight
    private let design: Font.Design
    private let tracking: CGFloat

    init(_ size: CGFloat, _ line: CGFloat, _ weight: Font.Weight, design: Font.Design = .default, tracking: CGFloat = 0) {
        _size = ScaledMetric(wrappedValue: size, relativeTo: .body)
        _line = ScaledMetric(wrappedValue: line, relativeTo: .body)
        self.weight = weight
        self.design = design
        self.tracking = tracking
    }

    func body(content: Content) -> some View {
        // San Francisco's own line is 1.193 times its size; the rest goes between the lines and around them.
        let extra = max(0, line - size * 1.193)
        content
            .font(.system(size: size, weight: weight, design: design))
            .tracking(tracking * size)
            .lineSpacing(extra)
            .padding(.vertical, extra / 2)
    }
}

extension View {
    func typo(_ size: CGFloat, _ line: CGFloat, _ weight: Font.Weight = .regular, design: Font.Design = .default,
              tracking: CGFloat = 0) -> some View {
        modifier(Typo(size, line, weight, design: design, tracking: tracking))
    }

    /// A larger area to touch than what is drawn, without moving anything.
    func touch(_ x: CGFloat, _ y: CGFloat) -> some View {
        padding(.horizontal, x).padding(.vertical, y).contentShape(Rectangle()).padding(.horizontal, -x).padding(.vertical, -y)
    }

    func hairline(_ edge: Alignment = .bottom) -> some View {
        overlay(alignment: edge) { Rectangle().fill(Color("Line")).frame(height: 1) }
    }
}

struct RowLine: View {
    var body: some View { Rectangle().fill(Color("RowLine")).frame(height: 1).padding(.horizontal, 16).accessibilityHidden(true) }
}

/// The G, with the letters after it when there is room.
struct Logo: View {
    var letters = false

    var body: some View {
        HStack(spacing: 0) {
            Image("LogoG").resizable().frame(width: 24.2, height: 24)
            Image("LogoLetters").resizable().frame(width: 57, height: 24)
                .frame(width: letters ? 57 : 0, alignment: .leading)
                .clipped()
                .opacity(letters ? 1 : 0)
        }
        .accessibilityElement()
        .accessibilityLabel("Gözet")
        .accessibilityAddTraits(.isHeader)
    }
}

/// The tab bar: 10 points, the pill (27), 2, the name (14).
enum Bar {
    static let height: CGFloat = 53
    static let top: CGFloat = 10
    static let pill = CGSize(width: 56, height: 27)
    static let name: CGFloat = 14
    /// From the names to the screen's edge, 6 above the home indicator.
    static let room: CGFloat = 19
}

/// The story's bottom row, a little roomier: 10 points, the drawing (24), 4, the name (14).
enum StoryRow {
    static let height: CGFloat = 52
    static let top: CGFloat = 10
    static let name: CGFloat = 14
    static let room: CGFloat = 30
}

/// A screen over a bar whose names stand `room` points over the screen's edge, partly in the home indicator's area. An iPhone
/// with a home button has no indicator and needs only 4.
struct BarScreen<Content: View, Row: View, Fill: View>: View {
    let fill: Fill
    let room: CGFloat
    let content: Content
    let bar: Row

    init(fill: Fill, room: CGFloat, @ViewBuilder content: () -> Content, @ViewBuilder bar: () -> Row) {
        self.fill = fill
        self.room = room
        self.content = content()
        self.bar = bar()
    }

    var body: some View {
        GeometryReader { g in
            let inset = g.safeAreaInsets.bottom
            VStack(spacing: 0) {
                content.frame(maxWidth: .infinity, maxHeight: .infinity)
                bar.padding(.bottom, inset > 0 ? room : 4).background { fill.ignoresSafeArea(edges: .bottom) }
            }
            // Down to the screen's edge; the room under the names is the bar's own.
            .padding(.bottom, -inset)
        }
        .ignoresSafeArea(.keyboard, edges: .bottom)
    }
}

/// The top of Kayıtlar and Ayarlar: the G at the left, the screen's name in the middle.
struct TitleBar: View {
    let title: LocalizedStringKey

    var body: some View {
        ZStack {
            Logo().frame(maxWidth: .infinity, alignment: .leading)
            Text(title).typo(17, 24, .semibold).foregroundStyle(Color("Ink")).accessibilityAddTraits(.isHeader)
        }
        .padding(.horizontal, 16)
        .frame(minHeight: 50)
        .hairline()
    }
}

/// A rounded choice: selected ones in clay.
struct Pill: View {
    let title: String
    var on = false
    let action: () -> Void

    var body: some View {
        Button(action: action) {
            Text(verbatim: title)
                .typo(13.5, 20, on ? .semibold : .medium)
                .foregroundStyle(on ? Color("OnSelected") : Color("Ink"))
                .lineLimit(1)
                .padding(.horizontal, 12)
                .frame(minHeight: 32)
                .background(on ? Color("Selected") : Color("Card"), in: Capsule())
                .touch(0, 6)
        }
        .buttonStyle(.plain)
        .accessibilityAddTraits(on ? .isSelected : [])
    }
}

// MARK: Pictures

/// Downloaded pictures at the size they are shown, kept in memory while there is room.
enum Pictures {
    private static let cache: NSCache<NSString, UIImage> = {
        let c = NSCache<NSString, UIImage>()
        c.totalCostLimit = 80 * 1024 * 1024
        return c
    }()
    private static let session: URLSession = {
        let c = URLSessionConfiguration.default
        c.timeoutIntervalForRequest = 15
        c.urlCache = URLCache(memoryCapacity: 4 << 20, diskCapacity: 150 << 20)
        return URLSession(configuration: c)
    }()

    private static func key(_ url: String, _ pixels: Int) -> NSString { "\(pixels)|\(url)" as NSString }

    static func ready(_ url: String, _ pixels: Int) -> UIImage? { cache.object(forKey: key(url, pixels)) }

    static func load(_ url: String, _ pixels: Int) async -> UIImage? {
        if let done = ready(url, pixels) { return done }
        guard let u = URL(string: url), let (data, r) = try? await session.data(from: u),
              (r as? HTTPURLResponse)?.statusCode ?? 200 < 400 else { return nil }
        let image = await Task.detached(priority: .userInitiated) { shrink(data, pixels) }.value
        if let image { cache.setObject(image, forKey: key(url, pixels), cost: Int(image.size.width * image.size.height * image.scale * image.scale * 4)) }
        return image
    }

    private static func shrink(_ data: Data, _ pixels: Int) -> UIImage? {
        guard let source = CGImageSourceCreateWithData(data as CFData, [kCGImageSourceShouldCache: false] as CFDictionary) else { return nil }
        let options: [CFString: Any] = [kCGImageSourceCreateThumbnailFromImageAlways: true, kCGImageSourceCreateThumbnailWithTransform: true,
                                        kCGImageSourceShouldCacheImmediately: true, kCGImageSourceThumbnailMaxPixelSize: pixels]
        return CGImageSourceCreateThumbnailAtIndex(source, 0, options as CFDictionary).map { UIImage(cgImage: $0) }
    }
}

/// A picture from the web that fills its place. A failed one is tried a few more times (a phone just back online).
struct WebPicture: View {
    let url: String
    let pixels: Int
    @State private var image: UIImage?

    init(url: String, pixels: Int) {
        self.url = url
        self.pixels = pixels
        _image = State(initialValue: Pictures.ready(url, pixels))
    }

    var body: some View {
        // The empty colour takes the size; the picture only fills it, whatever its shape.
        Color("Card")
            .overlay { if let image { Image(uiImage: image).resizable().scaledToFill() } }
            .clipped()
            .accessibilityHidden(true)
            .task(id: url) {
                image = Pictures.ready(url, pixels)
                for wait in [0, 2, 4, 8] where image == nil {
                    try? await Task.sleep(for: .seconds(wait))
                    if Task.isCancelled { return }
                    image = await Pictures.load(url, pixels)
                }
            }
    }
}

/// An outlet's small mark: its site's icon, or its first letter.
struct OutletBadge: View {
    let name: String
    var icon = ""
    var size: CGFloat = 16
    @State private var image: UIImage?

    init(_ a: Article, size: CGFloat = 16) { self.init(name: a.source, icon: a.icon, size: size) }

    init(name: String, icon: String, size: CGFloat = 16) {
        self.name = name
        self.icon = icon
        self.size = size
        _image = State(initialValue: Pictures.ready(icon, 128))
    }

    private var letterColor: Color {
        let tones: [(Double, Double, Double)] = [(0.16, 0.35, 0.56), (0.55, 0.29, 0.15), (0.21, 0.42, 0.30), (0.35, 0.28, 0.53),
                                                 (0.48, 0.16, 0.25), (0.13, 0.42, 0.45)]
        let t = tones[name.unicodeScalars.reduce(0) { ($0 &* 31 &+ Int($1.value)) & 0xFFFF } % tones.count]
        return Color(red: t.0, green: t.1, blue: t.2)
    }

    var body: some View {
        Group {
            if let image {
                Image(uiImage: image).resizable().scaledToFit().background(.white)
            } else {
                letterColor.overlay {
                    Text(verbatim: String(name.first ?? " ").uppercased(with: Locale(identifier: "tr")))
                        .font(.system(size: size * 0.6, weight: .bold)).foregroundStyle(.white)
                }
            }
        }
        .frame(width: size, height: size)
        .clipShape(RoundedRectangle(cornerRadius: size * 0.28))
        .accessibilityHidden(true)
        .task(id: icon) {
            image = Pictures.ready(icon, 128)
            guard image == nil, !icon.isEmpty else { return }
            #if DEBUG
            if StoreDemo.on { return }
            #endif
            image = await Pictures.load(icon, 128)
        }
    }
}

// MARK: Page and buttons

private struct BlackPageKey: EnvironmentKey { static let defaultValue = false }

extension EnvironmentValues {
    /// The "Black" theme: the dark theme on a pure black page.
    var blackPage: Bool {
        get { self[BlackPageKey.self] }
        set { self[BlackPageKey.self] = newValue }
    }
}

struct PageBackground: View {
    @Environment(\.blackPage) private var black
    var body: some View { black ? Color.black : Color("Paper") }
}

extension View {
    /// Gözet's page and panel colours in place of the system's greys.
    func paperList() -> some View {
        scrollContentBackground(.hidden).background(PageBackground().ignoresSafeArea())
    }
}

/// The main button: ink on the page colour, as on Android.
struct InkButton: ButtonStyle {
    @Environment(\.isEnabled) private var enabled

    func makeBody(configuration: Configuration) -> some View {
        configuration.label
            .font(.body.weight(.semibold))
            .foregroundStyle(Color("Paper"))
            .padding(.horizontal, 24)
            .frame(minHeight: 50)
            .background(Color("Ink").opacity(enabled ? (configuration.isPressed ? 0.8 : 1) : 0.3), in: Capsule())
    }
}

/// What a list shows instead of stories.
struct EmptyNote: View {
    let icon: String
    let title: LocalizedStringKey
    var detail: LocalizedStringKey?
    var retry: (() -> Void)?

    var body: some View {
        VStack(spacing: 10) {
            Image(systemName: icon).font(.system(size: 34, weight: .light)).foregroundStyle(Color("Muted")).accessibilityHidden(true)
            Text(title).typo(17, 24, .semibold).foregroundStyle(Color("Ink"))
            if let detail { Text(detail).typo(14.5, 20).foregroundStyle(Color("Muted")) }
            if let retry { Button("feed.retry", action: retry).buttonStyle(InkButton()).padding(.top, 8) }
        }
        .multilineTextAlignment(.center)
        .padding(.horizontal, 32)
        .padding(.vertical, 72)
        .frame(maxWidth: .infinity)
    }
}

/// The system's share panel, which says whether something was really shared.
enum ShareSheet {
    @MainActor static func present(_ items: [Any], done: @escaping () -> Void) {
        let c = UIActivityViewController(activityItems: items, applicationActivities: nil)
        c.completionWithItemsHandler = { _, completed, _, _ in if completed { done() } }
        guard let scene = UIApplication.shared.connectedScenes.compactMap({ $0 as? UIWindowScene }).first(where: { $0.activationState == .foregroundActive }),
              var top = (scene.keyWindow ?? scene.windows.first)?.rootViewController else { return }
        while let next = top.presentedViewController, !next.isBeingDismissed { top = next }
        top.present(c, animated: true)
    }
}
