package com.example.audio360

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.media.*
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.widget.*
import java.io.*
import java.nio.*

class MainActivity : Activity() {
    private lateinit var statusText: TextView
    private lateinit var btnSelect: Button
    private lateinit var btnPlayPause: Button
    private lateinit var btnDelete: Button
    private var mediaPlayer: MediaPlayer? = null
    private var tempIn: File? = null
    private var tempOut: File? = null
    private var isLoaded = false

    external fun convertTo360(inputPath: String, outputPath: String): Boolean

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(Color.parseColor("#0F0F13"))
            setPadding(60, 60, 60, 60)
        }
        val title = TextView(this).apply {
            text = "360 SPATIAL 8D"
            textSize = 26f
            setTextColor(Color.parseColor("#00E5FF"))
            gravity = Gravity.CENTER
        }
        statusText = TextView(this).apply {
            text = "Select any MP3 / M4A / WAV song"
            textSize = 16f
            setTextColor(Color.LTGRAY)
            gravity = Gravity.CENTER
            setPadding(0, 30, 0, 70)
        }
        btnSelect = Button(this).apply {
            text = "1. Select Song"
            setBackgroundColor(Color.parseColor("#00E5FF"))
            setTextColor(Color.BLACK)
        }
        btnPlayPause = Button(this).apply { text = "2. Play / Pause"; isEnabled = false }
        btnDelete = Button(this).apply {
            text = "3. Delete Temp"
            setBackgroundColor(Color.parseColor("#D32F2F"))
            setTextColor(Color.WHITE)
            isEnabled = false
        }
        layout.addView(title); layout.addView(statusText)
        layout.addView(btnSelect); layout.addView(btnPlayPause); layout.addView(btnDelete)
        setContentView(layout)

        try { System.loadLibrary("audio360"); isLoaded = true }
        catch (e: Throwable) { statusText.text = "Error: ${e.message}"; btnSelect.isEnabled = false }

        btnSelect.setOnClickListener {
            if (!isLoaded) return@setOnClickListener
            cleanUp()
            startActivityForResult(Intent.createChooser(Intent(Intent.ACTION_GET_CONTENT).apply { type = "audio/*" }, "Select"), 101)
        }
        btnPlayPause.setOnClickListener {
            mediaPlayer?.let { p ->
                if (p.isPlaying) { p.pause(); btnPlayPause.text = "Play 360" }
                else { p.start(); btnPlayPause.text = "Pause 360" }
            }
        }
        btnDelete.setOnClickListener {
            cleanUp(); statusText.text = "Deleted!"; Toast.makeText(this, "Deleted!", Toast.LENGTH_SHORT).show()
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(req: Int, res: Int, data: Intent?) {
        super.onActivityResult(req, res, data)
        if (req == 101 && res == RESULT_OK) data?.data?.let { processAudio(it) }
    }

    private fun processAudio(uri: Uri) {
        statusText.text = "Converting to 360... Wait!"
        btnSelect.isEnabled = false
        tempIn = File(cacheDir, "in.wav"); tempOut = File(cacheDir, "out.wav")
        Thread {
            val ok = decodeToWav(uri, tempIn!!) && convertTo360(tempIn!!.absolutePath, tempOut!!.absolutePath)
            tempIn?.delete()
            runOnUiThread {
                btnSelect.isEnabled = true
                if (ok) {
                    statusText.text = "360 Ready! Put on headphones"
                    mediaPlayer?.release()
                    mediaPlayer = MediaPlayer().apply { setDataSource(tempOut!!.absolutePath); prepare() }
                    btnPlayPause.isEnabled = true; btnDelete.isEnabled = true
                } else { statusText.text = "Failed to process!"; cleanUp() }
            }
        }.start()
    }

    private fun decodeToWav(uri: Uri, outFile: File): Boolean = try {
        val ex = MediaExtractor().apply { setDataSource(this@MainActivity, uri, null) }
        var idx = -1; var fmt: MediaFormat? = null
        for (i in 0 until ex.trackCount) {
            val f = ex.getTrackFormat(i)
            if ((f.getString(MediaFormat.KEY_MIME) ?: "").startsWith("audio/")) { idx = i; fmt = f; break }
        }
        ex.selectTrack(idx)
        var rate = fmt!!.getInteger(MediaFormat.KEY_SAMPLE_RATE)
        var ch = fmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
        val codec = MediaCodec.createDecoderByType(fmt.getString(MediaFormat.KEY_MIME)!!).apply { configure(fmt, null, null, 0); start() }
        val pcm = ByteArrayOutputStream(); val info = MediaCodec.BufferInfo(); var eos = false
        while (true) {
            if (!eos) {
                val i = codec.dequeueInputBuffer(10000)
                if (i >= 0) {
                    val sz = ex.readSampleData(codec.getInputBuffer(i)!!, 0)
                    if (sz < 0) { codec.queueInputBuffer(i, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM); eos = true }
                    else { codec.queueInputBuffer(i, 0, sz, ex.sampleTime, 0); ex.advance() }
                }
            }
            val o = codec.dequeueOutputBuffer(info, 10000)
            if (o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                rate = codec.outputFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                ch = codec.outputFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            } else if (o >= 0) {
                val buf = codec.getOutputBuffer(o)!!; val chunk = ByteArray(info.size); buf.get(chunk); buf.clear()
                if (ch == 1) {
                    val m = ShortArray(chunk.size / 2); ByteBuffer.wrap(chunk).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(m)
                    val s = ByteBuffer.allocate(m.size * 4).order(ByteOrder.LITTLE_ENDIAN)
                    for (x in m) { s.putShort(x); s.putShort(x) }
                    pcm.write(s.array())
                } else pcm.write(chunk)
                codec.releaseOutputBuffer(o, false)
                if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break
            }
        }
        codec.stop(); codec.release(); ex.release()
        val data = pcm.toByteArray()
        val h = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray()); putInt(data.size + 36); put("WAVEfmt ".toByteArray()); putInt(16)
            putShort(1); putShort(2); putInt(rate); putInt(rate * 4); putShort(4); putShort(16)
            put("data".toByteArray()); putInt(data.size)
        }
        FileOutputStream(outFile).use { it.write(h.array()); it.write(data) }
        true
    } catch (e: Exception) { false }

    private fun cleanUp() {
        mediaPlayer?.stop(); mediaPlayer?.release(); mediaPlayer = null
        tempIn?.delete(); tempOut?.delete(); tempIn = null; tempOut = null
        btnPlayPause.isEnabled = false; btnPlayPause.text = "2. Play / Pause"; btnDelete.isEnabled = false
    }

    override fun onDestroy() { super.onDestroy(); cleanUp() }
}
