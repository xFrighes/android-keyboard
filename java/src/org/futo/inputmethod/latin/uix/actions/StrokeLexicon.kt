package org.futo.inputmethod.latin.uix.actions

import java.io.InputStream
import java.util.zip.GZIPInputStream
import kotlin.math.hypot

internal data class StrokePoint(val x: Float, val y: Float) {
    fun distanceTo(other: StrokePoint): Float = hypot(x - other.x, y - other.y)
}

// Keep deliberate turns. Crossing a key on a straight segment does not select it.
internal fun strokeAnchors(path: List<StrokePoint>, tolerance: Float): List<StrokePoint> {
    if (path.size <= 2) return path
    val first = path.first()
    val last = path.last()
    val dx = last.x - first.x
    val dy = last.y - first.y
    val segmentLengthSquared = dx * dx + dy * dy
    var furthest = 0
    var distance = tolerance
    for (i in 1 until path.lastIndex) {
        val point = path[i]
        val projection = if (segmentLengthSquared == 0f) 0f else
            (((point.x - first.x) * dx + (point.y - first.y) * dy) / segmentLengthSquared)
                .coerceIn(0f, 1f)
        val deviation = point.distanceTo(StrokePoint(first.x + projection * dx, first.y + projection * dy))
        if (deviation > distance) {
            distance = deviation
            furthest = i
        }
    }
    if (furthest == 0) return listOf(first, last)
    return strokeAnchors(path.subList(0, furthest + 1), tolerance).dropLast(1) +
        strokeAnchors(path.subList(furthest, path.size), tolerance)
}

internal data class StrokeLetters(
    val first: Char,
    val last: Char? = null,
    val middle: String = "",
) {
    val literal: String
        get() = if (first == last && middle.isEmpty()) first.toString()
        else buildString {
            append(first)
            append(middle)
            last?.let { append(it) }
        }

    fun withLetter(letter: Char): StrokeLetters =
        if (last == null) copy(last = letter) else copy(middle = middle + letter)

    fun withoutLetter(): StrokeLetters? = when {
        middle.isNotEmpty() -> copy(middle = middle.dropLast(1))
        last != null -> copy(last = null)
        else -> null
    }

    fun matches(word: String): Boolean {
        if (last == null || word.first() != first || word.last() != last) return false
        var index = 0
        for (i in 1 until word.lastIndex) {
            if (index < middle.length && word[i] == middle[index]) index++
        }
        return index == middle.length
    }
}

internal class StrokeLexicon private constructor(private val wordsByEnds: Map<Int, List<String>>) {
    fun candidates(letters: StrokeLetters, predictions: List<String> = emptyList()): List<String> {
        val last = letters.last ?: return listOf(letters.literal)
        val words = wordsByEnds[endKey(letters.first, last)].orEmpty()
        val predicted = predictions.filter { it in words && letters.matches(it) }
        val matches = words.asSequence().filter(letters::matches).take(16).toList()
        return (predicted + matches + letters.literal).distinct()
    }

    companion object {
        private val wordLine = Regex("""^ word=([A-Za-z]+(?:['’][A-Za-z]+)*),f=(\d+),flags=([^,]*)""")

        fun load(input: InputStream): StrokeLexicon {
            val words = GZIPInputStream(input).bufferedReader().useLines { lines ->
                lines.mapNotNull { line ->
                    val match = wordLine.find(line) ?: return@mapNotNull null
                    val (word, frequency, flags) = match.destructured
                    val score = frequency.toInt()
                    if (score < 60 || "offensive" in flags || "nonword" in flags) {
                        null
                    } else {
                        word.lowercase().replace('’', '\'') to score
                    }
                }.toList()
            }
            val byEnds = words.sortedByDescending { it.second }.distinctBy { it.first }
                .groupBy({ endKey(it.first.first(), it.first.last()) }, { it.first })
            return StrokeLexicon(byEnds)
        }

        private fun endKey(first: Char, last: Char): Int = (first - 'a') * 26 + (last - 'a')
    }
}
