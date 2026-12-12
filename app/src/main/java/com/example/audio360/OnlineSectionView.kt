package com.example.audio360

import android.content.ClipboardManager
import android.content.Context
import android.graphics.*
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.text.TextUtils
import android.view.*
import android.widget.*
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlin.math.abs

class OnlineSectionView(
    ctx: Context,
    private val onConvertStreamUrl: (songTitle: String, streamUrl: String) -> Unit
) : FrameLayout(ctx) {

    data class OnlineTrack(val title: String, val author: String, val durationText: String, val videoId: String)

    private val offlineLayout: LinearLayout
    private val onlineLayout: LinearLayout
    private val modeSliderView: View
    private val searchSection: LinearLayout
    private val linkSection: LinearLayout

    private val etQuery: EditText
    private val listResults: ListView
    private val tvSearchStatus: TextView
    private val results = mutableListOf<OnlineTrack>()
    private val adapter: BaseAdapter

    private val etLink: EditText
    private val tvLinkStatus: TextView

    private var activeMode = 0
    private var downX = 0f

    private val invidiousInstances = listOf(
        "https://inv.nadeko." + "net",
        "https://invidious.nerdvpn." + "de",
        "https://yewtu." + "be",
        "https://invidious.privacyredirect." + "com"
    )

    private val pipedInstances = listOf(
        "https://pipedapi." + "kavin.rocks",
        "https://pipedapi." + "adminforge.de",
        "https://pipedapi." + "smnz.de"
    )

    init {
        offlineLayout = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(40, 20, 40, 40)
            visibility = View.GONE
        }

        val brokenHeartView = object : View(ctx) {
            val p = Paint(Paint.ANTI_ALIAS_FLAG)
            override fun onDraw(c: Canvas) {
                val cx = width / 2f
                val cy = height / 2f - 10f

                p.shader = RadialGradient(cx, cy + 20f, 175f, intArrayOf(Color.argb(40, 148, 163, 184), Color.TRANSPARENT), null, Shader.TileMode.CLAMP)
                c.drawCircle(cx, cy + 20f, 175f, p)
                p.shader = null

                c.save()
                c.translate(cx - 26f, cy - 18f)
                c.rotate(-14f)
                val leftHeart = Path().apply {
                    moveTo(0f, -55f)
                    cubicTo(-35f, -105f, -115f, -75f, -105f, -10f)
                    cubicTo(-95f, 45f, -35f, 80f, 5f, 105f)
                    lineTo(-12f, 58f)
                    lineTo(14f, 22f)
                    lineTo(-10f, -16f)
                    lineTo(12f, -38f)
                    close()
                }
                p.style = Paint.Style.FILL
                p.shader = LinearGradient(-105f, -90f, 15f, 105f, intArrayOf(Color.argb(175, 241, 245, 249), Color.argb(70, 148, 163, 184), Color.argb(135, 203, 213, 225)), null, Shader.TileMode.CLAMP)
                c.drawPath(leftHeart, p)
                p.shader = null
                p.style = Paint.Style.STROKE; p.strokeWidth = 3f; p.color = Color.argb(210, 255, 255, 255)
                c.drawPath(leftHeart, p)
                c.restore()

                c.save()
                c.translate(cx + 42f, cy + 34f)
                c.rotate(28f)
                val rightHeart = Path().apply {
                    moveTo(8f, -45f)
                    cubicTo(42f, -95f, 115f, -65f, 102f, -4f)
                    cubicTo(92f, 48f, 36f, 82f, -4f, 105f)
                    lineTo(-16f, 58f)
                    lineTo(10f, 22f)
                    lineTo(-14f, -16f)
                    close()
                }
                p.style = Paint.Style.FILL
                p.shader = LinearGradient(-15f, -80f, 105f, 105f, intArrayOf(Color.argb(165, 241, 245, 249), Color.argb(60, 148, 163, 184), Color.argb(130, 203, 213, 225)), null, Shader.TileMode.CLAMP)
                c.drawPath(rightHeart, p)
                p.shader = null
                p.style = Paint.Style.STROKE; p.strokeWidth = 3f; p.color = Color.argb(200, 255, 255, 255)
                c.drawPath(rightHeart, p)
                c.restore()

                val shards = listOf(
                    floatArrayOf(cx - 8f, cy + 48f, 12f),
                    floatArrayOf(cx - 26f, cy + 72f, 9f),
                    floatArrayOf(cx + 4f, cy + 76f, 8f),
                    floatArrayOf(cx - 4f, cy + 8f, 7f)
                )
                for (s in shards) {
                    val sp = Path().apply {
                        moveTo(s[0], s[1] - s[2])
                        lineTo(s[0] + s[2], s[1] + s[2] * 0.4f)
                        lineTo(s[0] - s[2] * 0.6f, s[1] + s[2])
                        close()
                    }
                    p.style = Paint.Style.FILL; p.color = Color.argb(150, 226, 232, 240); c.drawPath(sp, p)
                    p.style = Paint.Style.STROKE; p.strokeWidth = 1.8f; p.color = Color.argb(220, 255, 255, 255); c.drawPath(sp, p)
                }
            }
        }.apply { layoutParams = LinearLayout.LayoutParams(420, 320) }

        val tvOffTitle = TextView(ctx).apply {
            text = "You are offline"
            textSize = 20f; setTypeface(null, Typeface.BOLD); setTextColor(Color.WHITE)
            gravity = Gravity.CENTER; setPadding(0, 12, 0, 8)
        }
        val tvOffSub = TextView(ctx).apply {
            text = "Connect to the internet to search or paste link for 8D"
            textSize = 13f; setTextColor(Color.parseColor("#94A3B8"))
            gravity = Gravity.CENTER; setPadding(20, 0, 20, 28)
        }
        val btnRetry = Button(ctx).apply {
            text = "Retry"
            setTextColor(Color.WHITE); textSize = 14.5f; setTypeface(null, Typeface.BOLD); isAllCaps = false
            background = GradientDrawable().apply { setColor(Color.parseColor("#1D4ED8")); cornerRadius = 50f; setStroke(2, Color.parseColor("#38BDF8")) }
            layoutParams = LinearLayout.LayoutParams(260, 106)
            setOnClickListener { checkNetworkAndRefresh() }
        }
        offlineLayout.addView(brokenHeartView); offlineLayout.addView(tvOffTitle); offlineLayout.addView(tvOffSub); offlineLayout.addView(btnRetry)

        onlineLayout = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(4, 4, 4, 6)
            visibility = View.GONE
        }

        modeSliderView = object : View(ctx) {
            val p = Paint(Paint.ANTI_ALIAS_FLAG)
            val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD) }

            override fun onTouchEvent(ev: MotionEvent): Boolean {
                when (ev.action) {
                    MotionEvent.ACTION_DOWN -> { downX = ev.x; return true }
                    MotionEvent.ACTION_UP -> {
                        val dx = ev.x - downX
                        if (abs(dx) > 40f) setMode(if (dx < 0) 1 else 0)
                        else setMode(if (ev.x < width / 2f) 0 else 1)
                        return true
                    }
                }
                return super.onTouchEvent(ev)
            }

            override fun onDraw(c: Canvas) {
                val w = width.toFloat(); val h = height.toFloat()
                val gap = 16f
                val cardW = (w - gap) / 2f

                val r0 = RectF(2f, 4f, cardW, h - 4f)
                val sel0 = (activeMode == 0)
                p.style = Paint.Style.FILL
                p.color = if (sel0) Color.parseColor("#1E293B") else Color.parseColor("#111626")
                c.drawRoundRect(r0, 36f, 36f, p)
                p.style = Paint.Style.STROKE; p.strokeWidth = if (sel0) 3.2f else 1.8f
                p.color = if (sel0) Color.parseColor("#38BDF8") else Color.parseColor("#334155")
                c.drawRoundRect(r0, 36f, 36f, p)

                tp.color = if (sel0) Color.WHITE else Color.parseColor("#64748B")
                tp.textSize = 31f
                c.drawText("Search Song", r0.centerX(), r0.centerY() + 4f, tp)
                tp.textSize = 20f
                tp.color = if (sel0) Color.parseColor("#38BDF8") else Color.parseColor("#475569")
                c.drawText("Find by name", r0.centerX(), r0.centerY() + 34f, tp)

                val r1 = RectF(cardW + gap, 4f, w - 2f, h - 4f)
                val sel1 = (activeMode == 1)
                p.style = Paint.Style.FILL
                p.color = if (sel1) Color.parseColor("#1E293B") else Color.parseColor("#111626")
                c.drawRoundRect(r1, 36f, 36f, p)
                p.style = Paint.Style.STROKE; p.strokeWidth = if (sel1) 3.2f else 1.8f
                p.color = if (sel1) Color.parseColor("#F43F5E") else Color.parseColor("#334155")
                c.drawRoundRect(r1, 36f, 36f, p)

                tp.color = if (sel1) Color.WHITE else Color.parseColor("#64748B")
                tp.textSize = 31f
                c.drawText("Paste Link", r1.centerX(), r1.centerY() + 4f, tp)
                tp.textSize = 20f
                tp.color = if (sel1) Color.parseColor("#F43F5E") else Color.parseColor("#475569")
                c.drawText("YouTube URL to 8D", r1.centerX(), r1.centerY() + 34f, tp)
            }
        }.apply { layoutParams = LinearLayout.LayoutParams(-1, 138).apply { bottomMargin = 16 } }

        searchSection = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(-1, 0, 1f)
        }
        val searchRow = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        etQuery = EditText(ctx).apply {
            hint = "Type song name to search..."
            setHintTextColor(Color.parseColor("#64748B"))
            setTextColor(Color.WHITE); textSize = 14f; isSingleLine = true
            setPadding(28, 22, 28, 22)
            background = GradientDrawable().apply { setColor(Color.parseColor("#14192D")); cornerRadius = 50f; setStroke(2, Color.parseColor("#334155")) }
            layoutParams = LinearLayout.LayoutParams(0, 112, 1f).apply { rightMargin = 12 }
        }
        val btnSearch = Button(ctx).apply {
            text = "Search"
            setTextColor(Color.WHITE); textSize = 13.5f; setTypeface(null, Typeface.BOLD); isAllCaps = false
            background = GradientDrawable().apply { setColor(Color.parseColor("#1D4ED8")); cornerRadius = 50f; setStroke(2, Color.parseColor("#38BDF8")) }
            layoutParams = LinearLayout.LayoutParams(170, 112)
            setOnClickListener { performSearch(etQuery.text.toString().trim()) }
        }
        searchRow.addView(etQuery); searchRow.addView(btnSearch)

        tvSearchStatus = TextView(ctx).apply {
            text = "Search any song & tap '+ 8D' to add to playlist"
            textSize = 12f; setTextColor(Color.parseColor("#38BDF8"))
            setPadding(12, 12, 12, 8)
        }

        listResults = ListView(ctx).apply {
            divider = ColorDrawable(Color.argb(65, 148, 163, 184))
            dividerHeight = 2
            layoutParams = LinearLayout.LayoutParams(-1, 0, 1f)
        }

        adapter = object : BaseAdapter() {
            override fun getCount() = results.size
            override fun getItem(p: Int) = results[p]
            override fun getItemId(p: Int) = p.toLong()
            override fun getView(pos: Int, convertView: View?, parent: ViewGroup?): View {
                val item = results[pos]
                val row = LinearLayout(ctx).apply {
                    orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                    setPadding(12, 20, 12, 20)
                }
                val col = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL; layoutParams = LinearLayout.LayoutParams(0, -2, 1f) }
                val tTitle = TextView(ctx).apply {
                    text = item.title; textSize = 14f; setTypeface(null, Typeface.BOLD); setTextColor(Color.WHITE)
                    isSingleLine = true; ellipsize = TextUtils.TruncateAt.END
                }
                val tSub = TextView(ctx).apply {
                    text = "${item.durationText} • ${item.author}"
                    textSize = 11.5f; setTextColor(Color.parseColor("#94A3B8"))
                    isSingleLine = true; ellipsize = TextUtils.TruncateAt.END; setPadding(0, 4, 0, 0)
                }
                col.addView(tTitle); col.addView(tSub)

                val btnAdd = TextView(ctx).apply {
                    text = "+ 8D"
                    textSize = 12.5f; setTypeface(null, Typeface.BOLD); setTextColor(Color.WHITE)
                    gravity = Gravity.CENTER; setPadding(26, 14, 26, 14)
                    background = GradientDrawable().apply { setColor(Color.parseColor("#1D4ED8")); cornerRadius = 40f; setStroke(1, Color.parseColor("#38BDF8")) }
                    layoutParams = LinearLayout.LayoutParams(-2, -2).apply { leftMargin = 14 }
                    setOnClickListener { fetchVideoIdAndConvert(item.videoId, item.title) }
                }
                row.addView(col); row.addView(btnAdd)
                return row
            }
        }
        listResults.adapter = adapter
        searchSection.addView(searchRow); searchSection.addView(tvSearchStatus); searchSection.addView(listResults)

        linkSection = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(16, 28, 16, 20)
            visibility = View.GONE
            layoutParams = LinearLayout.LayoutParams(-1, 0, 1f)
        }

        tvLinkStatus = TextView(ctx).apply {
            text = "Paste any YouTube song link to convert into ~4 MB 8D"
            textSize = 12.5f; setTextColor(Color.parseColor("#38BDF8"))
            gravity = Gravity.CENTER
        }

        val tvLinkHead = TextView(ctx).apply {
            text = "Paste YouTube Song Link"
            textSize = 17f; setTypeface(null, Typeface.BOLD); setTextColor(Color.WHITE)
            gravity = Gravity.CENTER; setPadding(0, 0, 0, 18)
        }

        etLink = EditText(ctx).apply {
            hint = "https://youtu.be... or youtube.com..."
            setHintTextColor(Color.parseColor("#64748B"))
            setTextColor(Color.WHITE); textSize = 14f; isSingleLine = true
            setPadding(30, 26, 30, 26)
            background = GradientDrawable().apply { setColor(Color.parseColor("#14192D")); cornerRadius = 44f; setStroke(2, Color.parseColor("#475569")) }
            layoutParams = LinearLayout.LayoutParams(-1, 122).apply { bottomMargin = 20 }
        }

        val linkBtnRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = 22 }
        }

        val btnPasteClip = Button(ctx).apply {
            text = "Paste Link"
            setTextColor(Color.WHITE); textSize = 14f; setTypeface(null, Typeface.BOLD); isAllCaps = false
            background = GradientDrawable().apply { setColor(Color.parseColor("#1E293B")); cornerRadius = 50f; setStroke(2, Color.parseColor("#38BDF8")) }
            layoutParams = LinearLayout.LayoutParams(0, 114, 1f).apply { rightMargin = 10 }
            setOnClickListener {
                try {
                    val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    val clip = cm.primaryClip?.getItemAt(0)?.text?.toString() ?: ""
                    if (clip.isNotEmpty()) {
                        etLink.setText(clip)
                        tvLinkStatus.text = "Link pasted! Tap 'Convert & Add to 8D Playlist'"
                    } else {
                        Toast.makeText(ctx, "Clipboard is empty", Toast.LENGTH_SHORT).show()
                    }
                } catch (_: Exception) {}
            }
        }

        val btnClearLink = Button(ctx).apply {
            text = "Clear"
            setTextColor(Color.parseColor("#94A3B8")); textSize = 14f; setTypeface(null, Typeface.BOLD); isAllCaps = false
            background = GradientDrawable().apply { setColor(Color.parseColor("#14192D")); cornerRadius = 50f; setStroke(2, Color.parseColor("#334155")) }
            layoutParams = LinearLayout.LayoutParams(210, 114).apply { leftMargin = 10 }
            setOnClickListener { etLink.setText(""); tvLinkStatus.text = "Paste any YouTube song link above" }
        }
        linkBtnRow.addView(btnPasteClip); linkBtnRow.addView(btnClearLink)

        val btnAddLinkToPlaylist = Button(ctx).apply {
            text = "Convert & Add to 8D Playlist"
            setTextColor(Color.WHITE); textSize = 15.5f; setTypeface(null, Typeface.BOLD); isAllCaps = false
            background = GradientDrawable().apply { setColor(Color.parseColor("#BE185D")); cornerRadius = 54f; setStroke(2, Color.parseColor("#F43F5E")) }
            layoutParams = LinearLayout.LayoutParams(-1, 126).apply { bottomMargin = 18 }
            setOnClickListener {
                val rawUrl = etLink.text.toString().trim()
                val vid = extractVideoIdFromUrl(rawUrl)
                if (vid.isEmpty()) {
                    tvLinkStatus.text = "Invalid link! Paste a valid YouTube video/music URL."
                } else {
                    fetchVideoIdAndConvert(vid, "")
                }
            }
        }

        linkSection.addView(tvLinkHead); linkSection.addView(etLink); linkSection.addView(linkBtnRow); linkSection.addView(btnAddLinkToPlaylist); linkSection.addView(tvLinkStatus)

        onlineLayout.addView(modeSliderView); onlineLayout.addView(searchSection); onlineLayout.addView(linkSection)
        addView(offlineLayout); addView(onlineLayout)
        checkNetworkAndRefresh()
    }

    private fun setMode(mode: Int) {
        activeMode = mode
        modeSliderView.invalidate()
        if (mode == 0) {
            linkSection.visibility = View.GONE
            searchSection.visibility = View.VISIBLE
        } else {
            searchSection.visibility = View.GONE
            linkSection.visibility = View.VISIBLE
        }
    }

    private fun extractVideoIdFromUrl(url: String): String {
        if (url.isEmpty()) return ""
        return when {
            url.contains("youtu.be/") -> url.substringAfter("youtu.be/").substringBefore("?").substringBefore("&").substringBefore("/")
            url.contains("v=") -> url.substringAfter("v=").substringBefore("&").substringBefore("#")
            url.contains("/shorts/") -> url.substringAfter("/shorts/").substringBefore("?").substringBefore("&")
            url.length == 11 && !url.contains(" ") -> url
            else -> ""
        }
    }

    fun checkNetworkAndRefresh() {
        if (isOnline()) {
            offlineLayout.visibility = View.GONE
            onlineLayout.visibility = View.VISIBLE
        } else {
            onlineLayout.visibility = View.GONE
            offlineLayout.visibility = View.VISIBLE
        }
    }

    @Suppress("DEPRECATION")
    private fun isOnline(): Boolean {
        return try {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                val net = cm.activeNetwork
                if (net != null) {
                    val caps = cm.getNetworkCapabilities(net)
                    if (caps != null && (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) || caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) || caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET))) {
                        return true
                    }
                }
            }
            cm.activeNetworkInfo?.isConnected == true
        } catch (_: Exception) { true }
    }

    private fun performSearch(q: String) {
        if (q.isEmpty()) return
        if (!isOnline()) { checkNetworkAndRefresh(); return }
        tvSearchStatus.text = "Searching '$q'..."
        Thread {
            val found = mutableListOf<OnlineTrack>()
            val encQ = URLEncoder.encode(q, "UTF-8")

            for (baseUrl in invidiousInstances) {
                if (found.isNotEmpty()) break
                try {
                    val api = "$baseUrl/api/v1/search?q=$encQ&type=video"
                    val conn = (URL(api).openConnection() as HttpURLConnection).apply {
                        connectTimeout = 6000; readTimeout = 6000
                        setRequestProperty("User-Agent", "Mozilla/5.0 (Android) Audio360")
                    }
                    if (conn.responseCode == 200) {
                        val arr = JSONArray(conn.inputStream.bufferedReader().use { it.readText() })
                        for (i in 0 until minOf(arr.length(), 18)) {
                            val o = arr.getJSONObject(i)
                            val title = o.optString("title", "Unknown")
                            val author = o.optString("author", "Artist")
                            val durSec = o.optInt("lengthSeconds", 0)
                            val vid = o.optString("videoId", "")
                            if (vid.isNotEmpty() && durSec >= 45) {
                                val durStr = String.format("%02d:%02d", durSec / 60, durSec % 60)
                                found.add(OnlineTrack(title, author, durStr, vid))
                            }
                        }
                    }
                } catch (_: Exception) {}
            }

            for (baseUrl in pipedInstances) {
                if (found.isNotEmpty()) break
                try {
                    val api = "$baseUrl/search?q=$encQ&filter=all"
                    val conn = (URL(api).openConnection() as HttpURLConnection).apply {
                        connectTimeout = 6000; readTimeout = 6000
                        setRequestProperty("User-Agent", "Mozilla/5.0 (Android) Audio360")
                    }
                    if (conn.responseCode == 200) {
                        val json = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
                        val items: JSONArray = json.optJSONArray("items") ?: JSONArray()
                        for (i in 0 until minOf(items.length(), 18)) {
                            val o = items.getJSONObject(i)
                            if (o.optString("type", "stream") != "stream") continue
                            val title = o.optString("title", "Unknown")
                            val author = o.optString("uploaderName", "Artist")
                            val durSec = o.optInt("duration", 0)
                            val vid = o.optString("url", "").substringAfter("v=").substringBefore("&")
                            if (vid.isNotEmpty() && durSec >= 45) {
                                val durStr = String.format("%02d:%02d", durSec / 60, durSec % 60)
                                found.add(OnlineTrack(title, author, durStr, vid))
                            }
                        }
                    }
                } catch (_: Exception) {}
            }

            post {
                results.clear()
                results.addAll(found)
                adapter.notifyDataSetChanged()
                tvSearchStatus.text = if (found.isEmpty()) "No songs found (servers busy). Try Paste Link." else "Found ${found.size} songs"
            }
        }.start()
    }

    private fun fetchVideoIdAndConvert(videoId: String, knownTitle: String) {
        if (!isOnline()) { checkNetworkAndRefresh(); return }
        tvSearchStatus.text = "Extracting audio stream..."
        tvLinkStatus.text = "Extracting audio stream from link..."
        Thread {
            var audioUrl = ""
            var finalTitle = knownTitle

            for (baseUrl in invidiousInstances) {
                if (audioUrl.isNotEmpty()) break
                try {
                    val api = "$baseUrl/api/v1/videos/$videoId"
                    val conn = (URL(api).openConnection() as HttpURLConnection).apply {
                        connectTimeout = 7000; readTimeout = 7000
                        setRequestProperty("User-Agent", "Mozilla/5.0 (Android) Audio360")
                    }
                    if (conn.responseCode == 200) {
                        val json = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
                        if (finalTitle.isEmpty()) finalTitle = json.optString("title", "Online_8D_Song")
                        val formats = json.optJSONArray("adaptiveFormats") ?: JSONArray()
                        for (i in 0 until formats.length()) {
                            val f = formats.getJSONObject(i)
                            val type = f.optString("type", "")
                            val url = f.optString("url", "")
                            if (url.isNotEmpty() && type.startsWith("audio/mp4")) {
                                audioUrl = url
                                break
                            }
                        }
                    }
                } catch (_: Exception) {}
            }

            for (baseUrl in pipedInstances) {
                if (audioUrl.isNotEmpty()) break
                try {
                    val api = "$baseUrl/streams/$videoId"
                    val conn = (URL(api).openConnection() as HttpURLConnection).apply {
                        connectTimeout = 7000; readTimeout = 7000
                        setRequestProperty("User-Agent", "Mozilla/5.0 (Android) Audio360")
                    }
                    if (conn.responseCode == 200) {
                        val json = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
                        if (finalTitle.isEmpty()) finalTitle = json.optString("title", "Online_8D_Song")
                        val streams = json.optJSONArray("audioStreams") ?: JSONArray()
                        for (i in 0 until streams.length()) {
                            val s = streams.getJSONObject(i)
                            val mime = s.optString("mimeType", "")
                            val url = s.optString("url", "")
                            if (url.isNotEmpty() && (mime.contains("mp4") || mime.contains("m4a"))) {
                                audioUrl = url
                                break
                            }
                        }
                    }
                } catch (_: Exception) {}
            }

            post {
                if (audioUrl.isNotEmpty()) {
                    tvSearchStatus.text = "Converting '$finalTitle' to 8D..."
                    tvLinkStatus.text = "Converting '$finalTitle' to 8D..."
                    onConvertStreamUrl(finalTitle.ifEmpty { "Online_8D_Song" }, audioUrl)
                } else {
                    tvSearchStatus.text = "Could not extract audio stream. Try again."
                    tvLinkStatus.text = "Could not extract audio from this link. Try again."
                }
            }
        }.start()
    }
}
