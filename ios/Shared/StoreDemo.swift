#if DEBUG
import Foundation

/// Android's StoreDemo.kt: invented Turkish stories, outlets and plain drawn pictures for the store screenshots.
/// Debug builds only, with the launch argument -store (the widget is told through the app group).
enum StoreDemo {
    static let flag = "store.demo"
    static let on: Bool = ProcessInfo.processInfo.arguments.contains("-store")
        || (Bundle.main.bundlePath.hasSuffix(".appex") && AppGroup.defaults.bool(forKey: flag))
    /// Starts the feed in the middle, so two pictures don't show the same top story.
    private static let turned = ProcessInfo.processInfo.arguments.contains("-black")

    private static let images = "https://raw.githubusercontent.com/egekarse/news-widget/main/docs/store-demo/img/"
    static let host = "https://ornek.gozet.web.app/"
    private static let outlets = ["Kent Postası", "Günlük Bülten", "Haber Masası", "Yeni Satır", "Ortak Gazete"]
    private static let minutes = [12, 34, 58, 75, 96, 130, 160, 190, 230, 270]

    private static let stories: [(slug: String, titles: [String], summary: String)] = [
        ("ruzgar", ["Rüzgârdan elektrik üretiminde yeni rekor", "Rüzgâr elektrik üretiminde rekor kırdı", "Elektrik üretiminde rüzgâr rekoru"],
         "Rüzgâr santralleri dün günlük üretimde yeni bir rekor kırdı."),
        ("tren", ["Hızlı tren hattında sefer sayısı artırılıyor", "Hızlı tren hattında sefer sayısı artıyor", "Hızlı tren seferlerinin sayısı artırılıyor"],
         "Hızlı tren hattında günlük sefer sayısı ocak ayından itibaren artıyor."),
        ("kopru", ["Köprüdeki bakım çalışması hafta sonu tamamlanıyor", "Köprüdeki bakım çalışması hafta sonu bitiyor"],
         "Köprüdeki bakım çalışması hafta sonu bitiyor."),
        ("gunes", ["Güneş paneli desteğinde başvuru süresi uzatıldı", "Güneş paneli desteği için başvuru süresi uzatıldı", "Güneş paneli başvurularında süre uzatıldı"],
         "Çatı tipi güneş paneli desteğine başvuru süresi uzatıldı."),
        ("kitap", ["Şehir kütüphaneleri hafta sonu gece yarısına kadar açık", "Kütüphaneler hafta sonu gece yarısına kadar açık kalacak"],
         "Şehir kütüphaneleri sınav dönemi boyunca geç saate kadar açık kalacak."),
        ("uydu", ["Yeni hava gözlem uydusu yörüngeye yerleşti", "Hava gözlem uydusu yörüngesine yerleşti", "Yeni gözlem uydusu yörüngeye ulaştı"],
         "Yeni hava gözlem uydusu yörüngesine yerleşti ve ilk görüntüleri gönderdi."),
        ("gol", ["Göl kıyısındaki yürüyüş yolu yeniden ziyarete açıldı", "Göl kıyısı yürüyüş yolu yeniden ziyarete açıldı"],
         "Göl kıyısındaki yürüyüş yolu yenilenerek yeniden açıldı."),
        ("saha", ["Haftanın maçında üç gol, iki kırmızı kart", "Haftanın maçında üç gol ve iki kırmızı kart"],
         "Haftanın maçı 2-1 sona erdi."),
        ("fener", ["Tarihi deniz feneri müze olarak açılıyor", "Tarihi deniz feneri müzeye dönüşüyor"],
         "Kıyıdaki tarihi deniz feneri restorasyonun ardından müze oluyor."),
        ("sehir", ["Toplu taşımada aktarmalar ücretsiz oluyor", "Toplu taşımada aktarmalar artık ücretsiz"],
         "Toplu taşımada 60 dakika içindeki aktarmalar ücretsiz oluyor."),
    ]

    /// Every story's first headline, then the other outlets' ones.
    static func feed() -> [Article] {
        ProcessInfo.processInfo.arguments.contains("-hard") ? hard() : usual()
    }

    private static func usual() -> [Article] {
        if local { return localFeed() }
        let now = nowMillis()
        let order = turned ? Array(stories[5...] + stories[..<5]) : stories
        return (0..<3).flatMap { j in
            order.enumerated().compactMap { i, s in
                guard j < s.titles.count else { return nil }
                return Article(title: s.titles[j], link: "\(host)\(s.slug)-\(j)", source: outlets[(i + j) % outlets.count],
                               time: now - Int64(minutes[i] + j * 7) * 60_000, summary: s.summary, image: images + s.slug + ".jpg")
            }
        }
    }

    /// The drawings' difficult cases: many outlets, long names and headlines, no picture.
    private static func hard() -> [Article] {
        let more = (1...12).map { "Örnek Gazete \($0)" }
        let list: [(String, String, [String], Int)] = [
            ("Boğaz’da yoğun sis nedeniyle gemi geçişleri iki yönlü olarak durduruldu", "", ["Kent Postası"] + more, 4),
            ("Deprem bölgesinde kalıcı konutların ikinci etabı için kura çekimi tarihi belli oldu", "sehir", ["Anadolu Postası"] + more.prefix(11), 12),
            ("Merkez kütüphanede bulunan 400 yıllık el yazması harita, restorasyonun ardından ilk kez sergilenecek", "kitap", ["Güneydoğu Ekspres", "Kent Postası"], 58),
            ("Asgari ücret toplantısının tarihi değişti", "", ["Cumhur Gazetesi", "Kent Postası", "Günlük Bülten"], 75),
            ("Hızlı tren hattında sefer sayısı artırılıyor", "tren", ["Günlük Bülten", "Kent Postası"], 96),
        ]
        return list.enumerated().flatMap { i, s in
            s.2.enumerated().map { j, outlet in
                Article(title: s.0, link: "\(host)zor-\(i)-\(j)", source: outlet, time: nowMillis() - Int64(s.3 + j) * 60_000,
                        image: s.1.isEmpty ? "" : images + s.1 + ".jpg")
            }
        }
    }

