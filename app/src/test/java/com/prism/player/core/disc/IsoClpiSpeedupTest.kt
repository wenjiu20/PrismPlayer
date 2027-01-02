package com.prism.player.core.disc

import androidx.media3.extractor.SeekPoint
import com.prism.player.core.player.BdavStreamMath
import com.prism.player.core.player.ClpiSeekMap
import okhttp3.OkHttpClient
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.BufferedReader
import java.io.IOException
import java.io.InputStreamReader
import java.io.OutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference

class IsoClpiSpeedupTest {

    private fun putBe16(buf: ByteArray, off: Int, value: Int) {
        buf[off] = ((value ushr 8) and 0xFF).toByte()
        buf[off + 1] = (value and 0xFF).toByte()
    }

    private fun putBe32(buf: ByteArray, off: Int, value: Long) {
        buf[off] = ((value ushr 24) and 0xFFL).toByte()
        buf[off + 1] = ((value ushr 16) and 0xFFL).toByte()
        buf[off + 2] = ((value ushr 8) and 0xFFL).toByte()
        buf[off + 3] = (value and 0xFFL).toByte()
    }

    private fun putPackedEpHeader(buf: ByteArray, off: Int, epStreamType: Int, numCoarse: Int, numFine: Int) {
        val packed = ((epStreamType.toLong() and 0x0FL) shl 34) or
            ((numCoarse.toLong() and 0xFFFFL) shl 18) or
            (numFine.toLong() and 0x3FFFFL)
        for (i in 0 until 6) {
            buf[off + i] = ((packed ushr ((5 - i) * 8)) and 0xFFL).toByte()
        }
    }

    private fun buildSyntheticClpi(numStcSeq: Int = 1): ByteArray {
        val buf = ByteArray(256)
        "HDMV0200".toByteArray(Charsets.US_ASCII).copyInto(buf, 0)
        val seqInfoStart = 40
        val cpiStart = 80
        putBe32(buf, 8, seqInfoStart.toLong())
        putBe32(buf, 16, cpiStart.toLong())

        // SequenceInfo
        putBe32(buf, seqInfoStart, 22L)
        buf[seqInfoStart + 5] = 1 // numAtcSeq
        buf[seqInfoStart + 10] = numStcSeq.toByte()
        val stcStart45k = 0x01A00000L
        val stcEnd45k = 0x01C80000L
        putBe32(buf, seqInfoStart + 18, stcStart45k)
        putBe32(buf, seqInfoStart + 22, stcEnd45k)

        // CPI -> EP_map
        putBe32(buf, cpiStart, 120L)
        buf[cpiStart + 5] = 1 // cpiType = EP_map
        val epMapStart = cpiStart + 6 // 86
        buf[epMapStart + 1] = 2 // 2 stream PID entries

        // Entry 0: DV EL 0x1015 (should be ignored in favor of 0x1011)
        putBe16(buf, epMapStart + 2, 0x1015)
        putPackedEpHeader(buf, epMapStart + 4, epStreamType = 2, numCoarse = 1, numFine = 1)
        putBe32(buf, epMapStart + 10, 26L)

        // Entry 1: primary video 0x1011
        putBe16(buf, epMapStart + 14, 0x1011)
        putPackedEpHeader(buf, epMapStart + 16, epStreamType = 1, numCoarse = 2, numFine = 4)
        val streamRelAddr = 42
        putBe32(buf, epMapStart + 22, streamRelAddr.toLong())

        val streamStart = epMapStart + streamRelAddr // 128
        val fineRelAddr = 4 + 2 * 8 // 20 -> fineBase = 148
        putBe32(buf, streamStart, fineRelAddr.toLong())

        // Coarse 0: ref=0, ptsCoarse=0x69 (LSB=1 must be masked by ~0x01 -> 0x68), noisy lower 17 bits in spn
        putBe32(buf, streamStart + 4, (0L shl 14) or 0x69L)
        putBe32(buf, streamStart + 8, 0x00021234L)
        // Coarse 1: ref=2, ptsCoarse=0x6D (masked -> 0x6C), noisy lower 17 bits in spn
        putBe32(buf, streamStart + 12, (2L shl 14) or 0x6DL)
        putBe32(buf, streamStart + 16, 0x0004ABCDL)

        val fineBase = streamStart + fineRelAddr
        // Fine 0: ptsFine=0x000, spnFine=0x00100
        putBe32(buf, fineBase + 0, (0x000L shl 17) or 0x00100L)
        // Fine 1: ptsFine=0x200, spnFine=0x00800
        putBe32(buf, fineBase + 4, (0x200L shl 17) or 0x00800L)
        // Fine 2: ptsFine=0x100, spnFine=0x00200
        putBe32(buf, fineBase + 8, (0x100L shl 17) or 0x00200L)
        // Fine 3: ptsFine=0x500, spnFine=0x01000
        putBe32(buf, fineBase + 12, (0x500L shl 17) or 0x01000L)
        return buf
    }

