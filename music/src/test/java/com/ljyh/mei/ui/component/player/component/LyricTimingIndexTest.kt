package com.ljyh.mei.ui.component.player.component

import com.ljyh.mei.ui.component.shimmer.shimmerFraction
import com.mocharealm.accompanist.lyrics.core.model.ISyncedLine
import com.mocharealm.accompanist.lyrics.core.model.karaoke.KaraokeAlignment
import com.mocharealm.accompanist.lyrics.core.model.karaoke.KaraokeLine
import com.mocharealm.accompanist.lyrics.core.model.synced.SyncedLine
import kotlin.math.absoluteValue
import kotlin.random.Random
import org.junit.Assert.*
import org.junit.Test

class LyricTimingIndexTest {
    private fun main(start: Int, end: Int, right: Boolean = false,
        nested: List<KaraokeLine.AccompanimentKaraokeLine>? = null) =
        KaraokeLine.MainKaraokeLine(emptyList(), "", if (right) KaraokeAlignment.End else KaraokeAlignment.Start,
            start, end, "", nested)

    private fun accompaniment(start: Int, end: Int) =
        KaraokeLine.AccompanimentKaraokeLine(emptyList(), "", KaraokeAlignment.Start, start, end, "")

    @Test
    fun overlapSidesAccompanimentGapsUnorderedStartsAndSeeksMatchLegacy() {
        val random = Random(208)
        val fixtures = mutableListOf<List<ISyncedLine>>(
            emptyList(), listOf(accompaniment(0, 1000)),
            listOf(main(1000, 20000), main(3000, 3500), main(1500, 6000, true), main(12000, 13000)),
            listOf(accompaniment(0, 4000), main(1000, 2000, nested = listOf(accompaniment(2000, 5000))),
                accompaniment(3000, 6000), main(5000, 6500, true), SyncedLine("普通", "", 15000, 18000)),
            listOf(main(9000, 10000), main(1000, 2000), main(500, 1500, true), main(20000, 20000)),
        )
        repeat(36) {
            fixtures += List(80) { index ->
                val start = random.nextInt(0, 60000)
                val end = start + random.nextInt(0, 12000)
                when (index % 5) {
                    0 -> accompaniment(start, end)
                    1 -> SyncedLine("普通", "", start, end)
                    else -> main(start, end, index % 2 == 0,
                        if (index % 7 == 0) listOf(accompaniment(start, end + 3000)) else null)
                }
            }
        }
        var positionsChecked = 0
        for (lines in fixtures) {
            val owners = legacyOwners(lines)
            assertEquals(owners, lyricAccompanimentOwners(lines))
            val index = LyricTimingIndex(lines)
            val positions = mutableListOf(-1, 0, Int.MIN_VALUE, Int.MAX_VALUE, 80000, 1, 4000)
            lines.forEach { positions += listOf(it.start - 1, it.start, it.end - 1, it.end, it.end + 1) }
            // Reverse jumps exercise seek behavior without relying on a forward cursor.
            for (time in positions + positions.asReversed()) {
                val actual = index.at(time)
                assertEquals("active at " + time, legacyActive(lines, time, owners), actual.activeIndices)
                assertEquals("focus at " + time, legacyFocus(lines, time, owners), actual.focusIndex)
                val interlude = lines.indices.firstOrNull { row ->
                    val previous = lines.getOrNull(row - 1)
                    previous != null && lines[row].start - previous.end > 5000 && time in previous.end..lines[row].start
                }
                assertEquals("interlude at " + time, interlude, index.interludeAt(time))
                positionsChecked++
            }
        }
        println("lyrics equivalence: " + fixtures.size + " fixtures, " + positionsChecked + " boundary/seek positions passed")
    }

