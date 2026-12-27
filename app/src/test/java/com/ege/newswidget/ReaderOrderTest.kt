package com.ege.newswidget

import org.junit.Assert.assertEquals
import org.junit.Test

/** Picture, summary, text (davranis.md, 23). */
class ReaderOrderTest {
    private val p1 = Block.Para("Birinci paragraf")
    private val p2 = Block.Para("İkinci paragraf")
    private val img = Block.Img("https://ornek.example/resim.jpg")

    @Test fun aPictureSecondMovesToTheTop() = assertEquals(listOf(img, p1, p2), leadPicture(listOf(p1, img, p2)))
    @Test fun aPictureFirstStays() = assertEquals(listOf(img, p1, p2), leadPicture(listOf(img, p1, p2)))
    @Test fun aPictureFurtherDownStaysWhereItIs() = assertEquals(listOf(p1, p2, img), leadPicture(listOf(p1, p2, img)))
}