    @Test
    fun clpiParserReconstructsCoarseAndFineEntriesAccurately() {
        val raw = buildSyntheticClpi()
        val index = ClpiParser.parse("00075", raw, clipTotalBytes = 100L * 1024L * 1024L)
        assertNotNull(index)
        index!!
        assertEquals("00075", index.clipName)
        assertEquals(0x01A00000L, index.basePts45k)
        assertEquals(ClpiParser.ticks45kToUs(0x00280000L), index.durationUs)
        assertEquals(4, index.size)

        val expectedTimes = longArrayOf(
            ClpiParser.ticks45kToUs(0x000000L),
            ClpiParser.ticks45kToUs(0x020000L),
            ClpiParser.ticks45kToUs(0x110000L),
            ClpiParser.ticks45kToUs(0x150000L)
        )
        val expectedSpns = longArrayOf(
            0x00020100L,
            0x00020800L,
            0x00040200L,
            0x00041000L
        )
        assertArrayEquals(expectedTimes, index.timesUs)
        assertArrayEquals(expectedSpns, index.spns)
    }

    @Test
    fun clpiParserRejectsMultiStcOrCorruptClip() {
        assertNull(ClpiParser.parse("00075", buildSyntheticClpi(numStcSeq = 2), 100L * 1024L * 1024L))
        assertNull(ClpiParser.parse("00075", ByteArray(20), 100L * 1024L * 1024L))
        assertNull(ClpiParser.parse("00075", buildSyntheticClpi().copyOf(100), 100L * 1024L * 1024L))
    }

    @Test
    fun clpiSeekIndexBinaryRoundTripPreservesExactValues() {
        val original = ClpiParser.parse("00075", buildSyntheticClpi(), 100L * 1024L * 1024L)!!
        val encoded = original.encodeBinary()
        val decoded = ClpiSeekIndex.decodeBinary(encoded)
        assertNotNull(decoded)
        decoded!!
        assertEquals(original.clipName, decoded.clipName)
        assertEquals(original.basePts45k, decoded.basePts45k)
        assertEquals(original.durationUs, decoded.durationUs)
        assertArrayEquals(original.timesUs, decoded.timesUs)
        assertArrayEquals(original.spns, decoded.spns)
        assertNull(ClpiSeekIndex.decodeBinary(byteArrayOf(1, 2, 3, 4)))
    }

    @Test
    fun clpiSeekMapReturnsBracketingPacketAlignedOffsets() {
        val index = ClpiParser.parse("00075", buildSyntheticClpi(), 100L * 1024L * 1024L)!!
        val tsTotal = BdavStreamMath.tsTotalSize(100L * 1024L * 1024L)
        val seekMap = ClpiSeekMap(index, tsTotal)
        assertTrue(seekMap.isSeekable)
        assertEquals(index.durationUs, seekMap.durationUs)

        // Exact hit at index 0
        val start = seekMap.getSeekPoints(0L)
        assertEquals(index.spns[0] * 188L, start.first.position)
        assertEquals(start.first, start.second)

        // Exact hit at index 2
        val exact = seekMap.getSeekPoints(index.timesUs[2])
        assertEquals(index.spns[2] * 188L, exact.first.position)
        assertEquals(exact.first, exact.second)

        // Between index 1 and 2 -> bracketing pair
        val midUs = (index.timesUs[1] + index.timesUs[2]) / 2L
        val mid = seekMap.getSeekPoints(midUs)
        assertEquals(index.timesUs[1], mid.first.timeUs)
        assertEquals(index.spns[1] * 188L, mid.first.position)
        assertEquals(index.timesUs[2], mid.second.timeUs)
        assertEquals(index.spns[2] * 188L, mid.second.position)

        // Clamped past end
        val end = seekMap.getSeekPoints(index.durationUs + 5_000_000L)
        assertEquals(index.spns.last() * 188L, end.first.position)
        assertEquals(end.first, end.second)
    }

