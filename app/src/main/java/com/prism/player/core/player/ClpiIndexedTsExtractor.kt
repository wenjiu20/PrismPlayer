package com.prism.player.core.player

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.TimestampAdjuster
import androidx.media3.common.util.UnstableApi
import androidx.media3.extractor.Extractor
import androidx.media3.extractor.ExtractorInput
import androidx.media3.extractor.ExtractorOutput
import androidx.media3.extractor.ForwardingExtractorInput
import androidx.media3.extractor.PositionHolder
import androidx.media3.extractor.SeekMap
import androidx.media3.extractor.SeekPoint
import androidx.media3.extractor.TrackOutput
import androidx.media3.extractor.ts.TsExtractor
import com.prism.player.core.disc.ClpiSeekIndex

/**
 * 基于蓝光 CLPI EP_map 的零二分 SeekMap，将目标时间直接映射到 188B TS 包对齐偏移。
 */
@OptIn(UnstableApi::class)
internal class ClpiSeekMap(
    private val index: ClpiSeekIndex,
    private val tsTotalBytes: Long
) : SeekMap {
    private val maxPacketOffset: Long =
        (tsTotalBytes - BdavStreamMath.TS_PACKET_SIZE.toLong()).coerceAtLeast(0L)

    override fun isSeekable(): Boolean = index.size >= 4 && tsTotalBytes >= BdavStreamMath.TS_PACKET_SIZE

    override fun getDurationUs(): Long = index.durationUs

    override fun getSeekPoints(timeUs: Long): SeekMap.SeekPoints {
        if (index.size == 0) return SeekMap.SeekPoints(SeekPoint.START)
        val clampedUs = timeUs.coerceIn(0L, index.durationUs)
        if (clampedUs < index.timesUs[0]) {
            return if (clampedUs == 0L) {
                SeekMap.SeekPoints(SeekPoint.START)
            } else {
                SeekMap.SeekPoints(SeekPoint.START, SeekPoint(index.timesUs[0], spnToOffset(index.spns[0])))
            }
        }
        val floorIdx = index.findFloorIndex(clampedUs)
        val firstTimeUs = index.timesUs[floorIdx]
        val firstPos = spnToOffset(index.spns[floorIdx])
        val firstPoint = SeekPoint(firstTimeUs, firstPos)
        if (firstTimeUs == clampedUs || floorIdx >= index.size - 1) {
            return SeekMap.SeekPoints(firstPoint)
        }
        val secondTimeUs = index.timesUs[floorIdx + 1]
        val secondPos = spnToOffset(index.spns[floorIdx + 1])
        return SeekMap.SeekPoints(firstPoint, SeekPoint(secondTimeUs, secondPos))
    }

    private fun spnToOffset(spn: Long): Long =
        (spn * BdavStreamMath.TS_PACKET_SIZE.toLong()).coerceIn(0L, maxPacketOffset)
}

@OptIn(UnstableApi::class)
private class UnknownLengthExtractorInput(
    input: ExtractorInput
) : ForwardingExtractorInput(input) {
    override fun getLength(): Long = C.LENGTH_UNSET.toLong()
}

/**
 * 包装 Media3 [TsExtractor]：当存在有效 [ClpiSeekIndex] 时，
 * 1) 向 [TsExtractor] 隐藏总长度，跳过末尾 `TsDurationReader` 探测与 `TsBinarySearchSeeker` 二分寻址；
 * 2) 拦截 `seekMap(...)` 输出精确的 [ClpiSeekMap]；
 * 3) 用 `basePts90k` 预置共享 [TimestampAdjuster]，保证任意位置直跳后时间戳与 `SeekMap` 对齐。
 */
@OptIn(UnstableApi::class)
internal class ClpiIndexedTsExtractor(
    private val delegate: TsExtractor,
    private val timestampAdjuster: TimestampAdjuster,
    private val seekIndex: ClpiSeekIndex
) : Extractor {
    private var tsTotalBytes: Long = C.LENGTH_UNSET.toLong()
    private var adjusterSeeded: Boolean = false
    private var cachedRawInput: ExtractorInput? = null
    private var cachedUnknownInput: UnknownLengthExtractorInput? = null

    override fun sniff(input: ExtractorInput): Boolean = delegate.sniff(input)

    override fun init(output: ExtractorOutput) {
        val wrappedOutput = object : ExtractorOutput {
            override fun track(id: Int, type: Int): TrackOutput = output.track(id, type)

            override fun endTracks() = output.endTracks()

            override fun seekMap(seekMap: SeekMap) {
                val len = tsTotalBytes
                if (len > 0L && seekIndex.isValidForTsTotalBytes(len)) {
                    output.seekMap(ClpiSeekMap(seekIndex, len))
                } else {
                    output.seekMap(seekMap)
                }
            }
        }
        delegate.init(wrappedOutput)
    }

    override fun read(input: ExtractorInput, seekPosition: PositionHolder): Int {
        val len = input.length
        if (len > 0L) {
            tsTotalBytes = len
        }
        ensureAdjusterSeeded()
        val effectiveInput = if (len > 0L && seekIndex.isValidForTsTotalBytes(len)) {
            val cached = cachedUnknownInput
            if (cached != null && cachedRawInput === input) {
                cached
            } else {
                UnknownLengthExtractorInput(input).also {
                    cachedRawInput = input
                    cachedUnknownInput = it
                }
            }
        } else {
            input
        }
        return delegate.read(effectiveInput, seekPosition)
    }

    override fun seek(position: Long, timeUs: Long) {
        ensureAdjusterSeeded()
        delegate.seek(position, timeUs)
    }

    override fun release() {
        cachedRawInput = null
        cachedUnknownInput = null
        delegate.release()
    }

    private fun ensureAdjusterSeeded() {
        if (!adjusterSeeded && !timestampAdjuster.isInitialized) {
            timestampAdjuster.adjustTsTimestamp(seekIndex.basePts90k)
            adjusterSeeded = true
        }
    }
}
