import BackgroundTasks
import UserNotifications
import WidgetKit

/// Breaking news, highlights and Günün Özeti, chosen on the phone like on Android.
/// iOS decides when background refresh runs, so alerts can come later than on Android (see docs/IOS.md).
enum Alerts {
    static let taskID = "com.aegeanworks.gozet.refresh"

    /// "Daha fazla" and "Daha az" under a single story's notification, as on Android, while Bana Özel may learn.
    static let more = "more", less = "less"

    static func registerButtons() {
        func button(_ id: String, _ name: String) -> UNNotificationAction { .init(identifier: id, title: NSLocalizedString(name, comment: "")) }
        UNUserNotificationCenter.current().setNotificationCategories([
            UNNotificationCategory(identifier: NoticeFormat.rated, actions: [button(more, "notification_more"), button(less, "notification_less")], intentIdentifiers: []),
        ])
    }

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
        guard s.hasAccepted else { return }
        Feeds.use(s)
        let interests = s.personalize ? LocalFiles.interests : Interests()
        async let about = s.breaking ? followedPicks(s) : []
        async let urgent = s.breaking ? breakingPicks(s, interests) : []
        // The widget and Günün Özeti stay in Turkish whatever Haber dili is; the other alerts follow it.
        async let turkish = try? Feeds.gundem(.turkiye)
        async let chosen = s.language == .tr ? nil : (try? Feeds.gundem(s.language))
        let filter = StoryFilter(s)
        let shown = await turkish.map { filter.apply($0) }
        if let shown {
            Store.saveSnapshot(.init(stories: shown, updated: Date(), region: s.home, topic: Topic.top))
            WidgetCenter.shared.reloadAllTimelines()
        }
        let picks = s.language == .tr ? shown : await chosen.map { filter.apply($0) }
        guard shown != nil || picks != nil else { return }
        // Any language will do for both together.
        let language = s.language == .tr ? "tr" : "en"
        let breaking = await urgent
        let followed = await about
        guard !Task.isCancelled else { return }
        if s.quietNights && Store.isNight() {
            for b in breaking { Store.remember(b.article, kind: Store.quietKind, related: b.related) }
            for f in followed { Store.remember(f.story.lead, kind: Store.quietKind) }
        } else {
            var room = Store.hourlyRoom(s.alertsPerHour)
            // Two groups can tell one story; the second is already sent by then.
            for b in breaking where room > 0 && !Store.alreadySent(b.article) {
                await post(b, kind: "breaking", word: NoticeFormat.matchedWord([b.article] + b.related, s.followed) ?? "")
                room -= 1
            }
            for (word, st) in followed where room > 0 && !Store.alreadySent(st.lead) {
                await post(.init(article: st.lead, line: Breaking.cleanTitle(st.lead.title), related: st.items), kind: "following", word: word)
                room -= 1
            }
            if s.highlights, breaking.isEmpty, followed.isEmpty, let entry = highlightPick(picks ?? [], language, interests: interests) { await post(entry, kind: "highlight") }
        }
        if s.digest, let shown { await prepareDigest(shown, s) }
        // Last: iOS gives a pass about half a minute, and the others matter to everyone.
        // What a category just sent leaves the bulletin that is close.
        if breaking.isEmpty, followed.isEmpty, await topicPick(s, interests), s.digest, let shown { await prepareDigest(shown, s) }
    }

    /// The chosen categories' big stories, under the category's name (TopicAlerts). iOS decides when a pass runs, so a category can
    /// wait longer than the hour it takes on Android. True when one went out.
    private static func topicPick(_ s: AppSettings, _ interests: Interests) async -> Bool {
        func open(_ s: AppSettings) -> Bool {
            let now = Date()
            let others = Store.sent().filter { ["breaking", "following", "highlight"].contains($0.kind) }.map(\.at) + Store.digests().map(\.at)
            return s.onboarded && s.breaking && TopicAlerts.due(Store.topicAlerts(), now: now, quietNights: s.quietNights, others: others)
        }
        guard open(s), !Task.isCancelled else { return false }
        let next = TopicAlerts.next(TopicAlerts.chosen(s.topics), sent: Store.topicAlerts(), read: Store.topicsRead, now: Date())
        guard !next.isEmpty else { return false }
        let filter = StoryFilter(s)
        for l in s.language.parts {
            async let front = (try? await Feeds.frontPage(l)) ?? []
            async let outlets = (try? await Feeds.latest(l)) ?? []
            let pages = await withTaskGroup(of: (Int, [Article]?).self) { group in
                for (i, t) in next.enumerated() { group.addTask { (i, try? await Feeds.topicHeadlines(t, l)) } }
                var out = [[Article]?](repeating: nil, count: next.count)
                for await (i, list) in group { out[i] = list }
                return out
            }
            let national = await front + outlets
            var read = Store.topicsRead
            for (t, list) in zip(next, pages) where list != nil { read[t.id] = Date() }
            Store.topicsRead = read
            // The reader may have changed their mind meanwhile.
            let latest = Store.load()
            guard open(latest), !Task.isCancelled else { return false }
            var feeds: [(topic: Topic, list: [Article])] = []
            for (t, list) in zip(next, pages) where latest.topics.contains(t.id) { if let list { feeds.append((topic: t, list: list)) } }
            if let (topic, entry) = TopicAlerts.pick(feeds, national: national, now: nowMillis(), language: l.code,
                                                     shows: { filter.shows($0) && !Classify.hidden($0, topics: latest.filterTopics) },
                                                     said: { Store.alreadySent($0) }, interest: interests.score) {
                await post(entry, kind: "following", word: topic.label, topic: topic.id)
                return true
            }
        }
        return false
    }

    /// New stories about the followed words since the last pass, two a word at most. iOS may let hours go by between
    /// passes, so it looks back up to six.
    private static func followedPicks(_ s: AppSettings) async -> [(word: String, story: Story)] {
        guard !s.followed.isEmpty else { return [] }
        let now = Date()
        let last = AppGroup.defaults.object(forKey: "following.checked") as? Date ?? now.addingTimeInterval(-3600)
        let hours = min(6, max(1, Int((now.timeIntervalSince(last) / 3600).rounded(.up))))
        let found = await Feeds.searches(s.followed, s.language, window: "\(hours)h")
        // Nothing got through: the next pass looks back over the same hours.
        if found.contains(where: { $0.stories != nil }) { AppGroup.defaults.set(now, forKey: "following.checked") }
        return choose(found, filter: StoryFilter(s), since: Int64(now.timeIntervalSince1970 * 1000) - Int64(hours) * 3_600_000)
    }

    static func choose(_ found: [(word: String, stories: [Article]?)], filter: StoryFilter, since: Int64) -> [(word: String, story: Story)] {
        var out: [(word: String, story: Story)] = []
        for (word, list) in found {
            let fits = (list ?? []).filter { $0.time >= since && filter.shows($0) && Breaking.follows($0.title, word) && Breaking.usableLine($0.title) && !Store.alreadySent($0) }
            for a in fits.prefix(2) where !out.contains(where: { Breaking.sameStory($0.story.lead, a) }) {
                out.append((word, Story(items: [a])))
            }
        }
        return out
    }

    // MARK: Choosing

    /// The front page and the outlets' news, chosen by the reader's frequency; the feeds are the ones Gündem loads in the same pass.
    private static func breakingPicks(_ s: AppSettings, _ interests: Interests) async -> [Digest.Entry] {
        var out: [Digest.Entry] = []
        for l in s.language.parts { out += await breakingPicks(s, interests, l) }
        return out
    }

    private static func breakingPicks(_ s: AppSettings, _ interests: Interests, _ l: ContentLanguage) async -> [Digest.Entry] {
        async let own = (try? await Feeds.latest(l)) ?? []
        let top = (try? await Feeds.frontPage(l)) ?? []
        return AlertPriority.candidates(top: top, outlets: await own, s, interests: interests).compactMap { st in
            guard !st.items.contains(where: { Store.alreadySent($0) }) else { return nil }
            // A story with no line that tells the news waits for one.
            guard let entry = Breaking.alertLine(st.items, l.code) else { return nil }
            return .init(article: entry.article, line: entry.line, related: st.items)
        }
    }

    /// Öne çıkan by the rules in Highlights, with what this phone has sent.
    static func highlightPick(_ stories: [Story], _ language: String, now: Date = Date(), interests: Interests = Interests()) -> Digest.Entry? {
        let sent = Store.sent()
        return Highlights.pick(stories, language, now: now, times: sent.filter { $0.kind == "highlight" }.map(\.at),
                               alerts: sent.filter { ["breaking", "following"].contains($0.kind) }.map(\.at), digests: Store.digests().map(\.at),
                               said: { Store.alreadySent($0, now: now) }, interest: interests.score)
    }

    // MARK: Sending

    private static func post(_ e: Digest.Entry, kind: String, word: String = "", topic: String? = nil) async {
        let c = UNMutableNotificationContent()
        // One format for every kind, see NoticeFormat.
        c.title = !word.isEmpty ? NoticeFormat.wordTitle(word) : NSLocalizedString(kind == "breaking" ? "alert.breaking" : "alert.highlight", comment: "")
        c.body = e.line
        c.sound = kind == "highlight" ? nil : .default
        c.threadIdentifier = kind
        if Store.load().personalize { c.categoryIdentifier = NoticeFormat.rated }
        c.userInfo = ["url": e.article.deepLink?.absoluteString ?? ""]
        c.interruptionLevel = kind == "breaking" ? .timeSensitive : .active
        let req = UNNotificationRequest(identifier: kind + "-" + e.article.link, content: c, trigger: nil)
        do {
            try await UNUserNotificationCenter.current().add(req)
            Store.remember(e.article, kind: topic == nil ? kind : Store.topicKind, related: e.related, topic: topic)
            await note(.init(at: Date(), kind: word.isEmpty ? Notice.Kind(rawValue: kind) ?? .breaking : .following, lines: [.init(article: e.article, line: e.line)]))
        } catch {}
    }

    /// The next of Günün Özeti's times.
    static func nextDigest(_ times: [Int], now: Date = Date(), _ cal: Calendar = .current) -> Date? {
        times.compactMap { cal.nextDate(after: now, matching: DateComponents(hour: $0 / 60, minute: $0 % 60, second: 0), matchingPolicy: .nextTime) }.min()
    }

    /// Günün Özeti at the reader's times: scheduled with the newest Gündem whenever the app or a background pass
    /// has headlines within three hours of the slot. No headlines that fresh, no bulletin.
    /// It may carry stories already sent as Son dakika or Öne çıkan, unless they went out in the last hour and a half before its
    /// time; it leaves out what an earlier bulletin said.
    static func prepareDigest(_ stories: [Story], _ s: AppSettings, now: Date = Date()) async {
        let cal = Calendar.current
        guard let slot = nextDigest(s.digestTimes, now: now),
              slot.timeIntervalSince(now) < 3 * 3600 else { return }
        let earlier = Store.digests().filter { $0.at < slot }
        let filter = StoryFilter(s)
        let picked = Digest.choose(filter.apply(stories), language: s.home.params.lang, lastDigest: earlier.map(\.at).max(),
                                   now: Int64(now.timeIntervalSince1970 * 1000), digest: true, justSent: Store.justSent(before: slot), shows: filter.shows,
                                   said: { a in earlier.contains { $0.says(a) } })
        let id = "digest-" + String(Int(slot.timeIntervalSince1970))
        guard !picked.isEmpty else {
            // The one prepared before would repeat what has gone out since.
            if !stories.isEmpty { await dropDigest(id, slot) }
            return
        }
        let c = digestContent(picked)
        let comps = cal.dateComponents([.year, .month, .day, .hour, .minute], from: slot)
        let req = UNNotificationRequest(identifier: id, content: c, trigger: UNCalendarNotificationTrigger(dateMatching: comps, repeats: false))
        do {
            try await UNUserNotificationCenter.current().add(req)
            Store.remember(Store.Bulletin(at: slot, entries: picked))
            await note(.init(at: slot, kind: .digest, lines: picked.map { .init(article: $0.article, line: $0.line) }))
        } catch {}
    }

    private static func dropDigest(_ id: String, _ slot: Date) async {
        UNUserNotificationCenter.current().removePendingNotificationRequests(withIdentifiers: [id])
        Store.forgetDigest(at: slot)
        let kept = LocalFiles.notices.filter { $0.kind != .digest || $0.at != slot }
        guard kept.count != LocalFiles.notices.count else { return }
        LocalFiles.notices = kept
        await MainActor.run { NotificationCenter.default.post(name: .gozetNotice, object: nil) }
    }

    /// Kept only when the phone may show notifications: the list is what the reader was sent.
    private static func note(_ n: Notice) async {
        let status = await UNUserNotificationCenter.current().notificationSettings().authorizationStatus
        guard status == .authorized || status == .provisional else { return }
        LocalFiles.notices = Notice.adding(n, to: LocalFiles.notices)
        await MainActor.run { NotificationCenter.default.post(name: .gozetNotice, object: nil) }
    }

    private static func digestContent(_ picked: [Digest.Entry]) -> UNMutableNotificationContent {
        let c = UNMutableNotificationContent()
        c.title = NSLocalizedString("alert.digest", comment: "")
        c.body = picked.map { "• " + $0.line }.joined(separator: "\n")
        c.threadIdentifier = "digest"
        c.userInfo = ["url": picked.first?.article.deepLink?.absoluteString ?? ""]
        return c
    }

    #if DEBUG
    /// For the UI test: asks permission, then sends one bulletin and one breaking alert from today's stories.
    static func demo(_ stories: [Story]) async {
        await requestPermission()
        let lines = stories.prefix(3).map { Digest.Entry(article: $0.lead, line: Breaking.cleanTitle($0.lead.title), related: $0.items) }
        let digest = UNNotificationRequest(identifier: "digest-demo", content: digestContent(lines),
                                           trigger: UNTimeIntervalNotificationTrigger(timeInterval: 6, repeats: false))
        try? await UNUserNotificationCenter.current().add(digest)
        try? await Task.sleep(for: .seconds(1))
        await post(lines[0], kind: "breaking")
    }

    /// The kinds with sample headlines, to look at the format (the same ones as on Android).
    static func samples() async {
        await requestPermission()
        UNUserNotificationCenter.current().removeAllDeliveredNotifications()
        func entry(_ t: String) -> Digest.Entry {
            let a = Article(title: t, link: "https://example.org/\(abs(t.hashValue))", source: "Örnek", time: nowMillis())
            return .init(article: a, line: t, related: [a])
        }
        let digest = ["Merkez Bankası politika faizini yüzde 38'e indirdi", "KAAN'ın ikinci prototipi ilk uçuşunu yaptı", "İstanbul'da yarın kar yağışı bekleniyor"]
        try? await UNUserNotificationCenter.current().add(.init(identifier: "digest-sample", content: digestContent(digest.map(entry)), trigger: nil))
        await post(entry("Merkez Bankası faiz kararını açıkladı: Politika faizi yüzde 38'e indirildi"), kind: "highlight")
        await post(entry("Kandilli: Ege Denizi'nde 4,3 büyüklüğünde deprem meydana geldi, can kaybı yok"), kind: "following", word: "deprem")
        await post(entry("GTA 6'nın PC sürümü mart ayında çıkıyor"), kind: "following", word: Topic.name("s:gaming"), topic: "s:gaming")
        await post(entry("Malatya'da 5,1 büyüklüğünde deprem: AFAD ilk bilgileri paylaştı"), kind: "breaking")
    }
    #endif

    /// The bulletins still waiting never come: the reader turned them off or moved their times.
    static func cancelDigest() async {
        Store.forgetWaitingDigests()
        LocalFiles.notices = LocalFiles.notices.filter { $0.at <= Date() }
        let center = UNUserNotificationCenter.current()
        center.removePendingNotificationRequests(withIdentifiers: await center.pendingNotificationRequests().map(\.identifier).filter { $0.hasPrefix("digest-") })
    }
}