    @Test
    fun httpRangeSourceStreamsInitialSeekChunkImmediatelyWithout512KiBBuffering() {
        val totalSize = 10L * 1024L * 1024L
        val seekOffset = 1024L * 1024L
        val seekRequestCount = AtomicInteger(0)
        val serverSentFirst16k = CountDownLatch(1)
        val releaseServerRest = CountDownLatch(1)
        val serverRunning = AtomicBoolean(true)
        val serverSocket = ServerSocket(0, 8, InetAddress.getByName("127.0.0.1"))
        val port = serverSocket.localPort

        val serverThread = Thread({
            while (serverRunning.get()) {
                val sock = runCatching { serverSocket.accept() }.getOrNull() ?: break
                Thread({
                    runCatching {
                        sock.use { s ->
                            val reader = BufferedReader(InputStreamReader(s.getInputStream()))
                            val reqLine = reader.readLine() ?: return@use
                            var rangeHeader = ""
                            while (true) {
                                val line = reader.readLine() ?: break
                                if (line.isEmpty()) break
                                if (line.startsWith("Range:", ignoreCase = true)) {
                                    rangeHeader = line.substringAfter(':').trim()
                                }
                            }
                            val out = s.getOutputStream()
                            val match = Regex("""bytes=(\d+)-(\d+)""").matchEntire(rangeHeader)
                            val start = match?.groupValues?.get(1)?.toLong() ?: 0L
                            val end = match?.groupValues?.get(2)?.toLong() ?: (totalSize - 1)
                            val len = end - start + 1L
                            val headers = "HTTP/1.1 206 Partial Content\r\n" +
                                "Content-Range: bytes $start-$end/$totalSize\r\n" +
                                "Content-Length: $len\r\n" +
                                "Accept-Ranges: bytes\r\n" +
                                "Connection: close\r\n\r\n"
                            out.write(headers.toByteArray(Charsets.ISO_8859_1))
                            if (start == 0L && len == 2L) {
                                out.write(byteArrayOf(0x01, 0x02))
                                out.flush()
                            } else if (start >= seekOffset) {
                                seekRequestCount.incrementAndGet()
                                val firstChunk = ByteArray(16 * 1024) { 0x47 }
                                out.write(firstChunk)
                                out.flush()
                                serverSentFirst16k.countDown()
                                // Hold remaining bytes so any 512 KiB / 128 KiB buffering would stall here.
                                releaseServerRest.await(5, TimeUnit.SECONDS)
                                val remaining = (len - firstChunk.size).toInt().coerceAtLeast(0)
                                if (remaining > 0) {
                                    out.write(ByteArray(remaining) { 0x55 })
                                    out.flush()
                                }
                            }
                        }
                    }
                }, "TestRangeConn").apply { isDaemon = true; start() }
            }
        }, "TestRangeServer").apply { isDaemon = true; start() }

        val client = OkHttpClient.Builder()
            .connectTimeout(3, TimeUnit.SECONDS)
            .readTimeout(5, TimeUnit.SECONDS)
            .build()
        val firstBytesArrived = CountDownLatch(1)
        val firstWriteSize = AtomicInteger(0)
        val workerDone = CountDownLatch(1)
        val workerError = AtomicReference<Throwable?>(null)
        val streamResult = AtomicReference<Long>(-1L)

        try {
            val source = HttpRangeSource(client, "http://127.0.0.1:$port/disc.iso")
            val consumer = object : OutputStream() {
                override fun write(b: Int) {
                    write(byteArrayOf(b.toByte()), 0, 1)
                }

                override fun write(b: ByteArray, off: Int, len: Int) {
                    firstWriteSize.compareAndSet(0, len)
                    firstBytesArrived.countDown()
                    // Simulate loopback client socket closing right after reading initial PCR/PTS
                    throw IOException("Simulated downstream socket closed")
                }
            }

            Thread({
                try {
                    streamResult.set(source.streamRange(seekOffset, 2L * 1024L * 1024L, consumer, { true }))
                } catch (t: Throwable) {
                    workerError.set(t)
                } finally {
                    workerDone.countDown()
                }
            }, "TestStreamWorker").apply { isDaemon = true; start() }

            assertTrue("Server should send initial 16 KiB", serverSentFirst16k.await(3, TimeUnit.SECONDS))
            assertTrue(
                "streamRange must flush first bytes immediately before server sends full chunk",
                firstBytesArrived.await(2, TimeUnit.SECONDS)
            )
            assertTrue("First write size should be <= 16 KiB but was ${firstWriteSize.get()}", firstWriteSize.get() in 1..(16 * 1024))
            assertTrue("streamRange should abort cleanly on downstream IOException", workerDone.await(2, TimeUnit.SECONDS))
            assertNull("Downstream IOException should not propagate as upstream error", workerError.get())
            assertEquals(0L, streamResult.get())
            Thread.sleep(200L)
            assertEquals("Downstream close must NOT trigger upstream retries", 1, seekRequestCount.get())
            source.close()
        } finally {
            releaseServerRest.countDown()
            serverRunning.set(false)
            runCatching { serverSocket.close() }
            serverThread.interrupt()
        }
    }

