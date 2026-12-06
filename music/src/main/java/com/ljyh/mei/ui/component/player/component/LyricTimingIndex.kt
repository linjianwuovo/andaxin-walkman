package com.ljyh.mei.ui.component.player.component

import com.mocharealm.accompanist.lyrics.core.model.ISyncedLine
import com.mocharealm.accompanist.lyrics.core.model.karaoke.KaraokeAlignment
import com.mocharealm.accompanist.lyrics.core.model.karaoke.KaraokeLine

internal data class LyricTimingFrame(val focusIndex: Int, val activeIndices: List<Int>)

/** Static metadata only: source order is significant even when start times are not sorted. */
internal class LyricTimingIndex(
    private val lines: List<ISyncedLine>,
    accompanimentOwners: Map<Int, Int> = lyricAccompanimentOwners(lines),
) {
    private val mainIndices = lines.indices.filter { lines[it] !is KaraokeLine.AccompanimentKaraokeLine }.toIntArray()
    private val rightAligned = BooleanArray(lines.size) { (lines[it] as? KaraokeLine)?.alignment == KaraokeAlignment.End }
    private val effectiveEnds = IntArray(lines.size) { index ->
        val line = lines[index]
        if (line is KaraokeLine.MainKaraokeLine) {
            maxOf(line.end, line.accompanimentLines?.maxOfOrNull { it.end } ?: line.end)
        } else line.end
    }
    private val accompanimentsByMain = accompanimentOwners.entries.groupBy({ it.value }, { it.key })
    private val interludeIndices = lines.indices.filter { index ->
        val previous = lines.getOrNull(index - 1)
        previous != null && lines[index].start - previous.end > 5000
    }.toIntArray()

    fun at(positionMs: Int): LyricTimingFrame {
        var left = -1
        var right = -1
        var next = -1
        for (index in mainIndices) {
            if (lines[index].start <= positionMs) {
                if (rightAligned[index]) right = index else left = index
            } else if (next < 0) next = index
        }
        // Choose the latest row on each side before checking its end, including gaps.
        val active = listOf(left, right).filter { index ->
            index >= 0 && (positionMs < effectiveEnds[index] || accompanimentsByMain[index].orEmpty().any { accompanimentIndex ->
                val accompaniment = lines[accompanimentIndex]
                positionMs >= accompaniment.start && positionMs < accompaniment.end
            })
        }.sorted()
        return LyricTimingFrame(
            active.firstOrNull() ?: next.takeIf { it >= 0 } ?: mainIndices.lastOrNull() ?: 0,
            active,
        )
    }

    fun interludeAt(positionMs: Int): Int? = interludeIndices.firstOrNull { index ->
        positionMs in lines[index - 1].end..lines[index].start
    }
}
