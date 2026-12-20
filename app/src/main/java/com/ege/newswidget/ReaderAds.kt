package com.ege.newswidget

import kotlin.math.abs

/** Zero-based block indices. Only text contributes to the budget, never images or generated copy. */
internal fun readerAdBreaks(blocks: List<Block>): List<Int> {
    var length = 0
    val breaks = mutableListOf<Pair<Int, Int>>()
    blocks.forEachIndexed { index, block ->
        if (block is Block.Para) {
            length += block.text.trim().length
            if (blocks.getOrNull(index + 1) is Block.Para) breaks += index to length
        }
    }
    if (length == 0) return emptyList()
    val end = listOf(blocks.lastIndex)
    if (length < 2400) return end
    if (length >= 7200) {
        // Keep at least 2,000 characters before, between and after the two cards.
        val first = breaks.filter { it.second in 2000..(length / 2 - 1000) }.minByOrNull { abs(it.second - length / 3) }
        val second = breaks.filter { it.second in (length / 2 + 1000)..(length - 2000) }.minByOrNull { abs(it.second - length * 2 / 3) }
        if (first != null && second != null) return listOf(first.first, second.first)
    }
    val middle = breaks.filter { it.second in 1000..(length - 1000) }.minByOrNull { abs(it.second - length / 2) }
    return if (middle != null) listOf(middle.first) else end
}
