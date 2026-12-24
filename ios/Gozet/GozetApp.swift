import BackgroundTasks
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
                if model.settings.hasAccepted {
                    RootView()
                        .task {
                            if !AppModel.demo { await Alerts.requestPermission() }
                            Alerts.schedule()
                            Offline.schedule()
                            model.resume()
                        }
                } else {
                    WelcomeView()
                }
            }
            .environmentObject(model)
            .environment(\.blackPage, model.settings.theme == .black)
            .onAppear { model.applyTheme() }
            .onReceive(NotificationCenter.default.publisher(for: .gozetDaily)) { _ in model.dailyArrived() }
            .onOpenURL { model.handle($0) }
            .onReceive(NotificationCenter.default.publisher(for: .gozetOpen)) { _ in
                if let url = AppDelegate.pending { AppDelegate.pending = nil; model.handle(url) }
            }
            .task {
                if let url = AppDelegate.pending { AppDelegate.pending = nil; model.handle(url) }
            }
            .onChange(of: phase) { _, p in
                if p == .active, model.settings.hasAccepted { model.resume() }
                if p == .background {
                    Alerts.schedule()
                    Offline.schedule()
                    if model.settings.digest, case .stories(let s)? = model.feeds[model.key(model.settings.home, Topic.top)] {
                        Task { await Alerts.prepareDigest(s, model.settings) }
                    }
                }
            }
        }
    }
}

extension Notification.Name {
    static let gozetOpen = Notification.Name("gozet.open")
}

final class AppDelegate: NSObject, UIApplicationDelegate, UNUserNotificationCenterDelegate {
    @MainActor static var pending: URL?

    func application(_ app: UIApplication, didFinishLaunchingWithOptions options: [UIApplication.LaunchOptionsKey: Any]? = nil) -> Bool {
        Alerts.register()
        Offline.register()
        UNUserNotificationCenter.current().delegate = self
        return true
    }

    func userNotificationCenter(_ c: UNUserNotificationCenter, willPresent n: UNNotification) async -> UNNotificationPresentationOptions {
        [.banner, .list, .sound]
    }

    func userNotificationCenter(_ c: UNUserNotificationCenter, didReceive r: UNNotificationResponse) async {
        guard let s = r.notification.request.content.userInfo["url"] as? String, let url = URL(string: s) else { return }
        await MainActor.run {
            AppDelegate.pending = url
            NotificationCenter.default.post(name: .gozetOpen, object: url)
        }
    }
}
