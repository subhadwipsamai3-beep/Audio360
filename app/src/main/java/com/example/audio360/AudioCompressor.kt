package com.example.audio360

import android.media.*
import java.io.File

object AudioCompressor {
    fun pcmToM4a(pcmBytes: ByteArray, sampleRate: Int, outM4aFile: File, isCancelled: () -> Boolean): Boolean {
        return try {
            val format = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, sampleRate, 2).apply {
                setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
                setInteger(MediaFormat.KEY_BIT_RATE, 128000)
                setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 65536)
            }

            val encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC).apply {
                configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
                start()
            }
            val muxer = MediaMuxer(outM4aFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            var trackIndex = -1
            var muxerStarted = false

            val bufInfo = MediaCodec.BufferInfo()
            var offset = 0
            var eosSent = false

            while (!isCancelled()) {
                if (!eosSent) {
                    val inIdx = encoder.dequeueInputBuffer(1000)
                    if (inIdx >= 0) {
                        val inBuf = encoder.getInputBuffer(inIdx)!!
                        inBuf.clear()
                        if (offset >= pcmBytes.size) {
                            encoder.queueInputBuffer(inIdx, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            eosSent = true
                        } else {
                            val len = minOf(pcmBytes.size - offset, inBuf.remaining())
                            inBuf.put(pcmBytes, offset, len)
                            val ptsUs = (offset * 1_000_000L) / (sampleRate * 4L)
                            encoder.queueInputBuffer(inIdx, 0, len, ptsUs, 0)
                            offset += len
                        }
                    }
                }

                val outIdx = encoder.dequeueOutputBuffer(bufInfo, 1000)
                if (outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    trackIndex = muxer.addTrack(encoder.outputFormat)
                    muxer.start()
                    muxerStarted = true
                } else if (outIdx >= 0) {
                    val outBuf = encoder.getOutputBuffer(outIdx)!!
                    if ((bufInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0 && bufInfo.size > 0 && muxerStarted) {
                        outBuf.position(bufInfo.offset)
                        outBuf.limit(bufInfo.offset + bufInfo.size)
                        muxer.writeSampleData(trackIndex, outBuf, bufInfo)
                    }
                    encoder.releaseOutputBuffer(outIdx, false)
                    if ((bufInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break
                }
            }
            encoder.stop(); encoder.release()
            if (muxerStarted) { muxer.stop(); muxer.release() }
            !isCancelled()
        } catch (e: Exception) {
            false
        }
    }
}
