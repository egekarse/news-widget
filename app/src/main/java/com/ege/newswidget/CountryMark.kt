package com.ege.newswidget

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Decorative country marks. The adjacent localized text supplies the accessible name. */
@Composable
internal fun CountryMark(region: Region) {
    if (region == Region.WORLD) {
        Icon(painterResource(R.drawable.ic_globe), null, Modifier.size(18.dp))
        return
    }
    val shape = RoundedCornerShape(2.dp)
    Canvas(Modifier.size(21.dp, 14.dp).clip(shape)
        .border(.5.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = .14f), shape)) {
        val u = size.width / 30f
        val red = Color(0xFFD91B34)
        val blue = Color(0xFF113779)
        val white = Color.White
        val gold = Color(0xFFFFCE32)
        fun rect(c: Color, x: Float, y: Float, width: Float, height: Float) =
            drawRect(c, Offset(x * u, y * u), Size(width * u, height * u))
        fun stripes(a: Color, b: Color, c: Color, vertical: Boolean = false) {
            drawRect(b)
            if (vertical) {
                rect(a, 0f, 0f, 10f, 20f)
                rect(c, 20f, 0f, 10f, 20f)
            } else {
                rect(a, 0f, 0f, 30f, 20f / 3)
                rect(c, 0f, 40f / 3, 30f, 20f / 3)
            }
        }
        fun cross(c: Color, x: Float, width: Float) {
            rect(c, x - width / 2, 0f, width, 20f)
            rect(c, 0f, 10f - width / 2, 30f, width)
        }
        when (region) {
            Region.TURKIYE, Region.KKTC -> {
                val north = region == Region.KKTC
                val ink = if (north) red else white
                val field = if (north) white else red
                drawRect(field)
                if (north) {
                    rect(red, 0f, 1.5f, 30f, 1.5f)
                    rect(red, 0f, 17f, 30f, 1.5f)
                }
                drawCircle(ink, 5.5f * u, Offset(12 * u, 10 * u))
                drawCircle(field, 4.4f * u, Offset(13.7f * u, 10 * u))
                val star = Path()
                repeat(10) { i ->
                    val a = PI + i * PI / 5
                    val r = if (i % 2 == 0) 3.3f else 1.42f
                    val x = (19 + r * cos(a).toFloat()) * u
                    val y = (10 + r * sin(a).toFloat()) * u
                    if (i == 0) star.moveTo(x, y) else star.lineTo(x, y)
                }
                star.close()
                drawPath(star, ink)
            }
            Region.SPAIN -> {
                drawRect(red)
                rect(gold, 0f, 5f, 30f, 10f)
                rect(red, 8f, 8f, 3f, 4f)
            }
            Region.UK -> {
                drawRect(blue)
                for (color in listOf(white, red)) {
                    val w = (if (color == white) 4f else 1.6f) * u
                    drawLine(color, Offset.Zero, Offset(size.width, size.height), w)
                    drawLine(color, Offset(0f, size.height), Offset(size.width, 0f), w)
                }
                cross(white, 15f, 7f)
                cross(red, 15f, 4f)
            }
            Region.USA -> {
                drawRect(red)
                repeat(6) { rect(white, 0f, (2 * it + 1) * 20f / 13, 30f, 20f / 13) }
                rect(blue, 0f, 0f, 13f, 140f / 13)
                repeat(4) { x -> repeat(3) { y ->
                    drawCircle(white, .75f * u, Offset((2 + 3 * x) * u, (2.4f + 3 * y) * u))
                } }
            }
            Region.SWEDEN -> { drawRect(Color(0xFF006AA7)); cross(gold, 11f, 4f) }
            Region.AUSTRIA -> stripes(red, white, red)
            Region.NETHERLANDS -> stripes(red, white, blue)
            Region.GERMANY -> stripes(Color.Black, red, gold)
            Region.FRANCE -> stripes(blue, white, red, true)
            Region.ITALY -> stripes(Color(0xFF008C45), white, red, true)
            Region.BELGIUM -> stripes(Color.Black, gold, red, true)
            Region.WORLD -> Unit
        }
    }
}
