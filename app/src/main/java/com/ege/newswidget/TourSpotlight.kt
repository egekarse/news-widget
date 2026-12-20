package com.ege.newswidget

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.dp

internal val LocalTour = compositionLocalOf<TourSpotlight?> { null }

internal enum class TourStep(val title: Int, val hint: Int) {
    MENU(R.string.topics, R.string.tour_sources),
    COUNTRY(R.string.countries, R.string.tour_tabs),
    SAVE(R.string.save_article, R.string.tour_save),
    LIKE(R.string.like_story, R.string.tour_like),
    LIBRARY(R.string.nav_saved, R.string.tour_library),
}

internal fun tourSteps(topic: String, personalize: Boolean) = TourStep.entries.filterNot {
    (it == TourStep.COUNTRY && (topic == ForYou.ID || topic == WORLD_TOPIC)) ||
        (it == TourStep.LIKE && !personalize)
}

internal class TourSpotlight(val step: TourStep, val steps: List<TourStep>, val advance: () -> Unit) {
    var origin by mutableStateOf(Offset.Zero)
    var target by mutableStateOf(Rect.Zero)
    var guide by mutableStateOf(Rect.Zero)
    var owner: Any? = null
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
internal fun Modifier.tourFocus(index: TourStep?): Modifier {
    val spot = LocalTour.current ?: return this
    if (spot.step != index) return this
    val owner = remember(spot) { Any() }
    val bring = remember { BringIntoViewRequester() }
    LaunchedEffect(spot) {
        withFrameNanos { }
        bring.bringIntoView()
    }
    DisposableEffect(spot) {
        onDispose {
            if (spot.owner === owner) {
                spot.owner = null
                spot.target = Rect.Zero
            }
        }
    }
    return bringIntoViewRequester(bring).onGloballyPositioned {
        val rect = it.boundsInRoot()
        if (!rect.isEmpty) {
            spot.owner = owner
            spot.target = rect
        } else if (spot.owner === owner) spot.target = Rect.Zero
    }
}

// The cutout follows real layout coordinates, including insets and scrolling.
// The underlying button receives the original gesture; never replay a synthetic click.
internal fun Modifier.spotlight(spot: TourSpotlight?): Modifier {
    if (spot == null) return this
    return onGloballyPositioned { spot.origin = it.positionInRoot() }
        .drawWithContent {
            drawContent()
            if (spot.target.isEmpty || spot.guide.isEmpty) return@drawWithContent
            val radius = CornerRadius(16.dp.toPx())
            val focus = RoundRect(spot.target.translate(-spot.origin).deflate(1.dp.toPx()), radius)
            val holes = Path().apply {
                addRoundRect(focus)
                addRoundRect(RoundRect(spot.guide.translate(-spot.origin), CornerRadius(18.dp.toPx())))
            }
            clipPath(holes, ClipOp.Difference) { drawRect(Color.Black.copy(alpha = 0.65f)) }
            drawPath(Path().apply { addRoundRect(focus) }, Color(0xFFEB4E2D), style = Stroke(2.dp.toPx()))
        }
        .pointerInput(spot) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                val point = down.position + spot.origin
                if (!spot.target.isEmpty && !spot.guide.isEmpty &&
                    point !in spot.target && point !in spot.guide) {
                    down.consume()
                    do {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        event.changes.forEach { it.consume() }
                    } while (event.changes.any { it.pressed })
                }
            }
        }
}