    @Test
    fun isoMetadataDetectionHandlesStrmQueryAndEmbyFields() {
        assertTrue(IsoMagicProbe.detectIsIsoMetadata(path = "https://cdn.example.com/Dune.Part.Two.iso?sign=abc123"))
        assertTrue(IsoMagicProbe.detectIsIsoMetadata(container = "strm", videoType = "Iso"))
        assertTrue(IsoMagicProbe.detectIsIsoMetadata(container = "mpegts", isoType = "BluRay"))
        assertTrue(IsoMagicProbe.detectIsIsoMetadata(container = "strm", name = "Dune.Part.Two.2024.2160p.BluRay.ISO"))
        assertTrue(IsoMagicProbe.detectIsIsoMetadata(container = "iso"))
        assertTrue(IsoMagicProbe.detectIsIsoMetadata(container = "bd-iso,mpegts"))
        assertTrue(IsoMagicProbe.detectIsIsoMetadata(path = "/movies/Movie.BDISO.strm"))

        assertEquals(DiscKind.BD_ISO, IsoMagicProbe.detectDiscKind(path = "/movies/Dune.iso"))
        assertEquals(DiscKind.DVD_ISO, IsoMagicProbe.detectDiscKind(container = "mpegts", isoType = "DVD"))
        assertEquals(DiscKind.DVD_ISO, IsoMagicProbe.detectDiscKind(container = "dvd-iso"))
        assertEquals(DiscKind.BDMV_FOLDER, IsoMagicProbe.detectDiscKind(fallbackPath = "/mnt/bd/BDMV/index.bdmv"))
        assertFalse(IsoMagicProbe.detectIsIsoMetadata(fallbackPath = "/mnt/bd/BDMV/index.bdmv"))
        assertEquals(DiscKind.BDMV_FOLDER, IsoMagicProbe.detectDiscKind(videoType = "BluRay"))
        assertFalse(IsoMagicProbe.detectIsIsoMetadata(videoType = "BluRay"))
        assertEquals(DiscKind.DVD_FOLDER, IsoMagicProbe.detectDiscKind(path = "/mnt/dvd/VIDEO_TS/VIDEO_TS.IFO"))
        assertFalse(IsoMagicProbe.detectIsIsoMetadata(path = "/mnt/dvd/VIDEO_TS/VIDEO_TS.IFO"))
    }

