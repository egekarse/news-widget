#if GOZET_PUSH
import FirebaseInstallations
import FirebaseMessaging
import UIKit
import UserNotifications

/// Keeps this phone in the server's groups that fit its settings, and out of Firebase Cloud Messaging when none does (Android's
/// ServerPush.kt).
@MainActor
enum ServerPush {
    private static let topicsKey = "push.topics", dateKey = "push.at"
    private static var working = false
    private static var again = false

    static var canFilter: Bool { Bundle.main.object(forInfoDictionaryKey: "GozetCanFilter") as? Bool ?? false }

    /// Apple's address for this phone, which Firebase needs before a group can be joined.
    static func device(_ token: Data) {
        guard Services.start() != nil else { return }
        Messaging.messaging().apnsToken = token
        Task { await sync(Store.load()) }
    }

    static func sync(_ s: AppSettings) async {
        // One at a time; a change in between is looked at once more.
        guard !working else { again = true; return }
        working = true
        await update(s)
        working = false
        if again { again = false; await sync(Store.load()) }
    }

    private static func update(_ s: AppSettings) async {
        // Firebase starts only after the notice and terms are accepted.
        guard s.hasAccepted else { return }
        let status = await UNUserNotificationCenter.current().notificationSettings().authorizationStatus
        let wanted = PushTopics.wanted(s, allowed: status == .authorized, canFilter: canFilter)
        let d = UserDefaults.standard
        let joined = Set(d.stringArray(forKey: topicsKey) ?? [])
        let recent = Date().timeIntervalSince(d.object(forKey: dateKey) as? Date ?? .distantPast) < 7 * 86_400
        if wanted == joined && (recent || wanted.isEmpty) { return }
        guard Services.start() != nil else { return }
        do {
            if wanted.isEmpty {
                // Leaving altogether: the token goes, its groups with it, and so does the installation id.
                try await Messaging.messaging().deleteToken()
                try await Installations.installations().delete()
                d.removeObject(forKey: topicsKey)
                d.removeObject(forKey: dateKey)
                return
            }
            guard Messaging.messaging().apnsToken != nil else { return UIApplication.shared.registerForRemoteNotifications() }
            // Join first, so a change of frequency never leaves a gap. The same story still shows only once.
            for t in recent ? wanted.subtracting(joined) : wanted {
                try await Messaging.messaging().subscribe(toTopic: t)
                d.set(Array(joined.union(wanted)), forKey: topicsKey)
            }
            for t in joined.subtracting(wanted) { try await Messaging.messaging().unsubscribe(fromTopic: t) }
            d.set(Array(wanted), forKey: topicsKey)
            d.set(Date(), forKey: dateKey)
        } catch {
            // Tried again when the app is next opened; until then the phone's own check finds the news by itself.
        }
    }
}
#endif
