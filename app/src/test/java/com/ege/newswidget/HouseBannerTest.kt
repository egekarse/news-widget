package com.ege.newswidget

import org.jsoup.Jsoup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HouseBannerTest {
    private val cdn = "https://sozcu01.sozcucdn.com/sozcu/production/uploads/images"

    // Shaped like a Sözcü story page on Dec 27: main photo, photos inside paragraphs, and the outlet's own banner box.
    private val sozcu = """
        <html><body><article>
          <div class="main-image"><img src="$cdn/2026/12/pendik1.jpg" width="1200" height="675" alt="Pendik'te binada patlama"></div>
          <div class="article-body">
            <p>Pendik'te bir binada gece saatlerinde doğalgaz kaynaklı patlama meydana geldi, ekipler bölgeye sevk edildi.</p>
            <p><img src="$cdn/2026/12/pendik2.jpg" width="1200" height="800" alt=""></p>
            <div class="post-inline-content-block"><a href="https://bit.ly/4tJNENq"><img src="$cdn/2026/6/j453hjreghepng.png" width="1200" height="300" alt="Kaynak olarak ekle"></a></div>
            <p>Patlamada yaralanan vatandaşlar çevredeki hastanelere kaldırıldı, binada hasar tespit çalışması sürüyor.</p>
            <p><img src="$cdn/2026/12/pendik3.jpg" width="1200" height="800" alt=""></p>
            <p>İtfaiye ekipleri soğutma çalışmalarını tamamladı, binadaki daireler kontrol için boşaltıldı.</p>
            <p><a href="https://www.sozcu.com.tr/"><img src="$cdn/2026/6/abone-ol.jpg" width="1200" height="300" alt=""></a></p>
            <p>Valilik, patlamanın nedenine ilişkin incelemenin sürdüğünü ve yaralıların durumunun iyi olduğunu açıkladı.</p>
          </div>
        </article></body></html>
    """.trimIndent()

    @Test fun sozcuBannerDropsAndStoryPhotosStay() {
        val pics = ArticleText.blocks(Jsoup.parse(sozcu, "https://www.sozcu.com.tr/pendik-p393935"))
            .filterIsInstance<Block.Img>().map { it.url.substringAfterLast('/') }
        assertEquals(listOf("pendik1.jpg", "pendik2.jpg", "pendik3.jpg"), pics)
    }

    @Test fun houseLinks() {
        assertTrue(ArticleText.houseLink("https://bit.ly/4tJNENq"))
        assertTrue(ArticleText.houseLink("https://www.sozcu.com.tr/"))
        assertTrue(ArticleText.houseLink("https://www.sozcu.com.tr"))
        assertTrue(ArticleText.houseLink("https://play.google.com/store/apps/details?id=x"))
        assertTrue(ArticleText.houseLink("https://www.hurriyet.com.tr/abonelik/"))
        assertFalse(ArticleText.houseLink(""))
        assertFalse(ArticleText.houseLink("https://www.sozcu.com.tr/pendik-te-binada-patlama-p393935"))
        assertFalse(ArticleText.houseLink("https://image.hurimg.com/i/hurriyet/90/750x422/6b301e84.jpg"))
    }
}