    @Test
    fun isoMetadataDetectionAvoidsFalsePositives() {
        assertFalse(IsoMagicProbe.detectIsIsoMetadata(container = "isom", path = "/movies/Demo.mp4", name = "Demo"))
        assertFalse(IsoMagicProbe.detectIsIsoMetadata(container = "mkv", path = "/movies/Isolation.2021.mkv", name = "Isolation"))
        assertFalse(IsoMagicProbe.detectIsIsoMetadata(container = "mp4", name = "Episode 01"))
        assertFalse(IsoMagicProbe.detectIsIsoMetadata(container = "strm", path = "/movies/Dune.strm", name = "4K HDR"))
        assertFalse(IsoMagicProbe.detectIsIsoMetadata(container = "mkv", path = "/shows/The.Isobar.S01E01.mkv", name = "S01E01"))
        assertFalse(IsoMagicProbe.detectIsIsoMetadata(path = "/movies/xxx.BD-ISO.Remux.mkv", name = "xxx.BD-ISO.Remux.mkv"))
        assertFalse(IsoMagicProbe.detectIsIsoMetadata(path = "/movies/Movie-ISO.mp4", name = "Movie-ISO.mp4"))
        assertFalse(IsoMagicProbe.detectIsIsoMetadata(container = "mkv", name = "BD-ISO Remux"))
        assertFalse(IsoMagicProbe.looksLikeDiscByMetadata(false, "Demo", "https://example.com/demo.mp4", "isom", "/demo.mp4"))
        assertTrue(IsoMagicProbe.isDefinitelyNonDiscContainer(containerHint = "isom"))
        assertFalse(IsoMagicProbe.looksLikeDiscByMetadata(false, "Dune DVD", "/movies/Dune.iso", "dvd-iso", "/movies/Dune.iso"))
    }

    @Test
    fun clpiSeekMapReturnsStartPointBeforeFirstEp() {
        val index = ClpiSeekIndex(
            clipName = "00001",
            basePts45k = 0x01000000L,
            durationUs = 120_000_000L,
            timesUs = longArrayOf(2_000_000L, 4_000_000L, 6_000_000L, 8_000_000L),
            spns = longArrayOf(1000L, 2000L, 3000L, 4000L)
        )
        val seekMap = ClpiSeekMap(index, tsTotalBytes = 10_000L * 188L)

        val atZero = seekMap.getSeekPoints(0L)
        assertEquals(SeekPoint.START, atZero.first)
        assertEquals(SeekPoint.START, atZero.second)

        val beforeFirst = seekMap.getSeekPoints(500_000L)
        assertEquals(SeekPoint.START, beforeFirst.first)
        assertEquals(2_000_000L, beforeFirst.second.timeUs)
        assertEquals(1000L * 188L, beforeFirst.second.position)
    }

    private fun buildSyntheticMpls(items: List<Triple<String, Long, Long>>): ByteArray {
        val plStart = 40
        var itemsBytes = 0
        for (ignored in items) itemsBytes += 2 + 20
        val buf = ByteArray(plStart + 10 + itemsBytes)
        "MPLS0200".toByteArray(Charsets.US_ASCII).copyInto(buf, 0)
        putBe32(buf, 8, plStart.toLong())
        putBe16(buf, plStart + 6, items.size)
        var p = plStart + 10
        for ((clipName, inTicks, outTicks) in items) {
            putBe16(buf, p, 20)
            val body = p + 2
            clipName.toByteArray(Charsets.US_ASCII).copyInto(buf, body)
            "M2TS".toByteArray(Charsets.US_ASCII).copyInto(buf, body + 5)
            // flags(2)@+9, stc_id(1)@+11, IN_time@+12, OUT_time@+16
            putBe16(buf, body + 9, 0x0001)
            buf[body + 11] = 0
            putBe32(buf, body + 12, inTicks)
            putBe32(buf, body + 16, outTicks)
            p = body + 20
        }
        return buf
    }

    @Test
    fun parseMplsPlaylistReadsCorrectInOutOffsetsAndGuardsObfuscatedLists() {
        val singleBytes = buildSyntheticMpls(listOf(Triple("00075", 10_000L, 460_000L)))
        val single = parseMplsPlaylist("00001.mpls", singleBytes, setOf("00075.m2ts"))
        assertNotNull(single)
        assertEquals(450_000L, single!!.durationTicks)
        assertEquals(listOf("00075.m2ts"), single.clips)

        val multiBytes = buildSyntheticMpls(
            listOf(
                Triple("00010", 0L, 90_000L),
                Triple("00011", 45_000L, 180_000L)
            )
        )
        val multi = parseMplsPlaylist("00800.mpls", multiBytes, setOf("00010.m2ts", "00011.m2ts"))
        assertNotNull(multi)
        assertEquals(225_000L, multi!!.durationTicks)
        assertEquals(listOf("00010.m2ts", "00011.m2ts"), multi.clips)

        // Duplicate clip should be rejected (conservative ScreenPass guard)
        val dupBytes = buildSyntheticMpls(
            listOf(
                Triple("00010", 0L, 90_000L),
                Triple("00010", 90_000L, 180_000L)
            )
        )
        assertNull(parseMplsPlaylist("00555.mpls", dupBytes, setOf("00010.m2ts")))

        // Missing clip should be rejected
        assertNull(parseMplsPlaylist("00800.mpls", multiBytes, setOf("00010.m2ts")))

        // Invalid outTime <= inTime should be rejected
        val badRangeBytes = buildSyntheticMpls(listOf(Triple("00075", 100_000L, 90_000L)))
        assertNull(parseMplsPlaylist("00002.mpls", badRangeBytes, setOf("00075.m2ts")))
    }

