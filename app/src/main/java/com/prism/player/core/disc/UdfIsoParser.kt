package com.prism.player.core.disc

import android.content.Context
import android.os.ParcelFileDescriptor
import android.util.Log
import com.prism.player.core.network.EntryOriginTag
import com.prism.player.core.network.PRISM_CORE_USER_AGENT
import com.prism.player.core.network.RefreshResult
import com.prism.player.core.network.SignedUrlSession
import com.prism.player.core.network.sameOrigin
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.Closeable
import java.io.FileInputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.ArrayDeque
import java.util.Locale
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.CompletableFuture
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

data class ByteExtent(
    val isoOffset: Long,
    val length: Long
)

data class DiscStreamEntry(
    val name: String,
    val totalSize: Long,
    val extents: List<ByteExtent>,
    val clpiSeekIndex: ClpiSeekIndex? = null,
    val clpiChecked: Boolean = false,
    val clipCount: Int = 1
)

interface RandomAccessSource : Closeable {
    val totalSize: Long
    fun readRange(offset: Long, length: Int): ByteArray
    fun streamRange(
        offset: Long,
        length: Long,
        out: OutputStream,
        isRunning: () -> Boolean,
        onCallCreated: ((Call) -> Unit)? = null
    ): Long
}

class HttpRangeSource(
    private val client: OkHttpClient,
    initialUrl: String,
    private val headers: Map<String, String> = emptyMap(),
    private val nowProvider: () -> Long = { System.currentTimeMillis() }
) : RandomAccessSource {

    private val entryUrl: String = initialUrl
    private val urlSession: SignedUrlSession
    private val streamStageLock = Any()

    @Volatile
    private var lastStreamEndOffset: Long = -1L

    @Volatile
    private var contiguousWritten: Long = 0L

    val resolvedUrl: String
        get() = urlSession.currentUrl

    override var totalSize: Long = -1L
        private set

    private val sectorCache = LinkedHashMap<Long, ByteArray>(64, 0.75f, true)

    private val rangePattern = Regex("""bytes\s+(\d+)-(\d+)/(\d+)""", RegexOption.IGNORE_CASE)

    private fun request(url: String, start: Long, end: Long) = Request.Builder().url(url).apply {
        tag(EntryOriginTag::class.java, EntryOriginTag(entryUrl))
        val isEntryOrigin = sameOrigin(url, entryUrl)
        var hasUa = false
        headers.forEach { (k, v) ->
            if (v.isBlank()) return@forEach
            if (k.equals("Authorization", ignoreCase = true) && !isEntryOrigin) return@forEach
            if (k.equals("User-Agent", ignoreCase = true)) hasUa = true
            header(k, v)
        }
        if (!hasUa) {
            header("User-Agent", PRISM_CORE_USER_AGENT)
        }
        header("Accept-Encoding", "identity")
        header("Range", "bytes=$start-$end")
    }.build()

    private fun okhttp3.Response.validateRange(start: Long, end: Long): Long {
        val parts = rangePattern.matchEntire(header("Content-Range").orEmpty().trim())?.groupValues
        val size = parts?.get(3)?.toLongOrNull() ?: -1L
        val length = body?.contentLength() ?: -1L
        if (code != 206 || parts == null || parts[1].toLongOrNull() != start ||
            parts[2].toLongOrNull() != end || size <= end || (totalSize > 0 && size != totalSize) ||
            (length >= 0 && length != end - start + 1) ||
            !header("Content-Encoding").orEmpty().ifEmpty { "identity" }.equals("identity", true)
        ) throw java.net.ProtocolException("Invalid HTTP $code range for bytes=$start-$end")
        return size
    }

    init {
        val initialResolved: String
        val initialEtag: String?
        client.newCall(request(initialUrl, 0, 1)).execute().use { resp ->
            totalSize = resp.validateRange(0, 1)
            initialResolved = resp.request.url.toString()
            initialEtag = resp.header("ETag")
            val head2 = resp.body!!.source().readByteArray(2L)
            com.prism.player.core.player.PrismNetworkMeter.recordRemoteBytes(head2.size.toLong())
        }
        urlSession = SignedUrlSession(
            client = client,
            entryUrl = entryUrl,
            initialResolvedUrl = initialResolved,
            headers = headers,
            requireStrictRangeProbe = true,
            expectedInitialSize = totalSize,
            nowProvider = nowProvider
        )
        urlSession.recordObservedIdentity(totalSize, initialEtag)
    }

    override fun readRange(offset: Long, length: Int): ByteArray {
        require(offset >= 0)
        if (length <= 0 || offset >= totalSize) return ByteArray(0)
        val count = minOf(length.toLong(), totalSize - offset).toInt()
        // Coalesce small metadata reads (<= 64 KiB) via 256 KiB aligned block cache for fast cold UDF traversal
        if (count <= 65536) {
            val out = ByteArray(count)
            var written = 0
            while (written < count) {
                val curOffset = offset + written
                val blockStart = (curOffset / METADATA_BLOCK_SIZE.toLong()) * METADATA_BLOCK_SIZE.toLong()
                val block = readAlignedBlock(blockStart)
                val inBlockOff = (curOffset - blockStart).toInt()
                if (inBlockOff >= block.size) break
                val copyLen = minOf(count - written, block.size - inBlockOff)
                System.arraycopy(block, inBlockOff, out, written, copyLen)
                written += copyLen
            }
            return if (written == count) out else out.copyOf(written)
        }
        return fetchExactRange(offset, count.toLong())
    }

    private fun readAlignedBlock(blockStart: Long): ByteArray {
        synchronized(sectorCache) {
            sectorCache[blockStart]?.let { return it }
        }
        val blockLen = minOf(METADATA_BLOCK_SIZE.toLong(), totalSize - blockStart)
        val fetched = fetchExactRange(blockStart, blockLen)
        if (fetched.isNotEmpty()) {
            synchronized(sectorCache) {
                while (sectorCache.size >= MAX_METADATA_BLOCKS) {
                    val firstKey = sectorCache.keys.firstOrNull() ?: break
                    sectorCache.remove(firstKey)
                }
                sectorCache[blockStart] = fetched
            }
        }
        return fetched
    }

    private fun fetchExactRange(offset: Long, count: Long): ByteArray {
        val end = offset + (count - 1)
        var renewed = false
        while (true) {
            val activeUrl = urlSession.getActiveUrl(proactiveRefresh = !renewed)
            var retryAfterRenew = false
            var failedCode = 0
            val data = client.newCall(request(activeUrl, offset, end)).execute().use { resp ->
                if (resp.code == 401 || resp.code == 403 || resp.code == 410) {
                    failedCode = resp.code
                    retryAfterRenew = !renewed
                    null
                } else {
                    resp.validateRange(offset, end)
                    urlSession.recordObservedIdentity(totalSize, resp.header("ETag"))
                    val buf = resp.body!!.source().readByteArray(count)
                    com.prism.player.core.player.PrismNetworkMeter.recordRemoteBytes(buf.size.toLong())
                    buf
                }
            }
            if (retryAfterRenew) {
                when (val r = urlSession.refreshOnAuthFailure(activeUrl, failedCode)) {
                    is RefreshResult.Refreshed -> {
                        renewed = true
                        continue
                    }
                    is RefreshResult.IdentityMismatch -> throw java.net.ProtocolException(r.message)
                    is RefreshResult.OriginAuthFailure -> throw java.net.ProtocolException("HTTP_AUTH_FAILED: ${r.message}")
                    is RefreshResult.Exhausted -> throw java.net.ProtocolException("CDN_EXPIRED: ${r.message}")
                    RefreshResult.Cancelled -> throw java.io.InterruptedIOException("Range read cancelled")
                    is RefreshResult.Failed -> throw java.net.ProtocolException("CDN_EXPIRED: ${r.message}")
                }
            }
            return data ?: throw java.net.ProtocolException("HTTP range auth/expiry error ($failedCode) at $offset-$end")
        }
    }

    override fun streamRange(
        offset: Long,
        length: Long,
        out: OutputStream,
        isRunning: () -> Boolean,
        onCallCreated: ((Call) -> Unit)?
    ): Long {
        if (length <= 0L) return 0L
        require(offset >= 0)
        if (offset >= totalSize) return 0L
        val actualLength = minOf(length, totalSize - offset)
        val maxEnd = offset + (actualLength - 1)

        // Reset progressive prefetch stage on any non-contiguous Seek.
        val baseContiguous = synchronized(streamStageLock) {
            if (offset != lastStreamEndOffset) {
                contiguousWritten = 0L
            }
            contiguousWritten
        }

        if (actualLength <= 512L * 1024L) {
            val wrote = streamChunkDirectlyWithRetry(offset, maxEnd, out, isRunning) {
                onCallCreated?.invoke(it)
            }
            if (wrote > 0L) {
                synchronized(streamStageLock) {
                    lastStreamEndOffset = offset + wrote
                    contiguousWritten = (baseContiguous + wrote).coerceAtMost(8L * 1024L * 1024L)
                }
            }
            return wrote
        }

        // Strict progressive prefetch driven ONLY by actual contiguous bytes written to the player:
        // Stage 0 (non-contiguous seek, first 128 KiB): direct streaming, zero 512 KiB buffering
        // Stage 1 (< 512 KiB written): 512 KiB chunks, max 1 in-flight (queued + active/writing)
        // Stage 2 (512 KiB ..< 4 MiB written): 2 MiB chunks, max 2 in-flight
        // Stage 3 (>= 4 MiB written): 4 MiB chunks, max 3 in-flight
        val stage1Chunk = 512L * 1024L
        val stage2Chunk = 2L * 1024L * 1024L
        val stage3Chunk = 4L * 1024L * 1024L
        var nextFetchOffset = offset
        var writtenTotal = 0L
        val inFlight = ArrayDeque<Pair<Long, CompletableFuture<ByteArray>>>()
        val callsForThisStream = mutableListOf<Call>()
        val writeSlice = 64 * 1024

        fun enqueueNext(activeExtra: Int) {
            val effectiveWritten = baseContiguous + writtenTotal
            val maxConcurrent = when {
                effectiveWritten >= 4L * 1024L * 1024L -> 3
                effectiveWritten >= 512L * 1024L -> 2
                else -> 1
            }
            val cSize = when {
                effectiveWritten >= 4L * 1024L * 1024L -> stage3Chunk
                effectiveWritten >= 512L * 1024L -> stage2Chunk
                else -> stage1Chunk
            }
            while ((inFlight.size + activeExtra) < maxConcurrent && nextFetchOffset <= maxEnd && isRunning()) {
                val cStart = nextFetchOffset
                val cEnd = minOf(cStart + cSize - 1L, maxEnd)
                val cLen = cEnd - cStart + 1L
                nextFetchOffset = cEnd + 1L

                val future = CompletableFuture<ByteArray>()
                val runnable = Runnable {
                    try {
                        if (!isRunning()) {
                            future.complete(ByteArray(0))
                            return@Runnable
                        }
                        val data = fetchChunkWithRetry(cStart, cEnd, isRunning) { call ->
                            synchronized(callsForThisStream) { callsForThisStream.add(call) }
                            onCallCreated?.invoke(call)
                        }
                        future.complete(data)
                    } catch (e: Throwable) {
                        future.completeExceptionally(e)
                    } finally {
                        if (!future.isDone) future.complete(ByteArray(0))
                    }
                }
                try {
                    prefetchExecutor.execute(runnable)
                    inFlight.addLast(cLen to future)
                } catch (_: RejectedExecutionException) {
                    if (inFlight.isNotEmpty() || activeExtra > 0) {
                        // Speculative prefetch while writer already has work: roll back cleanly,
                        // never hijack the writer thread and never leave an orphan waiting Future.
                        nextFetchOffset = cStart
                        break
                    }
                    // Mandatory current chunk when pool is saturated: execute only this single chunk.
                    if (!isRunning()) {
                        future.complete(ByteArray(0))
                        break
                    }
                    try {
                        val data = fetchChunkWithRetry(cStart, cEnd, isRunning) { call ->
                            synchronized(callsForThisStream) { callsForThisStream.add(call) }
                            onCallCreated?.invoke(call)
                        }
                        future.complete(data)
                    } catch (e: Throwable) {
                        future.completeExceptionally(e)
                    } finally {
                        if (!future.isDone) future.complete(ByteArray(0))
                    }
                    inFlight.addLast(cLen to future)
                }
            }
        }

        try {
            if (baseContiguous == 0L) {
                val firstLen = minOf(actualLength, 128L * 1024L)
                val firstEnd = offset + firstLen - 1L
                nextFetchOffset = offset + firstLen
                val firstWrote = streamChunkDirectlyWithRetry(
                    start = offset,
                    end = firstEnd,
                    out = out,
                    isRunning = isRunning,
                    onFirstBytesWritten = {
                        // Start Stage 1 prefetch in parallel only AFTER first 16 KiB reached downstream,
                        // so aborted seek probes never trigger a wasted upstream request.
                        if (nextFetchOffset <= maxEnd && isRunning()) {
                            enqueueNext(activeExtra = 0)
                        }
                    },
                    onCallCreated = { call ->
                        synchronized(callsForThisStream) { callsForThisStream.add(call) }
                        onCallCreated?.invoke(call)
                    }
                )
                writtenTotal += firstWrote
                if (firstWrote < firstLen || !isRunning()) {
                    synchronized(streamStageLock) {
                        lastStreamEndOffset = offset + writtenTotal
                        contiguousWritten = (baseContiguous + writtenTotal).coerceAtMost(8L * 1024L * 1024L)
                    }
                    return writtenTotal
                }
                nextFetchOffset = maxOf(nextFetchOffset, offset + firstWrote)
            }
            enqueueNext(activeExtra = 0)
            while (inFlight.isNotEmpty() && isRunning()) {
                val (expectedLen, future) = inFlight.removeFirst()
                // activeExtra=1 accounts for the popped chunk currently being awaited/written.
                enqueueNext(activeExtra = 1)
                val data = future.get()
                if (data.isEmpty() || !isRunning()) break
                var pos = 0
                while (pos < data.size && isRunning()) {
                    val toWrite = minOf(writeSlice, data.size - pos)
                    out.write(data, pos, toWrite)
                    pos += toWrite
                    writtenTotal += toWrite
                }
                enqueueNext(activeExtra = 0)
                if (data.size.toLong() < expectedLen) break
            }
            synchronized(streamStageLock) {
                lastStreamEndOffset = offset + writtenTotal
                contiguousWritten = (baseContiguous + writtenTotal).coerceAtMost(8L * 1024L * 1024L)
            }
            return writtenTotal
        } catch (e: Exception) {
            if (!isRunning()) return writtenTotal
            throw e
        } finally {
            synchronized(callsForThisStream) {
                callsForThisStream.forEach { call -> runCatching { call.cancel() } }
                callsForThisStream.clear()
            }
            while (inFlight.isNotEmpty()) {
                inFlight.removeFirst().second.cancel(true)
            }
        }
    }

    private fun streamChunkDirectlyWithRetry(
        start: Long,
        end: Long,
        out: OutputStream,
        isRunning: () -> Boolean,
        onFirstBytesWritten: (() -> Unit)? = null,
        onCallCreated: (Call) -> Unit
    ): Long {
        val expected = end - start + 1L
        val buf = ByteArray(16 * 1024)
        var written = 0L
        var retries = 0
        var renewed = false
        var notifiedFirst = false
        while (written < expected && isRunning()) {
            var activeCall: Call? = null
            var downstreamFailed = false
            val activeUrl = urlSession.getActiveUrl(proactiveRefresh = !renewed)
            try {
                val attemptOffset = start + written
                val call = client.newCall(request(activeUrl, attemptOffset, end))
                activeCall = call
                onCallCreated(call)
                if (!isRunning()) {
                    call.cancel()
                    return written
                }
                var authFailureCode = 0
                var failedFinalUrl = activeUrl
                call.execute().use { resp ->
                    if (resp.code == 401 || resp.code == 403 || resp.code == 410) {
                        authFailureCode = resp.code
                        failedFinalUrl = resp.request.url.toString()
                        return@use
                    }
                    if (resp.code == 429 || resp.code == 503) {
                        if (retries < 4) {
                            retries++
                            if (isRunning()) Thread.sleep(200L * retries)
                            return@use
                        }
                    }
                    resp.validateRange(attemptOffset, end)
                    urlSession.recordObservedIdentity(totalSize, resp.header("ETag"))
                    val stream = resp.body!!.byteStream()
                    while (written < expected && isRunning()) {
                        val toRead = minOf(buf.size.toLong(), expected - written).toInt()
                        val n = stream.read(buf, 0, toRead)
                        if (n <= 0) throw java.io.EOFException("Incomplete range at ${start + written}")
                        com.prism.player.core.player.PrismNetworkMeter.recordRemoteBytes(n.toLong())
                        try {
                            out.write(buf, 0, n)
                            out.flush()
                        } catch (e: java.io.IOException) {
                            downstreamFailed = true
                            throw e
                        }
                        if (!notifiedFirst) {
                            notifiedFirst = true
                            onFirstBytesWritten?.invoke()
                        }
                        written += n
                    }
                }
                if (authFailureCode != 0) {
                    if (renewed) {
                        throw java.net.ProtocolException("CDN_EXPIRED: HTTP $authFailureCode persisted after refresh at $attemptOffset-$end")
                    }
                    when (val r = urlSession.refreshOnAuthFailure(failedFinalUrl, authFailureCode)) {
                        is RefreshResult.Refreshed -> {
                            renewed = true
                            continue
                        }
                        is RefreshResult.IdentityMismatch -> throw java.net.ProtocolException("IDENTITY_MISMATCH: ${r.message}")
                        is RefreshResult.OriginAuthFailure -> throw java.net.ProtocolException("HTTP_AUTH_FAILED: ${r.message}")
                        is RefreshResult.Exhausted -> throw java.net.ProtocolException("CDN_EXPIRED: ${r.message}")
                        RefreshResult.Cancelled -> return written
                        is RefreshResult.Failed -> throw java.net.ProtocolException("CDN_EXPIRED: ${r.message}")
                    }
                }
            } catch (e: Exception) {
                activeCall?.cancel()
                if (downstreamFailed || !isRunning()) return written
                if ((e is java.net.SocketException || e is java.io.InterruptedIOException ||
                        e is java.io.EOFException) && retries < 4) {
                    retries++
                    if (isRunning()) runCatching { Thread.sleep(200L * retries) }
                    continue
                }
                throw e
            }
        }
        return written
    }

    private fun fetchChunkWithRetry(
        start: Long,
        end: Long,
        isRunning: () -> Boolean,
        onCallCreated: (Call) -> Unit
    ): ByteArray {
        val expected = (end - start + 1L).toInt()
        val out = ByteArray(expected)
        var filled = 0
        var retries = 0
        var renewed = false
        while (filled < expected && isRunning()) {
            var activeCall: Call? = null
            val activeUrl = urlSession.getActiveUrl(proactiveRefresh = !renewed)
            try {
                // A read can throw after earlier bytes have already been copied.
                val attemptOffset = start + filled
                val call = client.newCall(request(activeUrl, attemptOffset, end))
                activeCall = call
                onCallCreated(call)
                if (!isRunning()) {
                    call.cancel()
                    return if (filled > 0) out.copyOf(filled) else ByteArray(0)
                }
                var authFailureCode = 0
                var failedFinalUrl = activeUrl
                call.execute().use { resp ->
                    if (resp.code == 401 || resp.code == 403 || resp.code == 410) {
                        authFailureCode = resp.code
                        failedFinalUrl = resp.request.url.toString()
                        return@use
                    }
                    if (resp.code == 429 || resp.code == 503) {
                        if (retries < 4) {
                            retries++
                            if (isRunning()) Thread.sleep(200L * retries)
                            return@use
                        }
                    }
                    resp.validateRange(attemptOffset, end)
                    urlSession.recordObservedIdentity(totalSize, resp.header("ETag"))
                    val stream = resp.body!!.byteStream()
                    while (filled < expected && isRunning()) {
                        val n = stream.read(out, filled, expected - filled)
                        if (n <= 0) throw java.io.EOFException("Incomplete range at ${start + filled}")
                        com.prism.player.core.player.PrismNetworkMeter.recordRemoteBytes(n.toLong())
                        filled += n
                    }
                }
                if (authFailureCode != 0) {
                    if (renewed) {
                        throw java.net.ProtocolException("CDN_EXPIRED: HTTP $authFailureCode persisted after refresh at $attemptOffset-$end")
                    }
                    when (val r = urlSession.refreshOnAuthFailure(failedFinalUrl, authFailureCode)) {
                        is RefreshResult.Refreshed -> {
                            renewed = true
                            continue
                        }
                        is RefreshResult.IdentityMismatch -> throw java.net.ProtocolException("IDENTITY_MISMATCH: ${r.message}")
                        is RefreshResult.OriginAuthFailure -> throw java.net.ProtocolException("HTTP_AUTH_FAILED: ${r.message}")
                        is RefreshResult.Exhausted -> throw java.net.ProtocolException("CDN_EXPIRED: ${r.message}")
                        RefreshResult.Cancelled -> return ByteArray(0)
                        is RefreshResult.Failed -> throw java.net.ProtocolException("CDN_EXPIRED: ${r.message}")
                    }
                }
            } catch (e: Exception) {
                activeCall?.cancel()
                if (!isRunning()) return ByteArray(0)
                if ((e is java.net.SocketException || e is java.io.InterruptedIOException ||
                        e is java.io.EOFException) && retries < 4) {
                    retries++
                    if (isRunning()) runCatching { Thread.sleep(200L * retries) }
                    continue
                }
                throw e
            }
        }
        return if (filled == expected) out else out.copyOf(filled)
    }

    companion object {
        private const val METADATA_BLOCK_SIZE = 256 * 1024
        private const val MAX_METADATA_BLOCKS = 32
        private val workerSeq = AtomicInteger(1)
        private val prefetchExecutor = ThreadPoolExecutor(
            3,
            12,
            30L,
            TimeUnit.SECONDS,
            ArrayBlockingQueue(16),
            { r -> Thread(r, "PrismPrefetch-${workerSeq.getAndIncrement()}").apply { isDaemon = true } },
            ThreadPoolExecutor.AbortPolicy()
        ).apply { allowCoreThreadTimeOut(true) }
    }

    override fun close() {
        urlSession.cancel()
        synchronized(sectorCache) { sectorCache.clear() }
    }
}

