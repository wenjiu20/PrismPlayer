package com.prism.player.core.disc

import android.content.Context
import android.util.Log
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.MessageDigest
import java.util.Arrays

/**
 * 蓝光 CLPI EP_map 精简寻址索引。
 *
 * 将单段连续 STC 时间线（45kHz）的 `(timeUs, spn)` 关键帧坐标压缩保存，
 * 供 Media3 在 BDAV 192B -> TS 188B 流上直接查表跳帧，避免百 GB 原盘二分查找。
 */
class ClpiSeekIndex(
    val clipName: String,
    val basePts45k: Long,
    val durationUs: Long,
    val timesUs: LongArray,
    val spns: LongArray
) {
    val size: Int
        get() = timesUs.size

    val basePts90k: Long
        get() = (basePts45k * 2L) and 0x1FFFFFFFFL

    /** 二分查找不超过 [targetUs] 的最大索引（夹紧到 `0 .. size - 1`）。 */
    fun findFloorIndex(targetUs: Long): Int {
        if (timesUs.isEmpty()) return 0
        val idx = Arrays.binarySearch(timesUs, targetUs)
        return when {
            idx >= 0 -> idx
            else -> (-idx - 2).coerceIn(0, timesUs.size - 1)
        }
    }

    fun isValidForTsTotalBytes(tsTotalBytes: Long): Boolean {
        if (size < 4 || timesUs.size != spns.size || durationUs <= 0L || tsTotalBytes < TS_PACKET_SIZE) {
            return false
        }
        return spns.last() * TS_PACKET_SIZE < tsTotalBytes
    }

    fun encodeBinary(): ByteArray {
        val nameBytes = clipName.toByteArray(Charsets.UTF_8)
        val out = ByteArrayOutputStream(64 + nameBytes.size + timesUs.size * 6)
        out.write(MAGIC)
        out.write(FORMAT_VERSION)
        writeU16BE(out, nameBytes.size)
        out.write(nameBytes)
        writeI64BE(out, basePts45k)
        writeI64BE(out, durationUs)
        writeI32BE(out, timesUs.size)

        var prevTime = 0L
        for (t in timesUs) {
            writeVarULong(out, (t - prevTime).coerceAtLeast(0L))
            prevTime = t
        }
        var prevSpn = 0L
        for (s in spns) {
            writeVarULong(out, (s - prevSpn).coerceAtLeast(0L))
            prevSpn = s
        }
        return out.toByteArray()
    }

    companion object {
        private val MAGIC = byteArrayOf('C'.code.toByte(), 'L'.code.toByte(), 'P'.code.toByte(), 'I'.code.toByte())
        private const val FORMAT_VERSION = 1
        private const val MIN_COUNT = 4
        private const val MAX_COUNT = 65536
        private const val TS_PACKET_SIZE = 188L

        fun decodeBinary(bytes: ByteArray): ClpiSeekIndex? {
            if (bytes.size < 27) return null
            if (bytes[0] != MAGIC[0] || bytes[1] != MAGIC[1] || bytes[2] != MAGIC[2] || bytes[3] != MAGIC[3]) {
                return null
            }
            if ((bytes[4].toInt() and 0xFF) != FORMAT_VERSION) return null
            var pos = 5
            if (pos + 2 > bytes.size) return null
            val nameLen = ((bytes[pos].toInt() and 0xFF) shl 8) or (bytes[pos + 1].toInt() and 0xFF)
            pos += 2
            if (nameLen < 0 || pos + nameLen + 20 > bytes.size) return null
            val clipName = String(bytes, pos, nameLen, Charsets.UTF_8)
            pos += nameLen
            val basePts45k = readI64BE(bytes, pos)
            pos += 8
            val durationUs = readI64BE(bytes, pos)
            pos += 8
            val count = readI32BE(bytes, pos)
            pos += 4
            if (durationUs <= 0L || count !in MIN_COUNT..MAX_COUNT) return null

            val times = LongArray(count)
            val spns = LongArray(count)
            val cursor = IntArray(1) { pos }

            var prevTime = 0L
            for (i in 0 until count) {
                val delta = readVarULong(bytes, cursor) ?: return null
                val cur = prevTime + delta
                if (i > 0 && cur <= prevTime) return null
                times[i] = cur
                prevTime = cur
            }
            var prevSpn = 0L
            for (i in 0 until count) {
                val delta = readVarULong(bytes, cursor) ?: return null
                val cur = prevSpn + delta
                if (i > 0 && cur <= prevSpn) return null
                spns[i] = cur
                prevSpn = cur
            }
            return ClpiSeekIndex(clipName, basePts45k, durationUs, times, spns)
        }

        private fun writeU16BE(out: ByteArrayOutputStream, value: Int) {
            out.write((value ushr 8) and 0xFF)
            out.write(value and 0xFF)
        }

        private fun writeI32BE(out: ByteArrayOutputStream, value: Int) {
            out.write((value ushr 24) and 0xFF)
            out.write((value ushr 16) and 0xFF)
            out.write((value ushr 8) and 0xFF)
            out.write(value and 0xFF)
        }

        private fun writeI64BE(out: ByteArrayOutputStream, value: Long) {
            for (shift in 56 downTo 0 step 8) {
                out.write(((value ushr shift) and 0xFFL).toInt())
            }
        }

        private fun readI32BE(b: ByteArray, off: Int): Int {
            return ((b[off].toInt() and 0xFF) shl 24) or
                ((b[off + 1].toInt() and 0xFF) shl 16) or
                ((b[off + 2].toInt() and 0xFF) shl 8) or
                (b[off + 3].toInt() and 0xFF)
        }

        private fun readI64BE(b: ByteArray, off: Int): Long {
            var res = 0L
            for (i in 0 until 8) {
                res = (res shl 8) or (b[off + i].toLong() and 0xFFL)
            }
            return res
        }

        private fun writeVarULong(out: ByteArrayOutputStream, value: Long) {
            var v = value
            while ((v and 0x7FL.inv()) != 0L) {
                out.write(((v and 0x7FL) or 0x80L).toInt())
                v = v ushr 7
            }
            out.write((v and 0x7FL).toInt())
        }

        private fun readVarULong(b: ByteArray, cursor: IntArray): Long? {
            var shift = 0
            var result = 0L
            var pos = cursor[0]
            while (pos < b.size && shift <= 63) {
                val byte = b[pos++].toInt() and 0xFF
                result = result or ((byte and 0x7F).toLong() shl shift)
                if ((byte and 0x80) == 0) {
                    cursor[0] = pos
                    return result
                }
                shift += 7
            }
            return null
        }
    }
}

