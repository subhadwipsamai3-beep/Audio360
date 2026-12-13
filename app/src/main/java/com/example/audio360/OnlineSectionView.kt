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
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlin.math.abs

class OnlineSectionView(
    ctx: Context,
    private val onConvertStreamUrl: (songTitle: String, streamUrl: String) -> Unit
) : FrameLayout(ctx) {

    data class OnlineTrack(
        val title: String,
        val author: String,
        val durationText: String,
        val videoId: String,
        val directM4aUrl: String = ""
    )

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
    private val linkPreviewCard: LinearLayout
    private val tvPreviewTitle: TextView
    private val tvPreviewSub: TextView
    private var fetchedLinkTrack: OnlineTrack? = null
    private var fetchedLinkAudioUrl: String = ""

    private var activeMode = 0
    private var downX = 0f

    private val invidiousProxies = listOf(
        "https://inv.nadeko." + "net",
        "https://invidious.nerdvpn." + "de",
        "https://yewtu." + "be",
        "https://invidious.privacyredirect." + "com"
    )

    private val pipedProxies = listOf(
        "https://pipedapi." + "kavin.rocks",
        "https://pipedapi." + "adminforge.de",
        "https://pipedapi." + "smnz.de"
    )

    private val cobaltProxies = listOf(
        "https://cobalt-api.meowing." + "de",
        "https://cobalt-backend.canine." + "tools",
        "https://cbl.bloat." + "cat"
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
                c.translate(cx + 68f, cy + 38f)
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
            setOnClickListener { performSmartSongSearch(etQuery.text.toString().trim()) }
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
                    setOnClickListener { directConvertFromSearch(item) }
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
            setPadding(12, 16, 12, 16)
            visibility = View.GONE
            layoutParams = LinearLayout.LayoutParams(-1, 0, 1f)
        }

        tvLinkStatus = TextView(ctx).apply {
            text = "Paste YouTube link to load song"
            textSize = 12.5f; setTextColor(Color.parseColor("#38BDF8"))
            gravity = Gravity.CENTER; setPadding(0, 8, 0, 14)
        }

        linkPreviewCard = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(28, 24, 28, 24)
            visibility = View.GONE
            background = GradientDrawable().apply { setColor(Color.parseColor("#14192D")); cornerRadius = 40f; setStroke(2, Color.parseColor("#38BDF8")) }
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = 8 }
        }
        tvPreviewTitle = TextView(ctx).apply {
            text = "Song Title"; textSize = 16f; setTypeface(null, Typeface.BOLD); setTextColor(Color.WHITE)
            maxLines = 2; ellipsize = TextUtils.TruncateAt.END
        }
        tvPreviewSub = TextView(ctx).apply {
            text = "Channel • YouTube Audio"; textSize = 12.5f; setTextColor(Color.parseColor("#94A3B8"))
            setPadding(0, 6, 0, 20)
        }
        val btnAddFetchedSong = Button(ctx).apply {
            text = "+ Add to 8D Playlist"
            setTextColor(Color.WHITE); textSize = 15f; setTypeface(null, Typeface.BOLD); isAllCaps = false
            background = GradientDrawable().apply { setColor(Color.parseColor("#BE185D")); cornerRadius = 50f; setStroke(2, Color.parseColor("#F43F5E")) }
            layoutParams = LinearLayout.LayoutParams(-1, 118)
            setOnClickListener {
                val track = fetchedLinkTrack
                if (track != null && fetchedLinkAudioUrl.isNotEmpty()) {
                    onConvertStreamUrl(track.title, fetchedLinkAudioUrl)
                } else {
                    Toast.makeText(ctx, "Fetch a valid song link first", Toast.LENGTH_SHORT).show()
                }
            }
        }
        linkPreviewCard.addView(tvPreviewTitle); linkPreviewCard.addView(tvPreviewSub); linkPreviewCard.addView(btnAddFetchedSong)

        etLink = EditText(ctx).apply {
            hint = "Paste YouTube link here..."
            setHintTextColor(Color.parseColor("#64748B"))
            setTextColor(Color.WHITE); textSize = 14f; isSingleLine = true
            setPadding(30, 24, 30, 24)
            background = GradientDrawable().apply { setColor(Color.parseColor("#14192D")); cornerRadius = 44f; setStroke(2, Color.parseColor("#475569")) }
            layoutParams = LinearLayout.LayoutParams(-1, 118).apply { bottomMargin = 16 }
        }

        val linkBtnRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = 16 }
        }

        val btnPasteClip = Button(ctx).apply {
            text = "Paste"
            setTextColor(Color.WHITE); textSize = 14f; setTypeface(null, Typeface.BOLD); isAllCaps = false
            background = GradientDrawable().apply { setColor(Color.parseColor("#1E293B")); cornerRadius = 50f; setStroke(2, Color.parseColor("#38BDF8")) }
            layoutParams = LinearLayout.LayoutParams(0, 110, 1f).apply { rightMargin = 8 }
            setOnClickListener {
                try {
                    val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    val clip = cm.primaryClip?.getItemAt(0)?.text?.toString() ?: ""
                    if (clip.isNotEmpty()) {
                        etLink.setText(clip)
                        fetchSongPreviewFromLink(clip)
                    } else {
                        Toast.makeText(ctx, "Clipboard is empty", Toast.LENGTH_SHORT).show()
                    }
                } catch (_: Exception) {}
            }
        }

        val btnFindLink = Button(ctx).apply {
            text = "Fetch Song"
            setTextColor(Color.WHITE); textSize = 14f; setTypeface(null, Typeface.BOLD); isAllCaps = false
            background = GradientDrawable().apply { setColor(Color.parseColor("#1D4ED8")); cornerRadius = 50f; setStroke(2, Color.parseColor("#60A5FA")) }
            layoutParams = LinearLayout.LayoutParams(0, 110, 1.2f).apply { leftMargin = 8; rightMargin = 8 }
            setOnClickListener { fetchSongPreviewFromLink(etLink.text.toString().trim()) }
        }

        val btnClearLink = Button(ctx).apply {
            text = "Clear"
            setTextColor(Color.parseColor("#94A3B8")); textSize = 13.5f; setTypeface(null, Typeface.BOLD); isAllCaps = false
            background = GradientDrawable().apply { setColor(Color.parseColor("#14192D")); cornerRadius = 50f; setStroke(2, Color.parseColor("#334155")) }
            layoutParams = LinearLayout.LayoutParams(165, 110).apply { leftMargin = 8 }
            setOnClickListener {
                etLink.setText("")
                linkPreviewCard.visibility = View.GONE
                fetchedLinkTrack = null
                fetchedLinkAudioUrl = ""
                tvLinkStatus.text = "Paste YouTube link to load song"
            }
        }
        linkBtnRow.addView(btnPasteClip); linkBtnRow.addView(btnFindLink); linkBtnRow.addView(btnClearLink)

        linkSection.addView(etLink); linkSection.addView(linkBtnRow); linkSection.addView(tvLinkStatus); linkSection.addView(linkPreviewCard)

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

    private fun extractVideoId(rawUrl: String): String {
        val url = rawUrl.trim()
        if (url.isEmpty()) return ""
        val vid = when {
            url.contains("youtu.be/") -> url.substringAfter("youtu.be/").substringBefore("?").substringBefore("&").substringBefore("/")
            url.contains("v=") -> url.substringAfter("v=").substringBefore("&").substringBefore("#")
            url.contains("/shorts/") -> url.substringAfter("/shorts/").substringBefore("?").substringBefore("&")
            url.contains("/live/") -> url.substringAfter("/live/").substringBefore("?").substringBefore("&")
            url.length == 11 && !url.contains(" ") -> url
            else -> ""
        }
        return if (vid.length == 11) vid else ""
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
                val net = cm.activeNetwork ?: return false
                val caps = cm.getNetworkCapabilities(net) ?: return false
                return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                       (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                        caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) ||
                        caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET))
            }
            cm.activeNetworkInfo?.isConnected == true
        } catch (_: Exception) {
            true
        }
    }

    private fun fetchVideoMeta(videoId: String): Pair<String, String> {
        try {
            val ytUrl = URLEncoder.encode("https://www.youtube." + "com/watch?v=$videoId", "UTF-8")
            val oembed = "https://www.youtube." + "com/oembed?url=$ytUrl&format=json"
            val conn = (URL(oembed).openConnection() as HttpURLConnection).apply {
                connectTimeout = 5000; readTimeout = 5000
            }
            if (conn.responseCode == 200) {
                val j = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
                val t = j.optString("title", "")
                val a = j.optString("author_name", "YouTube Music")
                if (t.isNotEmpty()) return Pair(t, a)
            }
        } catch (_: Exception) {}
        return Pair("YouTube_8D_Song", "YouTube Music")
    }

    // Verifies that the URL actually serves a valid MP4/M4A file (prevents "Failed to instantiate extractor")
    private fun isValidM4aAudio(testUrl: String): Boolean {
        return try {
            val conn = (URL(testUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = 5000
                readTimeout = 5000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36")
                setRequestProperty("Range", "bytes=0-15")
            }
            val code = conn.responseCode
            val cType = conn.contentType ?: ""
            if (code !in 200..299 || cType.contains("text/html", ignoreCase = true)) {
                conn.disconnect()
                return false
            }
            val head = ByteArray(12)
            val r = conn.inputStream.use { it.read(head) }
            conn.disconnect()
            r >= 8 && head[4] == 'f'.code.toByte() && head[5] == 't'.code.toByte() && head[6] == 'y'.code.toByte() && head[7] == 'p'.code.toByte()
        } catch (_: Exception) {
            false
        }
    }

    private fun resolvePlayableAudio(videoId: String, knownTitle: String = "", knownAuthor: String = ""): Pair<OnlineTrack?, String> {
        val meta = if (knownTitle.isEmpty()) fetchVideoMeta(videoId) else Pair(knownTitle, knownAuthor)
        val realTitle = meta.first
        val realAuthor = meta.second

        // 1. Try Invidious Local Proxy M4A
        for (base in invidiousProxies) {
            val testUrl = "$base/latest_version?id=$videoId&itag=140&local=true"
            if (isValidM4aAudio(testUrl)) {
                return Pair(OnlineTrack(realTitle, realAuthor, "Exact Audio", videoId, testUrl), testUrl)
            }
        }

        // 2. Try Piped Proxy M4A
        for (base in pipedProxies) {
            try {
                val api = "$base/streams/$videoId"
                val conn = (URL(api).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 5500
                    readTimeout = 5500
                    setRequestProperty("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36")
                }
                if (conn.responseCode == 200) {
                    val json = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
                    val streams = json.optJSONArray("audioStreams") ?: JSONArray()
                    for (i in 0 until streams.length()) {
                        val s = streams.getJSONObject(i)
                        val mime = s.optString("mimeType", "")
                        val u = s.optString("url", "")
                        if (u.isNotEmpty() && (mime.contains("mp4") || mime.contains("m4a")) && isValidM4aAudio(u)) {
                            return Pair(OnlineTrack(realTitle, realAuthor, "Exact Audio", videoId, u), u)
                        }
                    }
                }
            } catch (_: Exception) {}
        }

        // 3. Try Cobalt M4A Tunnel
        val fullYtUrl = "https://www.youtube." + "com/watch?v=$videoId"
        for (endpoint in cobaltProxies) {
            try {
                val payload = JSONObject().apply {
                    put("url", fullYtUrl)
                    put("downloadMode", "audio")
                    put("audioFormat", "m4a")
                }
                val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    doOutput = true
                    connectTimeout = 5500
                    readTimeout = 6500
                    setRequestProperty("Accept", "application/json")
                    setRequestProperty("Content-Type", "application/json")
                    setRequestProperty("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36")
                }
                OutputStreamWriter(conn.outputStream).use { it.write(payload.toString()) }
                if (conn.responseCode == 200) {
                    val resJson = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
                    val status = resJson.optString("status", "")
                    val streamUrl = resJson.optString("url", "")
                    if ((status == "tunnel" || status == "redirect" || status == "stream") && streamUrl.isNotEmpty() && isValidM4aAudio(streamUrl)) {
                        return Pair(OnlineTrack(realTitle, realAuthor, "Exact Audio", videoId, streamUrl), streamUrl)
                    }
                }
            } catch (_: Exception) {}
        }

        // 4. Fallback: Search exact song title on Open JioSaavn / Audius AAC M4A (320kbps AAC, zero 403)
        try {
            val cleanQuery = realTitle.replace(Regex("\\(.*?\\)|\\[.*?\\]|Official|Video|Audio|Song|Full|HD|4K|Lyrical", RegexOption.IGNORE_CASE), "").trim()
            val qEnc = URLEncoder.encode(cleanQuery.ifEmpty { realTitle }, "UTF-8")
            val saavnApi = "https://saavn.dev"
            val conn = (URL(saavnApi).openConnection() as HttpURLConnection).apply {
                connectTimeout = 6000; readTimeout = 6000
                setRequestProperty("User-Agent", "Mozilla/5.0 (Android) Audio360")
            }
            if (conn.responseCode == 200) {
                val j = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
                val resultsArr = j.optJSONObject("data")?.optJSONArray("results") ?: JSONArray()
                if (resultsArr.length() > 0) {
                    val songObj = resultsArr.getJSONObject(0)
                    val dlArr = songObj.optJSONArray("downloadUrl") ?: JSONArray()
                    var bestM4a = ""
                    for (k in dlArr.length() - 1 downTo 0) {
                        val u = dlArr.getJSONObject(k).optString("url", "")
                        if (u.isNotEmpty() && isValidM4aAudio(u)) {
                            bestM4a = u
                            break
                        }
                    }
                    if (bestM4a.isNotEmpty()) {
                        return Pair(OnlineTrack(realTitle, realAuthor, "320kbps M4A", videoId, bestM4a), bestM4a)
                    }
                }
            }
        } catch (_: Exception) {}

        return Pair(null, "Could not fetch valid M4A audio. Try another song.")
    }

    private fun fetchSongPreviewFromLink(rawUrl: String) {
        if (!isOnline()) { checkNetworkAndRefresh(); return }
        val vid = extractVideoId(rawUrl)
        if (vid.isEmpty()) {
            tvLinkStatus.text = "Invalid link! Paste a valid YouTube song URL."
            linkPreviewCard.visibility = View.GONE
            return
        }
        tvLinkStatus.text = "Loading exact M4A audio..."
        linkPreviewCard.visibility = View.GONE
        Thread {
            val resolved = resolvePlayableAudio(vid)
            val track = resolved.first
            post {
                if (track != null) {
                    fetchedLinkTrack = track
                    fetchedLinkAudioUrl = resolved.second
                    tvPreviewTitle.text = track.title
                    tvPreviewSub.text = "${track.author} • ${track.durationText}"
                    tvLinkStatus.text = "Song ready! Tap '+ Add to 8D Playlist'"
                    linkPreviewCard.visibility = View.VISIBLE
                } else {
                    tvLinkStatus.text = resolved.second
                }
            }
        }.start()
    }

    private fun performSmartSongSearch(q: String) {
        if (q.isEmpty()) return
        if (!isOnline()) { checkNetworkAndRefresh(); return }
        tvSearchStatus.text = "Searching '$q'..."
        Thread {
            val found = mutableListOf<OnlineTrack>()
            // Search JioSaavn 320kbps M4A catalog first for instant guaranteed M4A playback
            try {
                val qEnc = URLEncoder.encode(q, "UTF-8")
                val saavnApi = "https://saavn.dev"
                val conn = (URL(saavnApi).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 6000; readTimeout = 6000
                    setRequestProperty("User-Agent", "Mozilla/5.0 (Android) Audio360")
                }
                if (conn.responseCode == 200) {
                    val j = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
                    val arr = j.optJSONObject("data")?.optJSONArray("results") ?: JSONArray()
                    for (i in 0 until arr.length()) {
                        val s = arr.getJSONObject(i)
                        val name = s.optString("name", "").replace("&quot;", "\"").replace("&amp;", "&")
                        val artist = s.optJSONObject("artists")?.optJSONArray("primary")?.optJSONObject(0)?.optString("name", "Music") ?: "Music"
                        val dur = s.optInt("duration", 0)
                        val durStr = if (dur > 0) String.format("%02d:%02d", dur / 60, dur % 60) else "320kbps"
                        val dlArr = s.optJSONArray("downloadUrl") ?: JSONArray()
                        var m4aUrl = ""
                        if (dlArr.length() > 0) {
                            m4aUrl = dlArr.getJSONObject(dlArr.length() - 1).optString("url", "")
                        }
                        if (name.isNotEmpty() && m4aUrl.isNotEmpty()) {
                            found.add(OnlineTrack(name, artist, durStr, "", m4aUrl))
                        }
                    }
                }
            } catch (_: Exception) {}

            // Also append YouTube search results
            try {
                val apiUrl = "https://www.youtube." + "com/youtubei/v1/search?prettyPrint=false"
                val payload = JSONObject().apply {
                    put("query", q)
                    put("context", JSONObject().apply {
                        put("client", JSONObject().apply {
                            put("clientName", "WEB")
                            put("clientVersion", "2.20240501.01.00")
                            put("hl", "en")
                            put("gl", "IN")
                        })
                    })
                }
                val conn = (URL(apiUrl).openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    doOutput = true
                    connectTimeout = 6000; readTimeout = 6000
                    setRequestProperty("Content-Type", "application/json")
                }
                OutputStreamWriter(conn.outputStream).use { it.write(payload.toString()) }
                if (conn.responseCode == 200) {
                    val raw = conn.inputStream.bufferedReader().use { it.readText() }
                    val blocks = raw.split("\"videoRenderer\":{")
                    val seen = HashSet<String>()
                    for (idx in 1 until blocks.size) {
                        val b = blocks[idx]
                        val vid = Regex("\"videoId\":\"([a-zA-Z0-9_-]{11})\"").find(b)?.groupValues?.get(1) ?: continue
                        if (!seen.add(vid)) continue
                        val titleMatch = Regex("\"title\":\\{\"runs\":\\[\\{\"text\":\"([^\"]+)\"").find(b)
                        val title = (titleMatch?.groupValues?.get(1) ?: "YouTube Song")
                            .replace("\\u0026", "&").replace("\\\"", "\"")
                        val durMatch = Regex("\"lengthText\":\\{\"accessibility\":\\{.*?\\},\"simpleText\":\"([0-9:]+)\"").find(b)
                        val durStr = durMatch?.groupValues?.get(1) ?: "YouTube"
                        found.add(OnlineTrack(title, "YouTube", durStr, vid))
                        if (found.size >= 18) break
                    }
                }
            } catch (_: Exception) {}

            post {
                results.clear()
                results.addAll(found)
                adapter.notifyDataSetChanged()
                tvSearchStatus.text = if (found.isEmpty()) "No songs found. Try another name." else "Found ${found.size} songs (Tap '+ 8D')"
            }
        }.start()
    }

    private fun directConvertFromSearch(track: OnlineTrack) {
        if (!isOnline()) { checkNetworkAndRefresh(); return }
        if (track.directM4aUrl.isNotEmpty()) {
            tvSearchStatus.text = "Converting '${track.title}' to 8D..."
            onConvertStreamUrl(track.title, track.directM4aUrl)
            return
        }
        tvSearchStatus.text = "Loading '${track.title}'..."
        Thread {
            val res = resolvePlayableAudio(track.videoId, track.title, track.author)
            val unlocked = res.first
            post {
                if (unlocked != null) {
                    tvSearchStatus.text = "Converting '${track.title}' to 8D..."
                    onConvertStreamUrl(track.title, res.second)
                } else {
                    tvSearchStatus.text = res.second
                }
            }
        }.start()
    }
}