class LocalPfdSource(
    private val pfd: ParcelFileDescriptor
) : RandomAccessSource {
    private val fis = FileInputStream(pfd.fileDescriptor)
    private val channel = fis.channel
    override val totalSize: Long = channel.size()

    override fun readRange(offset: Long, length: Int): ByteArray {
        if (length <= 0 || offset >= totalSize) return ByteArray(0)
        val toRead = minOf(length.toLong(), totalSize - offset).toInt()
        val buf = ByteBuffer.allocate(toRead)
        var readTotal = 0
        while (readTotal < toRead) {
            val n = channel.read(buf, offset + readTotal)
            if (n <= 0) break
            readTotal += n
        }
        val arr = buf.array()
        return if (readTotal == toRead) arr else arr.copyOf(readTotal)
    }

    override fun streamRange(
        offset: Long,
        length: Long,
        out: OutputStream,
        isRunning: () -> Boolean,
        onCallCreated: ((Call) -> Unit)?
    ): Long {
        if (length <= 0L || offset >= totalSize) return 0L
        val targetLen = minOf(length, totalSize - offset)
        val buf = ByteBuffer.allocate(64 * 1024)
        var writtenTotal = 0L
        while (writtenTotal < targetLen && isRunning()) {
            val toRead = minOf(buf.capacity().toLong(), targetLen - writtenTotal).toInt()
            buf.clear()
            buf.limit(toRead)
            val n = channel.read(buf, offset + writtenTotal)
            if (n <= 0) break
            out.write(buf.array(), 0, n)
            writtenTotal += n
        }
        return writtenTotal
    }

    override fun close() {
        runCatching { fis.close() }
        runCatching { pfd.close() }
    }
}