object ClpiParser {
    const val MAX_POINTS = 32768
    private const val PRIMARY_VIDEO_PID = 0x1011
    private const val BDAV_PACKET_SIZE = 192L
    private const val MAX_DURATION_TICKS_45K = 8L * 3600L * 45_000L

    fun ticks45kToUs(ticks45k: Long): Long =
        (ticks45k / 45_000L) * 1_000_000L + ((ticks45k % 45_000L) * 1_000_000L) / 45_000L

    fun parse(clipName: String, bytes: ByteArray, clipTotalBytes: Long): ClpiSeekIndex? {
        if (bytes.size < 40 || clipTotalBytes < BDAV_PACKET_SIZE) return null
        val magic = String(bytes, 0, 8, Charsets.US_ASCII)
        if (!magic.startsWith("HDMV")) return null

        val seqInfoStart = beU32(bytes, 8).toInt()
        val cpiStart = beU32(bytes, 16).toInt()
        if (seqInfoStart !in 40 until bytes.size || cpiStart !in 40 until bytes.size) return null

        // SequenceInfo: only accept single ATC + single STC continuous timeline
        if (seqInfoStart + 26 > bytes.size) return null
        val numAtcSeq = u8(bytes, seqInfoStart + 5)
        val numStcSeq = u8(bytes, seqInfoStart + 10)
        if (numAtcSeq != 1 || numStcSeq != 1) return null

        val stcStart45k = beU32(bytes, seqInfoStart + 18)
        val stcEnd45k = beU32(bytes, seqInfoStart + 22)
        val durationTicks45k = (stcEnd45k - stcStart45k) and 0xFFFFFFFFL
        if (durationTicks45k !in 45_000L..MAX_DURATION_TICKS_45K) return null
        val durationUs = ticks45kToUs(durationTicks45k)

        // CPI -> EP_map
        if (cpiStart + 8 > bytes.size) return null
        val cpiLen = beU32(bytes, cpiStart).toInt()
        if (cpiLen <= 2) return null
        val cpiType = u8(bytes, cpiStart + 5) and 0x0F
        if (cpiType != 1) return null

        val epMapStart = cpiStart + 6
        if (epMapStart + 2 > bytes.size) return null
        val numStreamPid = u8(bytes, epMapStart + 1)

        data class EpMapStreamEntry(
            val pid: Int,
            val epStreamType: Int,
            val numCoarse: Int,
            val numFine: Int,
            val streamRelAddr: Int
        )

        var chosen: EpMapStreamEntry? = null
        var fallback: EpMapStreamEntry? = null
        for (i in 0 until numStreamPid) {
            val entryOff = epMapStart + 2 + i * 12
            if (entryOff + 12 > bytes.size) break
            val pid = beU16(bytes, entryOff)
            val packed48 = ((bytes[entryOff + 2].toLong() and 0xFFL) shl 40) or
                ((bytes[entryOff + 3].toLong() and 0xFFL) shl 32) or
                ((bytes[entryOff + 4].toLong() and 0xFFL) shl 24) or
                ((bytes[entryOff + 5].toLong() and 0xFFL) shl 16) or
                ((bytes[entryOff + 6].toLong() and 0xFFL) shl 8) or
                (bytes[entryOff + 7].toLong() and 0xFFL)
            val epStreamType = ((packed48 ushr 34) and 0x0FL).toInt()
            val numCoarse = ((packed48 ushr 18) and 0xFFFFL).toInt()
            val numFine = (packed48 and 0x3FFFFL).toInt()
            val streamRelAddr = beU32(bytes, entryOff + 8).toInt()
            if (numCoarse <= 0 || numFine <= 0 || streamRelAddr <= 0) continue

            val candidate = EpMapStreamEntry(pid, epStreamType, numCoarse, numFine, streamRelAddr)
            if (pid == PRIMARY_VIDEO_PID) {
                chosen = candidate
                break
            } else if (fallback == null && epStreamType == 1) {
                fallback = candidate
            }
        }
        val stream = chosen ?: fallback ?: return null

        val streamStart = epMapStart + stream.streamRelAddr
        if (streamStart < epMapStart || streamStart + 4 > bytes.size) return null
        val fineRelAddr = beU32(bytes, streamStart).toInt()
        if (fineRelAddr <= 0) return null
        val coarseBase = streamStart + 4
        val fineBase = streamStart + fineRelAddr
        if (coarseBase.toLong() + stream.numCoarse.toLong() * 8L > bytes.size.toLong()) return null
        if (fineBase.toLong() + stream.numFine.toLong() * 4L > bytes.size.toLong()) return null

        val coarseRef = IntArray(stream.numCoarse)
        val coarsePts = LongArray(stream.numCoarse)
        val coarseSpn = LongArray(stream.numCoarse)
        for (c in 0 until stream.numCoarse) {
            val hi32 = beU32(bytes, coarseBase + c * 8)
            coarseRef[c] = ((hi32 ushr 14) and 0x3FFFFL).toInt()
            coarsePts[c] = hi32 and 0x3FFFL
            coarseSpn[c] = beU32(bytes, coarseBase + c * 8 + 4)
        }

        val initialCap = stream.numFine.coerceAtMost(MAX_POINTS * 2)
        var rawTimes = LongArray(initialCap)
        var rawSpns = LongArray(initialCap)
        var rawCount = 0

        for (c in 0 until stream.numCoarse) {
            val startFine = coarseRef[c].coerceIn(0, stream.numFine)
            val endFine = (if (c + 1 < stream.numCoarse) coarseRef[c + 1] else stream.numFine)
                .coerceIn(0, stream.numFine)
            val ptsCoarseMasked = (coarsePts[c] and 0x3FFEL) shl 18
            val spnCoarseMasked = coarseSpn[c] and 0xFFFE0000L

            for (f in startFine until endFine) {
                val fineWord = beU32(bytes, fineBase + f * 4)
                val ptsFine = (fineWord ushr 17) and 0x7FFL
                val spnFine = fineWord and 0x1FFFFL
                val pts45k = (ptsCoarseMasked + (ptsFine shl 8)) and 0xFFFFFFFFL
                val spn = spnCoarseMasked or spnFine

                var relTicks = (pts45k - stcStart45k) and 0xFFFFFFFFL
                if (relTicks > 0xFFFF0000L) {
                    relTicks = 0L
                }
                if (relTicks > durationTicks45k + 450_000L) continue
                if (spn < 0L || spn * BDAV_PACKET_SIZE >= clipTotalBytes) continue

                val timeUs = ticks45kToUs(relTicks).coerceAtMost(durationUs)
                if (rawCount > 0) {
                    if (spn <= rawSpns[rawCount - 1] || timeUs <= rawTimes[rawCount - 1]) continue
                }
                if (rawCount == rawTimes.size) {
                    val newCap = rawTimes.size * 2
                    rawTimes = rawTimes.copyOf(newCap)
                    rawSpns = rawSpns.copyOf(newCap)
                }
                rawTimes[rawCount] = timeUs
                rawSpns[rawCount] = spn
                rawCount++
            }
        }

        if (rawCount < 4) return null

        val outTimes: LongArray
        val outSpns: LongArray
        if (rawCount > MAX_POINTS) {
            val minStepUs = (durationUs / MAX_POINTS).coerceAtLeast(1_000_000L)
            val tmpTimes = LongArray(MAX_POINTS + 2)
            val tmpSpns = LongArray(MAX_POINTS + 2)
            var outCount = 0
            tmpTimes[outCount] = rawTimes[0]
            tmpSpns[outCount] = rawSpns[0]
            outCount++
            var lastKeptTime = rawTimes[0]
            for (i in 1 until rawCount - 1) {
                if (rawTimes[i] - lastKeptTime >= minStepUs && outCount < MAX_POINTS + 1) {
                    tmpTimes[outCount] = rawTimes[i]
                    tmpSpns[outCount] = rawSpns[i]
                    lastKeptTime = rawTimes[i]
                    outCount++
                }
            }
            if (rawSpns[rawCount - 1] > tmpSpns[outCount - 1] && rawTimes[rawCount - 1] > tmpTimes[outCount - 1]) {
                tmpTimes[outCount] = rawTimes[rawCount - 1]
                tmpSpns[outCount] = rawSpns[rawCount - 1]
                outCount++
            }
            outTimes = tmpTimes.copyOf(outCount)
            outSpns = tmpSpns.copyOf(outCount)
        } else {
            outTimes = rawTimes.copyOf(rawCount)
            outSpns = rawSpns.copyOf(rawCount)
        }

        if (outTimes.size < 4) return null
        if (outTimes.last() < durationUs / 2L) return null
        if (outSpns.last() * BDAV_PACKET_SIZE >= clipTotalBytes) return null

        return ClpiSeekIndex(clipName, stcStart45k, durationUs, outTimes, outSpns)
    }

