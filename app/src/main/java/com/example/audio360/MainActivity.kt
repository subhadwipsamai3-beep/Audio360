package com.example.audio360

import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaPlayer
import android.net.Uri
import android.os.Bundle
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

class MainActivity : AppCompatActivity() {

    private lateinit var statusText: TextView
    private lateinit var btnSelect: Button
    private lateinit var btnPlayPause: Button
    private lateinit var btnDelete: Button

    private var mediaPlayer: MediaPlayer? = null
    private var tempDecodedWav: File? = null
    private var tempOutputWav: File? = null
    private var isNativeLoaded = false

    external fun convertTo360(inputPath: String, outputPath: String): Boolean

    private val pickAudioLauncher = registerForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) {
            processAudio(uri)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        statusText = findViewById(R.id.statusText)
        btnSelect = findViewById(R.id.btnSelect)
        btnPlayPause = findViewById(R.id.btnPlayPause)
        btnDelete = findViewById(R.id.btnDelete)

        try {
            System.loadLibrary("audio360")
            isNativeLoaded = true
        } catch (e: Throwable) {
            statusText.text = "Engine Load Error:\n${e.message}"
            btnSelect.isEnabled = false
        }

        btnSelect.setOnClickListener {
            if (!isNativeLoaded) return@setOnClickListener
            cleanUpTempFiles()
            pickAudioLauncher.launch("audio/*")
        }

        btnPlayPause.setOnClickListener {
            mediaPlayer?.let { player ->
                if (player.isPlaying) {
                    player.pause()
                    btnPlayPause.text = "Play 360°"
                } else {
                    player.start()
                    btnPlayPause.text = "Pause 360°"
                }
            }
        }

        btnDelete.setOnClickListener {
            cleanUpTempFiles()
            statusText.text = "Audio deleted from cache!"
            Toast.makeText(this, "Deleted!", Toast.LENGTH_SHORT).show()
        }
    }

    private fun processAudio(uri: Uri) {
        statusText.text = "Decoding & Applying 360° C++ Engine...\nPlease wait!"
        btnSelect.isEnabled = false

        tempDecodedWav = File(cacheDir, "decoded_in.wav")
        tempOutputWav = File(cacheDir, "final_360.wav")

        Thread {
            val decodedOk = decodeAnyAudioToStereoWav(uri, tempDecodedWav!!)
            val convertedOk = if (decodedOk) {
                convertTo360(tempDecodedWav!!.absolutePath, tempOutputWav!!.absolutePath)
            } else false

            tempDecodedWav?.delete()

            runOnUiThread {
                btnSelect.isEnabled = true
                if (convertedOk) {
                    statusText.text = "360° Ready! Put on your headphones 🎧"
                    setupPlayer()
                    btnPlayPause.isEnabled = true
                    btnDelete.isEnabled = true
                } else {
                    statusText.text = "Failed to process this audio file."
                    cleanUpTempFiles()
                }
            }
        }.start()
    }

    private fun decodeAnyAudioToStereoWav(uri: Uri, outWavFile: File): Boolean {
        return try {
            val extractor = MediaExtractor()
            extractor.setDataSource(this, uri, null)

            var trackIndex = -1
            var format: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val f = extractor.getTrackFormat(i)
                val mime = f.getString(MediaFormat.KEY_MIME) ?: ""
                if (mime.startsWith("audio/")) {
                    trackIndex = i
                    format = f
                    break
                }
            }
            if (trackIndex < 0 || format == null) return false

            extractor.selectTrack(trackIndex)
            val mime = format.getString(MediaFormat.KEY_MIME)!!
            var sampleRate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            var channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)

            val codec = MediaCodec.createDecoderByType(mime)
            codec.configure(format, null, null, 0)
            codec.start()

            val pcmStream = ByteArrayOutputStream()
            val bufferInfo = MediaCodec.BufferInfo()
            var isEOS = false

            while (true) {
                if (!isEOS) {
                    val inIndex = codec.dequeueInputBuffer(10000)
                    if (inIndex >= 0) {
                        val inBuf = codec.getInputBuffer(inIndex)!!
                        val sampleSize = extractor.readSampleData(inBuf, 0)
                        if (sampleSize < 0) {
                            codec.queueInputBuffer(inIndex, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            isEOS = true
                        } else {
                            codec.queueInputBuffer(inIndex, 0, sampleSize, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                    }
                }

                val outIndex = codec.dequeueOutputBuffer(bufferInfo, 10000)
                if (outIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    val newFormat = codec.outputFormat
                    sampleRate = newFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                    channels = newFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                } else if (outIndex >= 0) {
                    val outBuf = codec.getOutputBuffer(outIndex)!!
                    val chunk = ByteArray(bufferInfo.size)
                    outBuf.get(chunk)
                    outBuf.clear()

                    if (channels == 1) {
                        val monoShorts = ShortArray(chunk.size / 2)
                        ByteBuffer.wrap(chunk).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(monoShorts)
                        val stereoBytes = ByteBuffer.allocate(monoShorts.size * 4).order(ByteOrder.LITTLE_ENDIAN)
                        for (s in monoShorts) {
                            stereoBytes.putShort(s)
                            stereoBytes.putShort(s)
                        }
                        pcmStream.write(stereoBytes.array())
                    } else {
                        pcmStream.write(chunk)
                    }

                    codec.releaseOutputBuffer(outIndex, false)
                    if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break
                }
            }

            codec.stop()
            codec.release()
            extractor.release()

            val pcmBytes = pcmStream.toByteArray()
            writeWavFile(outWavFile, pcmBytes, sampleRate, 2)
            true
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }

    private fun writeWavFile(file: File, pcmData: ByteArray, sampleRate: Int, channels: Int) {
        val byteRate = sampleRate * channels * 2
        val totalDataLen = pcmData.size + 36
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)

        header.put("RIFF".toByteArray())
        header.putInt(totalDataLen)
        header.put("WAVE".toByteArray())
        header.put("fmt ".toByteArray())
        header.putInt(16)
        header.putShort(1)
        header.putShort(channels.toShort())
        header.putInt(sampleRate)
        header.putInt(byteRate)
        header.putShort((channels * 2).toShort())
        header.putShort(16)
        header.put("data".toByteArray())
        header.putInt(pcmData.size)

        FileOutputStream(file).use { out ->
            out.write(header.array())
            out.write(pcmData)
        }
    }

    private fun setupPlayer() {
        mediaPlayer?.release()
        mediaPlayer = MediaPlayer().apply {
            setDataSource(tempOutputWav!!.absolutePath)
            prepare()
        }
    }

    private fun cleanUpTempFiles() {
        mediaPlayer?.stop()
        mediaPlayer?.release()
        mediaPlayer = null

        tempDecodedWav?.delete()
        tempOutputWav?.delete()
        tempDecodedWav = null
        tempOutputWav = null

        btnPlayPause.isEnabled = false
        btnPlayPause.text = "2. Play / Pause 360°"
        btnDelete.isEnabled = false
    }

    override fun onDestroy() {
        super.onDestroy()
        cleanUpTempFiles()
    }
}