private data class LongAd(
    val length: Long,
    val block: Long,
    val partRef: Int
)

private data class PartitionInfo(
    val number: Int,
    val startSector: Long,
    val lengthSectors: Long
)

private data class MetadataPartitionInfo(
    val partitionNumber: Int,
    val metadataFileLoc: Long,
    val metadataMirrorLoc: Long,
    val allocationUnitSize: Long
)

private data class PartitionMapEntry(
    val type: Int,
    val partitionNumber: Int,
    val metadata: MetadataPartitionInfo? = null
)

private data class FileEntryInfo(
    val tagId: Int,
    val icbFlags: Int,
    val fileType: Int,
    val infoLength: Long,
    val allocType: Int,
    val allocData: ByteArray
)

object UdfIsoParser {
    private const val SECTOR_SIZE = 2048L

    fun probeAndResolveMainM2ts(source: RandomAccessSource): DiscStreamEntry? {
        return runCatching {
            val vrs = source.readRange(16L * SECTOR_SIZE, 5 * SECTOR_SIZE.toInt())
            var hasBea = false
            var hasNsr = false
            for (s in 0 until 5) {
                val off = s * SECTOR_SIZE.toInt()
                if (off + 6 <= vrs.size) {
                    val id = String(vrs, off + 1, 5, Charsets.US_ASCII)
                    if (id == "BEA01") hasBea = true
                    if (id == "NSR02" || id == "NSR03") hasNsr = true
                }
            }
            if (!hasBea || !hasNsr) {
                Log.i("PrismHUD", "[ISO-BRIDGE] 非 UDF 光盘镜像 (BEA=$hasBea, NSR=$hasNsr)，直接透传原链接")
                return null
            }

            // Read AVDP at sector 256
            val avdp = source.readRange(256L * SECTOR_SIZE, SECTOR_SIZE.toInt())
            if (u16(avdp, 0) != 2) {
                Log.w("PrismHUD", "[ISO-BRIDGE] Sector 256 AVDP tagId=${u16(avdp, 0)} != 2")
                return null
            }
            val mvdsLen = u32(avdp, 16)
            val mvdsLoc = u32(avdp, 20)
            val mvdsSectors = ((mvdsLen + SECTOR_SIZE - 1) / SECTOR_SIZE).toInt().coerceIn(1, 64)
            val mvdsBytes = source.readRange(mvdsLoc * SECTOR_SIZE, mvdsSectors * SECTOR_SIZE.toInt())

            val partitions = mutableMapOf<Int, PartitionInfo>()
            val partitionMaps = mutableListOf<PartitionMapEntry>()
            var blockSize = SECTOR_SIZE
            var fsdAd: LongAd? = null

            for (s in 0 until mvdsSectors) {
                val off = s * SECTOR_SIZE.toInt()
                if (off + 200 > mvdsBytes.size) break
                val tag = u16(mvdsBytes, off)
                if (tag == 8) break // Terminating Descriptor
                when (tag) {
                    5 -> { // Partition Descriptor
                        val partNum = u16(mvdsBytes, off + 22)
                        val start = u32(mvdsBytes, off + 188)
                        val len = u32(mvdsBytes, off + 192)
                        partitions[partNum] = PartitionInfo(partNum, start, len)
                    }
                    6 -> { // Logical Volume Descriptor
                        val bs = u32(mvdsBytes, off + 212)
                        if (bs > 0) blockSize = bs
                        fsdAd = parseLongAd(mvdsBytes, off + 248)
                        val mapTableLen = u32(mvdsBytes, off + 264).toInt()
                        val mapCount = u32(mvdsBytes, off + 268).toInt()
                        var p = off + 440
                        val mapEnd = minOf(mvdsBytes.size, p + mapTableLen)
                        for (m in 0 until mapCount) {
                            if (p + 2 > mapEnd) break
                            val type = mvdsBytes[p].toInt() and 0xFF
                            val len = mvdsBytes[p + 1].toInt() and 0xFF
                            if (len <= 0 || p + len > mapEnd) break
                            if (type == 1 && len >= 6) {
                                val pNum = u16(mvdsBytes, p + 4)
                                partitionMaps.add(PartitionMapEntry(1, pNum))
                            } else if (type == 2 && len >= 64) {
                                val idStr = String(mvdsBytes, p + 5, 23, Charsets.ISO_8859_1)
                                if (idStr.contains("Metadata Partition")) {
                                    // Offset +36 is VolumeSequenceNumber (u16), +38 is PartitionNumber (u16)
                                    val pNum = u16(mvdsBytes, p + 38)
                                    val metaLoc = u32(mvdsBytes, p + 40)
                                    val metaMirror = u32(mvdsBytes, p + 44)
                                    val allocUnit = u32(mvdsBytes, p + 52)
                                    partitionMaps.add(
                                        PartitionMapEntry(
                                            type = 2,
                                            partitionNumber = pNum,
                                            metadata = MetadataPartitionInfo(pNum, metaLoc, metaMirror, allocUnit)
                                        )
                                    )
                                } else {
                                    val pNum = u16(mvdsBytes, p + 38)
                                    partitionMaps.add(PartitionMapEntry(2, pNum))
                                }
                            }
                            p += len
                        }
                    }
                }
            }

            if (fsdAd == null || partitions.isEmpty() || partitionMaps.isEmpty()) {
                Log.w("PrismHUD", "[ISO-BRIDGE] MVDS 缺少 FSD 或分区信息 (fsd=${fsdAd != null}, parts=${partitions.size}, maps=${partitionMaps.size})")
                return null
            }

            val reader = UdfVolumeReader(source, blockSize, partitions, partitionMaps)
            reader.initMetadataPartitions()

            // Read File Set Descriptor (tag 256)
            val fsdBytes = reader.readBlock(fsdAd.partRef, fsdAd.block, blockSize.toInt())
            val fsdTag = u16(fsdBytes, 0)
            if (fsdTag != 256) {
                Log.w("PrismHUD", "[ISO-BRIDGE] FSD tagId=$fsdTag != 256")
                return null
            }
            val rootIcb = parseLongAd(fsdBytes, 400)
            val rootEntries = reader.readDirectory(rootIcb)
            val bdmvEntry = rootEntries.firstOrNull { it.name.equals("BDMV", ignoreCase = true) && it.isDir }
            if (bdmvEntry == null) {
                Log.w("PrismHUD", "[ISO-BRIDGE] UDF 根目录未找到 BDMV (共 ${rootEntries.size} 项)")
                return null
            }
            val bdmvEntries = reader.readDirectory(bdmvEntry.icb)
            val streamEntry = bdmvEntries.firstOrNull { it.name.equals("STREAM", ignoreCase = true) && it.isDir }
            if (streamEntry == null) {
                Log.w("PrismHUD", "[ISO-BRIDGE] BDMV 下未找到 STREAM")
                return null
            }
            val streamFiles = reader.readDirectory(streamEntry.icb)
                .filter { !it.isDir && it.name.lowercase(Locale.US).endsWith(".m2ts") }

            if (streamFiles.isEmpty()) {
                Log.w("PrismHUD", "[ISO-BRIDGE] BDMV/STREAM 下无 .m2ts 文件")
                return null
            }

            // Build lookup map of all .m2ts files -> resolved extents
            val clipMap = LinkedHashMap<String, DiscStreamEntry>()
            streamFiles.forEach { f ->
                val fe = reader.readFileEntry(f.icb.partRef, f.icb.block) ?: return@forEach
                val extents = reader.resolveExtents(f.icb.partRef, fe)
                if (extents.isNotEmpty() && fe.infoLength > 0L) {
                    clipMap[f.name.lowercase(Locale.US)] = DiscStreamEntry(f.name, fe.infoLength, extents)
                }
            }

            val clipinfEntry = bdmvEntries.firstOrNull { it.name.equals("CLIPINF", ignoreCase = true) && it.isDir }

            // Prefer main-feature BDMV/PLAYLIST/*.mpls (multi-clip seamless branching support!)
            val playlistEntry = bdmvEntries.firstOrNull { it.name.equals("PLAYLIST", ignoreCase = true) && it.isDir }
            if (playlistEntry != null && clipMap.isNotEmpty()) {
                val mplsMain = resolveMainFeatureFromMpls(reader, playlistEntry.icb, clipinfEntry?.icb, clipMap)
                if (mplsMain != null) {
                    Log.i(
                        "PrismHUD",
                        "[ISO-BRIDGE] 成功通过 MPLS 解析主正片: ${mplsMain.name} (${String.format(Locale.US, "%.1f", mplsMain.totalSize / 1048576.0)} MB, ${mplsMain.extents.size} extents, clpi=${mplsMain.clpiSeekIndex?.size ?: 0}pts)"
                    )
                    return mplsMain
                }
            }

            val main = clipMap.values.maxByOrNull { it.totalSize } ?: return null
            val mainBaseName = main.name.substringBeforeLast('.').lowercase(Locale.US)
            val clpiIndex = clipinfEntry?.let { loadClpiForClip(reader, it.icb, mainBaseName, main.totalSize) }
            val result = main.copy(clpiSeekIndex = clpiIndex, clpiChecked = true)
            Log.i(
                "PrismHUD",
                "[ISO-BRIDGE] 成功解析真蓝光 UDF: BDMV/STREAM/${result.name} (${String.format(Locale.US, "%.1f", result.totalSize / 1048576.0)} MB, ${result.extents.size} extents, 共 ${clipMap.size} 个 m2ts, clpi=${clpiIndex?.size ?: 0}pts)"
            )
            result
        }.getOrElse { err ->
            Log.w("PrismHUD", "[ISO-BRIDGE] UDF 解析异常: ${err.message}")
            null
        }
    }
}

