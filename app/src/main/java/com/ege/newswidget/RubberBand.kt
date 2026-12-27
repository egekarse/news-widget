package com.ege.newswidget

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.foundation.OverscrollEffect
import androidx.compose.foundation.OverscrollFactory
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.LayoutModifierNode
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Velocity
import kotlin.math.abs
import kotlin.math.sign

/**
 * Resistance at the ends of every vertical list and page (Ege, Dec 27): pulled past its top or bottom, the content
 * follows the finger less and less, and springs back softly when let go. It is the platform's overscroll hook
 * (LocalOverscrollFactory in AppTheme), so it only gets what nothing else used: pull to refresh, sheets and the
 * pager take their part first. Off with reduced motion. davranis.md, 15.
 */
internal object RubberBand {
    /** How far the content moves for [pulled] pixels past the end, at most [limit]. */
    fun stretch(offset: Float, pulled: Float, limit: Float): Float {
        val room = (1f - abs(offset) / limit).coerceIn(0f, 1f)
        return (offset + pulled * 0.55f * room * room).coerceIn(-limit, limit)
    }
}

internal class RubberBandFactory(private val limit: Float, private val off: Boolean) : OverscrollFactory {
    override fun createOverscrollEffect(): OverscrollEffect = RubberBandEffect(limit, off)
    override fun equals(other: Any?) = other is RubberBandFactory && other.limit == limit && other.off == off
    override fun hashCode() = 31 * limit.hashCode() + off.hashCode()
}

private class RubberBandEffect(private val limit: Float, private val off: Boolean) : OverscrollEffect {
    private val shift = mutableFloatStateOf(0f)
    override val isInProgress get() = shift.floatValue != 0f

    override fun applyToScroll(delta: Offset, source: NestedScrollSource, performScroll: (Offset) -> Offset): Offset {
        if (off) return performScroll(delta)
        var dy = delta.y
        var relaxed = 0f
        val now = shift.floatValue
        // Moving back toward the content first takes the stretch away.
        if (now != 0f && dy != 0f && sign(dy) != sign(now)) {
            relaxed = if (abs(dy) >= abs(now)) -now else dy
            shift.floatValue = now + relaxed
            dy -= relaxed
        }
        val used = performScroll(Offset(delta.x, dy))
        val left = dy - used.y
        if (source == NestedScrollSource.UserInput && left != 0f) {
            shift.floatValue = RubberBand.stretch(shift.floatValue, left, limit)
            return Offset(used.x, relaxed + used.y + left)
        }
        return Offset(used.x, relaxed + used.y)
    }

    override suspend fun applyToFling(velocity: Velocity, performFling: suspend (Velocity) -> Velocity) {
        if (shift.floatValue == 0f) { performFling(velocity); return }
        animate(shift.floatValue, 0f, velocity.y, spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow)) { v, _ ->
            shift.floatValue = v
        }
    }

    override val node: DelegatableNode = BandNode(shift)
}

private class BandNode(private val shift: androidx.compose.runtime.MutableFloatState) : Modifier.Node(), LayoutModifierNode {
    override fun MeasureScope.measure(measurable: Measurable, constraints: Constraints): MeasureResult {
        val p = measurable.measure(constraints)
        return layout(p.width, p.height) { p.placeWithLayer(0, 0) { translationY = shift.floatValue } }
    }
}
