import BackgroundTasks
import UserNotifications
import WidgetKit

/// Breaking news, highlights and Günün Özeti, chosen on the phone like on Android.
/// iOS decides when background refresh runs, so alerts can come later than on Android (see docs/IOS.md).
enum Alerts {
    static let taskID = "com.aegeanworks.gozet.refresh"

    static func requestPermission() async {
        _ = try? await UNUserNotificationCenter.current().requestAuthorization(options: [.alert, .sound, .badge])
    }

    static func register() {
        BGTaskScheduler.shared.register(forTaskWithIdentifier: taskID, using: nil) { task in
            guard let task = task as? BGAppRefreshTask else { return }
            schedule()
            let work = Task { await check(); task.setTaskCompleted(success: !Task.isCancelled) }
            task.expirationHandler = { work.cancel() }
        }
    }

    static func schedule() {
        let r = BGAppRefreshTaskRequest(identifier: taskID)
        r.earliestBeginDate = Date(timeIntervalSinceNow: 20 * 60)
        try? BGTaskScheduler.shared.submit(r)
    }

    /// One background pass: refresh the widget's headlines and send what is due.
    static func check() async {
        let s = Store.load()
        guard s.hasAccepted, let stories = try? await Feeds.gundem(s.home) else { return }
        let shown = stories.filter { !Classify.hidden($0.lead, topics: s.filterTopics) }
        Store.saveSnapshot(.init(stories: shown, updated: Date(), region: s.home, topic: Topic.top))
        WidgetCenter.shared.reloadAllTimelines()
        if s.breaking, let story = breakingPick(shown) { await post(story, kind: "breaking") }
        else if s.highlights, let story = highlightPick(shown) { await post(story, kind: "highlight") }
        if s.digest { await prepareDigest(shown) }
    }

    // MARK: Choosing

    static func breakingPick(_ stories: [Story], now: Date = Date()) -> Story? {
        stories.first { st in
            let title = st.lead.title
            let sources = Gundem.sourceCount(st.items)
            let newest = st.items.map(\.time).max() ?? 0
            guard newest > 0, Double(nowMillis() - newest) < 90 * 60_000 else { return false }
            let marked = st.items.filter { Breaking.isMarked($0.title) }.count >= 2
            let strong = AlertPriority.decisive(title) || Gundem.publicOutcome(title)
            let big = AlertPriority.majorEvent(title)
            let need = strong ? 2 : (big ? 3 : 4)
            return sources >= need && (strong || big || marked || (AlertPriority.publicMoney(title) && sources >= 4)) &&
                !Store.alreadySent(st.lead)
        }
    }

    static func highlightPick(_ stories: [Story], now: Date = Date()) -> Story? {
        let hour = Calendar.current.component(.hour, from: now)
        guard (9..<22).contains(hour) else { return nil }
        let today = Store.sent().filter { $0.kind == "highlight" && Calendar.current.isDate($0.at, inSameDayAs: now) }
        guard today.count < 3, today.allSatisfy({ now.timeIntervalSince($0.at) >= 2 * 3600 }) else { return nil }
        return stories.prefix(5).first { st in
            let newest = st.items.map(\.time).max() ?? 0
            return Gundem.sourceCount(st.items) >= 3 && newest > 0 && Double(nowMillis() - newest) < 4 * 3_600_000 &&
                !Store.alreadySent(st.lead)
        }
    }

    // MARK: Sending

    private static func post(_ st: Story, kind: String) async {
        let c = UNMutableNotificationContent()
        c.title = NSLocalizedString(kind == "breaking" ? "alert.breaking" : "alert.highlight", comment: "")
        c.body = st.lead.title
        c.subtitle = st.lead.source
        c.sound = kind == "breaking" ? .default : nil
        c.threadIdentifier = kind
        c.userInfo = ["url": st.lead.deepLink?.absoluteString ?? ""]
        c.interruptionLevel = kind == "breaking" ? .timeSensitive : .active
        let req = UNNotificationRequest(identifier: kind + "-" + st.id, content: c, trigger: nil)
        do {
            try await UNUserNotificationCenter.current().add(req)
            Store.remember(st.lead, kind: kind)
        } catch {}
    }

    /// Günün Özeti at 12:00 and 21:00: scheduled with the newest Gündem whenever the app or a background pass
    /// has headlines within three hours of the slot. No headlines that fresh, no bulletin.
    static func prepareDigest(_ stories: [Story], now: Date = Date()) async {
        let cal = Calendar.current
        guard let slot = [12, 21].compactMap({ cal.date(bySettingHour: $0, minute: 0, second: 0, of: now) })
            .map({ $0 < now ? cal.date(byAdding: .day, value: 1, to: $0)! : $0 }).min(),
              slot.timeIntervalSince(now) < 3 * 3600 else { return }
        let fresh = stories.filter { !Store.alreadySent($0.lead) }
        let picked = Array((fresh + stories.filter { !fresh.contains($0) }).prefix(3))
        guard !picked.isEmpty else { return }
        let c = digestContent(picked)
        let comps = cal.dateComponents([.year, .month, .day, .hour, .minute], from: slot)
        let id = "digest-" + String(Int(slot.timeIntervalSince1970))
        let req = UNNotificationRequest(identifier: id, content: c, trigger: UNCalendarNotificationTrigger(dateMatching: comps, repeats: false))
        try? await UNUserNotificationCenter.current().add(req)
    }

    private static func digestContent(_ picked: [Story]) -> UNMutableNotificationContent {
        let c = UNMutableNotificationContent()
        c.title = NSLocalizedString("alert.digest", comment: "")
        c.body = picked.map { "• " + $0.lead.title }.joined(separator: "\n")
        c.threadIdentifier = "digest"
        c.userInfo = ["url": picked.first?.lead.deepLink?.absoluteString ?? ""]
        return c
    }

    #if DEBUG
    /// For the UI test: asks permission, then sends one bulletin and one breaking alert from today's stories.
    static func demo(_ stories: [Story]) async {
        await requestPermission()
        let digest = UNNotificationRequest(identifier: "digest-demo", content: digestContent(Array(stories.prefix(3))),
                                           trigger: UNTimeIntervalNotificationTrigger(timeInterval: 6, repeats: false))
        try? await UNUserNotificationCenter.current().add(digest)
        try? await Task.sleep(for: .seconds(1))
        await post(stories[0], kind: "breaking")
    }
    #endif

    static func cancelDigest() {
        UNUserNotificationCenter.current().getPendingNotificationRequests { list in
            UNUserNotificationCenter.current().removePendingNotificationRequests(withIdentifiers: list.map(\.identifier).filter { $0.hasPrefix("digest-") })
        }
    }
}
