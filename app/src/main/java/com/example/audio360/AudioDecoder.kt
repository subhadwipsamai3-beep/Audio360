package com.example.audio360

import android.content.Context
import android.media.*
import android.net.Uri
import java.io.*
import java.nio.*

object AudioDecoder {
    fun decodeToWav(ctx: Context, uri: Uri, outFile: File, isCancelled: () -> Boolean): Boolean {
        return try {
            val ex = MediaExtractor().apply { setDataSource(ctx, uri, null) }
            var idx = -1
            var fmt: MediaFormat? = null
            var tIdx = 0
            while (tIdx < ex.trackCount) {
                val f = ex.getTrackFormat(tIdx)
                if ((f.getString(MediaFormat.KEY_MIME) ?: "").startsWith("audio/")) {
                    idx = tIdx
                    fmt = f
                    break
                }
                tIdx++
            }
            ex.selectTrack(idx)
            var rate = fmt!!.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            var ch = fmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            val codec = MediaCodec.createDecoderByType(fmt.getString(MediaFormat.KEY_MIME)!!).apply {
                configure(fmt, null, null, 0)
                start()
            }
            val pcm = ByteArrayOutputStream()
            val info = MediaCodec.BufferInfo()
            var eos = false
            while (!isCancelled()) {
                if (!eos) {
                    val i = codec.dequeueInputBuffer(10000)
                    if (i >= 0) {
                        val sz = ex.readSampleData(codec.getInputBuffer(i)!!, 0)
                        if (sz < 0) {
                            codec.queueInputBuffer(i, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            eos = true
                        } else {
                            codec.queueInputBuffer(i, 0, sz, ex.sampleTime, 0)
                            ex.advance()
                        }
                    }
                }
                val o = codec.dequeueOutputBuffer(info, 10000)
                if (o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    rate = codec.outputFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                    ch = codec.outputFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                } else if (o >= 0) {
                    val buf = codec.getOutputBuffer(o)!!
                    val chunk = ByteArray(info.size)
                    buf.get(chunk)
                    buf.clear()
                    if (ch == 1) {
                        val m = ShortArray(chunk.size / 2)
                        ByteBuffer.wrap(chunk).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(m)
                        val s = ByteBuffer.allocate(m.size * 4).order(ByteOrder.LITTLE_ENDIAN)
                        var mi = 0
                        while (mi < m.size) {
                            s.putShort(m[mi])
                            s.putShort(m[mi])
                            mi++
                        }
                        pcm.write(s.array())
                    } else {
                        pcm.write(chunk)
                    }
                    codec.releaseOutputBuffer(o, false)
                    if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break
                }
            }
            codec.stop()
            codec.release()
            ex.release()
            if (isCancelled()) return false
            val data = pcm.toByteArray()
            val h = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
                put("RIFF".toByteArray())
                putInt(data.size + 36)
                put("WAVEfmt ".toByteArray())
                putInt(16)
                putShort(1)
                putShort(2)
                putInt(rate)
                putInt(rate * 4)
                putShort(4)
                putShort(16)
                put("data".toByteArray())
                putInt(data.size)
            }
            FileOutputStream(outFile).use {
                it.write(h.array())
                it.write(data)
            }
            true
        } catch (e: Exception) {
            false
        }
    }
}
