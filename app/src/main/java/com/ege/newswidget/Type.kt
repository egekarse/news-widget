package com.ege.newswidget

import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.isSpecified

/** Inter (SIL Open Font License 1.1), four weights cut to Latin and Turkish letters. */
internal val Inter = FontFamily(
    Font(R.font.inter_regular, FontWeight.Normal), Font(R.font.inter_medium, FontWeight.Medium),
    Font(R.font.inter_semibold, FontWeight.SemiBold), Font(R.font.inter_bold, FontWeight.Bold),
)

/**
 * Every text size of the shared design in one place (docs: gozet/ortak-tasarim/OLCULER.md, "Yazı"). Android's text
 * looks as small as on the iPhone: phones narrower than 400 dp (smallest width, so turning the phone changes
 * nothing) take the first column, wider ones the second.
 */
internal class GozetType(val wide: Boolean) {
    private fun t(narrow: Float, wide: Float, line: Float? = null, lineWide: Float? = line,
                  weight: FontWeight = FontWeight.Normal, tracking: Float = 0f) = TextStyle(
        fontFamily = Inter, fontWeight = weight, letterSpacing = tracking.em,
        fontSize = (if (this.wide) wide else narrow).sp,
        lineHeight = (if (this.wide) lineWide else line)?.sp ?: androidx.compose.ui.unit.TextUnit.Unspecified,
    )

    val featured = t(19.5f, 21.5f, 25f, 27.5f, FontWeight.Bold, -0.014f)
    val featuredNoImage = t(22f, 24f, 28f, 31f, FontWeight.Bold, -0.014f)
    val rowTitle = t(15f, 16.5f, 20f, 22f, FontWeight.SemiBold, -0.006f)
    val cardSource = t(11f, 12f, 16f, weight = FontWeight.Medium)
    val cardMeta = t(11f, 12f, 16f)
    val storySource = t(11.5f, 12.5f, 20f, weight = FontWeight.Medium)
    val storyMeta = t(11.5f, 12.5f, 20f)
    val dateRow = t(12f, 13f, 18f, weight = FontWeight.Medium)
    val note = t(12f, 13f, 18f)
    val tab = t(14f, 15.5f, 22f, weight = FontWeight.Medium)
    val tabSelected = tab.copy(fontWeight = FontWeight.SemiBold)
    val chip = t(12.5f, 13.5f, weight = FontWeight.Medium)
    val chipSelected = chip.copy(fontWeight = FontWeight.SemiBold)
    val barLabel = t(11f, 11.5f, 15f, weight = FontWeight.Medium)
    val barLabelSelected = barLabel.copy(fontWeight = FontWeight.SemiBold)
    val storyBarLabel = t(11f, 11.5f, 15f, weight = FontWeight.Medium)
    val storyBarLabelSelected = storyBarLabel.copy(fontWeight = FontWeight.SemiBold)
    val screenTitle = t(15.5f, 17f, 24f, weight = FontWeight.SemiBold)
    val settingRow = t(14.5f, 16f, 22f, weight = FontWeight.Medium)
    val settingValue = t(13f, 14.5f)
    val groupTitle = t(12.5f, 13.5f, weight = FontWeight.SemiBold)
    val menuDate = t(12f, 13f, 18f, weight = FontWeight.Medium)
    val feedName = t(16f, 17.5f, 24f, weight = FontWeight.SemiBold)   // the category's name in the strip once scrolled
    val feedTitle = t(24f, 26f, 32f, weight = FontWeight.Bold, tracking = -0.014f)   // the large name at the list's top (kategori-basligi.md)
    val feedDate = t(13f, 14f, 24f)
    val sheetTitle = t(16f, 17.5f, weight = FontWeight.Bold)
    val sheetRow = t(14f, 15.5f, weight = FontWeight.Medium)
    /** The story text at 100 %; its title is 1,48 times as large and grows with the percentage. */
    val storyBodySize = if (wide) 17f else 15.5f
    val storyBodyLine = 24.5f / 15.5f
    val storyTitleRatio = 1.48f
    val aiSummary = 14f to 21f
    val aiSummaryWide = 15f to 23f

    /** Material's own roles in Inter, without Material's letter spacing, at the same scale as the table above. */
    val material: Typography = Typography().let { m ->
        val k = if (wide) 1f else 0.9f
        fun TextStyle.g() = copy(fontFamily = Inter, letterSpacing = 0.em, fontSize = fontSize * k, lineHeight = lineHeight * k)
        Typography(m.displayLarge.g(), m.displayMedium.g(), m.displaySmall.g(), m.headlineLarge.g(), m.headlineMedium.g(),
            m.headlineSmall.g(), m.titleLarge.g(), m.titleMedium.g(), m.titleSmall.g(), m.bodyLarge.g(), m.bodyMedium.g(),
            m.bodySmall.g(), m.labelLarge.g(), m.labelMedium.g(), m.labelSmall.g())
    }
}

internal val LocalGozetType = staticCompositionLocalOf { GozetType(false) }

@Composable
internal fun wideScreen() = LocalConfiguration.current.smallestScreenWidthDp >= 400

/** Set once at start from the phone's smallest width; the text size kept from before is converted with it. */
internal object ScreenClass { @Volatile var narrow = true }

/** Heading sizes grow with the phone's text size up to 1,3 times, then stop (kategori-basligi.md, "Büyük yazı"). */
@Composable
internal fun headScale(): Float = kotlin.math.min(androidx.compose.ui.platform.LocalDensity.current.fontScale, 1.3f)

/** [this] at [k] times its size, fixed in dp so the phone's text size changes it no further. */
@Composable
internal fun TextStyle.atScale(k: Float): TextStyle {
    val d = androidx.compose.ui.platform.LocalDensity.current
    return with(d) {
        copy(fontSize = androidx.compose.ui.unit.Dp(fontSize.value * k).toSp(),
            lineHeight = if (lineHeight.isSpecified) androidx.compose.ui.unit.Dp(lineHeight.value * k).toSp() else lineHeight)
    }
}
