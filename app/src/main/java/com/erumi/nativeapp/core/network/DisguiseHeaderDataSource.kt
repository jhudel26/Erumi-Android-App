package com.erumi.nativeapp.core.network

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.TransferListener
import java.io.ByteArrayOutputStream

/**
 * Custom Media3 DataSource that inspects incoming stream data chunks.
 * If the CDN prepended a 1x1 PNG disguise header (\x89PNG ... IEND + CRC)
 * to mask MPEG-TS chunks as image files (anti-hotlink defense), this DataSource
 * strips the disguise bytes on-the-fly and presents pure TS packets to ExoPlayer.
 */
@OptIn(UnstableApi::class)
class DisguiseHeaderDataSource(private val upstream: DataSource) : DataSource {

    private var disguiseCheckComplete = false
    private var isPngDisguised = false
    private val pngSignature = byteArrayOf(0x89.toByte(), 0x50.toByte(), 0x4E.toByte(), 0x47.toByte())
    private val iendSignature = "IEND".toByteArray(Charsets.US_ASCII)

    private class ExposedByteArrayOutputStream : ByteArrayOutputStream() {
        val rawBuffer: ByteArray get() = buf
    }

    private val headerBuffer = ExposedByteArrayOutputStream()
    private val tempBuf = ByteArray(8192)
    private var leftoverBuffer: ByteArray? = null
    private var leftoverOffset = 0

    override fun addTransferListener(transferListener: TransferListener) {
        upstream.addTransferListener(transferListener)
    }

    override fun open(dataSpec: DataSpec): Long {
        disguiseCheckComplete = false
        isPngDisguised = false
        headerBuffer.reset()
        leftoverBuffer = null
        leftoverOffset = 0
        return upstream.open(dataSpec)
    }

    override fun getUri(): Uri? = upstream.uri

    override fun getResponseHeaders(): Map<String, List<String>> = upstream.responseHeaders

    override fun close() {
        headerBuffer.reset()
        leftoverBuffer = null
        leftoverOffset = 0
        upstream.close()
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0

        leftoverBuffer?.let { leftover ->
            val remaining = leftover.size - leftoverOffset
            val toCopy = minOf(remaining, length)
            System.arraycopy(leftover, leftoverOffset, buffer, offset, toCopy)
            leftoverOffset += toCopy
            if (leftoverOffset >= leftover.size) {
                leftoverBuffer = null
                leftoverOffset = 0
            }
            return toCopy
        }

        if (disguiseCheckComplete) {
            return upstream.read(buffer, offset, length)
        }

        var zeroReads = 0
        while (!disguiseCheckComplete) {
            val bytesRead = upstream.read(tempBuf, 0, tempBuf.size)
            if (bytesRead == C.RESULT_END_OF_INPUT) {
                val accumulated = headerBuffer.toByteArray()
                headerBuffer.reset()
                if (accumulated.isNotEmpty()) {
                    disguiseCheckComplete = true
                    return drainToOutput(accumulated, 0, accumulated.size, buffer, offset, length)
                }
                return C.RESULT_END_OF_INPUT
            }
            if (bytesRead == 0) {
                if (++zeroReads > 16) return 0
                continue
            }
            zeroReads = 0

            headerBuffer.write(tempBuf, 0, bytesRead)
            val currentBuf = headerBuffer.rawBuffer
            val currentLen = headerBuffer.size()

            if (!isPngDisguised) {
                if (currentLen >= 4) {
                    if (currentBuf[0] == pngSignature[0] &&
                        currentBuf[1] == pngSignature[1] &&
                        currentBuf[2] == pngSignature[2] &&
                        currentBuf[3] == pngSignature[3]
                    ) {
                        isPngDisguised = true
                    } else {
                        disguiseCheckComplete = true
                        headerBuffer.reset()
                        return drainToOutput(currentBuf, 0, currentLen, buffer, offset, length)
                    }
                } else {
                    continue
                }
            }

            val iendEndOffset = findPngEndOffset(currentBuf, currentLen)
            if (iendEndOffset != -1) {
                disguiseCheckComplete = true
                headerBuffer.reset()
                val payloadSize = currentLen - iendEndOffset
                if (payloadSize > 0) {
                    return drainToOutput(currentBuf, iendEndOffset, payloadSize, buffer, offset, length)
                }
                continue
            }

            if (currentLen > 65536) {
                disguiseCheckComplete = true
                headerBuffer.reset()
                return drainToOutput(currentBuf, 0, currentLen, buffer, offset, length)
            }
        }

        return upstream.read(buffer, offset, length)
    }

    private fun findPngEndOffset(data: ByteArray, size: Int): Int {
        // First try strict PNG chunk framing (after 8-byte PNG signature)
        if (size >= 8) {
            var pos = 8
            while (pos + 12 <= size) {
                val chunkLen = ((data[pos].toInt() and 0xFF) shl 24) or
                    ((data[pos + 1].toInt() and 0xFF) shl 16) or
                    ((data[pos + 2].toInt() and 0xFF) shl 8) or
                    (data[pos + 3].toInt() and 0xFF)
                if (chunkLen < 0 || chunkLen > 65536) break
                val isIend = data[pos + 4] == iendSignature[0] &&
                    data[pos + 5] == iendSignature[1] &&
                    data[pos + 6] == iendSignature[2] &&
                    data[pos + 7] == iendSignature[3]
                val nextPos = pos + 8 + chunkLen + 4
                if (nextPos > size) return -1 // Chunk still incomplete
                if (isIend) return nextPos
                pos = nextPos
            }
        }
        // Fallback linear scan for truncated/non-standard 8-byte PNG headers
        val maxScan = size - 8
        for (i in 0..maxScan) {
            if (data[i] == iendSignature[0] &&
                data[i + 1] == iendSignature[1] &&
                data[i + 2] == iendSignature[2] &&
                data[i + 3] == iendSignature[3]
            ) {
                return i + 8
            }
        }
        return -1
    }

    private fun drainToOutput(
        source: ByteArray,
        sourceOffset: Int,
        sourceLength: Int,
        dest: ByteArray,
        destOffset: Int,
        destLength: Int
    ): Int {
        val toCopy = minOf(sourceLength, destLength)
        System.arraycopy(source, sourceOffset, dest, destOffset, toCopy)
        if (sourceLength > toCopy) {
            val rem = sourceLength - toCopy
            val leftover = ByteArray(rem)
            System.arraycopy(source, sourceOffset + toCopy, leftover, 0, rem)
            leftoverBuffer = leftover
            leftoverOffset = 0
        }
        return toCopy
    }
}
