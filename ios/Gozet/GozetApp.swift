import SwiftUI
import UserNotifications

@main
struct GozetApp: App {
    @UIApplicationDelegateAdaptor(AppDelegate.self) private var delegate
    @StateObject private var model = AppModel()
    @Environment(\.scenePhase) private var phase

    var body: some Scene {
        WindowGroup {
            Group {
                if model.settings.hasAccepted && (!model.settings.onboarded || model.setupAgain) {
                    SetupView()
                } else if model.settings.hasAccepted {
                    RootView()
                        .task {
                            let s = model.settings
                            if !AppModel.demo, s.breaking || s.digest || s.highlights { await Alerts.requestPermission() }
                            Alerts.schedule()
                            model.resume()
                            // Once iOS's own question is answered.
                            if model.tourWaits { model.tourWaits = false; model.tour = .menu }
                        }
                } else {
                    WelcomeView()
                }
            }
            .environmentObject(model)
            .environment(\.blackPage, model.settings.theme == .black)
            .onAppear { AppDelegate.model = model; model.applyTheme() }
            .onReceive(NotificationCenter.default.publisher(for: .gozetNotice)) { _ in model.refreshNotices() }
            .onOpenURL { if Account.shared.receive($0) { model.openAccount() } else { model.handle($0) } }
            .onContinueUserActivity(NSUserActivityTypeBrowsingWeb) { a in
                if let url = a.webpageURL, Account.shared.receive(url) { model.openAccount() }
            }
            .onReceive(NotificationCenter.default.publisher(for: .gozetOpen)) { _ in
                if let url = AppDelegate.pending { AppDelegate.pending = nil; model.handle(url) }
            }
            .task {
                if let url = AppDelegate.pending { AppDelegate.pending = nil; model.handle(url) }
            }
            #if GOZET_PUSH
            .task(id: PushTopics.wanted(model.settings, allowed: true)) { await ServerPush.sync(model.settings) }
            .onChange(of: phase) { _, p in if p == .active { Task { await ServerPush.sync(model.settings) } } }
            #endif
            .onChange(of: phase) { _, p in
                if p == .active, model.settings.hasAccepted { model.resume() }
                if p == .background {
                    Account.shared.leaving()
                    Alerts.schedule()
                    if model.settings.digest, model.settings.language == .tr, case .stories(let s)? = model.feeds[Topic.top] {
                        Task { await Alerts.prepareDigest(s, model.settings) }
                    }
                }
            }
        }
    }
}

extension Notification.Name {
    static let gozetOpen = Notification.Name("gozet.open")
    static let gozetNotice = Notification.Name("gozet.notice")
}

final class AppDelegate: NSObject, UIApplicationDelegate, UNUserNotificationCenterDelegate {
    @MainActor static var pending: URL?
    /// Nil when iOS started the app only for a button on a notification.
    @MainActor static weak var model: AppModel?

    func application(_ app: UIApplication, didFinishLaunchingWithOptions options: [UIApplication.LaunchOptionsKey: Any]? = nil) -> Bool {
        Alerts.register()
        UNUserNotificationCenter.current().delegate = self
        Alerts.registerButtons()
        return true
    }

    #if GOZET_PUSH
    func application(_ app: UIApplication, didRegisterForRemoteNotificationsWithDeviceToken token: Data) { ServerPush.device(token) }
    #endif

    /// iOS finished a voice's download while the app was away.
    func application(_ app: UIApplication, handleEventsForBackgroundURLSession id: String, completionHandler: @escaping () -> Void) {
        guard id == VoicePacks.sessionID else { return completionHandler() }
        VoicePacks.shared.finished = completionHandler
    }

    func userNotificationCenter(_ c: UNUserNotificationCenter, willPresent n: UNNotification) async -> UNNotificationPresentationOptions {
        [.banner, .list, .sound]
    }

    func userNotificationCenter(_ c: UNUserNotificationCenter, didReceive r: UNNotificationResponse) async {
        let info = r.notification.request.content.userInfo
        guard let url = (info["url"] as? String).flatMap({ URL(string: $0) }) ?? PushStory(info)?.articles.first?.deepLink else { return }
        let rating: Interests.Rating? = r.actionIdentifier == Alerts.more ? .more : r.actionIdentifier == Alerts.less ? .less : nil
        await MainActor.run {
            if let rating {
                guard let a = Article(deepLink: url) else { return }
                if let model = AppDelegate.model { model.rated(a, rating); return }
                var kept = LocalFiles.interests
                kept.rate(a, rating)
                LocalFiles.interests = kept
                return
            }
            AppDelegate.pending = url
            NotificationCenter.default.post(name: .gozetOpen, object: url)
        }
    }
}
