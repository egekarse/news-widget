#if DEBUG
import Foundation

/// Android's StoreDemo.kt of the store pictures (store/visuals-v2), word for word: invented stories in the mix of a Turkish front page.
/// Photos are public domain or CC0, listed in LISANSLAR.md beside that branch's pictures. Debug builds only, with -store -turkiye.
extension StoreDemo {
    struct Local {
        let slug: String, minutes: Int, titles: [String], body: [String]
        var points: [String] = []
        /// The stand-in for Gemini's answer.
        var summary: String { (points.isEmpty ? Array(body.prefix(3)) : points).map { "• " + $0 }.joined(separator: "\n") }
    }

    static let localFlag = "store.demo.turkiye"
    static let local: Bool = ProcessInfo.processInfo.arguments.contains("-turkiye")
        || (Bundle.main.bundlePath.hasSuffix(".appex") && AppGroup.defaults.bool(forKey: localFlag))
    /// Its own addresses, so a story kept from the other set never opens in its place.
    static let localHost = host + "tr/"
    static let localImages = "https://raw.githubusercontent.com/egekarse/news-widget/store/visuals-v2/docs/store-demo/photo/"
    static let localOutlets = ["Yelkovan Bülteni", "Mavi Satır", "Ihlamur Defteri", "Rıhtım Sayfası", "Poyraz Bülteni"]
    /// -story SLUG: the story the reader opens.
    static var localReader: String {
        let args = ProcessInfo.processInfo.arguments
        return args.firstIndex(of: "-story").flatMap { $0 + 1 < args.count ? args[$0 + 1] : nil } ?? "trafik"
    }

    static func localFeed() -> [Article] {
        let now = nowMillis()
        return localStories.enumerated().flatMap { i, s in
            s.titles.enumerated().map { j, title in
                Article(title: title, link: "\(localHost)\(s.slug)-\(j)", source: localOutlets[(i + j) % localOutlets.count],
                        time: now - Int64(s.minutes + j * 6) * 60_000, summary: s.body[0], image: localImages + s.slug + ".jpg")
            }
        }
    }

