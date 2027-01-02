package com.prism.player.core.disc

import android.util.Log
import com.prism.player.core.player.BdavStreamMath
import com.prism.player.core.player.PrismDiagLog
import okhttp3.Call
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.SynchronousQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

/**
 * Loopback HTTP 1.1 server exposing a single virtual `/stream.m2ts` file
 * backed directly by the physical UDF ISO byte extents over HTTP Range or local FileChannel.
 * Supports full `Accept-Ranges: bytes` & `206 Partial Content` for instant seeking in libmpv & Media3.
 *
 * v0.12.0：每次新 GET Range 请求都会立刻取消该代以前的所有并发预取 upstream Call 与旧 Socket，
 * 避免拖动进度条时旧流占满带宽导致长时间卡顿/dur=0.0s。
 */
class LocalIsoHttpProxy(
    private val source: RandomAccessSource,
    private val entry: DiscStreamEntry
) {
    private val running = AtomicBoolean(false)
    private var serverSocket: ServerSocket? = null
    private var acceptThread: Thread? = null
    private val workerSeq = AtomicInteger(1)
    private val executor = ThreadPoolExecutor(
        2,
        12,
        30L,
        TimeUnit.SECONDS,
        SynchronousQueue(),
        { r -> Thread(r, "PrismIsoProxy-${workerSeq.getAndIncrement()}").apply { isDaemon = true } },
        ThreadPoolExecutor.AbortPolicy()
    ).apply { allowCoreThreadTimeOut(true) }

    val isAlive: Boolean
        get() = running.get() && serverSocket?.isClosed == false

    private val activeGetGen = AtomicLong(0L)
    private val activeSockets = ConcurrentHashMap<Long, Socket>()
    private val activeCalls = ConcurrentHashMap<Long, CopyOnWriteArrayList<Call>>()
    private val probeCacheLock = Any()
    @Volatile
    private var headCache: ByteArray? = null
    @Volatile
    private var tailCache: ByteArray? = null
    @Volatile
    private var tailCacheStart: Long = Long.MAX_VALUE

    var port: Int = 0
        private set

    @Volatile
    var supportsTsStream: Boolean = false
        private set

    val clpiSeekIndex: ClpiSeekIndex?
        get() = entry.clpiSeekIndex

    val clipCount: Int
        get() = entry.clipCount

    val streamUrl: String
        get() = "http://127.0.0.1:$port/stream.m2ts"

    val tsStreamUrl: String
        get() = "http://127.0.0.1:$port/stream.ts"

    fun start(): String {
        if (running.getAndSet(true)) return streamUrl
        val firstExt = entry.extents.firstOrNull()
        if (firstExt != null && firstExt.length > 0L) {
            val headLen = minOf(PROBE_CACHE_SIZE.toLong(), firstExt.length).toInt()
            val headBytes = runCatching { source.readRange(firstExt.isoOffset, headLen) }.getOrNull()
            if (headBytes != null && headBytes.isNotEmpty()) {
                supportsTsStream = headBytes.size >= 197 && BdavStreamMath.isBdav192Header(headBytes)
                synchronized(probeCacheLock) {
                    headCache = headBytes
                }
            }
        }
        val ss = ServerSocket(0, 16, InetAddress.getByName("127.0.0.1"))
        serverSocket = ss
        port = ss.localPort
        acceptThread = Thread({
            while (running.get()) {
                val client = runCatching { ss.accept() }.getOrNull() ?: break
                runCatching {
                    executor.execute { handleClient(client) }
                }.onFailure {
                    runCatching { client.close() }
                }
            }
        }, "PrismIsoAccept-$port").apply {
            isDaemon = true
            start()
        }
        Log.i("PrismHUD", "[ISO-BRIDGE] 本地虚拟流服务启动: $streamUrl (${entry.name}, bdav192=$supportsTsStream)")
        PrismDiagLog.log("ISO", "start url=$streamUrl name=${entry.name} total=${entry.totalSize} bdav192=$supportsTsStream")
        return streamUrl
    }

    private fun abortOlderRequests(currentGen: Long) {
        activeCalls.entries.removeIf { (gen, list) ->
            if (gen < currentGen) {
                list.forEach { call -> runCatching { call.cancel() } }
                list.clear()
                true
            } else false
        }
        activeSockets.entries.removeIf { (gen, sock) ->
            if (gen < currentGen) {
                runCatching { sock.close() }
                true
            } else false
        }
    }

    private val singleRange = Regex("""bytes=([0-9]*)-([0-9]*)""", RegexOption.IGNORE_CASE)

    private fun requestedRange(header: String?, total: Long): LongRange? {
        if (total <= 0) return null
        if (header == null) return 0L until total
        val (left, right) = singleRange.matchEntire(header)?.destructured ?: return null
        if (left.isEmpty()) {
            val suffix = right.toLongOrNull()?.takeIf { it > 0 } ?: return null
            return (total - suffix).coerceAtLeast(0L) until total
        }
        val start = left.toLongOrNull() ?: return null
        val end = if (right.isEmpty()) total - 1 else right.toLongOrNull() ?: return null
        if (start >= total || end < start) return null
        return start..minOf(end, total - 1)
    }

    private fun handleClient(socket: Socket) {
        var myGen = -1L
        var logPath = "/stream.m2ts"
        var logRange: String? = null
        try {
            socket.use { sock ->
                sock.soTimeout = 15000
                val reader = BufferedReader(InputStreamReader(sock.getInputStream()))
                val requestLine = reader.readLine() ?: return
                val parts = requestLine.split(" ")
                val method = parts.getOrNull(0)?.uppercase() ?: "GET"
                val reqPath = parts.getOrNull(1)?.substringBefore('?') ?: "/stream.m2ts"
                logPath = reqPath
                val serveStrippedTs = reqPath.endsWith("/stream.ts", ignoreCase = true) && supportsTsStream

                var rangeHeader: String? = null
                while (true) {
                    val line = reader.readLine() ?: break
                    if (line.isEmpty()) break
                    if (line.startsWith("Range:", ignoreCase = true)) {
                        rangeHeader = line.substringAfter(':').trim()
                    }
                }
                logRange = rangeHeader

                val total = if (serveStrippedTs) BdavStreamMath.tsTotalSize(entry.totalSize) else entry.totalSize
                val range = requestedRange(rangeHeader, total)
                if (range == null) {
                    val error = "HTTP/1.1 416 Range Not Satisfiable\r\n" +
                        "Content-Range: bytes */$total\r\nContent-Length: 0\r\nConnection: close\r\n\r\n"
                    sock.getOutputStream().write(error.toByteArray(Charsets.US_ASCII))
                    return
                }
                val start = range.first
                val end = range.last
                val isPartial = rangeHeader != null

                // 新 GET Range 请求到达时，立刻中止旧的废弃流读取（HEAD 不打断正在播放的 GET）
                if (method == "GET") {
                    myGen = activeGetGen.incrementAndGet()
                    activeSockets[myGen] = sock
                    abortOlderRequests(myGen)
                }

                val contentLen = (end - start + 1L).coerceAtLeast(0L)
                val out: OutputStream = sock.getOutputStream()
                val header = buildString {
                    if (isPartial) {
                        append("HTTP/1.1 206 Partial Content\r\n")
                        append("Content-Range: bytes $start-$end/$total\r\n")
                    } else {
                        append("HTTP/1.1 200 OK\r\n")
                    }
                    append("Content-Type: video/mp2t\r\n")
                    append("Accept-Ranges: bytes\r\n")
                    append("Content-Length: $contentLen\r\n")
                    append("Connection: close\r\n\r\n")
                }
                out.write(header.toByteArray(Charsets.ISO_8859_1))
                out.flush()

                if (method == "HEAD" || contentLen <= 0L) return

                if (serveStrippedTs) {
                    val mapping = BdavStreamMath.mapTsRangeToM2ts(start, end)
                    val tsOut = BdavToTsOutputStream(out, mapping)
                    streamVirtualRange(myGen, mapping.m2tsStart, mapping.m2tsLength, tsOut)
                    tsOut.flush()
                } else {
                    streamVirtualRange(myGen, start, contentLen, out)
                    out.flush()
                }
            }
        } catch (t: Throwable) {
            val isStillActive = running.get() && (myGen < 0L || activeGetGen.get() == myGen)
            if (isStillActive && t !is java.net.SocketException) {
                val msg = "[ISO-BRIDGE] stream error path=$logPath range=$logRange: ${t.javaClass.simpleName}: ${t.message}"
                Log.w("PrismHUD", msg)
                PrismDiagLog.log("ISO", msg)
            }
        } finally {
            if (myGen >= 0L) {
                activeCalls.remove(myGen)?.forEach { runCatching { it.cancel() } }
                activeSockets.remove(myGen)
            }
        }
    }

    private fun streamVirtualRange(gen: Long, virtualStart: Long, length: Long, out: OutputStream) {
        var remaining = length
        var vOffset = virtualStart
        val keepAlive = { running.get() && (gen < 0L || activeGetGen.get() == gen) }

        val hc = headCache
        if (hc != null && vOffset < hc.size.toLong()) {
            val rel = vOffset.toInt()
            val n = minOf(remaining, (hc.size - rel).toLong()).toInt()
            if (n > 0) {
                out.write(hc, rel, n)
                out.flush()
                vOffset += n
                remaining -= n
                if (remaining <= 0L || !keepAlive()) return
            }
        }
        val tc = tailCache
        val tcStart = tailCacheStart
        if (tc != null && vOffset >= tcStart) {
            val rel = (vOffset - tcStart).toInt()
            if (rel >= 0 && rel < tc.size) {
                val n = minOf(remaining, (tc.size - rel).toLong()).toInt()
                out.write(tc, rel, n)
                out.flush()
                vOffset += n
                remaining -= n
                if (remaining <= 0L || !keepAlive()) return
            }
        }

        val captureHead = vOffset == 0L && headCache == null
        val tailThreshold = (entry.totalSize - PROBE_CACHE_SIZE.toLong()).coerceAtLeast(0L)
        val captureTail = !captureHead && vOffset >= tailThreshold && tailCache == null
        val captureStart = vOffset
        val teeOut = when {
            captureHead -> TeeCaptureOutputStream(out, PROBE_CACHE_SIZE)
            captureTail -> TeeCaptureOutputStream(out, PROBE_CACHE_SIZE)
            else -> null
        }
        val sink: OutputStream = teeOut ?: out
        val totalRequested = remaining
        var extBase = 0L

        for (ext in entry.extents) {
            val extEnd = extBase + ext.length
            if (vOffset >= extEnd) {
                extBase = extEnd
                continue
            }
            val inExtOff = vOffset - extBase
            val isoPos = ext.isoOffset + inExtOff
            val toStream = minOf(ext.length - inExtOff, remaining)

            if (toStream > 0L && keepAlive()) {
                val streamed = source.streamRange(
                    offset = isoPos,
                    length = toStream,
                    out = sink,
                    isRunning = keepAlive,
                    onCallCreated = { call ->
                        if (gen >= 0L) {
                            val list = activeCalls.computeIfAbsent(gen) { CopyOnWriteArrayList() }
                            list.add(call)
                            if (!keepAlive()) {
                                runCatching { call.cancel() }
                            }
                        }
                    }
                )
                if (streamed <= 0L) break
                vOffset += streamed
                remaining -= streamed
                if (streamed < toStream) break
            }
            if (remaining <= 0L || !keepAlive()) break
            extBase = extEnd
        }

        if (teeOut != null) {
            val bytes = teeOut.capturedBytes()
            if (bytes.isNotEmpty()) {
                synchronized(probeCacheLock) {
                    if (captureHead && headCache == null &&
                        (bytes.size >= PROBE_CACHE_SIZE || vOffset >= entry.totalSize)
                    ) {
                        headCache = bytes
                    } else if (captureTail && tailCache == null && bytes.isNotEmpty()) {
                        tailCache = bytes
                        tailCacheStart = captureStart
                    }
                }
            }
        }
    }

    fun stop() {
        if (!running.getAndSet(false)) return
        synchronized(probeCacheLock) {
            headCache = null
            tailCache = null
            tailCacheStart = Long.MAX_VALUE
        }
        activeCalls.values.forEach { list -> list.forEach { runCatching { it.cancel() } } }
        activeCalls.clear()
        activeSockets.values.forEach { runCatching { it.close() } }
        activeSockets.clear()
        runCatching { serverSocket?.close() }
        serverSocket = null
        runCatching { acceptThread?.interrupt() }
        acceptThread = null
        runCatching { source.close() }
        runCatching { executor.shutdownNow() }
    }

    private class TeeCaptureOutputStream(
        private val target: OutputStream,
        private val maxBytes: Int
    ) : OutputStream() {
        private val cap = java.io.ByteArrayOutputStream(minOf(maxBytes, 64 * 1024))
        private val oneByte = ByteArray(1)

        override fun write(b: Int) {
            oneByte[0] = b.toByte()
            write(oneByte, 0, 1)
        }

        override fun write(b: ByteArray, off: Int, len: Int) {
            if (len <= 0) return
            target.write(b, off, len)
            val rem = maxBytes - cap.size()
            if (rem > 0) {
                cap.write(b, off, minOf(rem, len))
            }
        }

        override fun flush() {
            target.flush()
        }

        fun capturedBytes(): ByteArray = cap.toByteArray()
    }

    companion object {
        private const val PROBE_CACHE_SIZE = 512 * 1024
    }

    private class BdavToTsOutputStream(
        private val target: OutputStream,
        mapping: BdavStreamMath.BdavRangeMapping
    ) : OutputStream() {
        private val transform = BdavStreamMath.BdavStripTransform(mapping)
        private val buf = ByteArray(32 * 1024)
        private var bufPos = 0
        private val oneByte = ByteArray(1)

        override fun write(b: Int) {
            oneByte[0] = b.toByte()
            write(oneByte, 0, 1)
        }

        override fun write(b: ByteArray, off: Int, len: Int) {
            if (len <= 0) return
            transform.process(b, off, len) { src, sOff, sLen ->
                var cur = sOff
                var rem = sLen
                while (rem > 0) {
                    val space = buf.size - bufPos
                    val copy = minOf(space, rem)
                    System.arraycopy(src, cur, buf, bufPos, copy)
                    bufPos += copy
                    cur += copy
                    rem -= copy
                    if (bufPos == buf.size) {
                        target.write(buf, 0, bufPos)
                        bufPos = 0
                    }
                }
            }
        }

        override fun flush() {
            if (bufPos > 0) {
                target.write(buf, 0, bufPos)
                bufPos = 0
            }
            target.flush()
        }
    }
}
