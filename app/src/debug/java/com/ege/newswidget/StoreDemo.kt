package com.ege.newswidget

/**
 * Invented Turkish stories and outlets for the store pictures, with licensed photos
 * (public domain and CC0, listed in tools/store-art/v2/photos.json and the licence file beside it).
 * Debug source set only. No real outlet, person or institution is quoted.
 */
internal object StoreDemo : DemoContent {
    const val IMG = "https://raw.githubusercontent.com/egekarse/news-widget/store/visuals-v2/docs/store-demo/photo/"
    private const val HOST = "https://ornek.gozet.web.app/"
    private val outlets = listOf("Yelkovan Bülteni", "Mavi Satır", "Ihlamur Defteri", "Rıhtım Sayfası", "Poyraz Bülteni")

    private class Story(val slug: String, val minutes: Int, val titles: List<String>, val body: List<String>, val summary: List<String> = emptyList())

    private val stories = listOf(
        Story("trafik", 9, listOf(
            "İstanbul'da trafik ışıkları yapay zekâya emanet",
            "Yapay zekâ İstanbul'un trafik ışıklarında: Bekleme süresi yarıya iniyor",
            "Uzmanlar temkinli: Yapay zekâ İstanbul'da trafik sorununu tek başına çözmez",
            "Kırmızı ışıkta beklemeye son: İstanbul'da trafik yapay zekâda",
            "İstanbul'un trafik ışıklarını yapay zekâ yönetecek"),
            listOf(
                "İstanbul'un en yoğun kavşaklarında trafik ışıklarının süresini artık yapay zekâ belirleyecek. Sistem, yoldaki araç sayısını kameralardan okuyup ışıkları anında ayarlıyor.",
                "Denemelerin yapıldığı kavşaklarda kırmızı ışıkta bekleme süresi neredeyse yarıya indi. Ambulans ve itfaiye yaklaştığında ışıklar güzergâh boyunca kendiliğinden yeşile dönüyor.",
                "Uzmanlar, uygulamanın olumlu olduğunu ama toplu taşıma büyümeden trafiğin kalıcı olarak rahatlamayacağını söylüyor.",
                "Sistemin bir yıl içinde bütün ana arterlere yayılması planlanıyor."),
            listOf(
                "Trafik ışıklarının süresi yoldaki yoğunluğa göre anında değişecek.",
                "Denemelerde kırmızı ışıkta bekleme süresi neredeyse yarıya indi.",
                "Uzmanlara göre kalıcı çözüm için toplu taşımanın da büyümesi gerekiyor.")),
        Story("milli-takim", 21, listOf(
            "Milli takım finalde: Uzatmada gelen gol turu getirdi",
            "Uzatmada gelen gol milli takımı finale taşıdı",
            "Milli takım finalde: Meydanlar sabaha kadar uyumadı",
            "Uzatmada bir gol yetti, milli takım finalde"),
            listOf("Milli takım, uzatmada bulduğu golle rakibini geçti ve adını finale yazdırdı.",
                "Normal süresi golsüz biten maçta düğümü uzatmanın son dakikasında gelen kafa golü çözdü. Bitiş düdüğüyle birlikte taraftarlar meydanlara akın etti.",
                "Final pazar akşamı oynanacak.")),
        Story("ruzgar", 38, listOf(
            "Rüzgâr santralinde rekor: Bir günde 1 milyon eve elektrik",
            "Rüzgâr santrali rekor kırdı: 1 milyon evin elektriği karşılandı",
            "Rüzgâr santralinden bir günde 1 milyon eve elektrik",
            "Rüzgâr santrali fırtınayı elektriğe çevirdi: Üretimde rekor"),
            listOf("Kıyıdan açıkta kurulu rüzgâr santrali, bir günde bir milyon evin elektriğini tek başına üretti. Bu, santralin açıldığı günden beri ulaştığı en yüksek üretim.",
                "Üretim özellikle gece saatlerinde arttı. Türbinler gün boyunca tam kapasiteye yakın çalıştı, fazla elektrik depolama tesisine aktarıldı.",
                "Mühendisler, santralin dalga boyunun yükseldiği saatlerde de durmadan çalıştığını anlatıyor. Kanatların açısı rüzgârın hızına göre kendiliğinden ayarlanıyor.",
                "Yeni türbinler devreye girdikçe benzer günlerin sıklaşması bekleniyor. Bahar aylarında sahaya iki yeni türbin eklenecek.")),
        Story("liman", 47, listOf(
            "Limanlarda robot dönemi: Gemiler yarı sürede yükleniyor",
            "Robot vinçler limanlarda: Gemiler artık yarı sürede yükleniyor",
            "Limanlarda robot vinçler devrede, gemiler beklemiyor"),
            listOf("Limanlarda vinçleri artık robotlar yönetiyor. Bir geminin yüklenmesi için gereken süre yarıya indi.",
                "Bekleme süresinin kısalması nakliye maliyetini düşürüyor. Operatörler vinçleri kontrol odasından izliyor.")),
        Story("ay", 55, listOf(
            "Ay'a iniş başarılı: İlk görüntüler geldi",
            "Ay yüzeyine iniş başarılı, ilk görüntüler Dünya'ya ulaştı",
            "Ay'dan ilk görüntüler geldi: Başarılı iniş canlı izlendi",
            "Başarılı iniş sonrası Ay'dan ilk görüntüler paylaşıldı",
            "Ay'a başarılı iniş: İnsansız araçtan ilk görüntüler"),
            listOf("İnsansız uzay aracı Ay yüzeyine sorunsuz indi. Aracın gönderdiği ilk görüntüler, inişten yirmi dakika sonra Dünya'ya ulaştı.",
                "Karelerde aracın indiği düzlük ve ufuktaki tepeler görülüyor. Kontrol merkezi, güneş panellerinin açıldığını ve bütün sistemlerin çalıştığını duyurdu.",
                "Araç iki hafta boyunca yüzeyden örnek toplayacak ve toprağın altında buz arayacak. Bulgular, Ay'da kurulacak ilk üssün yerini belirlemeye yardım edecek.",
                "Bir sonraki görevde toplanan örneklerin Dünya'ya getirilmesi planlanıyor.")),
        Story("vapur", 64, listOf(
            "Boğaz'da elektrikli vapur dönemi başlıyor",
            "Boğaz'da elektrikli vapur için geri sayım",
            "İlk elektrikli vapur Boğaz'a iniyor"),
            listOf("Boğaz hattında elektrikli vapurlar sefere hazırlanıyor. Yeni vapurlar yolcu indirip bindirirken iskelede şarj olacak.",
                "Denemelerde motor gürültüsü neredeyse hiç duyulmadı.")),
        Story("kar", 96, listOf(
            "Bu kış bol kar yağacak: Uzmanlar tahminini yeniledi",
            "Uzmanlar kış tahminini yeniledi: Bol kar yağacak"),
            listOf("Uzmanlar uzun dönem tahminini yeniledi. Yeni haritalara göre kış, son yılların en karlı mevsimi olacak.",
                "Kar yağışının iç kesimlerden başlayıp kıyı kentlerine yayılması bekleniyor.")),
        Story("batarya", 128, listOf(
            "Elektrikli otomobilde 10 dakikada tam şarj dönemi",
            "Elektrikli otomobil 10 dakikada şarj oldu"),
            listOf("Yeni nesil batarya, elektrikli bir otomobili on dakikada tam şarj etti.",
                "Araştırmacılar, bataryanın iki yıl içinde seri üretime geçeceğini söylüyor.")),
    )

    private fun articles(i: Int, s: Story, now: Long) = s.titles.mapIndexed { j, title ->
        Article(title, "$HOST${s.slug}-$j", outlets[(i + j) % outlets.size], now - (s.minutes + j * 6) * 60_000L,
            summary = s.body.first(), image = IMG + s.slug + ".jpg")
    }

    fun groups(): List<List<Article>> { val now = System.currentTimeMillis(); return stories.mapIndexed { i, s -> articles(i, s, now) } }
    fun lead(slug: String) = groups()[stories.indexOfFirst { it.slug == slug }].first()

    override fun feed(): List<Article> = groups().flatten()

    private fun story(link: String) = link.takeIf { it.startsWith(HOST) }?.removePrefix(HOST)?.substringBeforeLast('-')
        ?.let { slug -> stories.firstOrNull { it.slug == slug } }

    override fun text(link: String): ReadResult.Text? = story(link)?.let { s ->
        ReadResult.Text(listOf(Block.Img(IMG + s.slug + ".jpg")) + s.body.map { Block.Para(it) })
    }

    override fun summary(link: String): String? = story(link)?.let { s ->
        s.summary.ifEmpty { s.body.take(3) }.joinToString("\n") { "• $it" }
    }
}
