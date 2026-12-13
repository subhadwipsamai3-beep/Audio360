package com.example.audio360

import android.content.Context
import android.media.*
import android.net.Uri
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.nio.ByteBuffer
import java.nio.ByteOrder

object AudioCompressor {
    fun convertUriDirectToM4a(
        ctx: Context,
        uri: Uri,
        outM4aFile: File,
        isCancelled: () -> Boolean,
        onProgress: (Int) -> Unit,
        onChunkReady: (ByteArray, Int) -> Boolean
    ): Boolean {
        val ex = MediaExtractor()
        return try {
            ex.setDataSource(ctx, uri, null)
            runExtractionPipeline(ex, outM4aFile, isCancelled, onProgress, onChunkReady)
        } catch (_: Exception) {
            try { ex.release() } catch (_: Exception) {}
            false
        }
    }

    fun convertUrlDirectToM4a(
        streamUrl: String,
        outM4aFile: File,
        isCancelled: () -> Boolean,
        onProgress: (Int) -> Unit,
        onChunkReady: (ByteArray, Int) -> Boolean
    ): Boolean {
        val tempDownload = File(outM4aFile.parentFile, "dl_${System.currentTimeMillis()}.m4a")
        return try {
            val baseUrl = streamUrl
                .replace(Regex("&range=[0-9-]+"), "")
                .replace(Regex("&rn=[0-9]+"), "")
                .replace(Regex("&rbuf=[0-9]+"), "")

            val ua = "com.google.android.apps.youtube.vr.oculus/1.65.09 (Linux; U; Android 14; Quest 3 Build/UP1A.231005.007.A1) gzip"

            // YouTube-style 512KB chunked range streaming (bypasses single-stream throttling & timeouts)
            val chunkSize = 524288L // 512 KB per request
            var startByte = 0L
            var totalBytes = -1L
            var lastReported = -1
            var rnCounter = 1

            FileOutputStream(tempDownload).use { output ->
                while (!isCancelled()) {
                    val endByte = startByte + chunkSize - 1L
                    val sep = if (baseUrl.contains("?")) "&" else "?"
                    val chunkUrl = if (baseUrl.contains("googlevideo.")) {
                        "$baseUrl${sep}range=$startByte-$endByte&rn=$rnCounter&rbuf=0"
                    } else {
                        baseUrl
                    }
                    rnCounter++

                    val conn = (URL(chunkUrl).openConnection() as HttpURLConnection).apply {
                        connectTimeout = 10000
                        readTimeout = 12000
                        instanceFollowRedirects = true
                        setRequestProperty("User-Agent", ua)
                        setRequestProperty("Accept", "*/*")
                        if (!baseUrl.contains("googlevideo.")) {
                            setRequestProperty("Range", "bytes=$startByte-$endByte")
                        }
                    }

                    val code = conn.responseCode
                    if (code !in 200..299) {
                        conn.disconnect()
                        break
                    }

                    if (totalBytes < 0) {
                        val clenMatch = Regex("[?&]clen=([0-9]+)").find(baseUrl)
                        if (clenMatch != null) {
                            totalBytes = clenMatch.groupValues[1].toLongOrNull() ?: -1L
                        } else {
                            val cr = conn.getHeaderField("Content-Range") ?: ""
                            if (cr.contains("/")) {
                                totalBytes = cr.substringAfter("/").trim().toLongOrNull() ?: -1L
                            }
                        }
                    }

                    var chunkRead = 0L
                    conn.inputStream.use { input ->
                        val buf = ByteArray(32768)
                        while (!isCancelled()) {
                            val r = input.read(buf)
                            if (r <= 0) break
                            output.write(buf, 0, r)
                            chunkRead += r
                        }
                    }
                    conn.disconnect()

                    if (chunkRead <= 0L) break
                    startByte += chunkRead

                    val dlPct = if (totalBytes > 0) {
                        ((startByte * 35L) / totalBytes).toInt().coerceIn(1, 35)
                    } else {
                        (1 + (startByte / 120_000L).toInt()).coerceIn(1, 35)
                    }
                    if (dlPct != lastReported) {
                        lastReported = dlPct
                        onProgress(dlPct)
                    }

                    if (totalBytes > 0 && startByte >= totalBytes) break
                    if (!baseUrl.contains("googlevideo.") && chunkRead < chunkSize) break
                }
            }

            if (isCancelled() || !tempDownload.exists() || tempDownload.length() < 8192) return false

            val ex = MediaExtractor()
            ex.setDataSource(tempDownload.absolutePath)
            runExtractionPipeline(ex, outM4aFile, isCancelled, { p ->
                onProgress(35 + (p * 65) / 100)
            }, onChunkReady)
        } catch (_: Exception) {
            false
        } finally {
            tempDownload.delete()
        }
    }

