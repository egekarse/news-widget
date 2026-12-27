import UserNotifications

/// Looks at the server's alert before iOS shows it: notes it, so the phone's own check doesn't tell the same story again, and
/// silences one that doesn't fit this reader's settings.
final class NotificationService: UNNotificationServiceExtension {
    private var give: ((UNNotificationContent) -> Void)?
    private var original: UNNotificationContent?

    override func didReceive(_ request: UNNotificationRequest, withContentHandler handler: @escaping (UNNotificationContent) -> Void) {
        (give, original) = (handler, request.content)
        guard let c = request.content.mutableCopy() as? UNMutableNotificationContent, let story = PushStory(c.userInfo) else { return finish(request.content) }
        let s = Store.load()
        let v = story.verdict(s, sent: { Store.alreadySent($0) }, room: Store.hourlyRoom(s.alertsPerHour), night: Store.isNight())
        c.body = v.line
        // One format for every kind: no outlet, and a followed story's title is the word itself.
        c.subtitle = ""
        if s.personalize { c.categoryIdentifier = NoticeFormat.rated }
        if let word = NoticeFormat.matchedWord([v.article], s.followed) { c.title = NoticeFormat.wordTitle(word) }
        c.userInfo = ["url": v.article.deepLink?.absoluteString ?? ""]
        if v.loud {
            Store.remember(v.article, kind: "breaking", related: story.articles)
            Store.pushedNotices = Notice.adding(.init(at: Date(), kind: .breaking, lines: [.init(article: v.article, line: v.line)]), to: Store.pushedNotices)
        } else {
            c.sound = nil
            c.interruptionLevel = .passive
        }
        finish(c)
    }

    /// iOS ran out of patience: the message as the server wrote it.
    override func serviceExtensionTimeWillExpire() { if let original { finish(original) } }

    private func finish(_ c: UNNotificationContent) {
        give?(c)
        give = nil
    }
}