private data class DirEntry(
    val name: String,
    val isDir: Boolean,
    val icb: LongAd
)

private class UdfVolumeReader(
    private val source: RandomAccessSource,
    private val blockSize: Long,
    private val partitions: Map<Int, PartitionInfo>,
    private val maps: List<PartitionMapEntry>
) {
    private val metadataExtentsByMapIndex = mutableMapOf<Int, List<ByteExtent>>()

    fun initMetadataPartitions() {
        maps.forEachIndexed { idx, map ->
            val meta = map.metadata ?: return@forEachIndexed
            val physPart = partitions[meta.partitionNumber] ?: return@forEachIndexed
            val metaFeOffset = (physPart.startSector + meta.metadataFileLoc) * blockSize
            val rawFe = source.readRange(metaFeOffset, blockSize.toInt())
            val fe = parseFileEntry(rawFe) ?: return@forEachIndexed
            val extents = resolveExtentsForPhysicalPartition(physPart, fe)
            if (extents.isNotEmpty()) {
                metadataExtentsByMapIndex[idx] = extents
            }
        }
    }

    fun resolveByteOffset(partRef: Int, block: Long): Long {
        val map = maps.getOrNull(partRef) ?: error("Invalid partRef=$partRef")
        val physPart = partitions[map.partitionNumber] ?: error("Missing partition ${map.partitionNumber}")
        val metaExtents = metadataExtentsByMapIndex[partRef]
        if (metaExtents != null) {
            var remaining = block * blockSize
            for (ext in metaExtents) {
                if (remaining < ext.length) {
                    return ext.isoOffset + remaining
                }
                remaining -= ext.length
            }
            error("Metadata block $block out of bounds")
        }
        return (physPart.startSector + block) * blockSize
    }

    fun readBlock(partRef: Int, block: Long, length: Int): ByteArray {
        val off = resolveByteOffset(partRef, block)
        return source.readRange(off, length)
    }

    fun readFileBytes(isoOffset: Long, length: Int): ByteArray = source.readRange(isoOffset, length)

    fun readFileContent(icb: LongAd, maxBytes: Int): ByteArray? {
        val fe = readFileEntry(icb.partRef, icb.block) ?: return null
        if (fe.infoLength <= 0L || fe.infoLength > maxBytes.toLong()) return null
        if (fe.allocType == 3) {
            return if (fe.allocData.size <= maxBytes) fe.allocData else null
        }
        val exts = resolveExtents(icb.partRef, fe)
        if (exts.isEmpty()) return null
        val out = ByteArray(fe.infoLength.toInt())
        var w = 0
        for (ext in exts) {
            if (w >= out.size) break
            val chunk = readFileBytes(ext.isoOffset, minOf(ext.length, (out.size - w).toLong()).toInt())
            if (chunk.isEmpty()) break
            System.arraycopy(chunk, 0, out, w, minOf(chunk.size, out.size - w))
            w += chunk.size
        }
        return if (w > 0) (if (w == out.size) out else out.copyOf(w)) else null
    }

    fun readFileEntry(partRef: Int, block: Long): FileEntryInfo? {
        val bytes = readBlock(partRef, block, blockSize.toInt())
        return parseFileEntry(bytes)
    }

    private fun parseFileEntry(bytes: ByteArray): FileEntryInfo? {
        if (bytes.size < 180) return null
        val tag = u16(bytes, 0)
        val fileType = bytes[27].toInt() and 0xFF
        val icbFlags = u16(bytes, 34)
        val allocType = icbFlags and 0x07

        return when (tag) {
            261 -> { // File Entry
                val infoLen = u64(bytes, 56)
                val lEa = u32(bytes, 168).toInt()
                val lAd = u32(bytes, 172).toInt()
                val start = 176 + lEa
                val end = minOf(bytes.size, start + lAd)
                FileEntryInfo(tag, icbFlags, fileType, infoLen, allocType, bytes.copyOfRange(start, end))
            }
            266 -> { // Extended File Entry
                val infoLen = u64(bytes, 56)
                val lEa = u32(bytes, 208).toInt()
                val lAd = u32(bytes, 212).toInt()
                val start = 216 + lEa
                val end = minOf(bytes.size, start + lAd)
                FileEntryInfo(tag, icbFlags, fileType, infoLen, allocType, bytes.copyOfRange(start, end))
            }
            else -> null
        }
    }

    fun resolveExtents(partRef: Int, fe: FileEntryInfo): List<ByteExtent> {
        val result = mutableListOf<ByteExtent>()
        val visitedAedBlocks = mutableSetOf<Long>()
        var currentData = fe.allocData
        var guard = 0
        while (guard++ < 64) {
            var jumped = false
            when (fe.allocType) {
                0 -> { // Short AD (8 bytes each)
                    var p = 0
                    while (p + 8 <= currentData.size) {
                        val rawLen = u32(currentData, p)
                        val lenType = ((rawLen ushr 30) and 0x3).toInt()
                        val len = rawLen and 0x3FFFFFFFL
                        val block = u32(currentData, p + 4)
                        if (len == 0L) break
                        if (lenType == 0) {
                            result.add(ByteExtent(resolveByteOffset(partRef, block), len))
                        } else if (lenType == 3 && visitedAedBlocks.add(block)) {
                            val aedBytes = readBlock(partRef, block, len.toInt())
                            if (u16(aedBytes, 0) == 258 && aedBytes.size >= 24) {
                                val nestedLen = u32(aedBytes, 20).toInt()
                                currentData = aedBytes.copyOfRange(24, minOf(aedBytes.size, 24 + nestedLen))
                                jumped = true
                            }
                            break
                        }
                        p += 8
                    }
                }
                1 -> { // Long AD (16 bytes each)
                    var p = 0
                    while (p + 16 <= currentData.size) {
                        val rawLen = u32(currentData, p)
                        val lenType = ((rawLen ushr 30) and 0x3).toInt()
                        val len = rawLen and 0x3FFFFFFFL
                        val block = u32(currentData, p + 4)
                        val pRef = u16(currentData, p + 8)
                        if (len == 0L) break
                        if (lenType == 0) {
                            result.add(ByteExtent(resolveByteOffset(pRef, block), len))
                        } else if (lenType == 3 && visitedAedBlocks.add((pRef.toLong() shl 32) or block)) {
                            val aedBytes = readBlock(pRef, block, len.toInt())
                            if (u16(aedBytes, 0) == 258 && aedBytes.size >= 24) {
                                val nestedLen = u32(aedBytes, 20).toInt()
                                currentData = aedBytes.copyOfRange(24, minOf(aedBytes.size, 24 + nestedLen))
                                jumped = true
                            }
                            break
                        }
                        p += 16
                    }
                }
            }
            if (!jumped) break
        }
        return result
    }

    private fun resolveExtentsForPhysicalPartition(physPart: PartitionInfo, fe: FileEntryInfo): List<ByteExtent> {
        val result = mutableListOf<ByteExtent>()
        if (fe.allocType == 0) {
            var p = 0
            while (p + 8 <= fe.allocData.size) {
                val rawLen = u32(fe.allocData, p)
                val lenType = ((rawLen ushr 30) and 0x3).toInt()
                val len = rawLen and 0x3FFFFFFFL
                val block = u32(fe.allocData, p + 4)
                if (len == 0L) break
                if (lenType == 0) {
                    result.add(ByteExtent((physPart.startSector + block) * blockSize, len))
                }
                p += 8
            }
        } else if (fe.allocType == 1) {
            var p = 0
            while (p + 16 <= fe.allocData.size) {
                val rawLen = u32(fe.allocData, p)
                val lenType = ((rawLen ushr 30) and 0x3).toInt()
                val len = rawLen and 0x3FFFFFFFL
                val block = u32(fe.allocData, p + 4)
                if (len == 0L) break
                if (lenType == 0) {
                    result.add(ByteExtent((physPart.startSector + block) * blockSize, len))
                }
                p += 16
            }
        }
        return result
    }

    fun readDirectory(icb: LongAd): List<DirEntry> {
        val fe = readFileEntry(icb.partRef, icb.block) ?: return emptyList()
        val data = if (fe.allocType == 3) {
            fe.allocData
        } else {
            val extents = resolveExtents(icb.partRef, fe)
            val total = minOf(fe.infoLength, 1024L * 1024L).toInt()
            val out = ByteArray(total)
            var written = 0
            for (ext in extents) {
                if (written >= total) break
                val take = minOf(ext.length, (total - written).toLong()).toInt()
                val chunk = source.readRange(ext.isoOffset, take)
                System.arraycopy(chunk, 0, out, written, minOf(chunk.size, total - written))
                written += chunk.size
            }
            out
        }

        val entries = mutableListOf<DirEntry>()
        var p = 0
        while (p + 38 <= data.size) {
            val tag = u16(data, p)
            if (tag != 257) break // File Identifier Descriptor
            val characteristics = data[p + 18].toInt() and 0xFF
            val lFi = data[p + 19].toInt() and 0xFF
            val childIcb = parseLongAd(data, p + 20)
            val lIu = u16(data, p + 36)
            val nameStart = p + 38 + lIu
            val nameEnd = minOf(data.size, nameStart + lFi)
            val isParent = (characteristics and 0x08) != 0
            val isDeleted = (characteristics and 0x04) != 0
            val isDir = (characteristics and 0x02) != 0
            if (!isParent && !isDeleted && lFi > 0 && nameEnd > nameStart) {
                val name = decodeOstaCs0(data, nameStart, lFi)
                if (name.isNotBlank()) {
                    entries.add(DirEntry(name, isDir, childIcb))
                }
            }
            val fidLen = 38 + lIu + lFi
            val padded = (fidLen + 3) and 3.inv()
            if (padded <= 0) break
            p += padded
        }
        return entries
    }
}