    @Test
    fun cachedStaticMetadataAndOneEvaluationReduceLineVisits() {
        val lines = CountingList(List(6000) { index ->
            val start = index * 200
            if (index % 4 == 0) accompaniment(start, start + 300)
            else main(start, start + 250, index % 2 == 0)
        })
        val owners = legacyOwners(lines)
        val index = LyricTimingIndex(lines)
        val positions = listOf(0, 400, 100000, 800000, 1199999, 10000, 2000000)
        lines.reads = 0
        for (time in positions) {
            legacyActive(lines, time, owners)
            legacyFocus(lines, time, owners)
            lines.indices.firstOrNull { row ->
                val previous = lines.getOrNull(row - 1)
                previous != null && lines[row].start - previous.end > 5000 && time in previous.end..lines[row].start
            }
        }
        val oldReads = lines.reads
        lines.reads = 0
        for (time in positions) { index.at(time); index.interludeAt(time) }
        assertTrue(lines.reads < oldReads / 2)
        println("lyrics line reads: " + oldReads + " -> " + lines.reads + " across " + positions.size + " seeks (static setup excluded)")
    }

    @Test
    fun shimmerKeepsTheExactPauseSweepAndCycleBoundaries() {
        for (elapsed in 0L..10000L) {
            val legacy = (((elapsed % 1050L) - 250L) / 800f).coerceIn(0f, 1f)
            assertEquals(legacy, shimmerFraction(elapsed), 0f)
        }
        assertEquals(0f, shimmerFraction(250), 0f)
        assertEquals(0.5f, shimmerFraction(650), 0f)
        assertEquals(0f, shimmerFraction(1050), 0f)
        println("shimmer phase: 10001 elapsed values match the original 250ms/800ms cycle")
    }

    private class CountingList<T>(private val source: List<T>) : AbstractList<T>() {
        var reads = 0
        override val size get() = source.size
        override fun get(index: Int): T { reads++; return source[index] }
    }
}

// Frozen pre-optimization timing algorithms.
private fun legacyLatestMain(lines: List<ISyncedLine>, positionMs: Int): List<Int> {
    var leftIndex = -1
    var rightIndex = -1
    lines.forEachIndexed { index, line ->
        if (line.start <= positionMs && line !is KaraokeLine.AccompanimentKaraokeLine) {
            if ((line as? KaraokeLine)?.alignment == KaraokeAlignment.End) {
                rightIndex = index
            } else {
                leftIndex = index
            }
        }
    }
    // Select before testing end times so a superseded long line cannot return in a gap.
    return listOf(leftIndex, rightIndex).filter { it >= 0 }.sorted()
}

private fun legacyOwners(lines: List<ISyncedLine>): Map<Int, Int> {
    val mainIndices = lines.indices.filter { lines[it] !is KaraokeLine.AccompanimentKaraokeLine }
    return buildMap {
        lines.forEachIndexed { index, line ->
            if (line !is KaraokeLine.AccompanimentKaraokeLine) return@forEachIndexed
            val before = mainIndices.lastOrNull { it < index }
            val after = mainIndices.firstOrNull { it > index }
            val owner = when {
                before == null -> after
                after == null -> before
                (line.start - lines[before].start).absoluteValue <=
                    (lines[after].start - line.start).absoluteValue -> before
                else -> after
            }
            if (owner != null) put(index, owner)
        }
    }
}

private fun legacyActive(
    lines: List<ISyncedLine>,
    positionMs: Int,
    accompanimentToMainMap: Map<Int, Int> = legacyOwners(lines),
): List<Int> = legacyLatestMain(lines, positionMs).filter { index ->
    val line = lines[index]
    val effectiveEnd = if (line is KaraokeLine.MainKaraokeLine) {
        maxOf(line.end, line.accompanimentLines?.maxOfOrNull { it.end } ?: line.end)
    } else {
        line.end
    }
    positionMs < effectiveEnd || accompanimentToMainMap.any { (accompanimentIndex, owner) ->
        val accompaniment = lines[accompanimentIndex]
        owner == index && positionMs >= accompaniment.start && positionMs < accompaniment.end
    }
}

private fun legacyFocus(
    lines: List<ISyncedLine>,
    positionMs: Int,
    accompanimentToMainMap: Map<Int, Int> = legacyOwners(lines),
): Int {
    val activeIndex = legacyActive(lines, positionMs, accompanimentToMainMap).firstOrNull()
    if (activeIndex != null) return activeIndex
    val nextIndex = lines.indexOfFirst {
        it !is KaraokeLine.AccompanimentKaraokeLine && it.start > positionMs
    }
    return if (nextIndex >= 0) nextIndex else lines.indexOfLast {
        it !is KaraokeLine.AccompanimentKaraokeLine
    }.coerceAtLeast(0)
}

