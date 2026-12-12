    private fun performSmartSongSearch(q: String) {
        if (q.isEmpty()) return
        if (!isOnline()) { checkNetworkAndRefresh(); return }
        tvSearchStatus.text = "Searching '$q'..."
        Thread {
            val found = mutableListOf<OnlineTrack>()

            // 1. Put instant-streamable Audius HQ tracks FIRST so +8D works in 1 tap!
            found.addAll(searchAudiusOpenTracks(q))

            // 2. Add YouTube tracks as well (using the exact same working resolver as Paste Link)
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
                        val durStr = durMatch?.groupValues?.get(1) ?: "8D Ready"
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
        if (track.directAudioUrl.isNotEmpty()) {
            tvSearchStatus.text = "Converting '${track.title}' to 8D..."
            onConvertStreamUrl(track.title, track.directAudioUrl)
            return
        }
        tvSearchStatus.text = "Loading '${track.title}'..."
        Thread {
            var res = tryYouTubeEmbeddedStream(track.videoId, track.title, track.author)
            if (res == null) {
                val cleaned = track.title.replace(Regex("\\(.*?\\)|\\[.*?\\]|\\|.*"), "")
                    .replace(Regex("(?i)official|video|audio|song|lyrics|lyrical|full|hd|4k|slowed|reverb"), "").trim()
                val words = cleaned.split(" ").filter { it.length > 2 }.take(3).joinToString(" ")
                val audiusMatches = searchAudiusOpenTracks(words.ifEmpty { cleaned.ifEmpty { track.title } })
                if (audiusMatches.isNotEmpty()) {
                    res = Pair(audiusMatches[0], audiusMatches[0].directAudioUrl)
                }
            }
            post {
                if (res != null) {
                    tvSearchStatus.text = "Converting '${track.title}' to 8D..."
                    onConvertStreamUrl(track.title, res.second)
                } else {
                    tvSearchStatus.text = "Could not load this track. Try another result."
                }
            }
        }.start()
    }