private fun loadClpiForClip(
    reader: UdfVolumeReader,
    clipinfDirIcb: LongAd,
    clipBaseName: String,
    clipTotalBytes: Long
): ClpiSeekIndex? = runCatching {
    val targetName = "$clipBaseName.clpi"
    val clpiEntry = reader.readDirectory(clipinfDirIcb)
        .firstOrNull { !it.isDir && it.name.equals(targetName, ignoreCase = true) }
    if (clpiEntry == null) {
        Log.i("PrismHUD", "[ISO-CLPI] 未找到 $targetName，回退标准 Seek")
        return@runCatching null
    }
    val bytes = reader.readFileContent(clpiEntry.icb, 4 * 1024 * 1024)
    if (bytes == null || bytes.size < 40) {
        Log.w("PrismHUD", "[ISO-CLPI] 读取 $targetName 失败或体积超限，回退标准 Seek")
        return@runCatching null
    }
    val parsed = ClpiParser.parse(clipBaseName, bytes, clipTotalBytes)
    if (parsed != null) {
        Log.i(
            "PrismHUD",
            "[ISO-CLPI] 解析成功: $targetName (${parsed.size} 点, dur=${parsed.durationUs / 1_000_000L}s, size=${bytes.size}B)"
        )
    } else {
        Log.i("PrismHUD", "[ISO-CLPI] 跳过 $targetName (非单 STC 或 EP_map 不满足要求)，回退标准 Seek")
    }
    parsed
}.onFailure { err ->
    Log.w("PrismHUD", "[ISO-CLPI] 解析 $clipBaseName.clpi 异常: ${err.message}")
}.getOrNull()

