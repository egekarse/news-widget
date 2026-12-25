import UserNotifications

/// Looks at the server's alert before iOS shows it: notes it, so the phone's own check doesn't tell the same story again, and
/// silences or drops one that doesn't fit this reader's settings.
final class NotificationService: UNNotificationServiceExtension {
    private var give: ((UNNotificationContent) -> Void)?
    private var original: UNNotificationContent?

    /// Set together with Apple's com.apple.developer.usernotifications.filtering, which lets empty content mean "show nothing".
    private var canDrop: Bool { Bundle.main.object(forInfoDictionaryKey: "GozetCanFilter") as? Bool ?? false }

    override func didReceive(_ request: UNNotificationRequest, withContentHandler handler: @escaping (UNNotificationContent) -> Void) {
        (give, original) = (handler, request.content)
        guard let c = request.content.mutableCopy() as? UNMutableNotificationContent, let story = PushStory(c.userInfo) else { return finish(request.content) }
        let s = Store.load()
        switch story.verdict(s, canDrop: canDrop, sent: { Store.alreadySent($0) }, room: Store.hourlyRoom(s.alertsPerHour), night: Store.isNight()) {
        case .drop:
            finish(UNNotificationContent())
        case .show(let line, let article, let loud):
            c.body = line
            c.subtitle = article.source
            c.userInfo = ["url": article.deepLink?.absoluteString ?? ""]
            if loud {
                Store.remember(article, kind: "breaking", related: story.articles)
                Store.pushedNotices = Notice.adding(.init(at: Date(), kind: .breaking, lines: [.init(article: article, line: line)]), to: Store.pushedNotices)
            } else {
                c.sound = nil
                c.interruptionLevel = .passive
            }
            finish(c)
        }
    }

    /// iOS ran out of patience: the message as the server wrote it.
    override func serviceExtensionTimeWillExpire() { if let original { finish(original) } }

    private func finish(_ c: UNNotificationContent) {
        give?(c)
        give = nil
    }
}