    @Test
    fun httpRangeSourceCoalescesSmallReadsInto256KiBAlignedBlockCache() {
        val totalSize = 1024L * 1024L
        val nonInitRequests = AtomicInteger(0)
        val serverRunning = AtomicBoolean(true)
        val serverSocket = ServerSocket(0, 8, InetAddress.getByName("127.0.0.1"))
        val port = serverSocket.localPort
        val payload = ByteArray(totalSize.toInt()) { (it * 31 and 0xFF).toByte() }

        val serverThread = Thread({
            while (serverRunning.get()) {
                val sock = runCatching { serverSocket.accept() }.getOrNull() ?: break
                Thread({
                    runCatching {
                        sock.use { s ->
                            val reader = BufferedReader(InputStreamReader(s.getInputStream()))
                            reader.readLine() ?: return@use
                            var rangeHeader = ""
                            while (true) {
                                val line = reader.readLine() ?: break
                                if (line.isEmpty()) break
                                if (line.startsWith("Range:", ignoreCase = true)) {
                                    rangeHeader = line.substringAfter(':').trim()
                                }
                            }
                            val match = Regex("""bytes=(\d+)-(\d+)""").matchEntire(rangeHeader)
                            val start = match?.groupValues?.get(1)?.toLong() ?: 0L
                            val end = match?.groupValues?.get(2)?.toLong() ?: (totalSize - 1)
                            val len = (end - start + 1L).toInt()
                            if (!(start == 0L && len == 2)) {
                                nonInitRequests.incrementAndGet()
                            }
                            val out = s.getOutputStream()
                            val headers = "HTTP/1.1 206 Partial Content\r\n" +
                                "Content-Range: bytes $start-$end/$totalSize\r\n" +
                                "Content-Length: $len\r\n" +
                                "Accept-Ranges: bytes\r\n" +
                                "Connection: close\r\n\r\n"
                            out.write(headers.toByteArray(Charsets.ISO_8859_1))
                            out.write(payload, start.toInt(), len)
                            out.flush()
                        }
                    }
                }, "TestBlockCacheConn").apply { isDaemon = true; start() }
            }
        }, "TestBlockCacheServer").apply { isDaemon = true; start() }

        val client = OkHttpClient.Builder()
            .connectTimeout(3, TimeUnit.SECONDS)
            .readTimeout(5, TimeUnit.SECONDS)
            .build()

        try {
            val source = HttpRangeSource(client, "http://127.0.0.1:$port/udf.iso")
            val r1 = source.readRange(0x8000L, 2048)
            val r2 = source.readRange(0x10000L, 4096)
            val r3 = source.readRange(0x3F000L, 2048)
            assertArrayEquals(payload.copyOfRange(0x8000, 0x8000 + 2048), r1)
            assertArrayEquals(payload.copyOfRange(0x10000, 0x10000 + 4096), r2)
            assertArrayEquals(payload.copyOfRange(0x3F000, 0x3F000 + 2048), r3)
            assertEquals("Three reads inside first 256 KiB should issue only 1 HTTP request", 1, nonInitRequests.get())

            // Cross-block read from 0x3F800 (2 KiB left in block 0) + 2 KiB in block 1
            val rCross = source.readRange(0x3F800L, 4096)
            assertArrayEquals(payload.copyOfRange(0x3F800, 0x3F800 + 4096), rCross)
            assertEquals("Cross-block read should only fetch 1 additional aligned block", 2, nonInitRequests.get())
            source.close()
        } finally {
            serverRunning.set(false)
            runCatching { serverSocket.close() }
            serverThread.interrupt()
        }
    }