internal data class ParsedMplsPlaylist(
    val name: String,
    val durationTicks: Long,
    val clips: List<String>
)

internal fun parseMplsPlaylist(
    name: String,
    bytes: ByteArray,
    availableClips: Set<String>
): ParsedMplsPlaylist? {
    if (bytes.size < 40) return null
    val magic = String(bytes, 0, 8, Charsets.US_ASCII)
    if (!magic.startsWith("MPLS")) return null
    val plStart = beU32(bytes, 8).toInt()
    if (plStart <= 0 || plStart + 10 > bytes.size) return null
    val itemCount = beU16(bytes, plStart + 6)
    if (itemCount <= 0 || itemCount > 120) return null

    var p = plStart + 10
    var totalTicks = 0L
    val clips = mutableListOf<String>()
    for (i in 0 until itemCount) {
        if (p + 2 > bytes.size) break
        val itemLen = beU16(bytes, p)
        val body = p + 2
        if (itemLen < 20 || body + itemLen > bytes.size) break
        val clipName = String(bytes, body, 5, Charsets.US_ASCII).lowercase(Locale.US)
        // Blu-ray MPLS PlayItem layout: name(5) + codec(4) + flags(2) + stc_id(1) => IN_time@+12, OUT_time@+16
        val inTime = beU32(bytes, body + 12)
        val outTime = beU32(bytes, body + 16)
        if (outTime > inTime) {
            totalTicks += (outTime - inTime)
        } else {
            return null
        }
        val fileKey = "$clipName.m2ts"
        if (fileKey !in availableClips) {
            return null
        }
        clips.add(fileKey)
        p = body + itemLen
    }
    val maxReasonableTicks = 6L * 3600L * 45_000L // 6 hours @ 45kHz
    if (clips.isEmpty() || clips.size > 60 || clips.size != clips.distinct().size) return null
    if (totalTicks <= 0L || totalTicks > maxReasonableTicks) return null
    return ParsedMplsPlaylist(name, totalTicks, clips)
}

