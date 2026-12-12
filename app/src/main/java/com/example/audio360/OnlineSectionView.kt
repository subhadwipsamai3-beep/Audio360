package com.example.audio360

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
        // 1. Offline View (3D Frosted Crystal Broken Heart - Matching Your First Image)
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

                // Soft dark glass shadow & ambient glow
                p.shader = RadialGradient(cx, cy + 20f, 175f, intArrayOf(Color.argb(40, 148, 163, 184), Color.TRANSPARENT), null, Shader.TileMode.CLAMP)
                c.drawCircle(cx, cy + 20f, 175f, p)
                p.shader = null

                // Left Half of 3D Crystal Broken Heart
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

                // Right Half of 3D Crystal Broken Heart (Fallen & Tilted)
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

                // Tiny Floating Glass Shards in the Crack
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
        offlineLayout.addView(brokenHeartView); offlineLayout.addView(tvOffTitle); offlineLayout.addView(tvOffSub); offlineLayout.addView(btnRetry)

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
        tvStatus.text = "Searching '$q'..."
        Thread {
            val found = mutableListOf<OnlineTrack>()
            try {
                val encQ = URLEncoder.encode(q, "UTF-8")
                val api = "https://pipedapi." + "kavin.rocks/search?q=$encQ&filter=music_songs"
                val conn = (URL(api).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 7000; readTimeout = 7000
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
                val api = "https://pipedapi." + "kavin.rocks/streams/${track.videoId}"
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
