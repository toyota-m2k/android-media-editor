package io.github.toyota32k.lib.media.editor.model

import io.github.toyota32k.media.lib.types.RangeMs

/**
 * 画質選択の試し変換で、変換する範囲を求める（状態を持たない純粋な計算）
 */
internal object TrialRanges {
    private const val MIN_FRAGMENT = 1000L

    /**
     * 開始位置(convertFrom)から limitDuration だけ変換するための範囲を求める。
     *
     * - convertFrom より後ろの有効範囲が limitDuration に満たないときは、動画の終わりから limitDuration 分とする。
     * - トリミング後の長さが limitDuration 以下なら、convertFrom は無視して全体とする。
     *
     * @param trimmingRanges 有効範囲（昇順）。空なら動画全体。終了位置 0 は動画の終わりを表す。
     */
    fun calc(trimmingRanges: List<RangeMs>, durationMs: Long, convertFrom: Long, limitDuration: Long): List<RangeMs> {
        val ranges = if (trimmingRanges.isEmpty()) {
            listOf(RangeMs(0L, durationMs))
        } else {
            trimmingRanges.map { if (it.endMs == 0L) it.copy(endMs = durationMs) else it }
        }
        if (ranges.sumOf { it.length } <= limitDuration) return ranges

        val after = ranges.filter { convertFrom < it.endMs }.map { RangeMs(maxOf(it.startMs, convertFrom), it.endMs) }
        if (after.sumOf { it.length } >= limitDuration) return after

        // 後ろの範囲から順に、limitDuration に達するまで集める
        val result = ArrayDeque<RangeMs>()
        var needed = limitDuration
        for (range in ranges.asReversed()) {
            if (range.length <= needed) {
                result.addFirst(range)
                needed -= range.length
            } else {
                // 短すぎる断片は使わない
                if (needed > MIN_FRAGMENT) {
                    result.addFirst(RangeMs(range.endMs - needed, range.endMs))
                }
                break
            }
        }
        return result
    }

    private val RangeMs.length: Long get() = endMs - startMs
}
