package com.example.audio360

import android.media.*
import java.io.File
import java.io.FileInputStream
import java.nio.ByteBuffer

object AudioCompressor {
    fun wavToM4a(wavFile: File, outM4aFile: File): Boolean {
        return try {
            val fis = FileInputStream(wavFile)
            val header = ByteArray(44)
            if (fis.read(header) < 44) { fis.close(); return false }
            val sampleRate = ByteBuffer.wrap(header, 24, 4).order(java.nio.ByteOrder.LITTLE_ENDIAN).int
            val channels = ByteBuffer.wrap(header, 22, 2).order(java.nio.ByteOrder.LITTLE_ENDIAN).short.toInt()

            val format = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, sampleRate, channels).apply {
                setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
                setInteger(MediaFormat.KEY_BIT_RATE, 192000)
                setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16384)
            }

            val encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC).apply {
                configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
                start()
            }
            val muxer = MediaMuxer(outM4aFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            var trackIndex = -1
            var muxerStarted = false

            val bufInfo = MediaCodec.BufferInfo()
            val chunk = ByteArray(8192)
            var totalBytesRead = 0L
            var eosSent = false

            while (true) {
                if (!eosSent) {
                    val inIdx = encoder.dequeueInputBuffer(10000)
                    if (inIdx >= 0) {
                        val inBuf = encoder.getInputBuffer(inIdx)!!
                        inBuf.clear()
                        val read = fis.read(chunk, 0, minOf(chunk.size, inBuf.remaining()))
                        if (read < 0) {
                            encoder.queueInputBuffer(inIdx, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            eosSent = true
                        } else {
                            inBuf.put(chunk, 0, read)
                            val ptsUs = (totalBytesRead * 1_000_000L) / (sampleRate * channels * 2L)
                            encoder.queueInputBuffer(inIdx, 0, read, ptsUs, 0)
                            totalBytesRead += read
                        }
                    }
                }

                val outIdx = encoder.dequeueOutputBuffer(bufInfo, 10000)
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
            fis.close(); encoder.stop(); encoder.release()
            if (muxerStarted) { muxer.stop(); muxer.release() }
            true
        } catch (e: Exception) {
            false
        }
    }
}
