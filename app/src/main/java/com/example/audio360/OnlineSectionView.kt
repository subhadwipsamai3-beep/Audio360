package com.example.audio360

import android.content.ClipboardManager
import android.content.Context
import android.graphics.*
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.text.Html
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

    private var activeMode = 0
    private var downX = 0f

    private val musicSearchApis = listOf(
        "https://saavn.sumit." + "co/api/search/songs?limit=15&query=",
        "https://jiosaavn-api-privatecvc2.vercel." + "app/search/songs?limit=15&query="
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
                    setOnClickListener {
                        tvSearchStatus.text = "Downloading & converting '${item.title}'..."
                        onConvertStreamUrl(item.title, item.directM4aUrl)
                    }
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
            text = "Channel • Exact Video Audio"; textSize = 12.5f; setTextColor(Color.parseColor("#94A3B8"))
            setPadding(0, 6, 0, 20)
        }
        val btnAddFetchedSong = Button(ctx).apply {
            text = "+ Add to 8D Playlist"
            setTextColor(Color.WHITE); textSize = 15f; setTypeface(null, Typeface.BOLD); isAllCaps = false
            background = GradientDrawable().apply { setColor(Color.parseColor("#BE185D")); cornerRadius = 50f; setStroke(2, Color.parseColor("#F43F5E")) }
            layoutParams = LinearLayout.LayoutParams(-1, 118)
            setOnClickListener {
                val track = fetchedLinkTrack
                if (track != null && track.directM4aUrl.isNotEmpty()) {
                    onConvertStreamUrl(track.title, track.directM4aUrl)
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

    @Suppress("DEPRECATION")
    private fun decodeHtmlEntities(s: String): String {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            Html.fromHtml(s, Html.FROM_HTML_MODE_LEGACY).toString()
        } else {
            Html.fromHtml(s).toString()
        }
    }

    // 1. Direct exact YouTube video audio extractor (For ANY channel, remix, local, or brand video!)
    private fun extractExactYouTubeVideoAudio(videoId: String): OnlineTrack? {
        // Method A: YouTube TVHTML5_SIMPLY_EMBEDDED_PLAYER + WEB_REMIX (Returns direct unencrypted URL for many videos)
        val clients = listOf(
            Triple("TVHTML5_SIMPLY_EMBEDDED_PLAYER", "2.0", "Mozilla/5.0 (SMART-TV; Linux; Tizen 8.0) AppleWebKit/537.36"),
            Triple("IOS", "20.11.6", "com.google.ios.youtube/20.11.6 (iPhone16,2; U; CPU iOS 18_3_0 like Mac OS X;)"),
            Triple("ANDROID_VR", "1.65.09", "com.google.android.apps.youtube.vr.oculus/1.65.09 (Linux; U; Android 14; Quest 3 Build/UP1A.231005.007.A1) gzip")
        )

        var extractedTitle = ""
        var extractedAuthor = "YouTube"

        for ((cName, cVer, ua) in clients) {
            try {
                val apiUrl = "https://www.youtube." + "com/youtubei/v1/player?prettyPrint=false"
                val contextObj = JSONObject().apply {
                    put("client", JSONObject().apply {
                        put("clientName", cName)
                        put("clientVersion", cVer)
                        put("hl", "en")
                        put("gl", "IN")
                    })
                    if (cName.contains("EMBEDDED")) {
                        put("thirdParty", JSONObject().apply {
                            put("embedUrl", "https://www.youtube." + "com/")
                        })
                    }
                }
                val payload = JSONObject().apply {
                    put("videoId", videoId)
                    put("context", contextObj)
                }
                val conn = (URL(apiUrl).openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    doOutput = true
                    connectTimeout = 6000
                    readTimeout = 6000
                    setRequestProperty("Content-Type", "application/json")
                    setRequestProperty("User-Agent", ua)
                }
                OutputStreamWriter(conn.outputStream).use { it.write(payload.toString()) }
                if (conn.responseCode == 200) {
                    val json = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
                    val vd = json.optJSONObject("videoDetails")
                    if (vd != null) {
                        val t = vd.optString("title", "")
                        if (t.isNotEmpty()) extractedTitle = t
                        val a = vd.optString("author", "")
                        if (a.isNotEmpty()) extractedAuthor = a
                    }
                    val sd = json.optJSONObject("streamingData")
                    val adaptive = sd?.optJSONArray("adaptiveFormats") ?: JSONArray()
                    for (i in 0 until adaptive.length()) {
                        val f = adaptive.getJSONObject(i)
                        val mime = f.optString("mimeType", "")
                        val u = f.optString("url", "")
                        // Only pick direct unthrottled audio/mp4 URLs that respond with HTTP 200
                        if (u.isNotEmpty() && mime.startsWith("audio/mp4")) {
                            val testConn = (URL(u).openConnection() as HttpURLConnection).apply {
                                requestMethod = "HEAD"
                                connectTimeout = 4000; readTimeout = 4000
                                setRequestProperty("User-Agent", ua)
                            }
                            val ok = testConn.responseCode in 200..299
                            testConn.disconnect()
                            if (ok) {
                                return OnlineTrack(extractedTitle.ifEmpty { "YouTube_8D_Audio" }, extractedAuthor, "Exact Video Audio", videoId, u)
                            }
                        }
                    }
                }
            } catch (_: Exception) {}
        }

        // Method B: Live Cobalt v10 instances (Direct exact video audio converter)
        val liveCobaltApis = listOf(
            "https://cobalt-api.kwiatekmiki." + "com",
            "https://cobalt.blackcat." + "swe",
            "https://cobalt.canine." + "tools"
        )
        val fullYtUrl = "https://www.youtube." + "com/watch?v=$videoId"
        for (ep in liveCobaltApis) {
            try {
                val payload = JSONObject().apply {
                    put("url", fullYtUrl)
                    put("downloadMode", "audio")
                    put("audioFormat", "mp3")
                }
                val conn = (URL(ep).openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    doOutput = true
                    connectTimeout = 5000
                    readTimeout = 6000
                    setRequestProperty("Accept", "application/json")
                    setRequestProperty("Content-Type", "application/json")
                    setRequestProperty("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36")
                }
                OutputStreamWriter(conn.outputStream).use { it.write(payload.toString()) }
                if (conn.responseCode == 200) {
                    val res = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
                    val streamUrl = res.optString("url", "")
                    if (streamUrl.startsWith("http")) {
                        val title = extractedTitle.ifEmpty { fetchYouTubeTitleReliable(videoId).first.ifEmpty { "YouTube_8D_Audio" } }
                        return OnlineTrack(title, extractedAuthor, "Exact Video Audio", videoId, streamUrl)
                    }
                }
            } catch (_: Exception) {}
        }

        // Return metadata even if direct stream needed fallback
        if (extractedTitle.isNotEmpty()) {
            return OnlineTrack(extractedTitle, extractedAuthor, "", videoId, "")
        }
        return null
    }

    private fun fetchYouTubeTitleReliable(videoId: String): Pair<String, String> {
        val watchUrl = "https://www.youtube." + "com/watch?v=$videoId"
        val encUrl = URLEncoder.encode(watchUrl, "UTF-8")

        try {
            val conn = (URL("https://www.youtube." + "com/oembed?url=$encUrl&format=json").openConnection() as HttpURLConnection).apply {
                connectTimeout = 4500; readTimeout = 4500
            }
            if (conn.responseCode == 200) {
                val j = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
                val t = j.optString("title", "")
                val a = j.optString("author_name", "Music")
                if (t.isNotEmpty()) return Pair(t, a)
            }
        } catch (_: Exception) {}

        try {
            val conn = (URL("https://noembed." + "com/embed?url=$encUrl").openConnection() as HttpURLConnection).apply {
                connectTimeout = 4500; readTimeout = 4500
            }
            if (conn.responseCode == 200) {
                val j = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
                val t = j.optString("title", "")
                val a = j.optString("author_name", "Music")
                if (t.isNotEmpty()) return Pair(t, a)
            }
        } catch (_: Exception) {}

        try {
            val conn = (URL(watchUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = 5500; readTimeout = 5500
                setRequestProperty("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/134.0.0.0 Safari/537.36")
            }
            if (conn.responseCode == 200) {
                val html = conn.inputStream.bufferedReader().use { it.readText() }
                val m = Regex("<title>(.*?)</title>", RegexOption.DOT_MATCHES_ALL).find(html)
                if (m != null) {
                    val rawTitle = decodeHtmlEntities(m.groupValues[1]).replace(" - YouTube", "").trim()
                    if (rawTitle.isNotEmpty() && !rawTitle.equals("YouTube", ignoreCase = true)) {
                        return Pair(rawTitle, "YouTube")
                    }
                }
            }
        } catch (_: Exception) {}

        return Pair("", "")
    }

    private fun queryStudioM4aTracks(rawQuery: String): List<OnlineTrack> {
        val list = mutableListOf<OnlineTrack>()
        val cleanQ = rawQuery
            .replace(Regex("\\(.*?\\)"), "")
            .replace(Regex("\\[.*?\\]"), "")
            .replace(Regex("(?i)official|video|audio|lyrics|lyrical|full song|4k|hd|8d|status|song|ft\\.|feat\\."), "")
            .replace("|", " ")
            .replace("-", " ")
            .replace(Regex("\\s+"), " ")
            .trim()
            .ifEmpty { rawQuery }

        val enc = URLEncoder.encode(cleanQ, "UTF-8")
        for (baseApi in musicSearchApis) {
            try {
                val conn = (URL("$baseApi$enc").openConnection() as HttpURLConnection).apply {
                    connectTimeout = 6500
                    readTimeout = 6500
                    setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/134.0.0.0 Mobile Safari/537.36")
                    setRequestProperty("Accept", "application/json")
                }
                if (conn.responseCode == 200) {
                    val root = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
                    val dataObj = root.optJSONObject("data")
                    val resultsArr = dataObj?.optJSONArray("results") ?: JSONArray()
                    for (i in 0 until resultsArr.length()) {
                        val s = resultsArr.getJSONObject(i)
                        val title = decodeHtmlEntities(s.optString("name", ""))
                        var artist = "Music"
                        val artistsObj = s.optJSONObject("artists")
                        if (artistsObj != null) {
                            val prim = artistsObj.optJSONArray("primary")
                            if (prim != null && prim.length() > 0) {
                                artist = decodeHtmlEntities(prim.getJSONObject(0).optString("name", "Music"))
                            }
                        } else if (s.has("primaryArtists")) {
                            artist = decodeHtmlEntities(s.optString("primaryArtists", "Music"))
                        }
                        val dur = s.optInt("duration", 0)
                        val durStr = if (dur > 0) String.format("%02d:%02d", dur / 60, dur % 60) else "320kbps"

                        val dlArr = s.optJSONArray("downloadUrl") ?: JSONArray()
                        var bestM4a = ""
                        for (k in dlArr.length() - 1 downTo 0) {
                            val itemObj = dlArr.getJSONObject(k)
                            val u = itemObj.optString("url", "").ifEmpty { itemObj.optString("link", "") }
                            if (u.startsWith("http")) {
                                bestM4a = u
                                break
                            }
                        }
                        if (title.isNotEmpty() && bestM4a.isNotEmpty()) {
                            list.add(OnlineTrack(title, artist, durStr, "", bestM4a))
                        }
                    }
                    if (list.isNotEmpty()) break
                }
            } catch (_: Exception) {}
        }
        return list
    }

    private fun pickBestMatchingTrack(ytTitle: String, candidates: List<OnlineTrack>): OnlineTrack {
        val coreTitle = ytTitle.substringBefore("|").substringBefore("-").substringBefore("(").substringBefore("[").trim().lowercase()
        return candidates.maxByOrNull { cand ->
            val cLower = cand.title.lowercase()
            var score = 0
            if (cLower == coreTitle) score += 100
            if (cLower.contains(coreTitle) || coreTitle.contains(cLower)) score += 60
            val words = coreTitle.split(" ").filter { it.length > 2 }
            for (w in words) {
                if (cLower.contains(w)) score += 15
            }
            score
        } ?: candidates[0]
    }

    private fun fetchSongPreviewFromLink(rawUrl: String) {
        if (!isOnline()) { checkNetworkAndRefresh(); return }
        val vid = extractVideoId(rawUrl)
        if (vid.isEmpty()) {
            tvLinkStatus.text = "Invalid link! Paste a valid YouTube song URL."
            linkPreviewCard.visibility = View.GONE
            return
        }
        tvLinkStatus.text = "Extracting exact YouTube video audio..."
        linkPreviewCard.visibility = View.GONE
        Thread {
            // Step 1: Try exact direct YouTube video audio first
            val exactVideo = extractExactYouTubeVideoAudio(vid)
            if (exactVideo != null && exactVideo.directM4aUrl.isNotEmpty()) {
                post {
                    fetchedLinkTrack = exactVideo
                    tvPreviewTitle.text = exactVideo.title
                    tvPreviewSub.text = "${exactVideo.author} • Exact Video Audio"
                    tvLinkStatus.text = "Exact video audio ready! Tap '+ Add to 8D Playlist'"
                    linkPreviewCard.visibility = View.VISIBLE
                }
                return@Thread
            }

            // Step 2: Use video title for exact studio M4A match
            val ytTitle = exactVideo?.title?.ifEmpty { fetchYouTubeTitleReliable(vid).first } ?: fetchYouTubeTitleReliable(vid).first
            val corePart = ytTitle.substringBefore("|").substringBefore("-").substringBefore("(").substringBefore("[").trim()
            var matches = if (corePart.isNotEmpty()) queryStudioM4aTracks(corePart) else emptyList()
            if (matches.isEmpty() && ytTitle.isNotEmpty()) {
                val shortWords = ytTitle.replace(Regex("[^a-zA-Z0-9\\s]"), " ").trim().split(Regex("\\s+")).take(3).joinToString(" ")
                if (shortWords.isNotEmpty()) matches = queryStudioM4aTracks(shortWords)
            }

            post {
                if (matches.isNotEmpty()) {
                    val best = pickBestMatchingTrack(ytTitle, matches)
                    fetchedLinkTrack = best
                    tvPreviewTitle.text = best.title
                    tvPreviewSub.text = "${best.author} • ${best.durationText} M4A"
                    tvLinkStatus.text = "Matched song ready! Tap '+ Add to 8D Playlist'"
                    linkPreviewCard.visibility = View.VISIBLE
                } else {
                    tvLinkStatus.text = if (ytTitle.isEmpty()) "Could not read video info. Try Search tab!" else "No audio found for '$corePart'. Try Search tab!"
                }
            }
        }.start()
    }

    private fun performSmartSongSearch(q: String) {
        if (q.isEmpty()) return
        if (!isOnline()) { checkNetworkAndRefresh(); return }
        tvSearchStatus.text = "Searching '$q'..."
        Thread {
            val found = queryStudioM4aTracks(q)
            post {
                results.clear()
                results.addAll(found)
                adapter.notifyDataSetChanged()
                tvSearchStatus.text = if (found.isEmpty()) "No songs found. Try another spelling." else "Found ${found.size} studio M4A songs (Tap '+ 8D')"
            }
        }.start()
    }
}
