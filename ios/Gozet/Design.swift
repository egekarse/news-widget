import ImageIO
import Network
import SwiftUI

// The look shared with Android (ortak tasarım): text sizes, the logo, pictures and small parts.

/// Inter, the interface's typeface on both phones (Gozet/Fonts, SIL Open Font License 1.1). Stories keep the phone's own serif.
extension Font {
    static func inter(_ size: CGFloat, _ weight: Font.Weight = .regular) -> Font {
        .custom(weight == .bold ? "Inter-Bold" : weight == .semibold ? "Inter-SemiBold" : weight == .medium ? "Inter-Medium" : "Inter-Regular", fixedSize: size)
    }

    /// Inter's own line is 1.21 times its size, New York's 1.193.
    static let interLine: CGFloat = 1.21
    static let serifLine: CGFloat = 1.193
}

extension Font.Weight {
    /// A step heavier with the phone's Bold Text setting, which only the system's own typeface follows by itself.
    func bolder(_ on: Bool) -> Font.Weight { !on ? self : self == .regular ? .medium : self == .medium ? .semibold : .bold }
}

/// The design's size and line height, both following the phone's text size.
struct Typo: ViewModifier {
    @Environment(\.legibilityWeight) private var legibility
    @ScaledMetric private var size: CGFloat
    @ScaledMetric private var line: CGFloat
    private let weight: Font.Weight
    private let tracking: CGFloat

    init(_ size: CGFloat, _ line: CGFloat, _ weight: Font.Weight, tracking: CGFloat = 0) {
        _size = ScaledMetric(wrappedValue: size, relativeTo: .body)
        _line = ScaledMetric(wrappedValue: line, relativeTo: .body)
        self.weight = weight
        self.tracking = tracking
    }

    func body(content: Content) -> some View {
        // What the line has over the letters' own goes between the lines and around them.
        let extra = max(0, line - size * Font.interLine)
        content
            .font(.inter(size, weight.bolder(legibility == .bold)))
            .tracking(tracking * size)
            .lineSpacing(extra)
            .padding(.vertical, extra / 2)
    }
}

/// Story text: the phone's serif or Inter, with the design's line height (27 for 17).
struct StoryText: ViewModifier {
    let size: CGFloat
    let serif: Bool
    var weight = Font.Weight.regular
    var line = 27.0 / 17

    func body(content: Content) -> some View {
        content
            .font(serif ? .system(size: size, weight: weight, design: .serif) : .inter(size, weight))
            .lineSpacing(max(0, size * (line - (serif ? Font.serifLine : Font.interLine))))
    }
}

/// One of the drawings shared with Android (tools/make_assets.py), in the text's colour.
struct Ico: View {
    let name: String
    var size: CGFloat = 24

    init(_ name: String, _ size: CGFloat = 24) {
        self.name = name
        self.size = size
    }

    var body: some View { Image("ic_" + name).resizable().frame(width: size, height: size).accessibilityHidden(true) }
}

extension View {
    func typo(_ size: CGFloat, _ line: CGFloat, _ weight: Font.Weight = .regular, tracking: CGFloat = 0) -> some View {
        modifier(Typo(size, line, weight, tracking: tracking))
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
    static let g: CGFloat = 24.2, rest: CGFloat = 57
    var letters = false

    var body: some View {
        HStack(spacing: 0) {
            Image("LogoG").resizable().frame(width: Self.g, height: 24)
            if letters { Image("LogoLetters").resizable().frame(width: Self.rest, height: 24) }
        }
        .accessibilityElement()
        .accessibilityLabel("Gözet")
        .accessibilityAddTraits(.isHeader)
    }
}

/// The names under both bars' drawings. They grow a little with the phone's text size, and the bar with them.
struct BarName: View {
    let name: LocalizedStringKey
    let on: Bool
    @ScaledMetric(relativeTo: .caption2) private var size = 11.5

    var body: some View {
        let shown = min(size, 15)
        Text(name).font(.inter(shown, on ? .semibold : .medium)).lineLimit(1).minimumScaleFactor(0.8).frame(height: 14 * max(1, shown / 11.5))
    }
}

/// The tab bar: 10 points, the pill (27), 2, the name (14).
enum Bar {
    static let height: CGFloat = 53
    static let top: CGFloat = 10
    static let pill = CGSize(width: 56, height: 27)
    static let gap: CGFloat = 2
    /// From the names to the screen's edge, 6 above the home indicator.
    static let room: CGFloat = 19
}

/// The story's bottom row, a little roomier: 10 points, the drawing (24), 4, the name (14).
enum StoryRow {
    static let height: CGFloat = 52
    static let top: CGFloat = 10
    static let gap: CGFloat = 4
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
                NowPlayingBar()
                bar.padding(.bottom, inset > 0 ? room : 4).background { fill.ignoresSafeArea(edges: .bottom) }
            }
            // Down to the screen's edge; the room under the names is the bar's own.
            .padding(.bottom, -inset)
        }
        .ignoresSafeArea(.keyboard, edges: .bottom)
    }
}

