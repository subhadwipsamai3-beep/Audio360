package com.example.audio360

import android.content.Context
import android.media.*
import android.net.Uri
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

object AudioCompressor {
    fun convertUriDirectToM4a(
        ctx: Context,
        uri: Uri,
        outM4aFile: File,
        isCancelled: () -> Boolean,
        onChunkReady: (ByteArray, Int) -> Boolean
    ): Boolean {
        var ex: MediaExtractor? = null
        var dec: MediaCodec? = null
        var enc: MediaCodec? = null
        var mux: MediaMuxer? = null
        var muxStarted = false

        return try {
            ex = MediaExtractor().apply { setDataSource(ctx, uri, null) }
            var idx = -1; var inFmt: MediaFormat? = null
            for (i in 0 until ex.trackCount) {
                val f = ex.getTrackFormat(i)
                if ((f.getString(MediaFormat.KEY_MIME) ?: "").startsWith("audio/")) { idx = i; inFmt = f; break }
            }
            if (idx < 0 || inFmt == null) return false
            ex.selectTrack(idx)

            var rate = inFmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            var ch = inFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            dec = MediaCodec.createDecoderByType(inFmt.getString(MediaFormat.KEY_MIME)!!).apply { configure(inFmt, null, null, 0); start() }

            val decInfo = MediaCodec.BufferInfo(); val encInfo = MediaCodec.BufferInfo()
            var decEos = false; var trackIdx = -1; var ptsBytes = 0L

            fun ensureEncoderStarted(sr: Int) {
                if (enc != null) return
                val encFmt = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, sr, 2).apply {
                    setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
                    setInteger(MediaFormat.KEY_BIT_RATE, 192000)
                    setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 65536)
                }
                enc = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC).apply { configure(encFmt, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE); start() }
                mux = MediaMuxer(outM4aFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            }

            fun drainEncoder(waitEnd: Boolean): Boolean {
                val e = enc ?: return false
                while (!isCancelled()) {
                    val eOut = e.dequeueOutputBuffer(encInfo, if (waitEnd) 5000 else 0)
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

            while (!isCancelled()) {
                if (!decEos) {
                    val inI = dec.dequeueInputBuffer(2000)
                    if (inI >= 0) {
                        val sz = ex.readSampleData(dec.getInputBuffer(inI)!!, 0)
                        if (sz < 0) { dec.queueInputBuffer(inI, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM); decEos = true }
                        else { dec.queueInputBuffer(inI, 0, sz, ex.sampleTime, 0); ex.advance() }
                    }
                }

                val outI = dec.dequeueOutputBuffer(decInfo, 2000)
                if (outI == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    rate = dec.outputFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                    ch = dec.outputFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                } else if (outI >= 0) {
                    ensureEncoderStarted(rate)
                    val b = dec.getOutputBuffer(outI)!!
                    val raw = ByteArray(decInfo.size); b.get(raw); b.clear()
                    dec.releaseOutputBuffer(outI, false)

                    val stereoBytes = if (ch == 1) {
                        val m = ShortArray(raw.size / 2)
                        ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(m)
                        val s = ByteBuffer.allocate(m.size * 4).order(ByteOrder.LITTLE_ENDIAN)
                        for (x in m) { s.putShort(x); s.putShort(x) }
                        s.array()
                    } else raw

                    if (stereoBytes.isNotEmpty()) {
                        if (!onChunkReady(stereoBytes, stereoBytes.size)) return false
                        var off = 0
                        while (off < stereoBytes.size && !isCancelled()) {
                            drainEncoder(false)
                            val eIn = enc!!.dequeueInputBuffer(5000)
                            if (eIn >= 0) {
                                val eb = enc!!.getInputBuffer(eIn)!!; eb.clear()
                                val len = minOf(stereoBytes.size - off, eb.remaining())
                                eb.put(stereoBytes, off, len)
                                val pts = (ptsBytes * 1_000_000L) / (rate * 4L)
                                enc!!.queueInputBuffer(eIn, 0, len, pts, 0)
                                off += len; ptsBytes += len
                            }
                        }
                    }

                    if ((decInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                        while (!isCancelled()) {
                            drainEncoder(false)
                            val eIn = enc!!.dequeueInputBuffer(5000)
                            if (eIn >= 0) {
                                enc!!.queueInputBuffer(eIn, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                break
                            }
                        }
                        drainEncoder(true)
                        return !isCancelled() && muxStarted
                    }
                }
                drainEncoder(false)
            }
            false
        } catch (e: Exception) {
            false
        } finally {
            try { dec?.stop(); dec?.release() } catch (_: Exception) {}
            try { enc?.stop(); enc?.release() } catch (_: Exception) {}
            try { ex?.release() } catch (_: Exception) {}
            try { if (muxStarted) { mux?.stop(); mux?.release() } } catch (_: Exception) {}
        }
    }
}