    private fun runExtractionPipeline(
        ex: MediaExtractor,
        outM4aFile: File,
        isCancelled: () -> Boolean,
        onProgress: (Int) -> Unit,
        onChunkReady: (ByteArray, Int) -> Boolean
    ): Boolean {
        var dec: MediaCodec? = null
        var enc: MediaCodec? = null
        var mux: MediaMuxer? = null
        var muxStarted = false

        return try {
            var idx = -1; var inFmt: MediaFormat? = null
            for (i in 0 until ex.trackCount) {
                val f = ex.getTrackFormat(i)
                if ((f.getString(MediaFormat.KEY_MIME) ?: "").startsWith("audio/")) { idx = i; inFmt = f; break }
            }
            if (idx < 0 || inFmt == null) return false
            ex.selectTrack(idx)

            val totalDurationUs = if (inFmt.containsKey(MediaFormat.KEY_DURATION)) inFmt.getLong(MediaFormat.KEY_DURATION) else 0L
            var rate = inFmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            var ch = inFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            dec = MediaCodec.createDecoderByType(inFmt.getString(MediaFormat.KEY_MIME)!!).apply {
                configure(inFmt, null, null, 0)
                start()
            }

            val decInfo = MediaCodec.BufferInfo(); val encInfo = MediaCodec.BufferInfo()
            var decEos = false; var trackIdx = -1; var ptsBytes = 0L
            var lastPct = -1

            val stageBuf = ByteArray(16384)
            var stageLen = 0

            fun ensureEncoderStarted(sr: Int) {
                if (enc != null) return
                val encFmt = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, sr, 2).apply {
                    setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
                    setInteger(MediaFormat.KEY_BIT_RATE, 160000)
                    setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 65536)
                }
                enc = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC).apply {
                    configure(encFmt, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
                    start()
                }
                mux = MediaMuxer(outM4aFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            }

            fun drainEncoder(waitEnd: Boolean): Boolean {
                val e = enc ?: return false
                while (!isCancelled()) {
                    val eOut = e.dequeueOutputBuffer(encInfo, if (waitEnd) 2000 else 0)
                    if (eOut == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                        if (!muxStarted) { trackIdx = mux!!.addTrack(e.outputFormat); mux!!.start(); muxStarted = true }
                    } else if (eOut >= 0) {
                        val eb = e.getOutputBuffer(eOut)!!
                        if ((encInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0 && encInfo.size > 0 && muxStarted) {
                            eb.position(encInfo.offset); eb.limit(encInfo.offset + encInfo.size)
                            mux!!.writeSampleData(trackIdx, eb, encInfo)
                        }
                        e.releaseOutputBuffer(eOut, false)
                        if ((encInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) return true
                    } else {
                        if (!waitEnd) break
                    }
                }
                return false
            }

            fun processAndEncode(data: ByteArray, lenBytes: Int): Boolean {
                val aligned = (lenBytes / 4) * 4
                if (aligned <= 0) return true
                if (!onChunkReady(data, aligned)) return false
                var off = 0
                while (off < aligned && !isCancelled()) {
                    drainEncoder(false)
                    val eIn = enc!!.dequeueInputBuffer(2000)
                    if (eIn >= 0) {
                        val eb = enc!!.getInputBuffer(eIn)!!; eb.clear()
                        val chunk = minOf(aligned - off, eb.remaining())
                        eb.put(data, off, chunk)
                        val pts = (ptsBytes * 1_000_000L) / (rate * 4L)
                        enc!!.queueInputBuffer(eIn, 0, chunk, pts, 0)
                        off += chunk; ptsBytes += chunk
                    }
                }
                return !isCancelled()
            }

            while (!isCancelled()) {
                if (!decEos) {
                    val inI = dec.dequeueInputBuffer(0)
                    if (inI >= 0) {
                        val sz = ex.readSampleData(dec.getInputBuffer(inI)!!, 0)
                        if (sz < 0) {
                            dec.queueInputBuffer(inI, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            decEos = true
                        } else {
                            if (totalDurationUs > 0) {
                                val pct = ((ex.sampleTime * 100L) / totalDurationUs).toInt().coerceIn(0, 99)
                                if (pct != lastPct) { lastPct = pct; onProgress(pct) }
                            }
                            dec.queueInputBuffer(inI, 0, sz, ex.sampleTime, 0)
                            ex.advance()
                        }
                    }
                }

                val outI = dec.dequeueOutputBuffer(decInfo, 0)
                if (outI == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    rate = dec.outputFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                    ch = dec.outputFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                } else if (outI >= 0) {
                    ensureEncoderStarted(rate)
                    val b = dec.getOutputBuffer(outI)!!
                    if (decInfo.size > 0) {
                        b.position(decInfo.offset)
                        b.limit(decInfo.offset + decInfo.size)
                        val raw = ByteArray(decInfo.size)
                        b.get(raw)
                        val stereoBytes = if (ch == 1) {
                            val m = ShortArray(raw.size / 2)
                            ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(m)
                            val s = ByteBuffer.allocate(m.size * 4).order(ByteOrder.LITTLE_ENDIAN)
                            for (x in m) { s.putShort(x); s.putShort(x) }
                            s.array()
                        } else {
                            raw
                        }

                        var srcPos = 0
                        while (srcPos < stereoBytes.size) {
                            val space = stageBuf.size - stageLen
                            val copyLen = minOf(space, stereoBytes.size - srcPos)
                            System.arraycopy(stereoBytes, srcPos, stageBuf, stageLen, copyLen)
                            stageLen += copyLen
                            srcPos += copyLen
                            if (stageLen == stageBuf.size) {
                                if (!processAndEncode(stageBuf, stageLen)) return false
                                stageLen = 0
                            }
                        }
                    }
                    b.clear()
                    dec.releaseOutputBuffer(outI, false)

                    if ((decInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                        if (stageLen > 0) {
                            if (!processAndEncode(stageBuf, stageLen)) return false
                            stageLen = 0
                        }
                        while (!isCancelled()) {
                            drainEncoder(false)
                            val eIn = enc!!.dequeueInputBuffer(2000)
                            if (eIn >= 0) {
                                enc!!.queueInputBuffer(eIn, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                break
                            }
                        }
                        drainEncoder(true)
                        onProgress(100)
                        return !isCancelled() && muxStarted
                    }
                }
                drainEncoder(false)
            }
            false
        } catch (_: Exception) {
            false
        } finally {
            try { dec?.stop(); dec?.release() } catch (_: Exception) {}
            try { enc?.stop(); enc?.release() } catch (_: Exception) {}
            try { ex.release() } catch (_: Exception) {}
            try { if (muxStarted) { mux?.stop(); mux?.release() } } catch (_: Exception) {}
        }
    }
}