    private fun u8(b: ByteArray, off: Int): Int = b[off].toInt() and 0xFF

    private fun beU16(b: ByteArray, off: Int): Int =
        ((b[off].toInt() and 0xFF) shl 8) or (b[off + 1].toInt() and 0xFF)

    private fun beU32(b: ByteArray, off: Int): Long =
        ((b[off].toLong() and 0xFFL) shl 24) or
            ((b[off + 1].toLong() and 0xFFL) shl 16) or
            ((b[off + 2].toLong() and 0xFFL) shl 8) or
            (b[off + 3].toLong() and 0xFFL)
}

object ClpiDiskCache {
    private const val DIR_NAME = "prism_clpi_cache"

    private fun cacheDir(context: Context): File = File(context.cacheDir, DIR_NAME)

    private fun fileNameForKey(cacheKey: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(cacheKey.toByteArray(Charsets.UTF_8))
        val hex = buildString(24) {
            for (i in 0 until 12) {
                val b = digest[i].toInt() and 0xFF
                append(HEX[b ushr 4])
                append(HEX[b and 0x0F])
            }
        }
        return "$hex.bin"
    }

    private val HEX = charArrayOf('0', '1', '2', '3', '4', '5', '6', '7', '8', '9', 'a', 'b', 'c', 'd', 'e', 'f')

