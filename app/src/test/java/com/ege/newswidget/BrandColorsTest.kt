package com.ege.newswidget

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.assertTrue
import org.junit.Test

class BrandColorsTest {
    @Test fun readableInAllThemes() {
        for (scheme in listOf(kesitColors(false), kesitColors(true), kesitColors(true, true))) {
            with(scheme) {
                readable(onSurface, surface)
                readable(onPrimary, primary)
                readable(onSurfaceVariant, surfaceContainer)
                readable(secondary, surface)
                readable(secondary, surfaceContainer)
                readable(onPrimaryContainer, primaryContainer)
                readable(onSecondaryContainer, secondaryContainer)
            }
        }
    }

    private fun readable(text: Color, background: Color) {
        val a = text.luminance()
        val b = background.luminance()
        assertTrue("$text on $background", (maxOf(a,b) + .05f) / (minOf(a,b) + .05f) >= 4.5f)
    }
}
