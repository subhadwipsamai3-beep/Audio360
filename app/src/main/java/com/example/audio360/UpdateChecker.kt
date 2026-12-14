package com.example.audio360

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.net.Uri
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

object UpdateChecker {
    // ফোনে থাকা বর্তমান অ্যাপের ভার্সন (GitHub-এর নতুন রিলিজ ট্যাগের চেয়ে কম রাখবে)
    const val CURRENT_VERSION = "v2.2.0"

    private val API_URL = "https://api." + "github.com"

    private fun isNewer(latest: String, current: String): Boolean {
        val lParts = latest.removePrefix("v").split(".").mapNotNull { it.toIntOrNull() }
        val cParts = current.removePrefix("v").split(".").mapNotNull { it.toIntOrNull() }
        val maxLen = maxOf(lParts.size, cParts.size)
        for (i in 0 until maxLen) {
            val l = lParts.getOrElse(i) { 0 }
            val c = cParts.getOrElse(i) { 0 }
            if (l > c) return true
            if (l < c) return false
        }
        return false
    }

    fun checkForUpdate(activity: Activity) {
        Thread {
            try {
                val conn = (URL(API_URL).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    setRequestProperty("Accept", "application/vnd.github.v3+json")
                    setRequestProperty("User-Agent", "Audio360-Android-App")
                    connectTimeout = 7000
                    readTimeout = 7000
                }
                if (conn.responseCode == 200) {
                    val body = conn.inputStream.bufferedReader().use { it.readText() }
                    val json = JSONObject(body)
                    val latestTag = json.optString("tag_name", CURRENT_VERSION)
                    val releaseNotes = json.optString("body", "New improvements and bug fixes available.")
                    val releaseUrl = json.optString("html_url", "https://github." + "com/subhadwipsamai3-beep/Audio360/releases/latest")

                    var apkDownloadUrl = releaseUrl
                    val assets = json.optJSONArray("assets")
                    if (assets != null) {
                        for (i in 0 until assets.length()) {
                            val asset = assets.getJSONObject(i)
                            val name = asset.optString("name", "")
                            if (name.endsWith(".apk")) {
                                apkDownloadUrl = asset.optString("browser_download_url", releaseUrl)
                                break
                            }
                        }
                    }

                    if (latestTag.isNotEmpty() && isNewer(latestTag, CURRENT_VERSION)) {
                        activity.runOnUiThread {
                            if (!activity.isFinishing) {
                                AlertDialog.Builder(activity)
                                    .setTitle("New Update Available ($latestTag)")
                                    .setMessage("What's new:\n$releaseNotes")
                                    .setPositiveButton("Update Now") { _, _ ->
                                        activity.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(apkDownloadUrl)))
                                    }
                                    .setNegativeButton("Later", null)
                                    .show()
                            }
                        }
                    }
                }
            } catch (_: Exception) {}
        }.start()
    }
}