    @Test
    fun httpRangeSourceOverlapsStage1PrefetchAfterFirstStage0Write() {
        val totalSize = 4L * 1024L * 1024L
        val streamStart = 1024L * 1024L
        val streamLen = 1024L * 1024L
        val stage1RequestedDuringStage0 = AtomicBoolean(false)
        val stage1Arrived = CountDownLatch(1)
        val releaseStage0 = CountDownLatch(1)
        val serverRunning = AtomicBoolean(true)
        val serverSocket = ServerSocket(0, 8, InetAddress.getByName("127.0.0.1"))
        val port = serverSocket.localPort

        val serverThread = Thread({
            while (serverRunning.get()) {
                val sock = runCatching { serverSocket.accept() }.getOrNull() ?: break
                Thread({
                    runCatching {
                        sock.use { s ->
                            val reader = BufferedReader(InputStreamReader(s.getInputStream()))
                            reader.readLine() ?: return@use
                            var rangeHeader = ""
                            while (true) {
                                val line = reader.readLine() ?: break
                                if (line.isEmpty()) break
                                if (line.startsWith("Range:", ignoreCase = true)) {
                                    rangeHeader = line.substringAfter(':').trim()
                                }
                            }
                            val match = Regex("""bytes=(\d+)-(\d+)""").matchEntire(rangeHeader)
                            val start = match?.groupValues?.get(1)?.toLong() ?: 0L
                            val end = match?.groupValues?.get(2)?.toLong() ?: (totalSize - 1)
                            val len = (end - start + 1L).toInt()
                            val out = s.getOutputStream()
                            val headers = "HTTP/1.1 206 Partial Content\r\n" +
                                "Content-Range: bytes $start-$end/$totalSize\r\n" +
                                "Content-Length: $len\r\n" +
                                "Accept-Ranges: bytes\r\n" +
                                "Connection: close\r\n\r\n"
                            out.write(headers.toByteArray(Charsets.ISO_8859_1))
                            when {
                                start == 0L && len == 2 -> {
                                    out.write(byteArrayOf(0x01, 0x02))
                                    out.flush()
                                }
                                start == streamStart -> {
                                    // Send first 16 KiB, then wait until Stage 1 arrives before sending remaining 112 KiB
                                    out.write(ByteArray(16 * 1024) { 0x11 })
                                    out.flush()
                                    val overlapped = stage1Arrived.await(2, TimeUnit.SECONDS)
                                    stage1RequestedDuringStage0.set(overlapped)
                                    releaseStage0.await(2, TimeUnit.SECONDS)
                                    out.write(ByteArray(len - 16 * 1024) { 0x22 })
                                    out.flush()
                                }
                                start == streamStart + 128L * 1024L -> {
                                    stage1Arrived.countDown()
                                    releaseStage0.countDown()
                                    out.write(ByteArray(len) { 0x33 })
                                    out.flush()
                                }
                                else -> {
                                    out.write(ByteArray(len) { 0x44 })
                                    out.flush()
                                }
                            }
                        }
                    }
                }, "TestOverlapConn").apply { isDaemon = true; start() }
            }
        }, "TestOverlapServer").apply { isDaemon = true; start() }

        val client = OkHttpClient.Builder()
            .connectTimeout(3, TimeUnit.SECONDS)
            .readTimeout(5, TimeUnit.SECONDS)
            .build()

        try {
            val source = HttpRangeSource(client, "http://127.0.0.1:$port/overlap.iso")
            val sink = java.io.ByteArrayOutputStream()
            val wrote = source.streamRange(streamStart, streamLen, sink, { true })
            assertEquals(streamLen, wrote)
            assertEquals(streamLen.toInt(), sink.size())
            assertTrue(
                "Stage 1 prefetch must start in parallel while Stage 0 is still streaming",
                stage1RequestedDuringStage0.get()
            )
            source.close()
        } finally {
            releaseStage0.countDown()
            serverRunning.set(false)
            runCatching { serverSocket.close() }
            serverThread.interrupt()
        }
    }
}
