import SwiftUI

/// The lists' look and where a story opens: on their settings pages and in the first steps.
struct DensityRows: View {
    @EnvironmentObject private var model: AppModel
    /// Without its name where a group's title has it.
    var named = true

    var body: some View {
        VStack(alignment: .leading, spacing: 12) {
            if named { Text("density").typo(16, 22, .medium).foregroundStyle(Color("Ink")) }
            ChoiceChips(options: [1, 2], chosen: $model.settings.density, page: true) { NSLocalizedString($0 == 2 ? "compact" : "balanced", comment: "") }
            LayoutPreview(compact: model.settings.density == 2, pictures: model.settings.showImages)
        }
        .padding(16)
        if model.settings.density == 1 {
            GroupLine()
            SwitchRow(Text("show_images"), on: $model.settings.showImages)
        }
    }
}

struct OpenModeRows: View {
    @EnvironmentObject private var model: AppModel

    var body: some View {
        ForEach(OpenMode.allCases, id: \.self) { m in
            if m != OpenMode.allCases.first { GroupLine() }
            ChoiceRow(title: m.title, detail: m.detail, on: model.settings.openMode == m) {
                withAnimation(.easeOut(duration: 0.2)) { model.settings.openMode = m }
            }
        }
    }
}

extension OpenMode {
    var title: LocalizedStringKey {
        switch self {
        case .reader: "open_reader"
        case .inApp: "open_in_app_browser"
        case .browser: "open_browser"
        }
    }
    var detail: LocalizedStringKey {
        switch self {
        case .reader: "settings.open_in.reader_detail"
        case .inApp: "settings.open_in.in_app_detail"
        case .browser: "settings.open_in.browser_detail"
        }
    }
}

/// The outline of a card as the lists will draw it.
private struct LayoutPreview: View {
    let compact: Bool
    let pictures: Bool
    private var picture: Bool { !compact && pictures }

    var body: some View {
        HStack(spacing: 12) {
            VStack(alignment: .leading, spacing: compact ? 6 : 9) {
                line(1)
                line(compact ? 0.68 : 0.86)
                if !compact { line(0.56) }
                HStack(spacing: 6) {
                    RoundedRectangle(cornerRadius: 3).frame(width: 11, height: 11)
                    Capsule().frame(width: 48, height: 5).opacity(0.7)
                }
                .foregroundStyle(Color("AccentColor"))
                .padding(.top, 3)
            }
            if picture { RoundedRectangle(cornerRadius: 10).fill(Color("Ink").opacity(0.14)).frame(width: 68, height: 56) }
            VStack(spacing: compact ? 6 : 16) { Ico("more", 17); Ico("save", 17) }.foregroundStyle(Color("Muted"))
        }
        .padding(.horizontal, 14)
        .padding(.vertical, compact ? 10 : 14)
        .background(PageFill(), in: RoundedRectangle(cornerRadius: 14))
        .animation(.easeOut(duration: 0.18), value: compact)
        .animation(.easeOut(duration: 0.18), value: pictures)
        .accessibilityElement()
        .accessibilityLabel(Text(compact ? LocalizedStringKey("layout_preview_compact") : picture ? LocalizedStringKey("layout_preview_image") : LocalizedStringKey("layout_preview_text")))
    }

    private func line(_ part: CGFloat) -> some View {
        Capsule().fill(Color("Ink").opacity(0.28)).frame(height: compact ? 7 : 9)
            .scaleEffect(x: part, anchor: .leading)
    }
}
