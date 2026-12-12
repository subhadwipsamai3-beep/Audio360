package com.example.audio360

import android.content.Context
import android.graphics.*
import android.graphics.drawable.GradientDrawable
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.text.TextUtils
import android.view.*
import android.widget.*
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

class OnlineSectionView(
    ctx: Context,
    private val onConvertStreamUrl: (songTitle: String, streamUrl: String) -> Unit
) : FrameLayout(ctx) {

    data class OnlineTrack(val title: String, val author: String, val durationText: String, val videoId: String)

    private val offlineLayout: LinearLayout
    private val onlineLayout: LinearLayout
    private val etQuery: EditText
    private val listResults: ListView
    private val tvStatus: TextView
    private val results = mutableListOf<OnlineTrack>()
    private val adapter: BaseAdapter

    init {
        // 1. Offline View (Floating 3D Glass Unplugged Illustration - No Box Border)
        offlineLayout = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(40, 20, 40, 40)
            visibility = View.GONE
        }

        val glassPlugView = object : View(ctx) {
            val p = Paint(Paint.ANTI_ALIAS_FLAG)
            override fun onDraw(c: Canvas) {
                val cx = width / 2f
                val cy = height / 2f - 10f

                // Ambient glow behind crystal plug
                p.shader = RadialGradient(cx, cy, 170f, intArrayOf(Color.argb(45, 56, 189, 248), Color.TRANSPARENT), null, Shader.TileMode.CLAMP)
                c.drawCircle(cx, cy, 170f, p)
                p.shader = null

                // Left Plug Body (3D Frosted Glass Left Piece)
                c.save()
                c.translate(cx - 56f, cy - 16f)
                c.rotate(-18f)
                val leftRect = RectF(-54f, -34f, 34f, 34f)
                p.style = Paint.Style.FILL
                p.shader = LinearGradient(-54f, -34f, 34f, 34f, intArrayOf(Color.argb(145, 226, 232, 240), Color.argb(45, 148, 163, 184), Color.argb(110, 56, 189, 248)), null, Shader.TileMode.CLAMP)
                c.drawRoundRect(leftRect, 20f, 20f, p)
                p.shader = null
                p.style = Paint.Style.STROKE; p.strokeWidth = 2.5f; p.color = Color.argb(190, 255, 255, 255)
                c.drawRoundRect(leftRect, 20f, 20f, p)
                // Glass prongs
                p.style = Paint.Style.FILL; p.color = Color.argb(180, 226, 232, 240)
                c.drawRoundRect(RectF(34f, -18f, 64f, -8f), 4f, 4f, p)
                c.drawRoundRect(RectF(34f, 8f, 64f, 18f), 4f, 4f, p)
                // Cable tail left
                p.style = Paint.Style.STROKE; p.strokeWidth = 8f; p.color = Color.argb(130, 148, 163, 184)
                c.drawPath(Path().apply { moveTo(-54f, 0f); quadTo(-95f, 10f, -115f, 48f) }, p)
                c.restore()

                // Right Socket Body (3D Frosted Glass Right Piece)
                c.save()
                c.translate(cx + 62f, cy + 20f)
                c.rotate(16f)
                val rightRect = RectF(-34f, -36f, 54f, 36f)
                p.style = Paint.Style.FILL
                p.shader = LinearGradient(-34f, -36f, 54f, 36f, intArrayOf(Color.argb(130, 226, 232, 240), Color.argb(40, 148, 163, 184), Color.argb(100, 52, 211, 153)), null, Shader.TileMode.CLAMP)
                c.drawRoundRect(rightRect, 20f, 20f, p)
                p.shader = null
                p.style = Paint.Style.STROKE; p.strokeWidth = 2.5f; p.color = Color.argb(185, 255, 255, 255)
                c.drawRoundRect(rightRect, 20f, 20f, p)
                // Cable tail right
                p.style = Paint.Style.STROKE; p.strokeWidth = 8f; p.color = Color.argb(130, 148, 163, 184)
                c.drawPath(Path().apply { moveTo(54f, 0f); quadTo(95f, -12f, 115f, -45f) }, p)
                c.restore()

                // Floating Crystal Shards / Sparks in the middle gap
                p.style = Paint.Style.FILL; p.color = Color.argb(200, 226, 232, 240)
                c.drawPath(Path().apply { moveTo(cx - 4f, cy - 6f); lineTo(cx + 8f, cy - 12f); lineTo(cx + 4f, cy + 2f); close() }, p)
                c.drawPath(Path().apply { moveTo(cx - 10f, cy + 16f); lineTo(cx + 2f, cy + 12f); lineTo(cx - 3f, cy + 24f); close() }, p)
                p.color = Color.argb(180, 56, 189, 248)
                c.drawCircle(cx + 12f, cy + 8f, 4f, p)
            }
        }.apply { layoutParams = LinearLayout.LayoutParams(420, 320) }

        val tvOffTitle = TextView(ctx).apply {
            text = "You are offline"
            textSize = 20f; setTypeface(null, Typeface.BOLD); setTextColor(Color.WHITE)
            gravity = Gravity.CENTER; setPadding(0, 12, 0, 8)
        }
        val tvOffSub = TextView(ctx).apply {
            text = "Connect to the internet to search & convert songs into 8D"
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
        offlineLayout.addView(glassPlugView); offlineLayout.addView(tvOffTitle); offlineLayout.addView(tvOffSub); offlineLayout.addView(btnRetry)

        // 2. Online Search & Convert View
        onlineLayout = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(4, 6, 4, 8)
            visibility = View.GONE
        }

        val searchRow = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        etQuery = EditText(ctx).apply {
            hint = "Search song or paste link..."
            setHintTextColor(Color.parseColor("#64748B"))
            setTextColor(Color.WHITE); textSize = 14f; isSingleLine = true
            setPadding(28, 22, 28, 22)
            background = GradientDrawable().apply { setColor(Color.parseColor("#14192D")); cornerRadius = 50f; setStroke(2, Color.parseColor("#334155")) }
            layoutParams = LinearLayout.LayoutParams(0, 114, 1f).apply { rightMargin = 12 }
        }
        val btnSearch = Button(ctx).apply {
            text = "Go"
            setTextColor(Color.WHITE); textSize = 14f; setTypeface(null, Typeface.BOLD); isAllCaps = false
            background = GradientDrawable().apply { setColor(Color.parseColor("#BE185D")); cornerRadius = 50f; setStroke(2, Color.parseColor("#F43F5E")) }
            layoutParams = LinearLayout.LayoutParams(150, 114)
            setOnClickListener { performSearch(etQuery.text.toString().trim()) }
        }
        searchRow.addView(etQuery); searchRow.addView(btnSearch)

        tvStatus = TextView(ctx).apply {
            text = "Search any song to convert into ~4 MB 8D"
            textSize = 12f; setTextColor(Color.parseColor("#38BDF8"))
            setPadding(12, 14, 12, 10)
        }

        listResults = ListView(ctx).apply {
            divider = android.graphics.drawable.ColorDrawable(Color.argb(65, 148, 163, 184))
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
                    setPadding(12, 22, 12, 22)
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
                    setOnClickListener { fetchAudioStreamAndConvert(item) }
                }
                row.addView(col); row.addView(btnAdd)
                return row
            }
        }
        listResults.adapter = adapter

        onlineLayout.addView(searchRow); onlineLayout.addView(tvStatus); onlineLayout.addView(listResults)
        addView(offlineLayout); addView(onlineLayout)
        checkNetworkAndRefresh()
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

    private fun isOnline(): Boolean {
        return try {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            val net = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(net) ?: return false
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        } catch (_: Exception) { false }
    }

    private fun performSearch(q: String) {
        if (q.isEmpty()) return
        if (!isOnline()) { checkNetworkAndRefresh(); return }
        tvStatus.text = "Searching '$q'..."
        Thread {
            val found = mutableListOf<OnlineTrack>()
            try {
                // Uses open Piped/Invidious public search API
                val encQ = URLEncoder.encode(q, "UTF-8")
                val api = "https://pipedapi."+"https://kavin.rocks" + "/search?q=$encQ&filter=music_songs"
                val conn = (URL(api).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 6000; readTimeout = 6000
                    setRequestProperty("User-Agent", "Audio360-App")
                }
                if (conn.responseCode == 200) {
                    val json = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
                    val items: JSONArray = json.optJSONArray("items") ?: JSONArray()
                    for (i in 0 until minOf(items.length(), 15)) {
                        val o = items.getJSONObject(i)
                        val title = o.optString("title", "Unknown")
                        val author = o.optString("uploaderName", "Artist")
                        val durSec = o.optInt("duration", 0)
                        val urlPath = o.optString("url", "")
                        val vid = urlPath.substringAfter("v=").substringBefore("&")
                        if (vid.isNotEmpty() && durSec >= 45) {
                            val durStr = String.format("%02d:%02d", durSec / 60, durSec % 60)
                            found.add(OnlineTrack(title, author, durStr, vid))
                        }
                    }
                }
            } catch (_: Exception) {}
            post {
                results.clear()
                results.addAll(found)
                adapter.notifyDataSetChanged()
                tvStatus.text = if (found.isEmpty()) "No songs found or server busy. Try again." else "Found ${found.size} songs"
            }
        }.start()
    }

    private fun fetchAudioStreamAndConvert(track: OnlineTrack) {
        if (!isOnline()) { checkNetworkAndRefresh(); return }
        tvStatus.text = "Fetching audio stream for '${track.title}'..."
        Thread {
            var audioUrl = ""
            try {
                val api = "https://kavin.rocks" + "/streams/${track.videoId}"
                val conn = (URL(api).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 7000; readTimeout = 7000
                    setRequestProperty("User-Agent", "Audio360-App")
                }
                if (conn.responseCode == 200) {
                    val json = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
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
                    if (audioUrl.isEmpty() && streams.length() > 0) {
                        audioUrl = streams.getJSONObject(0).optString("url", "")
                    }
                }
            } catch (_: Exception) {}

            post {
                if (audioUrl.isNotEmpty()) {
                    tvStatus.text = "Converting '${track.title}' to 8D..."
                    onConvertStreamUrl(track.title, audioUrl)
                } else {
                    tvStatus.text = "Could not extract audio stream. Try another song."
                }
            }
        }.start()
    }
}