/// The bar stays behind the keyboard, so a list over it needs its own room to scroll up to the keyboard's edge.
struct KeyboardRoom: ViewModifier {
    @State private var keyboard: CGFloat = 0

    func body(content: Content) -> some View {
        content
            .safeAreaInset(edge: .bottom, spacing: 0) { Color.clear.frame(height: keyboard).accessibilityHidden(true) }
            .onReceive(NotificationCenter.default.publisher(for: UIResponder.keyboardWillChangeFrameNotification)) { n in
                guard let end = n.userInfo?[UIResponder.keyboardFrameEndUserInfoKey] as? CGRect,
                      let window = UIApplication.shared.connectedScenes.compactMap({ ($0 as? UIWindowScene)?.keyWindow }).first else { return }
                // What the keyboard covers of the list: its height without the bar behind it.
                let bar = Bar.height + (window.safeAreaInsets.bottom > 0 ? Bar.room : 4)
                let time = n.userInfo?[UIResponder.keyboardAnimationDurationUserInfoKey] as? Double ?? 0.25
                withAnimation(.easeOut(duration: time)) { keyboard = max(0, window.bounds.height - end.minY - bar) }
            }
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
                .padding(.horizontal, 13)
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
    /// The longer side in pixels of a row's picture and of the large card's.
    static let row = 300, hero = 1200

    private static let cache: NSCache<NSString, UIImage> = {
        let c = NSCache<NSString, UIImage>()
        c.totalCostLimit = 80 * 1024 * 1024
        return c
    }()
    /// Kept by address whatever the outlet's headers say: many send no-cache or a few minutes, and a picture seen a moment ago came
    /// from the network again (Ege, Dec 27). A story's picture doesn't change under the same address.
    private static let store = URLCache(memoryCapacity: 4 << 20, diskCapacity: 200 << 20, directory: URL.cachesDirectory.appending(path: "pictures"))
    private static let session: URLSession = {
        let c = URLSessionConfiguration.default
        c.timeoutIntervalForRequest = 15
        c.urlCache = nil
        return URLSession(configuration: c)
    }()
    private static let network: NWPathMonitor = {
        let m = NWPathMonitor()
        m.start(queue: .global(qos: .utility))
        return m
    }()
    private static let lock = NSLock()
    nonisolated(unsafe) private static var running: [NSString: Task<UIImage?, Never>] = [:]

    private static func key(_ url: String, _ pixels: Int) -> NSString { "\(pixels)|\(url)" as NSString }

    static func ready(_ url: String, _ pixels: Int) -> UIImage? { cache.object(forKey: key(url, pixels)) }

    /// One download for everyone who asks. It goes on when its row leaves the screen: the picture is there on the way back.
    static func load(_ url: String, _ pixels: Int, _ priority: TaskPriority = .userInitiated) async -> UIImage? {
        if let done = ready(url, pixels) { return done }
        #if DEBUG
        if old { return await oldLoad(url, pixels) }
        #endif
        let k = key(url, pixels)
        let task = lock.withLock {
            if let t = running[k] { return t }
            let t = Task.detached(priority: priority) {
                let image = await fetch(url, pixels)
                if let image { cache.setObject(image, forKey: k, cost: Int(image.size.width * image.size.height * image.scale * image.scale * 4)) }
                lock.withLock { running[k] = nil }
                return image
            }
            running[k] = t
            return t
        }
        return await task.value
    }

    #if DEBUG
    /// TEMPORARY: the way it was, to measure against.
    static let old = ProcessInfo.processInfo.arguments.contains("-oldpictures")
    private static let oldSession: URLSession = {
        let c = URLSessionConfiguration.default
        c.timeoutIntervalForRequest = 15
        c.urlCache = URLCache(memoryCapacity: 4 << 20, diskCapacity: 150 << 20)
        return URLSession(configuration: c)
    }()
    private static func oldLoad(_ url: String, _ pixels: Int) async -> UIImage? {
        guard let u = URL(string: url), let (data, r) = try? await oldSession.data(from: u), (r as? HTTPURLResponse)?.statusCode ?? 200 < 400 else { return nil }
        let image = await Task.detached(priority: .userInitiated) { shrink(data, pixels) }.value
        if let image { cache.setObject(image, forKey: key(url, pixels), cost: Int(image.size.width * image.size.height * image.scale * image.scale * 4)) }
        return image
    }
    #endif

    private static func fetch(_ url: String, _ pixels: Int) async -> UIImage? {
        guard let u = URL(string: url) else { return nil }
        let request = URLRequest(url: u)
        if let kept = store.cachedResponse(for: request), let image = shrink(kept.data, pixels) { return image }
        guard let (data, r) = try? await session.data(for: request), (r as? HTTPURLResponse)?.statusCode ?? 200 < 400,
              let image = shrink(data, pixels) else { return nil }
        store.storeCachedResponse(CachedURLResponse(response: r, data: data), for: request)
        return image
    }

    /// Low Data Mode: nothing is fetched ahead.
    static var saving: Bool { network.currentPath.isConstrained }

    /// The first pictures of a list the reader is likely to open next, only where megabytes don't cost and not in Low Data Mode.
    static func ahead(_ list: [(url: String, pixels: Int)]) {
        #if DEBUG
        if StoreDemo.on || old { return }
        #endif
        let path = network.currentPath
        guard path.status == .satisfied, !path.isExpensive, !path.isConstrained else { return }
        for p in list where !p.url.isEmpty && ready(p.url, p.pixels) == nil { Task { _ = await load(p.url, p.pixels, .utility) } }
    }

    private static func shrink(_ data: Data, _ pixels: Int) -> UIImage? {
        guard let source = CGImageSourceCreateWithData(data as CFData, [kCGImageSourceShouldCache: false] as CFDictionary) else { return nil }
        let options: [CFString: Any] = [kCGImageSourceCreateThumbnailFromImageAlways: true, kCGImageSourceCreateThumbnailWithTransform: true,
                                        kCGImageSourceShouldCacheImmediately: true, kCGImageSourceThumbnailMaxPixelSize: pixels]
        return CGImageSourceCreateThumbnailAtIndex(source, 0, options as CFDictionary).map { UIImage(cgImage: $0) }
    }
}

#if DEBUG
/// How long each picture on the screen kept its place empty (testPicturesOnTheWayBack).
enum PictureLog {
    private static let file: URL? = ProcessInfo.processInfo.arguments.firstIndex(of: "-picturelog").map { URL(fileURLWithPath: ProcessInfo.processInfo.arguments[$0 + 1]) }
    private static let lock = NSLock()
    static func add(_ what: String, _ seconds: Double, _ pixels: Int) {
        guard let file else { return }
        let line = Data("\(Int(Date().timeIntervalSince1970 * 1000)) \(what) \(Int(seconds * 1000)) \(pixels)\n".utf8)
        lock.withLock {
            if let h = try? FileHandle(forWritingTo: file) { h.seekToEndOfFile(); h.write(line); try? h.close() } else { try? line.write(to: file) }
        }
    }
}
#endif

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
                #if DEBUG
                let began = CACurrentMediaTime(), there = image != nil
                defer { PictureLog.add(there ? "there" : image == nil ? "left" : "came", CACurrentMediaTime() - began, pixels) }
                #endif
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
    /// The first letter in place of the outlet's mark.
    var letter = false
    @State private var image: UIImage?

    init(_ a: Article, size: CGFloat = 16, letter: Bool = false) { self.init(name: a.source, icon: a.icon, size: size, letter: letter) }

    init(name: String, icon: String, size: CGFloat = 16, letter: Bool = false) {
        self.letter = letter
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
            if let image, !letter {
                Image(uiImage: image).resizable().scaledToFit().background(.white)
            } else {
                letterColor.overlay {
                    Text(verbatim: String(name.first ?? " ").uppercased(with: Locale(identifier: "tr")))
                        .font(.inter(size * 0.6, .bold)).foregroundStyle(.white)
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
            .typo(16, 22, .semibold)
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
    var button: LocalizedStringKey = "feed.retry"
    var retry: (() -> Void)?

    var body: some View {
        VStack(spacing: 10) {
            Ico(icon, 26).foregroundStyle(Color("OnSelected")).frame(width: 56, height: 56).background(Color("Selected"), in: Circle())
                .padding(.bottom, 4)
            Text(title).typo(17, 24, .semibold).foregroundStyle(Color("Ink"))
            if let detail { Text(detail).typo(14.5, 20).foregroundStyle(Color("Muted")) }
            if let retry { Button(button, action: retry).buttonStyle(InkButton()).padding(.top, 8) }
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