    static let localStories: [Local] = [
        .init(slug: "trafik", minutes: 9,
              titles: ["İstanbul'da trafik ışıkları yapay zekâya emanet",
                       "Yapay zekâ İstanbul'un trafik ışıklarında: Bekleme süresi yarıya iniyor",
                       "Uzmanlar temkinli: Yapay zekâ İstanbul'da trafik sorununu tek başına çözmez",
                       "Kırmızı ışıkta beklemeye son: İstanbul'da trafik yapay zekâda",
                       "İstanbul'un trafik ışıklarını yapay zekâ yönetecek"],
              body: ["İstanbul'un en yoğun kavşaklarında trafik ışıklarının süresini artık yapay zekâ belirleyecek. Sistem, yoldaki araç sayısını kameralardan okuyup ışıkları anında ayarlıyor.",
                     "Denemelerin yapıldığı kavşaklarda kırmızı ışıkta bekleme süresi neredeyse yarıya indi. Ambulans ve itfaiye yaklaştığında ışıklar güzergâh boyunca kendiliğinden yeşile dönüyor.",
                     "Uzmanlar, uygulamanın olumlu olduğunu ama toplu taşıma büyümeden trafiğin kalıcı olarak rahatlamayacağını söylüyor.",
                     "Sistemin bir yıl içinde bütün ana arterlere yayılması planlanıyor."],
              points: ["Trafik ışıklarının süresi yoldaki yoğunluğa göre anında değişecek.",
                       "Denemelerde kırmızı ışıkta bekleme süresi neredeyse yarıya indi.",
                       "Uzmanlara göre kalıcı çözüm için toplu taşımanın da büyümesi gerekiyor."]),
        .init(slug: "milli-takim", minutes: 21,
              titles: ["Milli takım finalde: Uzatmada gelen gol turu getirdi",
                       "Uzatmada gelen gol milli takımı finale taşıdı",
                       "Milli takım finalde: Meydanlar sabaha kadar uyumadı",
                       "Uzatmada bir gol yetti, milli takım finalde"],
              body: ["Milli takım, uzatmada bulduğu golle rakibini geçti ve adını finale yazdırdı.",
                     "Normal süresi golsüz biten maçta düğümü uzatmanın son dakikasında gelen kafa golü çözdü. Bitiş düdüğüyle birlikte taraftarlar meydanlara akın etti.",
                     "Final pazar akşamı oynanacak."]),
        .init(slug: "ruzgar", minutes: 38,
              titles: ["Rüzgâr santralinde rekor: Bir günde 1 milyon eve elektrik",
                       "Rüzgâr santrali rekor kırdı: 1 milyon evin elektriği karşılandı",
                       "Rüzgâr santralinden bir günde 1 milyon eve elektrik",
                       "Rüzgâr santrali fırtınayı elektriğe çevirdi: Üretimde rekor"],
              body: ["Kıyıdan açıkta kurulu rüzgâr santrali, bir günde bir milyon evin elektriğini tek başına üretti. Bu, santralin açıldığı günden beri ulaştığı en yüksek üretim.",
                     "Üretim özellikle gece saatlerinde arttı. Türbinler gün boyunca tam kapasiteye yakın çalıştı, fazla elektrik depolama tesisine aktarıldı.",
                     "Mühendisler, santralin dalga boyunun yükseldiği saatlerde de durmadan çalıştığını anlatıyor. Kanatların açısı rüzgârın hızına göre kendiliğinden ayarlanıyor.",
                     "Yeni türbinler devreye girdikçe benzer günlerin sıklaşması bekleniyor. Bahar aylarında sahaya iki yeni türbin eklenecek."]),
        .init(slug: "liman", minutes: 47,
              titles: ["Limanlarda robot dönemi: Gemiler yarı sürede yükleniyor",
                       "Robot vinçler limanlarda: Gemiler artık yarı sürede yükleniyor",
                       "Limanlarda robot vinçler devrede, gemiler beklemiyor"],
              body: ["Limanlarda vinçleri artık robotlar yönetiyor. Bir geminin yüklenmesi için gereken süre yarıya indi.",
                     "Bekleme süresinin kısalması nakliye maliyetini düşürüyor. Operatörler vinçleri kontrol odasından izliyor."]),
        .init(slug: "ay", minutes: 55,
              titles: ["Ay'a iniş başarılı: İlk görüntüler geldi",
                       "Ay yüzeyine iniş başarılı, ilk görüntüler Dünya'ya ulaştı",
                       "Ay'dan ilk görüntüler geldi: Başarılı iniş canlı izlendi",
                       "Başarılı iniş sonrası Ay'dan ilk görüntüler paylaşıldı",
                       "Ay'a başarılı iniş: İnsansız araçtan ilk görüntüler"],
              body: ["İnsansız uzay aracı Ay yüzeyine sorunsuz indi. Aracın gönderdiği ilk görüntüler, inişten yirmi dakika sonra Dünya'ya ulaştı.",
                     "Karelerde aracın indiği düzlük ve ufuktaki tepeler görülüyor. Kontrol merkezi, güneş panellerinin açıldığını ve bütün sistemlerin çalıştığını duyurdu.",
                     "Araç iki hafta boyunca yüzeyden örnek toplayacak ve toprağın altında buz arayacak. Bulgular, Ay'da kurulacak ilk üssün yerini belirlemeye yardım edecek.",
                     "Bir sonraki görevde toplanan örneklerin Dünya'ya getirilmesi planlanıyor."]),
        .init(slug: "vapur", minutes: 64,
              titles: ["Boğaz'da elektrikli vapur dönemi başlıyor",
                       "Boğaz'da elektrikli vapur için geri sayım",
                       "İlk elektrikli vapur Boğaz'a iniyor"],
              body: ["Boğaz hattında elektrikli vapurlar sefere hazırlanıyor. Yeni vapurlar yolcu indirip bindirirken iskelede şarj olacak.",
                     "Denemelerde motor gürültüsü neredeyse hiç duyulmadı."]),
        .init(slug: "kar", minutes: 96,
              titles: ["Bu kış bol kar yağacak: Uzmanlar tahminini yeniledi",
                       "Uzmanlar kış tahminini yeniledi: Bol kar yağacak"],
              body: ["Uzmanlar uzun dönem tahminini yeniledi. Yeni haritalara göre kış, son yılların en karlı mevsimi olacak.",
                     "Kar yağışının iç kesimlerden başlayıp kıyı kentlerine yayılması bekleniyor."]),
        .init(slug: "batarya", minutes: 128,
              titles: ["Elektrikli otomobilde 10 dakikada tam şarj dönemi",
                       "Elektrikli otomobil 10 dakikada şarj oldu"],
              body: ["Yeni nesil batarya, elektrikli bir otomobili on dakikada tam şarj etti.",
                     "Araştırmacılar, bataryanın iki yıl içinde seri üretime geçeceğini söylüyor."]),
    ]
}
#endif