private fun resolveMainFeatureFromMpls(
    reader: UdfVolumeReader,
    playlistDirIcb: LongAd,
    clipinfDirIcb: LongAd?,
    clipMap: Map<String, DiscStreamEntry>
): DiscStreamEntry? {
    val allMpls = reader.readDirectory(playlistDirIcb)
        .filter { !it.isDir && it.name.lowercase(Locale.US).endsWith(".mpls") }
    if (allMpls.isEmpty()) return null

    val likelyObfuscated = allMpls.size > 100
    val mplsFiles = allMpls
        .sortedWith(compareBy<DirEntry>({ !it.name.equals("00800.mpls", ignoreCase = true) }, { it.name.lowercase(Locale.US) }))
        .take(64)
    val largestClipBytes = clipMap.values.maxOfOrNull { it.totalSize } ?: 0L

    val playlists = mplsFiles.mapNotNull { entry ->
        runCatching {
            val bytes = reader.readFileContent(entry.icb, 512 * 1024) ?: return@runCatching null
            val parsed = parseMplsPlaylist(entry.name, bytes, clipMap.keys) ?: return@runCatching null
            // Conservative ScreenPass guard: don't gamble on multi-clip lists inside heavily obfuscated discs
            if (likelyObfuscated && parsed.clips.size > 1) return@runCatching null
            val sumBytes = parsed.clips.sumOf { clipMap[it]?.totalSize ?: 0L }
            if (largestClipBytes > 0L && sumBytes < largestClipBytes / 2L) return@runCatching null
            parsed
        }.getOrNull()
    }

    val best = playlists.maxByOrNull { it.durationTicks } ?: return null
    val mergedExtents = mutableListOf<ByteExtent>()
    var totalBytes = 0L
    best.clips.forEach { clipKey ->
        val clip = clipMap[clipKey] ?: return@forEach
        mergedExtents.addAll(clip.extents)
        totalBytes += clip.totalSize
    }
    if (mergedExtents.isEmpty() || totalBytes <= 0L) return null
    val clpiIndex = if (best.clips.size == 1 && clipinfDirIcb != null) {
        val singleClipBase = best.clips.first().substringBeforeLast('.').lowercase(Locale.US)
        loadClpiForClip(reader, clipinfDirIcb, singleClipBase, totalBytes)
    } else null
    return DiscStreamEntry(
        name = "${best.name} (${best.clips.size} clips)",
        totalSize = totalBytes,
        extents = mergedExtents,
        clpiSeekIndex = clpiIndex,
        clpiChecked = true,
        clipCount = best.clips.size
    )
}

private fun beU16(b: ByteArray, off: Int): Int {
    return ((b[off].toInt() and 0xFF) shl 8) or (b[off + 1].toInt() and 0xFF)
}

private fun beU32(b: ByteArray, off: Int): Long {
    return ((b[off].toLong() and 0xFF) shl 24) or
        ((b[off + 1].toLong() and 0xFF) shl 16) or
        ((b[off + 2].toLong() and 0xFF) shl 8) or
        (b[off + 3].toLong() and 0xFF)
}

private fun parseLongAd(bytes: ByteArray, offset: Int): LongAd {
    val len = u32(bytes, offset) and 0x3FFFFFFFL
    val block = u32(bytes, offset + 4)
    val partRef = u16(bytes, offset + 8)
    return LongAd(len, block, partRef)
}