    static func search(_ q: String) -> [Article] {
        let turkish = Locale(identifier: "tr")
        let word = q.replacingOccurrences(of: "\"", with: "").lowercased(with: turkish)
        return (feed() + (local ? [] : more())).filter { $0.title.lowercased(with: turkish).contains(word) }
    }

    /// Only for the search picture ("hafta sonu").
    private static func more() -> [Article] {
        let extra: [(String, String, Int)] = [
            ("Hafta sonu hava güneşli geçecek", "gunes", 210), ("Göl çevresinde hafta sonu yürüyüş etkinliği", "gol", 250),
            ("Müzeler hafta sonu ücretsiz gezilecek", "fener", 290),
        ]
        return extra.enumerated().map { i, s in
            Article(title: s.0, link: "\(host)ek-\(i)", source: outlets[(i + 2) % outlets.count],
                    time: nowMillis() - Int64(s.2) * 60_000, summary: s.0, image: images + s.1 + ".jpg")
        }
    }

    static var publishers: [Publisher] { (local ? localOutlets : outlets).map { Publisher(name: $0, url: host + "feed") } }

    static let followed = local ? ["milli takım", "yapay zekâ", "elektrikli otomobil"] : ["Hızlı tren", "Güneş paneli", "Kütüphane", "Rüzgâr", "Köprü"]

    static var saved: [Article] { (local ? ["ruzgar", "batarya"] : ["kitap", "uydu", "gol", "fener", "gunes"]).compactMap { s in usual().first { $0.link == "\(local ? localHost : host)\(s)-0" } } }

    private static func first(_ slug: String) -> Article { usual().first { $0.link == "\(local ? localHost : host)\(slug)-0" }! }

    /// Opened before, so its card shows how a read story looks.
    static var read: Set<String> { local ? [] : [first("gunes").link] }

    static var notices: [Notice] {
        func at(_ hours: Double) -> Date { Date().addingTimeInterval(-hours * 3600) }
        func line(_ slug: String) -> Notice.Line { let a = first(slug); return .init(article: a, line: a.title) }
        // What the app really sends: sport comes through a followed word, a story every outlet carries as breaking.
        if local {
            return [Notice(at: at(0.1), kind: .breaking, lines: [line("ay")]), Notice(at: at(0.3), kind: .following, lines: [line("milli-takim")]),
                    Notice(at: at(1.2), kind: .digest, lines: [line("trafik"), line("ruzgar"), line("liman")])]
        }
        return [Notice(at: at(0.4), kind: .breaking, lines: [line("ruzgar")]), Notice(at: at(2.5), kind: .following, lines: [line("tren")]),
                Notice(at: at(26), kind: .digest, lines: [line("uydu"), line("kitap"), line("sehir")])]
    }

    static var readerStory: Story { Story(items: usual().filter { $0.link.contains("/\(local ? localReader : "ruzgar")-") }) }

    static func text(_ link: String) -> ReadText? {
        if local, let s = localStories.first(where: { link.hasPrefix(localHost + $0.slug + "-") }) {
            return ReadText(image: localImages + s.slug + ".jpg", paragraphs: s.body)
        }
        guard link.hasPrefix(host), let s = stories.first(where: { link.hasPrefix(host + $0.slug + "-") }) else { return nil }
        let body = s.slug == "ruzgar" ? [
            "Rüzgâr santralleri dün gün boyunca toplam elektrik tüketiminin üçte birini karşılayarak yeni bir günlük üretim rekoru kırdı.",
            "Kuvvetli ve kesintisiz esen rüzgâr, kıyı bölgelerindeki santrallerin neredeyse tam kapasiteyle çalışmasını sağladı. Önceki rekor geçen yılın şubat ayında kırılmıştı.",
            "Enerji uzmanları, yeni kurulan türbinlerin ve iletim hatlarındaki iyileştirmelerin bu sonuçta önemli rol oynadığını belirtiyor. Şebekeye verilen fazla elektrik, depolama tesislerinde biriktirildi.",
            "Önümüzdeki yıl devreye girmesi planlanan yeni santrallerle rüzgârın toplam üretimdeki payının daha da artması bekleniyor.",
        ] : [s.summary]
        return ReadText(image: images + s.slug + ".jpg", paragraphs: body)
    }

    /// The stand-in for Gemini's answer about the reader's story.
    static let summary = local ? localStories.first { $0.slug == localReader }?.summary ?? "" :
        "• Rüzgâr santralleri elektrik tüketiminin üçte birini karşılayarak günlük üretim rekoru kırdı.\n" +
        "• Kıyı bölgelerindeki santraller neredeyse tam kapasiteyle çalıştı, önceki rekor geçen yılın şubat ayındaydı.\n" +
        "• Fazla elektrik depolama tesislerinde biriktirildi, gelecek yıl yeni santraller devreye girecek."

    struct ReadText { let image: String; let paragraphs: [String] }
}
#endif