    fun put(context: Context, cacheKey: String, index: ClpiSeekIndex): String? = runCatching {
        val dir = cacheDir(context)
        if (!dir.exists() && !dir.mkdirs()) return null
        val fileName = fileNameForKey(cacheKey)
        val target = File(dir, fileName)
        val tmp = File(dir, "$fileName.tmp")
        tmp.writeBytes(index.encodeBinary())
        if (target.exists()) target.delete()
        if (!tmp.renameTo(target)) {
            target.writeBytes(tmp.readBytes())
            tmp.delete()
        }
        fileName
    }.onFailure { err ->
        Log.w("PrismHUD", "[ISO-CLPI] 写入磁盘缓存失败: ${err.message}")
    }.getOrNull()

    fun get(context: Context, fileName: String): ClpiSeekIndex? = runCatching {
        if (fileName.isBlank() || fileName.contains('/') || fileName.contains('\\')) return null
        val f = File(cacheDir(context), fileName)
        if (!f.exists() || !f.isFile || f.length() <= 0L) return null
        ClpiSeekIndex.decodeBinary(f.readBytes())
    }.getOrNull()

    fun delete(context: Context, fileName: String?) {
        if (fileName.isNullOrBlank() || fileName.contains('/') || fileName.contains('\\')) return
        runCatching {
            val f = File(cacheDir(context), fileName)
            if (f.exists()) f.delete()
        }
    }
}