private fun decodeOstaCs0(bytes: ByteArray, offset: Int, len: Int): String {
    if (len <= 0) return ""
    val compId = bytes[offset].toInt() and 0xFF
    return when (compId) {
        8 -> String(bytes, offset + 1, len - 1, Charsets.ISO_8859_1)
        16 -> String(bytes, offset + 1, len - 1, Charsets.UTF_16BE)
        else -> String(bytes, offset, len, Charsets.ISO_8859_1)
    }.trim('\u0000')
}

private fun u16(b: ByteArray, off: Int): Int {
    return (b[off].toInt() and 0xFF) or ((b[off + 1].toInt() and 0xFF) shl 8)
}

private fun u32(b: ByteArray, off: Int): Long {
    return (b[off].toLong() and 0xFF) or
        ((b[off + 1].toLong() and 0xFF) shl 8) or
        ((b[off + 2].toLong() and 0xFF) shl 16) or
        ((b[off + 3].toLong() and 0xFF) shl 24)
}

private fun u64(b: ByteArray, off: Int): Long {
    return ByteBuffer.wrap(b, off, 8).order(ByteOrder.LITTLE_ENDIAN).long
}

/**
 * 持久化 UDF 蓝光主正片 extents 缓存（最多 32 条 LRU），
 * 解决《沙丘 2》等大原盘每次打开都需串行遍历 UDF 目录耗时 9.3s 的问题。
 */
object UdfDiscCache {
    private const val PREFS = "prism_udf_cache"
    private const val KEY_ENTRIES = "entries_json"
    private const val MAX_ENTRIES = 32

    private val memCache = LinkedHashMap<String, DiscStreamEntry>(16, 0.75f, true)
    private val clpiFiles = HashMap<String, String>()
    private val _revision = MutableStateFlow(0)
    val revision: StateFlow<Int> = _revision.asStateFlow()
    @Volatile
    private var loadedFromDisk = false

    @Synchronized
    private fun ensureLoaded(context: Context) {
        if (loadedFromDisk) return
        loadedFromDisk = true
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_ENTRIES, null) ?: return
        runCatching {
            val root = JSONObject(raw)
            val iter = root.keys()
            while (iter.hasNext()) {
                val k = iter.next()
                val obj = root.optJSONObject(k) ?: continue
                val name = obj.optString("name")
                val total = obj.optLong("totalSize", 0L)
                val extArr = obj.optJSONArray("extents") ?: continue
                val exts = buildList {
                    for (i in 0 until extArr.length()) {
                        val pair = extArr.optJSONArray(i) ?: continue
                        add(ByteExtent(pair.optLong(0), pair.optLong(1)))
                    }
                }
                val clpiChecked = obj.optBoolean("clpiChecked", false)
                val clpiFile = obj.optString("clpiFile", "").takeIf { it.isNotBlank() }
                val clipCount = obj.optInt("clipCount", 1).coerceAtLeast(1)
                if (name.isNotBlank() && total > 0L && exts.isNotEmpty()) {
                    // Lazy-load CLPI .bin only inside get() to keep hasSourcePrefix/hasCachedIso lightweight
                    memCache[k] = DiscStreamEntry(
                        name = name,
                        totalSize = total,
                        extents = exts,
                        clpiSeekIndex = null,
                        clpiChecked = clpiChecked,
                        clipCount = clipCount
                    )
                    if (clpiFile != null) {
                        clpiFiles[k] = clpiFile
                    }
                }
            }
        }
    }

    @Synchronized
    fun get(context: Context, key: String): DiscStreamEntry? {
        ensureLoaded(context)
        val entry = memCache[key] ?: return null
        if (entry.clpiSeekIndex == null) {
            val cf = clpiFiles[key]
            if (cf != null) {
                val loaded = ClpiDiskCache.get(context, cf)
                if (loaded != null) {
                    val hydrated = entry.copy(clpiSeekIndex = loaded)
                    memCache[key] = hydrated
                    return hydrated
                } else {
                    clpiFiles.remove(key)
                    val degraded = entry.copy(clpiChecked = false)
                    memCache[key] = degraded
                    return degraded
                }
            }
        }
        return entry
    }

    @Synchronized
    fun hasCachedIso(
        context: Context,
        serverId: String?,
        itemId: String?,
        mediaSourceId: String?,
        isSingleVersion: Boolean
    ): Boolean {
        if (serverId.isNullOrBlank() || itemId.isNullOrBlank()) return false
        ensureLoaded(context)
        if (!mediaSourceId.isNullOrBlank()) {
            val exactPrefix = "$serverId|$itemId|$mediaSourceId|"
            if (memCache.keys.any { it.startsWith(exactPrefix) }) return true
            if (isSingleVersion) {
                val legacyPrefix = "$serverId|$itemId|"
                return memCache.keys.any { it.startsWith(legacyPrefix) && it.count { ch -> ch == '|' } == 2 }
            }
            return false
        }
        val prefix = "$serverId|$itemId|"
        return memCache.keys.any { it.startsWith(prefix) }
    }

    @Synchronized
    fun hasSourcePrefix(context: Context, sourceKey: String): Boolean {
        if (sourceKey.isBlank()) return false
        ensureLoaded(context)
        val prefix = "$sourceKey|"
        return memCache.keys.any { it.startsWith(prefix) }
    }

    @Synchronized
    fun removeBySourcePrefix(context: Context, sourceKey: String) {
        if (sourceKey.isBlank()) return
        ensureLoaded(context)
        val prefix = "$sourceKey|"
        val toRemove = memCache.keys.filter { it.startsWith(prefix) }
        if (toRemove.isEmpty()) return
        toRemove.forEach { k ->
            memCache.remove(k)
            clpiFiles.remove(k)?.let { ClpiDiskCache.delete(context, it) }
        }
        persistLocked(context)
        _revision.value = _revision.value + 1
    }

    @Synchronized
    fun put(context: Context, key: String, entry: DiscStreamEntry) {
        ensureLoaded(context)
        val oldFile = clpiFiles.remove(key)
        val newFile = entry.clpiSeekIndex?.let { ClpiDiskCache.put(context, key, it) }
        if (oldFile != null && oldFile != newFile) {
            ClpiDiskCache.delete(context, oldFile)
        }
        if (newFile != null) {
            clpiFiles[key] = newFile
        }
        memCache[key] = entry.copy(clpiChecked = entry.clpiChecked || newFile != null)
        while (memCache.size > MAX_ENTRIES) {
            val first = memCache.keys.firstOrNull() ?: break
            memCache.remove(first)
            clpiFiles.remove(first)?.let { ClpiDiskCache.delete(context, it) }
        }
        persistLocked(context)
        _revision.value = _revision.value + 1
    }

    private fun persistLocked(context: Context) {
        runCatching {
            val root = JSONObject()
            memCache.forEach { (k, v) ->
                val extArr = JSONArray()
                v.extents.forEach { e -> extArr.put(JSONArray().put(e.isoOffset).put(e.length)) }
                val itemObj = JSONObject()
                    .put("name", v.name)
                    .put("totalSize", v.totalSize)
                    .put("extents", extArr)
                    .put("clpiChecked", v.clpiChecked)
                    .put("clipCount", v.clipCount)
                clpiFiles[k]?.let { itemObj.put("clpiFile", it) }
                root.put(k, itemObj)
            }
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putString(KEY_ENTRIES, root.toString()).apply()
        }
    }
}
